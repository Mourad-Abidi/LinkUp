import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createAuthServer, SINGLE_DEVICE_CONFLICT_MESSAGE } from './server.js';

const DEVICE_1 = 'install-uuid-device-0001';
const DEVICE_2 = 'install-uuid-device-0002';
const DEVICE_3 = 'install-uuid-device-0003';

async function startTestServer(overrides = {}) {
  const sentEmails = [];
  let nowMs = 1_760_000_000_000;
  let shouldFailEmail = false;

  const server = createAuthServer({
    now: () => nowMs,
    tokenSecret: 'test-server-secret-value-for-otp-hmac',
    sendMail: async (mail) => {
      if (shouldFailEmail) {
        throw new Error('SMTP delivery refused');
      }
      sentEmails.push(mail);
    },
    ...overrides
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  return {
    baseUrl,
    sentEmails,
    advanceMs: (delta) => {
      nowMs += delta;
    },
    setFailEmail: (fail) => {
      shouldFailEmail = fail;
    },
    close: () => new Promise((resolve) => server.close(resolve))
  };
}

async function postJson(url, body) {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  });
  return { status: res.status, data: await res.json() };
}

test('full 8-digit OTP registration, login, refresh rotation, and logout lifecycle with Account ID', async () => {
  const ctx = await startTestServer();
  try {
    // 1. Invalid email rejected
    const badEmail = await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'not-an-email' });
    assert.equal(badEmail.status, 400);
    assert.equal(badEmail.data.errorCode, 'INVALID_EMAIL');

    // 2. Request code for new user -> generates 8-digit OTP
    const req1 = await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'Alice.Gmail@gmail.com' });
    assert.equal(req1.status, 200);
    assert.equal(req1.data.expiresInSeconds, 300);
    assert.equal(ctx.sentEmails.length, 1);
    const firstCode = ctx.sentEmails[0].code;
    assert.match(firstCode, /^\d{8}$/);

    // 3. Rate limit blocks immediate resend
    const immediateResend = await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'alice.gmail@gmail.com' });
    assert.equal(immediateResend.status, 429);
    assert.equal(immediateResend.data.errorCode, 'RATE_LIMITED');

    // 4. Advance past cooldown and request new code -> invalidates first code
    ctx.advanceMs(61_000);
    const req2 = await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'alice.gmail@gmail.com' });
    assert.equal(req2.status, 200);
    assert.equal(ctx.sentEmails.length, 2);
    const secondCode = ctx.sentEmails[1].code;

    if (firstCode !== secondCode) {
      const oldAttempt = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
        email: 'alice.gmail@gmail.com',
        code: firstCode,
        deviceId: DEVICE_1
      });
      assert.equal(oldAttempt.status, 401);
      assert.equal(oldAttempt.data.errorCode, 'INVALID_CODE');
    }

    // 5. Missing deviceId rejected strictly
    const noDevice = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'alice.gmail@gmail.com',
      code: secondCode
    });
    assert.equal(noDevice.status, 400);
    assert.equal(noDevice.data.errorCode, 'DEVICE_ID_REQUIRED');

    // 6. Verify second code succeeds, creates new user, assigns sequential accountNumber = 1
    const verify1 = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'alice.gmail@gmail.com',
      code: secondCode,
      deviceId: DEVICE_1,
      deviceName: 'Pixel 9 Pro'
    });
    assert.equal(verify1.status, 200);
    assert.equal(verify1.data.isNewUser, true);
    assert.equal(verify1.data.user.accountNumber, 1);
    assert.ok(verify1.data.accessToken);
    assert.ok(verify1.data.refreshToken);

    // 7. Reusing verified code is rejected
    const reuse = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'alice.gmail@gmail.com',
      code: secondCode,
      deviceId: DEVICE_1
    });
    assert.equal(reuse.status, 401);
    assert.equal(reuse.data.errorCode, 'CODE_INVALID_OR_USED');

    // 8. Refresh rotates token, preserves accountNumber = 1, and invalidates old refresh token
    const refreshed = await postJson(`${ctx.baseUrl}/api/auth/refresh`, {
      refreshToken: verify1.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(refreshed.status, 200);
    assert.equal(refreshed.data.user.accountNumber, 1);
    assert.notEqual(refreshed.data.refreshToken, verify1.data.refreshToken);

    const replayRefresh = await postJson(`${ctx.baseUrl}/api/auth/refresh`, {
      refreshToken: verify1.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(replayRefresh.status, 401);
    assert.equal(replayRefresh.data.errorCode, 'SESSION_EXPIRED');

    // 9. Refresh from wrong deviceId is rejected strictly
    const wrongDeviceRefresh = await postJson(`${ctx.baseUrl}/api/auth/refresh`, {
      refreshToken: refreshed.data.refreshToken,
      deviceId: DEVICE_2
    });
    assert.equal(wrongDeviceRefresh.status, 401);
    assert.equal(wrongDeviceRefresh.data.errorCode, 'DEVICE_SESSION_REVOKED');

    // 10. Existing user logs in on SAME device via OTP flow (isNewUser = false, same accountNumber = 1)
    ctx.advanceMs(61_000);
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'alice.gmail@gmail.com' });
    const thirdCode = ctx.sentEmails[2].code;
    const verifyExisting = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'alice.gmail@gmail.com',
      code: thirdCode,
      deviceId: DEVICE_1
    });
    assert.equal(verifyExisting.status, 200);
    assert.equal(verifyExisting.data.isNewUser, false);
    assert.equal(verifyExisting.data.user.accountNumber, 1);

    // 11. Logout releases device and revokes session
    const logoutRes = await postJson(`${ctx.baseUrl}/api/auth/logout`, {
      refreshToken: verifyExisting.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(logoutRes.status, 200);
    const afterLogoutRefresh = await postJson(`${ctx.baseUrl}/api/auth/refresh`, {
      refreshToken: verifyExisting.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(afterLogoutRefresh.status, 401);
  } finally {
    await ctx.close();
  }
});

test('enforces 5-minute code expiration, attempt lockout, and email delivery error handling', async () => {
  const ctx = await startTestServer();
  try {
    ctx.setFailEmail(true);
    const mailFail = await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'bob@gmail.com' });
    assert.equal(mailFail.status, 502);
    assert.equal(mailFail.data.errorCode, 'EMAIL_DELIVERY_FAILED');

    ctx.setFailEmail(false);
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'bob@gmail.com' });

    for (let i = 0; i < 4; i++) {
      const bad = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
        email: 'bob@gmail.com',
        code: '00000000' === ctx.sentEmails[0].code ? '99999999' : '00000000',
        deviceId: DEVICE_1
      });
      assert.equal(bad.status, 401);
      assert.equal(bad.data.errorCode, 'INVALID_CODE');
    }
    const fifthBad = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'bob@gmail.com',
      code: '00000000' === ctx.sentEmails[0].code ? '99999999' : '00000000',
      deviceId: DEVICE_1
    });
    assert.equal(fifthBad.status, 429);
    assert.equal(fifthBad.data.errorCode, 'TOO_MANY_ATTEMPTS');

    ctx.advanceMs(16 * 60 * 1000);
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'bob@gmail.com' });
    const freshCode = ctx.sentEmails[1].code;
    ctx.advanceMs(5 * 60 * 1000 + 1000);
    const expired = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'bob@gmail.com',
      code: freshCode,
      deviceId: DEVICE_1
    });
    assert.equal(expired.status, 401);
    assert.equal(expired.data.errorCode, 'CODE_EXPIRED');
  } finally {
    await ctx.close();
  }
});

test('assigns sequential non-reusable IDs, persists across restarts, and backfills legacy accounts', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'linkup-auth-db-'));
  const dbPath = path.join(tmpDir, 'auth-db.json');

  // Seed legacy pre-existing DB without accountNumber on two accounts
  fs.writeFileSync(
    dbPath,
    JSON.stringify({
      version: 1,
      nextAccountNumber: 1,
      users: {
        'legacy1@gmail.com': {
          id: 'legacy-uuid-1',
          email: 'legacy1@gmail.com',
          fullName: 'Legacy One',
          username: 'legacy1',
          dateJoined: 'Oct 01, 2026',
          createdAtMs: 1_759_000_000_000,
          activeDevice: null
        },
        'legacy2@gmail.com': {
          id: 'legacy-uuid-2',
          email: 'legacy2@gmail.com',
          fullName: 'Legacy Two',
          username: 'legacy2',
          dateJoined: 'Oct 02, 2026',
          createdAtMs: 1_759_100_000_000,
          activeDevice: null
        }
      },
      refreshTokens: {}
    }),
    'utf8'
  );

  const ctx1 = await startTestServer({ dbPath });
  try {
    // Sign into legacy1 -> retrieves backfilled accountNumber = 1 (without duplicating account)
    await postJson(`${ctx1.baseUrl}/api/auth/request-code`, { email: 'legacy1@gmail.com' });
    const l1 = await postJson(`${ctx1.baseUrl}/api/auth/verify-code`, {
      email: 'legacy1@gmail.com',
      code: ctx1.sentEmails.at(-1).code,
      deviceId: DEVICE_1
    });
    assert.equal(l1.status, 200);
    assert.equal(l1.data.isNewUser, false);
    assert.equal(l1.data.user.id, 'legacy-uuid-1');
    assert.equal(l1.data.user.accountNumber, 1);

    // Delete legacy1 account
    const delRes = await postJson(`${ctx1.baseUrl}/api/auth/account/delete`, {
      refreshToken: l1.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(delRes.status, 200);
    assert.equal(delRes.data.retiredAccountNumber, 1);

    // Register a brand new user -> receives "3" (never reuses deleted "1" or legacy2's "2")
    await postJson(`${ctx1.baseUrl}/api/auth/request-code`, { email: 'newuser3@gmail.com' });
    const n3 = await postJson(`${ctx1.baseUrl}/api/auth/verify-code`, {
      email: 'newuser3@gmail.com',
      code: ctx1.sentEmails.at(-1).code,
      deviceId: DEVICE_2
    });
    assert.equal(n3.status, 200);
    assert.equal(n3.data.isNewUser, true);
    assert.equal(n3.data.user.accountNumber, 3);
  } finally {
    await ctx1.close();
  }

  // Restart server from persisted disk DB -> retains nextAccountNumber & activeDevice lock
  const ctx2 = await startTestServer({ dbPath });
  try {
    await postJson(`${ctx2.baseUrl}/api/auth/request-code`, { email: 'legacy2@gmail.com' });
    const l2 = await postJson(`${ctx2.baseUrl}/api/auth/verify-code`, {
      email: 'legacy2@gmail.com',
      code: ctx2.sentEmails.at(-1).code,
      deviceId: DEVICE_1
    });
    assert.equal(l2.status, 200);
    assert.equal(l2.data.user.accountNumber, 2);

    await postJson(`${ctx2.baseUrl}/api/auth/request-code`, { email: 'newuser4@gmail.com' });
    const n4 = await postJson(`${ctx2.baseUrl}/api/auth/verify-code`, {
      email: 'newuser4@gmail.com',
      code: ctx2.sentEmails.at(-1).code,
      deviceId: DEVICE_3
    });
    assert.equal(n4.status, 200);
    assert.equal(n4.data.user.accountNumber, 4);
  } finally {
    await ctx2.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('enforces strict single-device policy, prevents concurrent claims, and supports email recovery with security alert', async () => {
  const ctx = await startTestServer();
  try {
    // Sign in on Device 1
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'solo@gmail.com' });
    const login1 = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'solo@gmail.com',
      code: ctx.sentEmails.at(-1).code,
      deviceId: DEVICE_1,
      deviceName: 'Pixel 8'
    });
    assert.equal(login1.status, 200);
    assert.equal(login1.data.user.accountNumber, 1);

    // Attempt login on Device 2 (or after reinstall/clear data generating new deviceId) -> BLOCKED (409)
    ctx.advanceMs(61_000);
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'solo@gmail.com' });
    const blockedLogin = await postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
      email: 'solo@gmail.com',
      code: ctx.sentEmails.at(-1).code,
      deviceId: DEVICE_2,
      deviceName: 'Galaxy S25'
    });
    assert.equal(blockedLogin.status, 409);
    assert.equal(blockedLogin.data.errorCode, 'DEVICE_ALREADY_ACTIVE');
    assert.equal(blockedLogin.data.message, SINGLE_DEVICE_CONFLICT_MESSAGE);

    // Device 1's session remains active until logged out or recovered
    const validate1 = await postJson(`${ctx.baseUrl}/api/auth/validate`, {
      refreshToken: login1.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(validate1.status, 200);
    assert.equal(validate1.data.valid, true);

    // Account Recovery on Device 2 via registered email OTP
    const recReq = await postJson(`${ctx.baseUrl}/api/auth/recovery/request-code`, {
      email: 'solo@gmail.com',
      deviceId: DEVICE_2
    });
    assert.equal(recReq.status, 200);
    const recoveryMail = ctx.sentEmails.at(-1);
    assert.equal(recoveryMail.kind, 'recovery_otp');

    const recVerify = await postJson(`${ctx.baseUrl}/api/auth/recovery/verify-code`, {
      email: 'solo@gmail.com',
      code: recoveryMail.code,
      deviceId: DEVICE_2,
      deviceName: 'Galaxy S25'
    });
    assert.equal(recVerify.status, 200);
    assert.equal(recVerify.data.deviceRecovered, true);
    assert.equal(recVerify.data.securityAlertSent, true);
    assert.equal(recVerify.data.user.accountNumber, 1);

    // Security notification email was delivered to registered email
    const alertEmail = ctx.sentEmails.at(-1);
    assert.equal(alertEmail.kind, 'device_alert');
    assert.equal(alertEmail.to, 'solo@gmail.com');
    assert.match(alertEmail.text, /Galaxy S25/);

    // Device 1's previous session is now revoked immediately!
    const device1RefreshAfterRecovery = await postJson(`${ctx.baseUrl}/api/auth/refresh`, {
      refreshToken: login1.data.refreshToken,
      deviceId: DEVICE_1
    });
    assert.equal(device1RefreshAfterRecovery.status, 401);
    assert.equal(device1RefreshAfterRecovery.data.errorCode, 'DEVICE_SESSION_REVOKED');

    // Concurrent claim race after logout: Device 1 & Device 3 try simultaneously -> only ONE succeeds!
    await postJson(`${ctx.baseUrl}/api/auth/logout`, {
      refreshToken: recVerify.data.refreshToken,
      deviceId: DEVICE_2
    });
    ctx.advanceMs(61_000);
    await postJson(`${ctx.baseUrl}/api/auth/request-code`, { email: 'solo@gmail.com' });
    const raceOtp = ctx.sentEmails.at(-1).code;
    const [raceA, raceB] = await Promise.all([
      postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
        email: 'solo@gmail.com',
        code: raceOtp,
        deviceId: DEVICE_1,
        deviceName: 'Pixel 8'
      }),
      postJson(`${ctx.baseUrl}/api/auth/verify-code`, {
        email: 'solo@gmail.com',
        code: raceOtp,
        deviceId: DEVICE_3,
        deviceName: 'Tablet Pro'
      })
    ]);
    const statuses = [raceA.status, raceB.status].sort();
    assert.equal(statuses[0], 200);
    assert.notEqual(statuses[1], 200);
  } finally {
    await ctx.close();
  }
});

import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import net from 'node:net';
import path from 'node:path';
import tls from 'node:tls';
import { fileURLToPath } from 'node:url';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const OTP_REGEX = /^\d{8}$/;

export const DEFAULT_OTP_TTL_MS = 5 * 60 * 1000; // 5 minutes
export const DEFAULT_RESEND_COOLDOWN_MS = 60 * 1000; // 60 seconds
export const DEFAULT_RATE_WINDOW_MS = 15 * 60 * 1000; // 15 minutes
export const DEFAULT_MAX_REQUESTS_PER_WINDOW = 5;
export const DEFAULT_MAX_VERIFY_ATTEMPTS = 5;
export const DEFAULT_LOCKOUT_MS = 15 * 60 * 1000; // 15 minutes
export const DEFAULT_ACCESS_TTL_MS = 15 * 60 * 1000; // 15 minutes
export const DEFAULT_REFRESH_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days

export const SINGLE_DEVICE_CONFLICT_MESSAGE =
  'This account is already active on another device. Log out from your previous device before signing in here.';

function hashSecret(value, salt, serverSecret) {
  return crypto
    .createHmac('sha256', `${serverSecret}:${salt}`)
    .update(value)
    .digest();
}

function hashOpaque(value, serverSecret) {
  return crypto
    .createHmac('sha256', serverSecret)
    .update(String(value))
    .digest('hex');
}

function timingSafeHexEqual(aHex, bHex) {
  if (typeof aHex !== 'string' || typeof bHex !== 'string' || aHex.length !== bHex.length) {
    return false;
  }
  return crypto.timingSafeEqual(Buffer.from(aHex, 'utf8'), Buffer.from(bHex, 'utf8'));
}

function normalizeEmail(raw) {
  return typeof raw === 'string' ? raw.trim().toLowerCase() : '';
}

function normalizeDeviceId(raw) {
  if (typeof raw !== 'string') return '';
  const trimmed = raw.trim();
  if (trimmed.length < 8 || trimmed.length > 160) return '';
  return trimmed;
}

function sanitizeDeviceName(raw) {
  if (typeof raw !== 'string') return 'Android Device';
  const clean = raw.replace(/[\r\n<>]+/g, ' ').trim().slice(0, 64);
  return clean || 'Android Device';
}

function defaultDisplayName(email) {
  const local = email.split('@')[0] || 'User';
  const built = local
    .split(/[._-]+/)
    .filter(Boolean)
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(' ');
  return built || 'LinkUp User';
}

function formatJoinedDate(nowMs) {
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: '2-digit',
    year: 'numeric'
  }).format(new Date(nowMs));
}

function sanitizeHeaderValue(v) {
  return String(v || '').replace(/[\r\n]+/g, ' ').trim();
}

/**
 * Minimal SMTP over TLS (port 465) / STARTTLS (port 587) or Resend HTTPS sender.
 * Credentials are read strictly from server environment variables.
 */
export async function sendEmailViaConfiguredTransport({ to, code, subject, text }) {
  const resendApiKey = process.env.RESEND_API_KEY?.trim();
  const from = sanitizeHeaderValue(
    process.env.EMAIL_FROM || process.env.SMTP_USER || 'LinkUp <no-reply@linkup.app>'
  );
  const resolvedSubject = subject || 'Your LinkUp 8-digit verification code';
  const resolvedText =
    text ||
    [
      'LinkUp Verification Code',
      '',
      `Your 8-digit verification code is: ${code}`,
      '',
      'This code expires in 5 minutes and can only be used once.',
      'If you did not request this code, you can safely ignore this email.'
    ].join('\n');

  if (resendApiKey) {
    const resp = await fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${resendApiKey}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        from,
        to: [to],
        subject: resolvedSubject,
        text: resolvedText
      })
    });
    if (!resp.ok) {
      const errBody = await resp.text().catch(() => '');
      throw new Error(`Email provider rejected delivery (${resp.status}): ${errBody}`);
    }
    return;
  }

  const smtpHost = process.env.SMTP_HOST?.trim();
  const smtpUser = process.env.SMTP_USER?.trim();
  const smtpPass = process.env.SMTP_PASS;
  const smtpPort = Number(process.env.SMTP_PORT || 465);
  const smtpSecure = process.env.SMTP_SECURE !== 'false' && smtpPort === 465;

  if (!smtpHost || !smtpUser || !smtpPass) {
    throw new Error(
      'Server email delivery transport is not configured (set SMTP_HOST/SMTP_USER/SMTP_PASS or RESEND_API_KEY).'
    );
  }

  await sendSmtpMail({
    host: smtpHost,
    port: smtpPort,
    secure: smtpSecure,
    user: smtpUser,
    pass: smtpPass,
    from,
    to,
    subject: resolvedSubject,
    text: resolvedText
  });
}

async function sendSmtpMail({ host, port, secure, user, pass, from, to, subject, text }) {
  const createLineReader = (socket) => {
    let buffer = '';
    const waiters = [];
    socket.on('data', (chunk) => {
      buffer += chunk.toString('utf8');
      while (waiters.length > 0) {
        const match = buffer.match(/^((?:.*\r?\n)*?\d{3} [^\r\n]*\r?\n)/);
        if (!match) break;
        const response = match[1];
        buffer = buffer.slice(response.length);
        const resolve = waiters.shift();
        resolve(response);
      }
    });
    return () =>
      new Promise((resolve, reject) => {
        const match = buffer.match(/^((?:.*\r?\n)*?\d{3} [^\r\n]*\r?\n)/);
        if (match) {
          const response = match[1];
          buffer = buffer.slice(response.length);
          resolve(response);
          return;
        }
        waiters.push(resolve);
        socket.once('error', reject);
        socket.once('close', () => reject(new Error('SMTP connection closed unexpectedly')));
      });
  };

  let socket = secure
    ? await new Promise((resolve, reject) => {
        const s = tls.connect({ host, port, servername: host }, () => resolve(s));
        s.once('error', reject);
      })
    : await new Promise((resolve, reject) => {
        const s = net.connect({ host, port }, () => resolve(s));
        s.once('error', reject);
      });

  socket.setTimeout(12_000, () => {
    socket.destroy(new Error('SMTP timeout'));
  });

  let readResponse = createLineReader(socket);
  const sendCmd = async (cmd, expectedPrefix) => {
    socket.write(`${cmd}\r\n`);
    const resp = await readResponse();
    if (!resp.startsWith(expectedPrefix)) {
      throw new Error(`SMTP error for command: ${resp.trim()}`);
    }
    return resp;
  };

  try {
    const greeting = await readResponse();
    if (!greeting.startsWith('220')) {
      throw new Error(`SMTP rejected connection: ${greeting.trim()}`);
    }

    const ehloResp = await sendCmd('EHLO linkup.app', '250');
    if (!secure && ehloResp.includes('STARTTLS')) {
      await sendCmd('STARTTLS', '220');
      socket = await new Promise((resolve, reject) => {
        const upgraded = tls.connect({ socket, servername: host }, () => resolve(upgraded));
        upgraded.once('error', reject);
      });
      readResponse = createLineReader(socket);
      await sendCmd('EHLO linkup.app', '250');
    }

    await sendCmd('AUTH LOGIN', '334');
    await sendCmd(Buffer.from(user, 'utf8').toString('base64'), '334');
    await sendCmd(Buffer.from(pass, 'utf8').toString('base64'), '235');

    const envelopeFrom = sanitizeHeaderValue(user);
    const cleanTo = sanitizeHeaderValue(to);
    await sendCmd(`MAIL FROM:<${envelopeFrom}>`, '250');
    await sendCmd(`RCPT TO:<${cleanTo}>`, '250');
    await sendCmd('DATA', '354');

    const payload = [
      `From: ${sanitizeHeaderValue(from)}`,
      `To: <${cleanTo}>`,
      `Subject: ${sanitizeHeaderValue(subject)}`,
      `Date: ${new Date().toUTCString()}`,
      'MIME-Version: 1.0',
      'Content-Type: text/plain; charset=UTF-8',
      '',
      text.replace(/\r?\n/g, '\r\n').replace(/^\./gm, '..'),
      '.'
    ].join('\r\n');

    socket.write(`${payload}\r\n`);
    const dataResp = await readResponse();
    if (!dataResp.startsWith('250')) {
      throw new Error(`SMTP DATA rejected: ${dataResp.trim()}`);
    }
    socket.write('QUIT\r\n');
  } finally {
    socket.end();
  }
}

/**
 * Transactional persistent auth store backed by atomic rename writes (or pure memory if dbPath === null).
 * Guarantees monotonic non-reusable account IDs and atomic single-device locking.
 */
function createTransactionalStore(dbPath, now) {
  let state = {
    version: 1,
    nextAccountNumber: 1,
    retiredAccountNumbers: [],
    users: {},
    refreshTokens: {}
  };

  function migrateAndNormalizeLoadedState(rawState) {
    const users = rawState?.users && typeof rawState.users === 'object' ? { ...rawState.users } : {};
    const refreshTokens =
      rawState?.refreshTokens && typeof rawState.refreshTokens === 'object'
        ? { ...rawState.refreshTokens }
        : {};
    const retired = Array.isArray(rawState?.retiredAccountNumbers)
      ? rawState.retiredAccountNumbers.filter((n) => Number.isInteger(n) && n >= 1)
      : [];

    let maxNumber = 0;
    const seenEmails = new Set();
    const usersMissingNumber = [];

    for (const [key, candidate] of Object.entries(users)) {
      if (!candidate || typeof candidate !== 'object') {
        delete users[key];
        continue;
      }
      const normEmail = normalizeEmail(candidate.email || key);
      if (!normEmail || seenEmails.has(normEmail)) {
        delete users[key];
        continue;
      }
      seenEmails.add(normEmail);
      if (key !== normEmail) {
        delete users[key];
      }
      const existingNum = Number(candidate.accountNumber);
      if (Number.isInteger(existingNum) && existingNum >= 1) {
        maxNumber = Math.max(maxNumber, existingNum);
        users[normEmail] = { ...candidate, email: normEmail, accountNumber: existingNum };
      } else {
        users[normEmail] = { ...candidate, email: normEmail };
        usersMissingNumber.push(users[normEmail]);
      }
    }

    for (const n of retired) {
      maxNumber = Math.max(maxNumber, n);
    }

    const storedNext = Number.isInteger(rawState?.nextAccountNumber) ? rawState.nextAccountNumber : 1;
    let nextAccountNumber = Math.max(storedNext, maxNumber + 1);

    // Deterministically assign sequential permanent IDs to pre-existing accounts without duplicates
    usersMissingNumber.sort((a, b) => {
      const aTs = Number(a.createdAtMs) || 0;
      const bTs = Number(b.createdAtMs) || 0;
      if (aTs !== bTs) return aTs - bTs;
      return String(a.email).localeCompare(String(b.email));
    });

    let mutated = usersMissingNumber.length > 0;
    for (const user of usersMissingNumber) {
      user.accountNumber = nextAccountNumber;
      nextAccountNumber += 1;
    }

    state = {
      version: 1,
      nextAccountNumber,
      retiredAccountNumbers: retired,
      users,
      refreshTokens
    };

    if (mutated && dbPath) {
      flushToDiskSync(state);
    }
  }

  function flushToDiskSync(snapshot) {
    if (!dbPath) return;
    const dir = path.dirname(dbPath);
    fs.mkdirSync(dir, { recursive: true });
    const tmpPath = `${dbPath}.tmp.${process.pid}.${crypto.randomBytes(6).toString('hex')}`;
    const payload = JSON.stringify(snapshot, null, 2);
    fs.writeFileSync(tmpPath, payload, { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(tmpPath, dbPath);
  }

  if (dbPath && fs.existsSync(dbPath)) {
    const raw = fs.readFileSync(dbPath, 'utf8').trim();
    if (raw) {
      migrateAndNormalizeLoadedState(JSON.parse(raw));
    }
  }

  // Serialized mutex queue guarantees atomic ACID commits across concurrent HTTP requests
  let txQueue = Promise.resolve();

  function runTransaction(fn) {
    const exec = txQueue.then(async () => {
      const draft = structuredClone(state);
      let dirty = false;
      const markDirty = () => {
        dirty = true;
      };
      const result = await fn(draft, { markDirty, now: now() });
      if (dirty) {
        if (dbPath) {
          flushToDiskSync(draft);
        }
        state = draft;
      }
      return result;
    });
    txQueue = exec.catch(() => {});
    return exec;
  }

  function readSnapshot() {
    return structuredClone(state);
  }

  return { runTransaction, readSnapshot };
}

export function createAuthServer({
  dbPath = null,
  sendMail = sendEmailViaConfiguredTransport,
  now = () => Date.now(),
  tokenSecret = process.env.TOKEN_SECRET || crypto.randomBytes(32).toString('hex'),
  otpTtlMs = DEFAULT_OTP_TTL_MS,
  resendCooldownMs = DEFAULT_RESEND_COOLDOWN_MS,
  rateWindowMs = DEFAULT_RATE_WINDOW_MS,
  maxRequestsPerWindow = DEFAULT_MAX_REQUESTS_PER_WINDOW,
  maxVerifyAttempts = DEFAULT_MAX_VERIFY_ATTEMPTS,
  lockoutMs = DEFAULT_LOCKOUT_MS,
  accessTtlMs = DEFAULT_ACCESS_TTL_MS,
  refreshTtlMs = DEFAULT_REFRESH_TTL_MS
} = {}) {
  const store = createTransactionalStore(dbPath, now);
  const activeOtpsByEmail = new Map();
  const recoveryOtpsByEmail = new Map();
  const requestTimestampsByEmail = new Map();
  const recoveryRequestTimestampsByEmail = new Map();
  const lockoutUntilByEmail = new Map();

  function formatPublicUser(user) {
    return {
      id: user.id,
      accountNumber: user.accountNumber,
      email: user.email,
      fullName: user.fullName,
      username: user.username,
      dateJoined: user.dateJoined,
      isVerified: true,
      activeDeviceName: user.activeDevice?.deviceName || null
    };
  }

  function issueSessionTokensInDraft(draft, user, deviceIdHash, deviceName, currentMs) {
    const sessionId = crypto.randomUUID();
    const accessExpiresAt = currentMs + accessTtlMs;
    const refreshExpiresAt = currentMs + refreshTtlMs;

    const payload = Buffer.from(
      JSON.stringify({
        sub: user.id,
        acct: user.accountNumber,
        email: user.email,
        sid: sessionId,
        exp: accessExpiresAt
      })
    ).toString('base64url');
    const sig = crypto
      .createHmac('sha256', tokenSecret)
      .update(payload)
      .digest('base64url');
    const accessToken = `${payload}.${sig}`;
    const refreshToken = crypto.randomBytes(40).toString('base64url');
    const refreshTokenHash = hashOpaque(refreshToken, tokenSecret);

    // Revoke stale refresh tokens from previous sessions (retain short-lived revoked tombstones for replaced devices)
    for (const [tokenKey, rec] of Object.entries(draft.refreshTokens)) {
      if (currentMs > rec.expiresAt) {
        delete draft.refreshTokens[tokenKey];
      } else if (rec.email === user.email) {
        if (!timingSafeHexEqual(rec.deviceIdHash, deviceIdHash)) {
          draft.refreshTokens[tokenKey] = {
            ...rec,
            revoked: true,
            revokedReason: 'DEVICE_SESSION_REVOKED'
          };
        } else {
          delete draft.refreshTokens[tokenKey];
        }
      }
    }

    draft.refreshTokens[refreshTokenHash] = {
      userId: user.id,
      accountNumber: user.accountNumber,
      email: user.email,
      sessionId,
      deviceIdHash,
      expiresAt: refreshExpiresAt,
      revoked: false,
      revokedReason: null
    };

    user.activeDevice = {
      deviceIdHash,
      deviceName,
      sessionId,
      boundAtMs: currentMs
    };
    user.lastKnownDeviceIdHash = deviceIdHash;

    return {
      accessToken,
      refreshToken,
      expiresAtEpochMs: accessExpiresAt,
      refreshExpiresAtEpochMs: refreshExpiresAt,
      user: formatPublicUser(user)
    };
  }

  async function notifyNewDeviceActive(user, deviceName, currentMs, viaRecovery) {
    const formattedTime = new Date(currentMs).toISOString();
    const subject = 'LinkUp Security Alert: New device active on your account';
    const text = [
      'LinkUp Account Security Notification',
      '',
      `A new device is now active on your LinkUp account (${user.email}, Account ID ${String(user.accountNumber).padStart(6, '0')}).`,
      `Device: ${deviceName}`,
      `Method: ${viaRecovery ? 'Email-verified account recovery' : 'Email verification login'}`,
      `Time (UTC): ${formattedTime}`,
      '',
      'Your previous device session has been locked/revoked under the single-device policy.',
      'If you did not authorize this activity, recover your account immediately using your registered email.'
    ].join('\n');

    try {
      await sendMail({
        to: user.email,
        kind: 'device_alert',
        subject,
        text,
        deviceName,
        accountNumber: user.accountNumber,
        viaRecovery
      });
      return true;
    } catch {
      return false;
    }
  }

  function sendJson(res, statusCode, body) {
    const raw = JSON.stringify(body);
    res.writeHead(statusCode, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff'
    });
    res.end(raw);
  }

  function parseJsonBody(req) {
    return new Promise((resolve, reject) => {
      let total = 0;
      const chunks = [];
      req.on('data', (chunk) => {
        total += chunk.length;
        if (total > 16 * 1024) {
          reject(Object.assign(new Error('Payload too large'), { statusCode: 413 }));
          req.destroy();
          return;
        }
        chunks.push(chunk);
      });
      req.on('end', () => {
        try {
          const text = Buffer.concat(chunks).toString('utf8').trim();
          resolve(text ? JSON.parse(text) : {});
        } catch {
          reject(Object.assign(new Error('Invalid JSON payload'), { statusCode: 400 }));
        }
      });
      req.on('error', reject);
    });
  }

  async function issueOtpCode({ email, otpMap, timestampMap, kind, subjectBuilder, textBuilder }) {
    const currentMs = now();

    const lockoutUntil = lockoutUntilByEmail.get(email) || 0;
    if (currentMs < lockoutUntil) {
      const retryAfterSeconds = Math.max(1, Math.ceil((lockoutUntil - currentMs) / 1000));
      return {
        status: 429,
        body: {
          errorCode: 'TOO_MANY_ATTEMPTS',
          message: `Too many failed verification attempts. Please wait ${retryAfterSeconds} seconds before requesting a new code.`,
          retryAfterSeconds
        }
      };
    }

    const existingOtp = otpMap.get(email);
    if (existingOtp && currentMs - existingOtp.issuedAt < resendCooldownMs) {
      const retryAfterSeconds = Math.max(
        1,
        Math.ceil((resendCooldownMs - (currentMs - existingOtp.issuedAt)) / 1000)
      );
      return {
        status: 429,
        body: {
          errorCode: 'RATE_LIMITED',
          message: `Please wait ${retryAfterSeconds} seconds before requesting another verification code.`,
          retryAfterSeconds
        }
      };
    }

    const recentRequests = (timestampMap.get(email) || []).filter(
      (ts) => currentMs - ts < rateWindowMs
    );
    if (recentRequests.length >= maxRequestsPerWindow) {
      const oldest = recentRequests[0];
      const retryAfterSeconds = Math.max(1, Math.ceil((rateWindowMs - (currentMs - oldest)) / 1000));
      return {
        status: 429,
        body: {
          errorCode: 'RATE_LIMITED',
          message: 'Too many code requests. Please wait before trying again.',
          retryAfterSeconds
        }
      };
    }

    otpMap.delete(email);

    const code = String(crypto.randomInt(10_000_000, 100_000_000));
    const salt = crypto.randomBytes(16).toString('hex');
    const digest = hashSecret(code, salt, tokenSecret);

    const otpRecord = {
      salt,
      digest,
      issuedAt: currentMs,
      expiresAt: currentMs + otpTtlMs,
      attempts: 0,
      used: false
    };

    try {
      await sendMail({
        to: email,
        code,
        kind,
        subject: subjectBuilder(code),
        text: textBuilder(code)
      });
    } catch {
      return {
        status: 502,
        body: {
          errorCode: 'EMAIL_DELIVERY_FAILED',
          message: 'Could not send the verification email. Please check your address or try again shortly.'
        }
      };
    }

    otpMap.set(email, otpRecord);
    recentRequests.push(currentMs);
    timestampMap.set(email, recentRequests);

    return {
      status: 200,
      body: {
        status: 'CODE_SENT',
        email,
        expiresInSeconds: Math.floor(otpTtlMs / 1000),
        resendCooldownSeconds: Math.floor(resendCooldownMs / 1000)
      }
    };
  }

  function verifyOtpRecord({ email, code, otpMap, currentMs }) {
    const lockoutUntil = lockoutUntilByEmail.get(email) || 0;
    if (currentMs < lockoutUntil) {
      const retryAfterSeconds = Math.max(1, Math.ceil((lockoutUntil - currentMs) / 1000));
      return {
        ok: false,
        status: 429,
        body: {
          errorCode: 'TOO_MANY_ATTEMPTS',
          message: `Too many failed attempts. Try again in ${retryAfterSeconds} seconds.`,
          retryAfterSeconds
        }
      };
    }

    const otpRecord = otpMap.get(email);
    if (!otpRecord || otpRecord.used) {
      return {
        ok: false,
        status: 401,
        body: {
          errorCode: 'CODE_INVALID_OR_USED',
          message: 'This verification code is invalid or has already been used. Please request a new code.'
        }
      };
    }

    if (currentMs > otpRecord.expiresAt) {
      otpMap.delete(email);
      return {
        ok: false,
        status: 401,
        body: {
          errorCode: 'CODE_EXPIRED',
          message: 'Verification code has expired (valid for 5 minutes). Please request a new code.'
        }
      };
    }

    const candidateDigest = hashSecret(code, otpRecord.salt, tokenSecret);
    const isMatch =
      candidateDigest.length === otpRecord.digest.length &&
      crypto.timingSafeEqual(candidateDigest, otpRecord.digest);

    if (!isMatch) {
      otpRecord.attempts += 1;
      if (otpRecord.attempts >= maxVerifyAttempts) {
        otpMap.delete(email);
        lockoutUntilByEmail.set(email, currentMs + lockoutMs);
        return {
          ok: false,
          status: 429,
          body: {
            errorCode: 'TOO_MANY_ATTEMPTS',
            message: 'Too many incorrect attempts. Please request a new verification code later.',
            retryAfterSeconds: Math.floor(lockoutMs / 1000)
          }
        };
      }
      const remaining = maxVerifyAttempts - otpRecord.attempts;
      return {
        ok: false,
        status: 401,
        body: {
          errorCode: 'INVALID_CODE',
          message: `Incorrect verification code. ${remaining} attempt(s) remaining.`,
          remainingAttempts: remaining
        }
      };
    }

    otpRecord.used = true;
    otpMap.delete(email);
    lockoutUntilByEmail.delete(email);
    return { ok: true };
  }

  async function handleRequestCode(req, res) {
    const body = await parseJsonBody(req);
    const email = normalizeEmail(body.email);

    if (!email || email.length > 254 || !EMAIL_REGEX.test(email)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_EMAIL',
        message: 'Please enter a valid Gmail or email address.'
      });
    }

    const out = await issueOtpCode({
      email,
      otpMap: activeOtpsByEmail,
      timestampMap: requestTimestampsByEmail,
      kind: 'otp',
      subjectBuilder: () => 'Your LinkUp 8-digit verification code',
      textBuilder: (code) =>
        [
          'LinkUp Verification Code',
          '',
          `Your 8-digit verification code is: ${code}`,
          '',
          'This code expires in 5 minutes and can only be used once.',
          'If you did not request this code, you can safely ignore this email.'
        ].join('\n')
    });
    return sendJson(res, out.status, out.body);
  }

  async function handleVerifyCode(req, res) {
    const body = await parseJsonBody(req);
    const email = normalizeEmail(body.email);
    const code = typeof body.code === 'string' ? body.code.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);
    const deviceName = sanitizeDeviceName(body.deviceName);

    if (!email || email.length > 254 || !EMAIL_REGEX.test(email)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_EMAIL',
        message: 'Please enter a valid email address.'
      });
    }

    if (!OTP_REGEX.test(code)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_CODE_FORMAT',
        message: 'Please enter all 8 digits of your verification code.'
      });
    }

    if (!deviceId) {
      return sendJson(res, 400, {
        errorCode: 'DEVICE_ID_REQUIRED',
        message: 'A valid device installation identifier is required.'
      });
    }

    const deviceIdHash = hashOpaque(deviceId, tokenSecret);

    const txOutcome = await store.runTransaction((draft, { markDirty, now: currentMs }) => {
      const otpCheck = verifyOtpRecord({
        email,
        code,
        otpMap: activeOtpsByEmail,
        currentMs
      });
      if (!otpCheck.ok) {
        return { status: otpCheck.status, body: otpCheck.body };
      }

      let user = draft.users[email];
      let isNewUser = false;

      if (!user) {
        isNewUser = true;
        const assignedAccountNumber = draft.nextAccountNumber;
        draft.nextAccountNumber += 1;

        const localPart = (email.split('@')[0] || 'linkup_user').toLowerCase();
        user = {
          id: crypto.randomUUID(),
          accountNumber: assignedAccountNumber,
          email,
          fullName: defaultDisplayName(email),
          username: localPart,
          dateJoined: formatJoinedDate(currentMs),
          createdAtMs: currentMs,
          activeDevice: null,
          lastKnownDeviceIdHash: null
        };
        draft.users[email] = user;
        markDirty();
      } else if (!Number.isInteger(user.accountNumber) || user.accountNumber < 1) {
        user.accountNumber = draft.nextAccountNumber;
        draft.nextAccountNumber += 1;
        markDirty();
      }

      // Atomic strict single-device check
      if (
        user.activeDevice &&
        user.activeDevice.deviceIdHash &&
        !timingSafeHexEqual(user.activeDevice.deviceIdHash, deviceIdHash)
      ) {
        // Persist user record creation/backfill if needed, but NEVER alter activeDevice or issue tokens
        return {
          status: 409,
          body: {
            errorCode: 'DEVICE_ALREADY_ACTIVE',
            message: SINGLE_DEVICE_CONFLICT_MESSAGE
          }
        };
      }

      const isDeviceSwitch =
        !isNewUser &&
        Boolean(user.lastKnownDeviceIdHash) &&
        !timingSafeHexEqual(user.lastKnownDeviceIdHash, deviceIdHash);

      const session = issueSessionTokensInDraft(draft, user, deviceIdHash, deviceName, currentMs);
      markDirty();

      return {
        status: 200,
        shouldNotifyNewDevice: isDeviceSwitch,
        userSnapshot: formatPublicUser(user),
        deviceName,
        currentMs,
        body: {
          status: 'AUTHENTICATED',
          isNewUser,
          ...session
        }
      };
    });

    if (txOutcome.status === 200 && txOutcome.shouldNotifyNewDevice) {
      await notifyNewDeviceActive(txOutcome.userSnapshot, txOutcome.deviceName, txOutcome.currentMs, false);
    }

    return sendJson(res, txOutcome.status, txOutcome.body);
  }

  async function handleRecoveryRequestCode(req, res) {
    const body = await parseJsonBody(req);
    const email = normalizeEmail(body.email);
    const deviceId = normalizeDeviceId(body.deviceId);

    if (!email || email.length > 254 || !EMAIL_REGEX.test(email)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_EMAIL',
        message: 'Please enter a valid email address.'
      });
    }

    if (!deviceId) {
      return sendJson(res, 400, {
        errorCode: 'DEVICE_ID_REQUIRED',
        message: 'A valid device installation identifier is required.'
      });
    }

    const snapshot = store.readSnapshot();
    const existingUser = snapshot.users[email];
    if (!existingUser) {
      return sendJson(res, 404, {
        errorCode: 'ACCOUNT_NOT_FOUND',
        message: 'No LinkUp account was found for that email address.'
      });
    }

    const out = await issueOtpCode({
      email,
      otpMap: recoveryOtpsByEmail,
      timestampMap: recoveryRequestTimestampsByEmail,
      kind: 'recovery_otp',
      subjectBuilder: () => 'LinkUp Account Recovery Verification Code',
      textBuilder: (code) =>
        [
          'LinkUp Account Recovery Request',
          '',
          `Your 8-digit account recovery verification code is: ${code}`,
          '',
          'Entering this code will release the previous device registration and activate your new device.',
          'This code expires in 5 minutes and can only be used once.',
          'If you did not request device recovery, keep this code private.'
        ].join('\n')
    });
    return sendJson(res, out.status, out.body);
  }

  async function handleRecoveryVerifyCode(req, res) {
    const body = await parseJsonBody(req);
    const email = normalizeEmail(body.email);
    const code = typeof body.code === 'string' ? body.code.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);
    const deviceName = sanitizeDeviceName(body.deviceName);

    if (!email || email.length > 254 || !EMAIL_REGEX.test(email)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_EMAIL',
        message: 'Please enter a valid email address.'
      });
    }

    if (!OTP_REGEX.test(code)) {
      return sendJson(res, 400, {
        errorCode: 'INVALID_CODE_FORMAT',
        message: 'Please enter all 8 digits of your recovery verification code.'
      });
    }

    if (!deviceId) {
      return sendJson(res, 400, {
        errorCode: 'DEVICE_ID_REQUIRED',
        message: 'A valid device installation identifier is required.'
      });
    }

    const deviceIdHash = hashOpaque(deviceId, tokenSecret);

    const txOutcome = await store.runTransaction((draft, { markDirty, now: currentMs }) => {
      const otpCheck = verifyOtpRecord({
        email,
        code,
        otpMap: recoveryOtpsByEmail,
        currentMs
      });
      if (!otpCheck.ok) {
        return { status: otpCheck.status, body: otpCheck.body };
      }

      const user = draft.users[email];
      if (!user) {
        return {
          status: 404,
          body: {
            errorCode: 'ACCOUNT_NOT_FOUND',
            message: 'No LinkUp account was found for that email address.'
          }
        };
      }

      if (!Number.isInteger(user.accountNumber) || user.accountNumber < 1) {
        user.accountNumber = draft.nextAccountNumber;
        draft.nextAccountNumber += 1;
      }

      // Release old activeDevice and revoke all old sessions, then atomically claim for this device
      const session = issueSessionTokensInDraft(draft, user, deviceIdHash, deviceName, currentMs);
      markDirty();

      return {
        status: 200,
        userSnapshot: formatPublicUser(user),
        deviceName,
        currentMs,
        body: {
          status: 'RECOVERED_AND_AUTHENTICATED',
          isNewUser: false,
          deviceRecovered: true,
          ...session
        }
      };
    });

    if (txOutcome.status === 200) {
      const notified = await notifyNewDeviceActive(
        txOutcome.userSnapshot,
        txOutcome.deviceName,
        txOutcome.currentMs,
        true
      );
      txOutcome.body.securityAlertSent = notified;
    }

    return sendJson(res, txOutcome.status, txOutcome.body);
  }

  async function handleRefresh(req, res) {
    const body = await parseJsonBody(req);
    const token = typeof body.refreshToken === 'string' ? body.refreshToken.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);

    if (!token) {
      return sendJson(res, 401, {
        errorCode: 'SESSION_EXPIRED',
        message: 'Your session has expired. Please sign in again.'
      });
    }

    if (!deviceId) {
      return sendJson(res, 401, {
        errorCode: 'DEVICE_SESSION_REVOKED',
        message: 'Your device session is invalid. Please sign in again.'
      });
    }

    const tokenHash = hashOpaque(token, tokenSecret);
    const deviceIdHash = hashOpaque(deviceId, tokenSecret);

    const txOutcome = await store.runTransaction((draft, { markDirty, now: currentMs }) => {
      const record = draft.refreshTokens[tokenHash];
      if (!record || record.revoked || currentMs > record.expiresAt) {
        const errCode = record?.revokedReason === 'DEVICE_SESSION_REVOKED'
          ? 'DEVICE_SESSION_REVOKED'
          : 'SESSION_EXPIRED';
        const errMessage = errCode === 'DEVICE_SESSION_REVOKED'
          ? 'This session is no longer active because your account was moved to another device.'
          : 'Your session has expired. Please sign in again.';
        if (record) {
          for (const [k, v] of Object.entries(draft.refreshTokens)) {
            if (v.sessionId === record.sessionId) {
              delete draft.refreshTokens[k];
            }
          }
          markDirty();
        }
        return {
          status: 401,
          body: {
            errorCode: errCode,
            message: errMessage
          }
        };
      }

      const user = draft.users[record.email];
      if (!user) {
        delete draft.refreshTokens[tokenHash];
        markDirty();
        return {
          status: 401,
          body: {
            errorCode: 'SESSION_EXPIRED',
            message: 'Your session is no longer valid. Please sign in again.'
          }
        };
      }

      const active = user.activeDevice;
      const deviceMatches =
        Boolean(active) &&
        active.sessionId === record.sessionId &&
        timingSafeHexEqual(active.deviceIdHash, deviceIdHash) &&
        timingSafeHexEqual(record.deviceIdHash, deviceIdHash);

      if (!deviceMatches) {
        delete draft.refreshTokens[tokenHash];
        markDirty();
        return {
          status: 401,
          body: {
            errorCode: 'DEVICE_SESSION_REVOKED',
            message: 'This session is no longer active on this device. Please sign in again.'
          }
        };
      }

      // Rotate refresh token cleanly while retaining same active device lock
      delete draft.refreshTokens[tokenHash];
      const nextSession = issueSessionTokensInDraft(
        draft,
        user,
        deviceIdHash,
        active.deviceName || 'Android Device',
        currentMs
      );
      markDirty();

      return {
        status: 200,
        body: {
          status: 'REFRESHED',
          ...nextSession
        }
      };
    });

    return sendJson(res, txOutcome.status, txOutcome.body);
  }

  async function handleValidateSession(req, res) {
    const body = await parseJsonBody(req);
    const token = typeof body.refreshToken === 'string' ? body.refreshToken.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);

    if (!token || !deviceId) {
      return sendJson(res, 401, {
        errorCode: 'DEVICE_SESSION_REVOKED',
        message: 'Session credentials are missing.'
      });
    }

    const tokenHash = hashOpaque(token, tokenSecret);
    const deviceIdHash = hashOpaque(deviceId, tokenSecret);
    const currentMs = now();
    const snapshot = store.readSnapshot();
    const record = snapshot.refreshTokens[tokenHash];
    if (!record || record.revoked || currentMs > record.expiresAt) {
      const errCode = record?.revokedReason === 'DEVICE_SESSION_REVOKED'
        ? 'DEVICE_SESSION_REVOKED'
        : 'SESSION_EXPIRED';
      return sendJson(res, 401, {
        errorCode: errCode,
        message: errCode === 'DEVICE_SESSION_REVOKED'
          ? 'This session was revoked or replaced on another device.'
          : 'Your session has expired. Please sign in again.'
      });
    }
    const user = snapshot.users[record.email];
    const active = user?.activeDevice;
    const valid =
      Boolean(user) &&
      Boolean(active) &&
      active.sessionId === record.sessionId &&
      timingSafeHexEqual(active.deviceIdHash, deviceIdHash) &&
      timingSafeHexEqual(record.deviceIdHash, deviceIdHash);

    if (!valid) {
      return sendJson(res, 401, {
        errorCode: 'DEVICE_SESSION_REVOKED',
        message: 'This session was revoked or replaced on another device.'
      });
    }

    return sendJson(res, 200, {
      valid: true,
      user: formatPublicUser(user)
    });
  }

  async function handleLogout(req, res) {
    const body = await parseJsonBody(req);
    const token = typeof body.refreshToken === 'string' ? body.refreshToken.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);

    if (token) {
      const tokenHash = hashOpaque(token, tokenSecret);
      const deviceIdHash = deviceId ? hashOpaque(deviceId, tokenSecret) : null;

      await store.runTransaction((draft, { markDirty }) => {
        const record = draft.refreshTokens[tokenHash];
        if (!record) return;

        for (const [k, v] of Object.entries(draft.refreshTokens)) {
          if (v.sessionId === record.sessionId) {
            delete draft.refreshTokens[k];
          }
        }
        delete draft.refreshTokens[tokenHash];

        const user = draft.users[record.email];
        if (
          user?.activeDevice &&
          user.activeDevice.sessionId === record.sessionId &&
          (!deviceIdHash || timingSafeHexEqual(user.activeDevice.deviceIdHash, deviceIdHash))
        ) {
          user.activeDevice = null;
        }
        markDirty();
      });
    }

    return sendJson(res, 200, { status: 'LOGGED_OUT' });
  }

  async function handleDeleteAccount(req, res) {
    const body = await parseJsonBody(req);
    const token = typeof body.refreshToken === 'string' ? body.refreshToken.trim() : '';
    const deviceId = normalizeDeviceId(body.deviceId);

    if (!token || !deviceId) {
      return sendJson(res, 401, {
        errorCode: 'SESSION_EXPIRED',
        message: 'Authentication required to delete account.'
      });
    }

    const tokenHash = hashOpaque(token, tokenSecret);
    const deviceIdHash = hashOpaque(deviceId, tokenSecret);

    const txOutcome = await store.runTransaction((draft, { markDirty, now: currentMs }) => {
      const record = draft.refreshTokens[tokenHash];
      if (!record || record.revoked || currentMs > record.expiresAt) {
        return {
          status: 401,
          body: { errorCode: 'SESSION_EXPIRED', message: 'Invalid or expired session.' }
        };
      }
      const user = draft.users[record.email];
      const active = user?.activeDevice;
      if (
        !user ||
        !active ||
        active.sessionId !== record.sessionId ||
        !timingSafeHexEqual(active.deviceIdHash, deviceIdHash)
      ) {
        return {
          status: 401,
          body: { errorCode: 'DEVICE_SESSION_REVOKED', message: 'Session is not active on this device.' }
        };
      }

      // Retire account ID permanently without ever decrementing nextAccountNumber
      draft.retiredAccountNumbers.push(user.accountNumber);
      for (const [k, v] of Object.entries(draft.refreshTokens)) {
        if (v.email === user.email) {
          delete draft.refreshTokens[k];
        }
      }
      delete draft.users[user.email];
      markDirty();

      return {
        status: 200,
        body: { status: 'ACCOUNT_DELETED', retiredAccountNumber: user.accountNumber }
      };
    });

    return sendJson(res, txOutcome.status, txOutcome.body);
  }

  return http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url || '/', 'http://localhost');
      if (req.method === 'GET' && url.pathname === '/health') {
        return sendJson(res, 200, { ok: true });
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/request-code') {
        return await handleRequestCode(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/verify-code') {
        return await handleVerifyCode(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/recovery/request-code') {
        return await handleRecoveryRequestCode(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/recovery/verify-code') {
        return await handleRecoveryVerifyCode(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/refresh') {
        return await handleRefresh(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/validate') {
        return await handleValidateSession(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/logout') {
        return await handleLogout(req, res);
      }
      if (req.method === 'POST' && url.pathname === '/api/auth/account/delete') {
        return await handleDeleteAccount(req, res);
      }
      return sendJson(res, 404, {
        errorCode: 'NOT_FOUND',
        message: 'Endpoint not found.'
      });
    } catch (err) {
      const status = err?.statusCode || 500;
      return sendJson(res, status, {
        errorCode: status === 400 ? 'BAD_REQUEST' : 'INTERNAL_ERROR',
        message: status === 400 ? 'Invalid request.' : 'Internal authentication error.'
      });
    }
  });
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const port = Number(process.env.PORT || 8787);
  const currentDir = path.dirname(fileURLToPath(import.meta.url));
  const defaultDbPath = process.env.AUTH_DB_PATH?.trim() || path.join(currentDir, 'data', 'auth-db.json');
  const server = createAuthServer({ dbPath: defaultDbPath });
  server.listen(port, '0.0.0.0', () => {
    console.log(`LinkUp Auth Backend listening on port ${port}`);
  });
}

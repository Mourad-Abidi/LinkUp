package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AuthApiErrorCode
import com.example.data.local.AuthApiException
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionState
import com.example.data.local.AuthSessionStorage
import com.example.data.local.DeviceIdentityProvider
import com.example.data.local.OkHttpAuthBackendTransport
import com.example.data.local.PersistedAuthSession
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SingleDeviceAccountIdTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).clearSession()
        AuthSessionStorage(context).setIntroCompleted(true)
        DeviceIdentityProvider(context).resetForTesting()
    }

    @After
    fun tearDown() {
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).clearSession()
        DeviceIdentityProvider(context).resetForTesting()
    }

    private class StatefulSingleDeviceBackend {
        val nextAccountSeq = AtomicLong(1L)
        val usersByEmail = mutableMapOf<String, AccountRecord>()
        val tokensByRefresh = mutableMapOf<String, TokenRecord>()
        val deviceAlertsSent = mutableListOf<String>()

        data class AccountRecord(
            val id: String,
            val accountNumber: Long,
            val email: String,
            var activeDeviceId: String?,
            var activeSessionId: String?
        )

        data class TokenRecord(
            val email: String,
            val deviceId: String,
            val sessionId: String,
            var revoked: Boolean = false
        )

        fun startHttpServer(): HttpServer {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.executor = Executors.newSingleThreadExecutor()

            server.createContext("/api/auth/request-code") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val email = req.optString("email", "").trim().lowercase()
                sendJson(
                    ex,
                    200,
                    JSONObject()
                        .put("email", email)
                        .put("expiresInSeconds", 300)
                        .put("resendCooldownSeconds", 60)
                )
            }

            server.createContext("/api/auth/verify-code") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val email = req.optString("email", "").trim().lowercase()
                val code = req.optString("code", "").trim()
                val deviceId = req.optString("deviceId", "").trim()

                if (deviceId.isBlank()) {
                    sendJson(
                        ex,
                        400,
                        JSONObject()
                            .put("errorCode", "DEVICE_ID_REQUIRED")
                            .put("message", "Device ID required.")
                    )
                    return@createContext
                }
                if (code != "12345678") {
                    sendJson(
                        ex,
                        401,
                        JSONObject()
                            .put("errorCode", "INVALID_CODE")
                            .put("message", "Invalid verification code.")
                    )
                    return@createContext
                }

                synchronized(this) {
                    val user = usersByEmail.getOrPut(email) {
                        val seq = nextAccountSeq.getAndIncrement()
                        AccountRecord(
                            id = "usr-$seq",
                            accountNumber = seq,
                            email = email,
                            activeDeviceId = null,
                            activeSessionId = null
                        )
                    }

                    if (user.activeDeviceId != null && user.activeDeviceId != deviceId) {
                        sendJson(
                            ex,
                            409,
                            JSONObject()
                                .put("errorCode", "DEVICE_ALREADY_ACTIVE")
                                .put("message", AuthManager.SINGLE_DEVICE_BLOCK_MESSAGE)
                        )
                        return@createContext
                    }

                    val sessionId = "sid-${System.nanoTime()}"
                    user.activeDeviceId = deviceId
                    user.activeSessionId = sessionId
                    val refresh = "ref-${System.nanoTime()}"
                    tokensByRefresh[refresh] = TokenRecord(email, deviceId, sessionId)

                    sendJson(ex, 200, buildSessionJson(user, refresh, isNewUser = false))
                }
            }

            server.createContext("/api/auth/recovery/request-code") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val email = req.optString("email", "").trim().lowercase()
                sendJson(
                    ex,
                    200,
                    JSONObject()
                        .put("email", email)
                        .put("expiresInSeconds", 300)
                        .put("resendCooldownSeconds", 60)
                )
            }

            server.createContext("/api/auth/recovery/verify-code") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val email = req.optString("email", "").trim().lowercase()
                val code = req.optString("code", "").trim()
                val deviceId = req.optString("deviceId", "").trim()

                if (code != "87654321") {
                    sendJson(
                        ex,
                        401,
                        JSONObject()
                            .put("errorCode", "INVALID_CODE")
                            .put("message", "Invalid recovery code.")
                    )
                    return@createContext
                }

                synchronized(this) {
                    val user = usersByEmail[email]
                    if (user == null) {
                        sendJson(
                            ex,
                            404,
                            JSONObject()
                                .put("errorCode", "ACCOUNT_NOT_FOUND")
                                .put("message", "Account not found.")
                        )
                        return@createContext
                    }

                    tokensByRefresh.values.filter { it.email == email }.forEach { it.revoked = true }
                    val sessionId = "sid-rec-${System.nanoTime()}"
                    user.activeDeviceId = deviceId
                    user.activeSessionId = sessionId
                    deviceAlertsSent += email

                    val refresh = "ref-rec-${System.nanoTime()}"
                    tokensByRefresh[refresh] = TokenRecord(email, deviceId, sessionId)

                    sendJson(ex, 200, buildSessionJson(user, refresh, isNewUser = false))
                }
            }

            server.createContext("/api/auth/validate") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val refresh = req.optString("refreshToken", "")
                val deviceId = req.optString("deviceId", "")

                synchronized(this) {
                    val rec = tokensByRefresh[refresh]
                    val user = rec?.let { usersByEmail[it.email] }
                    val valid = rec != null && !rec.revoked && user != null &&
                        user.activeDeviceId == deviceId && user.activeSessionId == rec.sessionId
                    if (!valid) {
                        sendJson(
                            ex,
                            401,
                            JSONObject()
                                .put("errorCode", "DEVICE_SESSION_REVOKED")
                                .put("message", "This session is no longer active because your account was moved to another device.")
                        )
                    } else {
                        sendJson(
                            ex,
                            200,
                            JSONObject().put("valid", true).put("user", userJson(user!!))
                        )
                    }
                }
            }

            server.createContext("/api/auth/refresh") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val refresh = req.optString("refreshToken", "")
                val deviceId = req.optString("deviceId", "")

                synchronized(this) {
                    val rec = tokensByRefresh[refresh]
                    val user = rec?.let { usersByEmail[it.email] }
                    if (rec == null || rec.revoked || user == null || user.activeDeviceId != deviceId) {
                        sendJson(
                            ex,
                            401,
                            JSONObject()
                                .put("errorCode", "DEVICE_SESSION_REVOKED")
                                .put("message", "Session revoked on this device.")
                        )
                        return@createContext
                    }
                    tokensByRefresh.remove(refresh)
                    val newRefresh = "ref-rot-${System.nanoTime()}"
                    tokensByRefresh[newRefresh] = rec
                    sendJson(ex, 200, buildSessionJson(user, newRefresh, isNewUser = false))
                }
            }

            server.createContext("/api/auth/logout") { ex ->
                val req = JSONObject(ex.requestBody.bufferedReader().readText())
                val refresh = req.optString("refreshToken", "")
                val deviceId = req.optString("deviceId", "")

                synchronized(this) {
                    val rec = tokensByRefresh.remove(refresh)
                    val user = rec?.let { usersByEmail[it.email] }
                    if (user != null && (deviceId.isBlank() || user.activeDeviceId == deviceId)) {
                        user.activeDeviceId = null
                        user.activeSessionId = null
                    }
                    sendJson(ex, 200, JSONObject().put("status", "LOGGED_OUT"))
                }
            }

            server.start()
            return server
        }

        private fun userJson(user: AccountRecord): JSONObject = JSONObject()
            .put("id", user.id)
            .put("accountNumber", user.accountNumber)
            .put("email", user.email)
            .put("fullName", "LinkUp User")
            .put("username", user.email.substringBefore("@"))
            .put("dateJoined", "Dec 18, 2026")

        private fun buildSessionJson(user: AccountRecord, refreshToken: String, isNewUser: Boolean): JSONObject {
            val now = System.currentTimeMillis()
            return JSONObject()
                .put("accessToken", "acc-${System.nanoTime()}")
                .put("refreshToken", refreshToken)
                .put("expiresAtEpochMs", now + 900_000L)
                .put("refreshExpiresAtEpochMs", now + 86_400_000L)
                .put("isNewUser", isNewUser)
                .put("user", userJson(user))
        }

        private fun sendJson(ex: com.sun.net.httpserver.HttpExchange, status: Int, body: JSONObject) {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
    }

    @Test
    fun accountPageDisplaysSixDigitPaddedIdCopiesExactNumericIdAndShowsCopiedMessage() {
        AuthManager.seedAuthenticatedSessionForTesting(
            context = context,
            email = "member1@gmail.com",
            fullName = "First Member",
            accountNumber = 1L
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()

            // Navigate Settings -> Account profile card
            composeRule.onNodeWithTag("nav_tab_settings").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("setting_row_account").performClick()
            composeRule.waitForIdle()

            // Account ID section visible with 6-digit padded display "000001"
            composeRule.onNodeWithTag("account_profile_page").assertIsDisplayed()
            composeRule.onNodeWithTag("account_id_section").assertIsDisplayed()
            composeRule.onNodeWithTag("account_id_value").assertTextEquals("000001")

            // Clicking copy copies exact numerical ID "1" to clipboard and shows "Account ID copied!"
            composeRule.onNodeWithTag("account_id_copy_button").performClick()
            composeRule.waitForIdle()

            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("1", cm.primaryClip?.getItemAt(0)?.text?.toString())
            composeRule.onNodeWithTag("account_id_copied_feedback").assertTextEquals("Account ID copied!")
        }
    }

    @Test
    fun singleDevicePolicyBlocksReinstallOrSecondDeviceAndSupportsEmailRecoveryAndRevocation() {
        val backend = StatefulSingleDeviceBackend()
        val server = backend.startHttpServer()
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        AuthManager.testTransportFactory = { ctx ->
            val identity = DeviceIdentityProvider(ctx)
            OkHttpAuthBackendTransport(
                baseUrlProvider = { baseUrl },
                deviceIdProvider = { identity.getOrCreateDeviceId() },
                deviceNameProvider = { identity.getDeviceDisplayName() }
            )
        }

        try {
            // 1. Device 1 signs in and gets Account ID 1 ("000001")
            ActivityScenario.launch(MainActivity::class.java).use {
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("auth_email_input").performTextInput("owner@gmail.com")
                composeRule.onNodeWithTag("auth_continue_button").performClick()
                composeRule.waitForIdle()

                composeRule.onNodeWithTag("auth_otp_input").performTextInput("12345678")
                composeRule.onNodeWithTag("auth_verify_button").performClick()
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.waitForIdle()
            }

            val device1Session = AuthSessionStorage(context).loadSession()!!
            val device1Id = DeviceIdentityProvider(context).getOrCreateDeviceId()
            assertEquals(1L, device1Session.accountNumber)

            // 2. Simulate app reinstall / clear data (wipes local session & generates NEW installation ID)
            AuthSessionStorage(context).clearSession()
            DeviceIdentityProvider(context).resetForTesting()

            // 3. Reinstalled / Device 2 attempts login -> BLOCKED with exact policy message -> recovers via email
            ActivityScenario.launch(MainActivity::class.java).use {
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("auth_email_input").performTextInput("owner@gmail.com")
                composeRule.onNodeWithTag("auth_continue_button").performClick()
                composeRule.waitForIdle()

                composeRule.onNodeWithTag("auth_otp_input").performTextInput("12345678")
                composeRule.onNodeWithTag("auth_verify_button").performClick()
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithTag("auth_device_conflict_screen").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.waitForIdle()

                composeRule.onNodeWithTag("auth_error_banner").assertIsDisplayed()
                composeRule.onNodeWithText(AuthManager.SINGLE_DEVICE_BLOCK_MESSAGE).assertIsDisplayed()
                composeRule.onAllNodesWithTag("home_screen").assertCountEquals(0)

                // Initiate Email Recovery
                composeRule.onNodeWithTag("auth_recover_device_button").performClick()
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithTag("auth_otp_input").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.waitForIdle()

                composeRule.onNodeWithTag("auth_otp_input").performTextInput("87654321")
                composeRule.onNodeWithTag("auth_verify_button").performClick()
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.waitForIdle()

                // Verify same Account ID (1 -> 000001) was preserved without creating duplicate account
                composeRule.onNodeWithTag("nav_tab_settings").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("setting_row_account").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("account_id_value").assertTextEquals("000001")
            }

            assertEquals(listOf("owner@gmail.com"), backend.deviceAlertsSent)

            // 4. Verify Device 1's displaced session is immediately rejected when it resumes online
            runBlocking {
                val device1Transport = OkHttpAuthBackendTransport(
                    baseUrlProvider = { baseUrl },
                    deviceIdProvider = { device1Id }
                )
                AuthSessionStorage(context).saveSession(device1Session)
                val staleManager = AuthManager(
                    context = context,
                    deviceIdentityProvider = DeviceIdentityProvider(context),
                    transport = device1Transport
                )
                assertFalse(staleManager.ensureValidSession())
                assertTrue(staleManager.authState.value is AuthSessionState.Unauthenticated)
                assertNull(AuthSessionStorage(context).loadSession())
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun worksOfflineAfterAuthenticationAndProtectsAccountIdFromClientModification() = runBlocking {
        val now = System.currentTimeMillis()
        AuthSessionStorage(context).saveSession(
            PersistedAuthSession(
                userId = "usr-42",
                email = "offline@gmail.com",
                fullName = "Offline User",
                username = "offline",
                dateJoined = "Dec 18, 2026",
                accessToken = "acc-valid",
                refreshToken = "ref-valid",
                expiresAtEpochMs = now + 900_000L,
                refreshExpiresAtEpochMs = now + 86_400_000L,
                accountNumber = 42L
            )
        )

        // Point transport to unreachable local port simulating offline device
        val offlineTransport = OkHttpAuthBackendTransport(
            baseUrlProvider = { "http://127.0.0.1:1" },
            deviceIdProvider = { "install-offline-device-1" }
        )
        val manager = AuthManager(context = context, transport = offlineTransport)

        assertTrue(manager.ensureValidSession())
        assertTrue(manager.authState.value is AuthSessionState.Authenticated)
        assertEquals("000042", manager.currentUser.value?.formattedAccountId())
        assertEquals("42", manager.currentUser.value?.exactNumericAccountId())

        // Profile update preserves immutable backend Account ID
        val updated = manager.updateProfile("Updated Name", "updated_handle")
        assertTrue(updated.isSuccess)
        assertEquals(42L, updated.getOrNull()?.accountNumber)
        assertEquals("000042", updated.getOrNull()?.formattedAccountId())

        // Revoked refresh response strictly rejects session even with unexpired local timestamp
        val server = StatefulSingleDeviceBackend().startHttpServer()
        try {
            val revokedTransport = OkHttpAuthBackendTransport(
                baseUrlProvider = { "http://127.0.0.1:${server.address.port}" },
                deviceIdProvider = { "install-offline-device-1" }
            )
            val revokedManager = AuthManager(context = context, transport = revokedTransport)
            assertFalse(revokedManager.ensureValidSession())
            assertTrue(revokedManager.authState.value is AuthSessionState.Unauthenticated)
        } finally {
            server.stop(0)
        }
    }
}

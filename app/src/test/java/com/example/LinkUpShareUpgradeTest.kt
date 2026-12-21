package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.LinkupFolderCategory
import com.example.data.local.LinkupStorageManager
import com.example.data.local.TransferHistoryRepository
import com.example.share.LinkUpShareManager
import com.example.share.QrPairingHelper
import com.example.share.engine.FileChunkCheckpoint
import com.example.share.engine.FileIntegrityVerifier
import com.example.share.engine.LinkUpShareCrypto
import com.example.share.engine.NearbyTransferEngine
import com.example.share.engine.SafeStorageHelper
import com.example.share.engine.TransferResumeRecord
import com.example.share.model.ConnectionMethod
import com.example.share.model.DiscoveredPeer
import com.example.share.model.FileManifest
import com.example.share.model.FileManifestItem
import com.example.share.model.ShareFormatters
import com.example.share.model.TransferMode
import com.example.share.model.TransferState
import com.example.ui.screens.share.IncomingManifestAcceptanceModal
import com.example.ui.screens.share.ShareHomeScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.LinkUpTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.SecureRandom

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class LinkUpShareUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: TransferHistoryRepository
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = TransferHistoryRepository(db.transferRecordDao())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun crypto_aesGcmRoundTrip_tamperRejection_andMutualHmac() {
        val salt = LinkUpShareCrypto.generateSalt()
        val keyA = LinkUpShareCrypto.deriveSessionKey("492817", salt)
        val keyWrong = LinkUpShareCrypto.deriveSessionKey("000000", salt)

        val senderChan = LinkUpShareCrypto.EncryptedChannel(keyA, 1, 2)
        val receiverChan = LinkUpShareCrypto.EncryptedChannel(keyA, 2, 1)
        val wrongChan = LinkUpShareCrypto.EncryptedChannel(keyWrong, 2, 1)

        val payload = "Confidential LinkUp Share payload > 4GB capable".toByteArray(Charsets.UTF_8)
        val cipher = senderChan.encrypt(payload)
        assertFalse(payload.contentEquals(cipher))
        assertArrayEquals(payload, receiverChan.decrypt(cipher))

        // Tampered byte must fail GCM authentication
        val tampered = cipher.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        var tamperFailed = false
        try {
            receiverChan.decrypt(tampered)
        } catch (_: Exception) {
            tamperFailed = true
        }
        assertTrue("Tampered ciphertext must be rejected", tamperFailed)

        // Wrong session key must fail decryption
        val cipher2 = senderChan.encrypt(payload)
        var wrongKeyFailed = false
        try {
            wrongChan.decrypt(cipher2)
        } catch (_: Exception) {
            wrongKeyFailed = true
        }
        assertTrue("Wrong session key must be rejected", wrongKeyFailed)

        // Mutual HMAC proof verification
        val challenge = LinkUpShareCrypto.generateChallenge()
        val validProof = LinkUpShareCrypto.computeAuthProof("492817", challenge, "SENDER")
        val badProof = LinkUpShareCrypto.computeAuthProof("111111", challenge, "SENDER")
        assertTrue(LinkUpShareCrypto.verifyAuthProof(validProof, validProof.copyOf()))
        assertFalse(LinkUpShareCrypto.verifyAuthProof(validProof, badProof))
    }

    @Test
    fun qrPairing_extendedHotspotExpiryAndLegacyCompatibility() {
        val futureExp = System.currentTimeMillis() + 60_000L
        val uri = QrPairingHelper.buildPairingUri(
            ipAddress = "192.168.43.1",
            port = 9090,
            deviceName = "Pixel Host",
            sessionPin = "654321",
            sessionId = "sid_abc123",
            expiresAtEpochMs = futureExp,
            hotspotSsid = "LinkUp_AP_01",
            hotspotPassphrase = "StrongPassWord9",
            method = ConnectionMethod.HOTSPOT,
            keyFingerprint = "deadbeefcafebabe"
        )
        val parsed = QrPairingHelper.parsePairingPayload(uri)
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed!!.ipAddress)
        assertEquals(9090, parsed.port)
        assertEquals("Pixel Host", parsed.deviceName)
        assertEquals("654321", parsed.sessionPin)
        assertEquals("sid_abc123", parsed.sessionId)
        assertEquals("LinkUp_AP_01", parsed.hotspotSsid)
        assertEquals("StrongPassWord9", parsed.hotspotPassphrase)
        assertTrue(parsed.hasHotspotCredentials)
        assertFalse(parsed.isExpired())
        assertEquals(ConnectionMethod.HOTSPOT, parsed.method)
        assertEquals("deadbeefcafebabe", parsed.keyFingerprint)

        // Expired QR detection
        val expiredUri = QrPairingHelper.buildPairingUri(
            ipAddress = "192.168.1.5",
            port = 8989,
            deviceName = "Old Peer",
            sessionPin = "123456",
            sessionId = "sid_old",
            expiresAtEpochMs = System.currentTimeMillis() - 5_000L
        )
        val expiredParsed = QrPairingHelper.parsePairingPayload(expiredUri)
        assertNotNull(expiredParsed)
        assertTrue(expiredParsed!!.isExpired())

        // Legacy 4-param URI remains supported
        val legacy = QrPairingHelper.parsePairingPayload(
            QrPairingHelper.buildPairingUri("10.0.0.2", 8989, "Legacy", "112233")
        )
        assertNotNull(legacy)
        assertEquals("10.0.0.2", legacy!!.ipAddress)
        assertFalse(legacy.isExpired())
    }

    @Test
    fun safeStorageHelper_preservesNestedFolders_andBlocksPathTraversal() {
        val cleanNested = SafeStorageHelper.sanitizeRelativePath("Vacation2026/Day1/photo.jpg", "fallback.jpg")
        assertEquals("Vacation2026/Day1/photo.jpg", cleanNested)

        val traversal = SafeStorageHelper.sanitizeRelativePath("../../../etc/passwd", "safe.bin")
        assertFalse(traversal.contains(".."))
        assertEquals("etc/passwd", traversal)

        val winDrive = SafeStorageHelper.sanitizeRelativePath("C:\\Windows\\System32\\a*b?.txt", "safe.txt")
        assertFalse(winDrive.contains(":"))
        assertFalse(winDrive.contains("*"))
        assertFalse(winDrive.contains("?"))
        assertTrue(winDrive.endsWith(".txt"))

        // 64-bit >4GB formatting (no int overflow)
        val fivePointFiveGb = (5.5 * 1024.0 * 1024.0 * 1024.0).toLong()
        assertEquals("5.50 GB", ShareFormatters.formatBytes(fivePointFiveGb))
        val twelveGb = 12L * 1024L * 1024L * 1024L
        assertEquals("12.00 GB", ShareFormatters.formatBytes(twelveGb))
        val offsetChunk10000 = 10_000L * NearbyTransferEngine.WIRE_CHUNK_BYTES.toLong()
        assertTrue("Offset must exceed Int.MAX_VALUE cleanly", offsetChunk10000 > Int.MAX_VALUE.toLong())
    }

    @Test
    fun loopback_encryptedTransfer_nestedFolderAndReceiverDeselection(): Unit = runBlocking {
        val receiver = NearbyTransferEngine(context, repo, scope)
        val sender = NearbyTransferEngine(context, repo, scope)
        val srcDir = File(context.cacheDir, "up_src_${System.nanoTime()}").apply { mkdirs() }
        val keepFile = File(srcDir, "keep_doc_${System.nanoTime()}.txt").apply {
            writeText("Nested folder encrypted transfer payload!")
        }
        val skipFile = File(srcDir, "skip_me_${System.nanoTime()}.txt").apply {
            writeText("Receiver unchecked this file.")
        }
        val relFolder = "Trip_${System.currentTimeMillis()}/Day1"
        val relKeep = "$relFolder/${keepFile.name}"

        try {
            receiver.startAdvertising(preferredPort = 0)
            waitFor(label = { "advertise: adv=${receiver.isAdvertising.value} port=${receiver.boundPort.value}" }) {
                receiver.isAdvertising.value && receiver.boundPort.value > 0
            }

            val peer = DiscoveredPeer(
                deviceId = "127.0.0.1:${receiver.boundPort.value}",
                deviceName = receiver.deviceName,
                ipAddress = "127.0.0.1",
                port = receiver.boundPort.value,
                transportType = TransferMode.NEARBY_WIFI,
                pinRequired = true,
                sessionPin = receiver.sessionPin.value
            )

            sender.sendFilesToPeer(
                peer,
                listOf(
                    FileManifestItem("f_keep", keepFile.name, keepFile.length(), "text/plain", localFilePath = keepFile.absolutePath, relativePath = relKeep),
                    FileManifestItem("f_skip", skipFile.name, skipFile.length(), "text/plain", localFilePath = skipFile.absolutePath)
                )
            )

            waitFor(label = {
                "manifest: rState=${receiver.transferState.value} rMsg=${receiver.progress.value.statusMessage} sState=${sender.transferState.value} sMsg=${sender.progress.value.statusMessage}"
            }) { receiver.pendingIncomingManifest.value != null }
            assertEquals(2, receiver.pendingIncomingManifest.value!!.items.size)

            // Receiver explicitly deselects skipFile and accepts ONLY f_keep
            receiver.acceptIncomingTransfer(selectedFileIds = setOf("f_keep"))

            waitFor(timeoutMs = 8_000L, label = {
                "rComplete: rState=${receiver.transferState.value} rMsg=${receiver.progress.value.statusMessage} sState=${sender.transferState.value} sMsg=${sender.progress.value.statusMessage}"
            }) { receiver.transferState.value == TransferState.COMPLETED }
            waitFor(timeoutMs = 8_000L, label = {
                "sComplete: rState=${receiver.transferState.value} rMsg=${receiver.progress.value.statusMessage} sState=${sender.transferState.value} sMsg=${sender.progress.value.statusMessage}"
            }) { sender.transferState.value == TransferState.COMPLETED }

            val receivedRoot = LinkupStorageManager.getSubfolder(context, LinkupFolderCategory.RECEIVED)
            val savedKeep = File(receivedRoot, relKeep)
            val savedSkip = File(receivedRoot, skipFile.name)

            assertTrue("Accepted nested file must exist at $savedKeep", savedKeep.exists())
            assertEquals("Nested folder encrypted transfer payload!", savedKeep.readText())
            assertFalse("Deselected file must NOT be saved", savedSkip.exists())

            savedKeep.delete()
            File(receivedRoot, relFolder.substringBefore("/")).deleteRecursively()
        } finally {
            receiver.stopAdvertising()
            sender.cancelTransfer()
            srcDir.deleteRecursively()
        }
    }

    @Test
    fun loopback_wrongPin_andExpiredSession_areRejected(): Unit = runBlocking {
        val receiver = NearbyTransferEngine(context, repo, scope)
        val sender = NearbyTransferEngine(context, repo, scope)
        val srcFile = File(context.cacheDir, "auth_test_${System.nanoTime()}.txt").apply {
            writeText("Protected content")
        }

        try {
            receiver.startAdvertising(preferredPort = 0)
            waitFor { receiver.isAdvertising.value && receiver.boundPort.value > 0 }

            val wrongPeer = DiscoveredPeer(
                deviceId = "127.0.0.1:${receiver.boundPort.value}",
                deviceName = receiver.deviceName,
                ipAddress = "127.0.0.1",
                port = receiver.boundPort.value,
                sessionPin = "000000" // Guaranteed wrong unless 1-in-1M collision
            )
            if (wrongPeer.sessionPin != receiver.sessionPin.value) {
                sender.sendFilesToPeer(
                    wrongPeer,
                    listOf(FileManifestItem("a1", srcFile.name, srcFile.length(), "text/plain", localFilePath = srcFile.absolutePath))
                )
                waitFor { sender.transferState.value == TransferState.FAILED }
                assertEquals(TransferState.FAILED, sender.transferState.value)
            }

            // Expired QR peer rejected immediately before connecting
            val expiredPeer = DiscoveredPeer(
                deviceId = "127.0.0.1:${receiver.boundPort.value}",
                deviceName = receiver.deviceName,
                ipAddress = "127.0.0.1",
                port = receiver.boundPort.value,
                sessionPin = receiver.sessionPin.value,
                expiresAtEpochMs = System.currentTimeMillis() - 10_000L
            )
            sender.resetState()
            sender.sendFilesToPeer(
                expiredPeer,
                listOf(FileManifestItem("a2", srcFile.name, srcFile.length(), "text/plain", localFilePath = srcFile.absolutePath))
            )
            assertEquals(TransferState.EXPIRED, sender.transferState.value)
        } finally {
            receiver.stopAdvertising()
            sender.cancelTransfer()
            srcFile.delete()
        }
    }

    @Test
    fun loopback_resumeFromLastVerifiedChunk_preservesFullIntegrity(): Unit = runBlocking {
        val receiver = NearbyTransferEngine(context, repo, scope)
        val sender = NearbyTransferEngine(context, repo, scope)
        val chunkSize = NearbyTransferEngine.WIRE_CHUNK_BYTES // 512 KB
        val totalSize = chunkSize * 2 + 128 * 1024 // ~1.15 MB (3 chunks)
        val randomBytes = ByteArray(totalSize).also { SecureRandom().nextBytes(it) }
        val srcFile = File(context.cacheDir, "resume_src_${System.nanoTime()}.bin").apply {
            writeBytes(randomBytes)
        }
        val expectedFullSha = FileIntegrityVerifier.calculateSha256(srcFile)
        val resumeTransferId = "tr_resume_${System.nanoTime()}"

        try {
            receiver.startAdvertising(preferredPort = 0)
            waitFor { receiver.isAdvertising.value && receiver.boundPort.value > 0 }

            // Pre-seed receiver with verified chunk #0 (first 512 KB) to simulate resuming an interrupted transfer
            val receivedRoot = LinkupStorageManager.getSubfolder(context, LinkupFolderCategory.RECEIVED)
            val partFile = SafeStorageHelper.getPartFile(receivedRoot, resumeTransferId, "f_big")
            partFile.writeBytes(randomBytes.copyOfRange(0, chunkSize))

            receiver.checkpointStore.saveCheckpoint(
                TransferResumeRecord(
                    transferId = resumeTransferId,
                    direction = "RECEIVE",
                    peerName = sender.deviceName,
                    peerIp = "127.0.0.1",
                    peerPort = receiver.boundPort.value,
                    sessionPin = receiver.sessionPin.value,
                    chunkSizeBytes = chunkSize,
                    fileCheckpoints = mapOf(
                        "f_big" to FileChunkCheckpoint(
                            fileId = "f_big",
                            fileName = srcFile.name,
                            relativePath = "",
                            partFilePath = partFile.absolutePath,
                            declaredSizeBytes = totalSize.toLong(),
                            chunkSizeBytes = chunkSize,
                            lastVerifiedChunkIndex = 0,
                            bytesVerified = chunkSize.toLong()
                        )
                    )
                )
            )

            val peer = DiscoveredPeer(
                deviceId = "127.0.0.1:${receiver.boundPort.value}",
                deviceName = receiver.deviceName,
                ipAddress = "127.0.0.1",
                port = receiver.boundPort.value,
                sessionPin = receiver.sessionPin.value
            )

            sender.sendFilesToPeer(
                peer = peer,
                items = listOf(FileManifestItem("f_big", srcFile.name, totalSize.toLong(), "application/octet-stream", localFilePath = srcFile.absolutePath)),
                resumeTransferId = resumeTransferId
            )

            waitFor { receiver.pendingIncomingManifest.value != null }
            receiver.acceptIncomingTransfer()

            waitFor(timeoutMs = 10_000L) { receiver.transferState.value == TransferState.COMPLETED }
            waitFor(timeoutMs = 10_000L) { sender.transferState.value == TransferState.COMPLETED }

            val finalFile = File(receivedRoot, srcFile.name)
            assertTrue("Resumed destination file must exist", finalFile.exists())
            assertEquals("Resumed file size must match exact original bytes", totalSize.toLong(), finalFile.length())
            assertEquals(
                "Final SHA-256 after resuming from chunk #0 must match original",
                expectedFullSha,
                FileIntegrityVerifier.calculateSha256(finalFile)
            )

            finalFile.delete()
        } finally {
            receiver.stopAdvertising()
            sender.cancelTransfer()
            srcFile.delete()
        }
    }

    @Test
    fun ui_shareHome_displaysSendReceiveAndThreeConnectionMethods() {
        val manager = LinkUpShareManager(context)
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.GOLDEN) {
                ShareHomeScreen(shareManager = manager)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("action_send_nearby").assertIsDisplayed()
        composeRule.onNodeWithTag("action_receive_nearby").assertIsDisplayed()
        composeRule.onNodeWithTag("method_qr_code").assertIsDisplayed()
        composeRule.onNodeWithTag("method_nearby_devices").assertIsDisplayed()
        composeRule.onNodeWithTag("method_same_wifi").assertIsDisplayed()
        manager.cleanup()
    }

    @Test
    fun ui_receiverApprovalModal_allowsPerFileDeselection() {
        val manifest = FileManifest(
            transferId = "ui_tr_1",
            senderDeviceName = "Sender Phone",
            senderDeviceId = "dev_1",
            items = listOf(
                FileManifestItem("i1", "photo.jpg", 1024L, "image/jpeg"),
                FileManifestItem("i2", "video.mp4", 2048L, "video/mp4")
            )
        )
        var acceptedIds: Set<String>? = null
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                IncomingManifestAcceptanceModal(
                    manifest = manifest,
                    availableStorageBytes = 500L * 1024L * 1024L,
                    isStorageInsufficient = false,
                    isDark = true,
                    primaryAccent = DarkElectricBlue,
                    onAcceptSelected = { acceptedIds = it },
                    onReject = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("incoming_file_checkbox_i2").performClick()
        composeRule.onNodeWithTag("accept_incoming_btn").performClick()
        assertEquals(setOf("i1"), acceptedIds)
    }

    private suspend fun waitFor(
        timeoutMs: Long = 5_000L,
        label: () -> String = { "" },
        predicate: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(40L)
        }
        val extra = label()
        assertTrue(
            if (extra.isNotBlank()) "Condition timed out after ${timeoutMs}ms ($extra)"
            else "Condition timed out after ${timeoutMs}ms",
            predicate()
        )
    }
}

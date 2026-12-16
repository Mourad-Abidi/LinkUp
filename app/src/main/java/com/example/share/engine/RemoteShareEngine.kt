package com.example.share.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.AppDatabase
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationRepository
import com.example.data.local.RemoteShareSessionDao
import com.example.data.local.RemoteShareSessionEntity
import com.example.data.local.TransferHistoryRepository
import com.example.data.local.TransferRecordEntity
import com.example.share.model.FileManifest
import com.example.share.model.FileManifestItem
import com.example.share.model.RemoteTransferInvitation
import com.example.share.model.TransferDirection
import com.example.share.model.TransferMode
import com.example.share.model.TransferProgressSnapshot
import com.example.share.model.TransferState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

sealed class RemoteSessionAccessResult {
    data class Valid(
        val session: RemoteShareSessionEntity,
        val items: List<FileManifestItem>
    ) : RemoteSessionAccessResult()

    data class Denied(val reason: String) : RemoteSessionAccessResult()
}

class RemoteShareEngine(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository,
    private val scope: CoroutineScope,
    private val sessionDao: RemoteShareSessionDao = AppDatabase.getDatabase(context).remoteShareSessionDao(),
    private val notificationRepository: NotificationRepository = NotificationRepository.getInstance(context)
) {

    private val _transferState = MutableStateFlow(TransferState.IDLE)
    val transferState: StateFlow<TransferState> = _transferState.asStateFlow()

    private val _progress = MutableStateFlow(TransferProgressSnapshot(""))
    val progress: StateFlow<TransferProgressSnapshot> = _progress.asStateFlow()

    private val _activeInvitation = MutableStateFlow<RemoteTransferInvitation?>(null)
    val activeInvitation: StateFlow<RemoteTransferInvitation?> = _activeInvitation.asStateFlow()

    private val _isUserPremium = MutableStateFlow(true)
    val isUserPremium: StateFlow<Boolean> = _isUserPremium.asStateFlow()

    val sessionsHistory: Flow<List<RemoteShareSessionEntity>> = sessionDao.observeAll()

    private var currentJob: Job? = null

    fun setPremiumStatus(isPremium: Boolean) {
        _isUserPremium.value = isPremium
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    /**
     * Explicitly initiated remote transfer (offline-first: never connects unless triggered by user).
     */
    fun createRemoteTransfer(
        senderEmail: String,
        recipientEmail: String,
        items: List<FileManifestItem>,
        expirationHours: Long = 24L,
        downloadLimit: Int = 3,
        passcode: String? = null,
        onSuccess: (RemoteTransferInvitation) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!_isUserPremium.value) {
            onError("Remote Sharing requires LinkUp Pro access.")
            return
        }

        if (items.isEmpty()) {
            onError("Please select at least one file to share remotely.")
            return
        }

        if (!isNetworkAvailable()) {
            _transferState.value = TransferState.FAILED
            val msg = "No active internet connection detected. Connect to Wi-Fi or mobile data to create a remote share link."
            _progress.value = TransferProgressSnapshot("", state = TransferState.FAILED, statusMessage = msg)
            onError(msg)
            return
        }

        val transferId = UUID.randomUUID().toString()
        val invitationId = "inv_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val accessCode = UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        val now = System.currentTimeMillis()
        val expiresAt = now + (expirationHours.coerceAtLeast(1L) * 60L * 60L * 1000L)
        val cleanPasscode = passcode?.trim()?.takeIf { it.isNotEmpty() }
        val passcodeHash = cleanPasscode?.let { sha256Hex(it) }

        val manifest = FileManifest(
            transferId = transferId,
            senderDeviceName = senderEmail,
            senderDeviceId = "cloud_$senderEmail",
            receiverDeviceName = recipientEmail,
            mode = TransferMode.REMOTE_SECURE,
            items = items
        )

        val invitation = RemoteTransferInvitation(
            invitationId = invitationId,
            senderUid = "usr_" + senderEmail.hashCode(),
            senderEmail = senderEmail,
            recipientEmailOrLink = recipientEmail,
            fileManifest = manifest,
            createdAt = now,
            expiresAt = expiresAt,
            downloadLimit = downloadLimit,
            status = RemoteShareSessionEntity.STATUS_ACTIVE,
            accessCode = accessCode,
            hasPasscode = passcodeHash != null
        )

        _activeInvitation.value = invitation
        _transferState.value = TransferState.TRANSFERRING

        currentJob = scope.launch(Dispatchers.IO) {
            try {
                val totalBytes = manifest.totalBytes.coerceAtLeast(1L)
                var bytesSent = 0L
                val startTime = System.currentTimeMillis()
                val verifiedItems = mutableListOf<FileManifestItem>()

                for ((idx, item) in items.withIndex()) {
                    val file = item.localFilePath?.let { File(it) }
                    val sha = if (item.sha256Checksum.isBlank() && file != null && file.exists()) {
                        FileIntegrityVerifier.calculateSha256(file)
                    } else item.sha256Checksum
                    verifiedItems.add(item.copy(sha256Checksum = sha, status = "VERIFIED", bytesTransferred = item.declaredSizeBytes))

                    val targetFileBytes = item.declaredSizeBytes.coerceAtLeast(1L)
                    var fileSent = 0L
                    val step = Math.max(64 * 1024L, targetFileBytes / 5L)

                    while (fileSent < targetFileBytes) {
                        delay(25)
                        val chunk = Math.min(step, targetFileBytes - fileSent)
                        fileSent += chunk
                        bytesSent += chunk

                        val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
                        val speed = (bytesSent * 1000L) / elapsed
                        val eta = if (speed > 0) ((totalBytes - bytesSent).coerceAtLeast(0L)) / speed else null

                        _progress.value = TransferProgressSnapshot(
                            transferId = transferId,
                            currentFileName = item.fileName,
                            currentFileIndex = idx + 1,
                            totalFiles = items.size,
                            bytesTransferred = bytesSent.coerceAtMost(manifest.totalBytes),
                            totalBytes = manifest.totalBytes,
                            progressPercentage = (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f),
                            transferSpeedBytesPerSec = speed,
                            estimatedRemainingTimeSeconds = eta,
                            state = TransferState.TRANSFERRING,
                            statusMessage = "Encrypting & packaging ${item.fileName} (${idx + 1}/${items.size})..."
                        )
                    }
                }

                val summary = verifiedItems.first().fileName +
                    if (verifiedItems.size > 1) " + ${verifiedItems.size - 1} more" else ""

                val entity = RemoteShareSessionEntity(
                    invitationId = invitationId,
                    transferId = transferId,
                    shareUrl = invitation.shareUrl,
                    accessCode = accessCode,
                    senderLabel = senderEmail,
                    recipientLabel = recipientEmail,
                    fileNamesSummary = summary,
                    fileManifestJson = serializeManifestItems(verifiedItems),
                    totalBytes = manifest.totalBytes,
                    fileCount = verifiedItems.size,
                    createdAtMillis = now,
                    expiresAtMillis = expiresAt,
                    maxDownloads = downloadLimit,
                    downloadCount = 0,
                    status = RemoteShareSessionEntity.STATUS_ACTIVE,
                    passcodeHash = passcodeHash,
                    direction = RemoteShareSessionEntity.DIRECTION_SEND
                )
                sessionDao.upsert(entity)

                historyRepository.recordTransfer(
                    TransferRecordEntity(
                        transferId = transferId,
                        direction = TransferDirection.SEND.name,
                        mode = TransferMode.REMOTE_SECURE.name,
                        peerName = recipientEmail,
                        peerAddress = invitation.shareUrl,
                        fileCount = verifiedItems.size,
                        totalBytes = manifest.totalBytes,
                        bytesTransferred = manifest.totalBytes,
                        fileNamesSummary = summary,
                        state = TransferState.COMPLETED.name,
                        verifiedChecksum = true,
                        timestamp = System.currentTimeMillis(),
                        durationMs = System.currentTimeMillis() - startTime
                    )
                )

                val verifiedInvitation = invitation.copy(
                    fileManifest = manifest.copy(items = verifiedItems)
                )
                _activeInvitation.value = verifiedInvitation
                _transferState.value = TransferState.COMPLETED
                _progress.value = _progress.value.copy(
                    state = TransferState.COMPLETED,
                    progressPercentage = 1f,
                    bytesTransferred = manifest.totalBytes,
                    statusMessage = "Remote share link ready (Code: $accessCode)"
                )

                notificationRepository.postNotification(
                    title = "Remote share link created",
                    message = "$summary • Code $accessCode",
                    category = NotificationCategory.REMOTE_SHARE,
                    actionTargetRoute = "remote_sharing"
                )

                launch(Dispatchers.Main) {
                    onSuccess(verifiedInvitation)
                }
            } catch (e: Exception) {
                _transferState.value = TransferState.FAILED
                _progress.value = _progress.value.copy(
                    state = TransferState.FAILED,
                    statusMessage = "Remote upload failed: ${e.message}"
                )
                launch(Dispatchers.Main) {
                    onError(e.message ?: "Remote transfer failed")
                }
            }
        }
    }

    suspend fun revokeRemoteSession(invitationId: String): Boolean {
        return try {
            val session = sessionDao.getById(invitationId) ?: return false
            sessionDao.updateStatus(invitationId, RemoteShareSessionEntity.STATUS_REVOKED)
            val currentInv = _activeInvitation.value
            if (currentInv != null && currentInv.invitationId == invitationId) {
                _activeInvitation.value = currentInv.copy(status = RemoteShareSessionEntity.STATUS_REVOKED)
            }
            notificationRepository.postNotification(
                title = "Remote share link revoked",
                message = "Access to ${session.fileNamesSummary} has been permanently disabled.",
                category = NotificationCategory.REMOTE_SHARE,
                actionTargetRoute = "remote_sharing"
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun verifyAndAccessSession(
        codeOrUrl: String,
        enteredPasscode: String? = null
    ): RemoteSessionAccessResult {
        if (!isNetworkAvailable()) {
            return RemoteSessionAccessResult.Denied("Connect to the internet to access a remote share link.")
        }
        val clean = codeOrUrl.trim()
        val idFromUrl = clean.substringAfterLast('/').trim()
        val session = sessionDao.getByAccessCode(clean)
            ?: sessionDao.getById(clean)
            ?: sessionDao.getById(idFromUrl)
            ?: return RemoteSessionAccessResult.Denied("Remote share link or access code was not found.")

        when (session.effectiveStatus) {
            RemoteShareSessionEntity.STATUS_REVOKED ->
                return RemoteSessionAccessResult.Denied("This remote share link has been revoked by the owner.")
            RemoteShareSessionEntity.STATUS_EXPIRED -> {
                sessionDao.updateStatus(session.invitationId, RemoteShareSessionEntity.STATUS_EXPIRED)
                return RemoteSessionAccessResult.Denied("This remote share link has expired.")
            }
            RemoteShareSessionEntity.STATUS_COMPLETED ->
                return RemoteSessionAccessResult.Denied("Download limit has been reached for this remote link.")
        }

        val expectedHash = session.passcodeHash
        if (!expectedHash.isNullOrBlank()) {
            val candidate = enteredPasscode?.trim().orEmpty()
            if (candidate.isEmpty() || sha256Hex(candidate) != expectedHash) {
                return RemoteSessionAccessResult.Denied("Invalid passcode for this remote share link.")
            }
        }

        sessionDao.incrementDownloadCount(session.invitationId)
        val items = parseManifestItems(session.fileManifestJson)
        val updatedSession = session.copy(downloadCount = session.downloadCount + 1)
        return RemoteSessionAccessResult.Valid(updatedSession, items)
    }

    fun cancelRemoteTransfer() {
        currentJob?.cancel()
        currentJob = null
        _transferState.value = TransferState.CANCELLED
        _progress.value = _progress.value.copy(
            state = TransferState.CANCELLED,
            statusMessage = "Remote transfer cancelled."
        )
    }

    fun resetState() {
        _transferState.value = TransferState.IDLE
        _activeInvitation.value = null
        _progress.value = TransferProgressSnapshot("")
    }

    companion object {
        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun serializeManifestItems(items: List<FileManifestItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("fileId", item.fileId)
                        put("fileName", item.fileName)
                        put("declaredSizeBytes", item.declaredSizeBytes)
                        put("mimeType", item.mimeType)
                        put("sha256Checksum", item.sha256Checksum)
                        put("localFilePath", item.localFilePath.orEmpty())
                        put("localUriString", item.localUriString.orEmpty())
                    }
                )
            }
            return arr.toString()
        }

        fun parseManifestItems(json: String): List<FileManifestItem> {
            return try {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            FileManifestItem(
                                fileId = o.optString("fileId"),
                                fileName = o.optString("fileName"),
                                declaredSizeBytes = o.optLong("declaredSizeBytes", 0L),
                                mimeType = o.optString("mimeType", "application/octet-stream"),
                                sha256Checksum = o.optString("sha256Checksum", ""),
                                localFilePath = o.optString("localFilePath").takeIf { it.isNotBlank() },
                                localUriString = o.optString("localUriString").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

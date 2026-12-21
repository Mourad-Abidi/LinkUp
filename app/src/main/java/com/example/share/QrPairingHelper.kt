package com.example.share

import android.graphics.Bitmap
import android.net.Uri
import com.example.share.model.ConnectionMethod
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.json.JSONObject
import java.nio.ByteBuffer

data class QrPairingPayload(
    val ipAddress: String,
    val port: Int,
    val deviceName: String,
    val sessionPin: String,
    val sessionId: String = "",
    val expiresAtEpochMs: Long = 0L,
    val hotspotSsid: String = "",
    val hotspotPassphrase: String = "",
    val method: ConnectionMethod = ConnectionMethod.QR_CODE,
    val keyFingerprint: String = ""
) {
    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return expiresAtEpochMs > 0L && nowEpochMs > expiresAtEpochMs
    }

    val hasHotspotCredentials: Boolean
        get() = hotspotSsid.isNotBlank() && hotspotPassphrase.isNotBlank()

    fun remainingSeconds(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (expiresAtEpochMs <= 0L) return -1L
        return ((expiresAtEpochMs - nowEpochMs) / 1000L).coerceAtLeast(0L)
    }
}

object QrPairingHelper {

    private const val SCHEME = "linkup"
    private const val HOST_PAIR = "pair"
    const val DEFAULT_SESSION_TTL_MS = 10 * 60 * 1000L // 10 minutes

    /**
     * Legacy 4-argument URI builder preserved for backwards compatibility.
     */
    fun buildPairingUri(
        ipAddress: String,
        port: Int,
        deviceName: String,
        sessionPin: String
    ): String {
        return buildPairingUri(
            ipAddress = ipAddress,
            port = port,
            deviceName = deviceName,
            sessionPin = sessionPin,
            sessionId = "",
            expiresAtEpochMs = 0L,
            hotspotSsid = "",
            hotspotPassphrase = "",
            method = ConnectionMethod.QR_CODE,
            keyFingerprint = ""
        )
    }

    /**
     * Full expiring pairing URI containing session auth credentials and optional hotspot details.
     */
    fun buildPairingUri(
        ipAddress: String,
        port: Int,
        deviceName: String,
        sessionPin: String,
        sessionId: String,
        expiresAtEpochMs: Long,
        hotspotSsid: String = "",
        hotspotPassphrase: String = "",
        method: ConnectionMethod = ConnectionMethod.QR_CODE,
        keyFingerprint: String = ""
    ): String {
        val builder = Uri.Builder()
            .scheme(SCHEME)
            .authority(HOST_PAIR)
            .appendQueryParameter("ip", ipAddress.trim())
            .appendQueryParameter("port", port.toString())
            .appendQueryParameter("name", deviceName.trim())
            .appendQueryParameter("pin", sessionPin.trim())
        if (sessionId.isNotBlank()) builder.appendQueryParameter("sid", sessionId.trim())
        if (expiresAtEpochMs > 0L) builder.appendQueryParameter("exp", expiresAtEpochMs.toString())
        if (hotspotSsid.isNotBlank()) builder.appendQueryParameter("ssid", hotspotSsid)
        if (hotspotPassphrase.isNotBlank()) builder.appendQueryParameter("psk", hotspotPassphrase)
        if (method != ConnectionMethod.QR_CODE) builder.appendQueryParameter("m", method.name)
        if (keyFingerprint.isNotBlank()) builder.appendQueryParameter("fp", keyFingerprint.trim())
        return builder.build().toString()
    }

    fun parsePairingPayload(raw: String): QrPairingPayload? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // 1. Custom LinkUp pairing URI: linkup://pair?ip=...&port=...&name=...&pin=...&sid=...&exp=...
        if (trimmed.startsWith("$SCHEME://", ignoreCase = true)) {
            return try {
                val uri = Uri.parse(trimmed)
                val ip = uri.getQueryParameter("ip")?.trim().orEmpty()
                val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 8989
                val name = uri.getQueryParameter("name")?.trim()?.ifBlank { "LinkUp Receiver" } ?: "LinkUp Receiver"
                val pin = uri.getQueryParameter("pin")?.trim().orEmpty()
                val sid = uri.getQueryParameter("sid")?.trim().orEmpty()
                val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: 0L
                val ssid = uri.getQueryParameter("ssid").orEmpty()
                val psk = uri.getQueryParameter("psk").orEmpty()
                val methodRaw = uri.getQueryParameter("m")?.trim().orEmpty()
                val method = runCatching {
                    if (methodRaw.isNotBlank()) ConnectionMethod.valueOf(methodRaw)
                    else if (ssid.isNotBlank()) ConnectionMethod.HOTSPOT
                    else ConnectionMethod.QR_CODE
                }.getOrDefault(ConnectionMethod.QR_CODE)
                val fp = uri.getQueryParameter("fp")?.trim().orEmpty()

                if ((ip.isBlank() && ssid.isBlank()) || port !in 1..65535) null
                else QrPairingPayload(
                    ipAddress = ip,
                    port = port,
                    deviceName = name,
                    sessionPin = pin,
                    sessionId = sid,
                    expiresAtEpochMs = exp,
                    hotspotSsid = ssid,
                    hotspotPassphrase = psk,
                    method = method,
                    keyFingerprint = fp
                )
            } catch (_: Exception) {
                null
            }
        }

        // 2. JSON payload: {"ip":"...","port":8989,"name":"...","pin":"...","sid":"...","exp":...,"ssid":"...","psk":"..."}
        if (trimmed.startsWith("{")) {
            return try {
                val json = JSONObject(trimmed)
                val ip = json.optString("ip", json.optString("ipAddress", "")).trim()
                val port = json.optInt("port", 8989)
                val name = json.optString("name", json.optString("deviceName", "LinkUp Receiver")).trim()
                val pin = json.optString("pin", json.optString("sessionPin", "")).trim()
                val sid = json.optString("sid", json.optString("sessionId", "")).trim()
                val exp = json.optLong("exp", json.optLong("expiresAtEpochMs", 0L))
                val ssid = json.optString("ssid", json.optString("hotspotSsid", ""))
                val psk = json.optString("psk", json.optString("hotspotPassphrase", ""))
                val methodRaw = json.optString("m", json.optString("method", "")).trim()
                val method = runCatching {
                    if (methodRaw.isNotBlank()) ConnectionMethod.valueOf(methodRaw)
                    else if (ssid.isNotBlank()) ConnectionMethod.HOTSPOT
                    else ConnectionMethod.QR_CODE
                }.getOrDefault(ConnectionMethod.QR_CODE)
                val fp = json.optString("fp", json.optString("keyFingerprint", "")).trim()

                if ((ip.isBlank() && ssid.isBlank()) || port !in 1..65535) null
                else QrPairingPayload(
                    ipAddress = ip,
                    port = port,
                    deviceName = name.ifBlank { "LinkUp Receiver" },
                    sessionPin = pin,
                    sessionId = sid,
                    expiresAtEpochMs = exp,
                    hotspotSsid = ssid,
                    hotspotPassphrase = psk,
                    method = method,
                    keyFingerprint = fp
                )
            } catch (_: Exception) {
                null
            }
        }

        // 3. Bare host:port fallback (e.g., 192.168.1.42:8989 or 192.168.1.42)
        val ipPortRegex = Regex("^([0-9]{1,3}(?:\\.[0-9]{1,3}){3})(?::([0-9]{1,5}))?$")
        val match = ipPortRegex.matchEntire(trimmed)
        if (match != null) {
            val ip = match.groupValues[1]
            val port = match.groupValues[2].toIntOrNull() ?: 8989
            if (port in 1..65535) {
                return QrPairingPayload(
                    ipAddress = ip,
                    port = port,
                    deviceName = "Device ($ip)",
                    sessionPin = ""
                )
            }
        }

        return null
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        return decodeLuminanceSource(source)
    }

    fun decodeQrFromYuvPlane(
        yBuffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int
    ): String? {
        if (width <= 0 || height <= 0) return null
        val data = ByteArray(width * height)
        val dup = yBuffer.duplicate()
        dup.rewind()
        if (rowStride == width) {
            dup.get(data, 0, minOf(data.size, dup.remaining()))
        } else {
            for (row in 0 until height) {
                val pos = row * rowStride
                if (pos < dup.limit()) {
                    dup.position(pos)
                    val toRead = minOf(width, dup.remaining())
                    dup.get(data, row * width, toRead)
                }
            }
        }
        val source = PlanarYUVLuminanceSource(
            data,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        return decodeLuminanceSource(source)
    }

    private fun decodeLuminanceSource(source: com.google.zxing.LuminanceSource): String? {
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        val reader = MultiFormatReader()
        return try {
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            reader.decode(binaryBitmap, hints).text
        } catch (_: NotFoundException) {
            null
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}

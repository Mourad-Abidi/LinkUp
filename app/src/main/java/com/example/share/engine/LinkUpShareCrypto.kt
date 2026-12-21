package com.example.share.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated AES-256-GCM framing & mutual HMAC-SHA256 handshake for LinkUp Share V2.
 * Uses a per-connection random salt and monotonic 64-bit sequence counter for unique 12-byte GCM nonces,
 * guaranteeing confidentiality, integrity, and mutual authentication without fragile self-signed TLS certs.
 */
object LinkUpShareCrypto {

    private const val GCM_TAG_BITS = 128
    private const val GCM_NONCE_SIZE = 12
    private const val SALT_SIZE = 16
    private const val CHALLENGE_SIZE = 32
    private const val MAX_FRAME_BYTES = 16 * 1024 * 1024 // 16 MB safety ceiling per frame

    private val secureRandom = SecureRandom()

    fun generateSessionPin(): String {
        val code = 100000 + secureRandom.nextInt(900000)
        return code.toString()
    }

    fun generateSessionId(): String {
        val bytes = ByteArray(12)
        secureRandom.nextBytes(bytes)
        return FileIntegrityVerifier.toHexString(bytes)
    }

    fun generateSalt(): ByteArray {
        val bytes = ByteArray(SALT_SIZE)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    fun generateChallenge(): ByteArray {
        val bytes = ByteArray(CHALLENGE_SIZE)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    /**
     * Produces a short human-verifiable SHA-256 fingerprint for the pairing credential.
     */
    fun computeFingerprint(sessionPin: String, sessionId: String = ""): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("$sessionPin:$sessionId".toByteArray(Charsets.UTF_8))
        return FileIntegrityVerifier.toHexString(digest.digest()).take(16)
    }

    /**
     * Derives a 256-bit AES session key using HKDF-Extract/Expand (HMAC-SHA256) from the
     * pairing secret + per-connection random salt + directional label.
     */
    fun deriveSessionKey(
        sharedSecret: String,
        salt: ByteArray,
        infoLabel: String = "linkup-share-v2"
    ): SecretKey {
        val prk = hmacSha256(
            key = if (salt.isEmpty()) ByteArray(32) else salt,
            data = sharedSecret.trim().toByteArray(Charsets.UTF_8)
        )
        val infoBytes = (infoLabel + "\u0001").toByteArray(Charsets.UTF_8)
        val okm = hmacSha256(prk, infoBytes)
        return SecretKeySpec(okm, 0, 32, "AES")
    }

    fun computeAuthProof(sharedSecret: String, challenge: ByteArray, roleLabel: String): ByteArray {
        val key = if (sharedSecret.isBlank()) "linkup-open".toByteArray(Charsets.UTF_8)
        else sharedSecret.trim().toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        mac.update(challenge)
        mac.update(roleLabel.toByteArray(Charsets.UTF_8))
        return mac.doFinal()
    }

    fun verifyAuthProof(expected: ByteArray, actual: ByteArray): Boolean {
        return MessageDigest.isEqual(expected, actual)
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /**
     * Builds a unique 12-byte GCM nonce from a 4-byte direction prefix and 8-byte monotonic counter.
     */
    private fun buildNonce(directionTag: Int, sequence: Long): ByteArray {
        return ByteBuffer.allocate(GCM_NONCE_SIZE)
            .putInt(directionTag)
            .putLong(sequence)
            .array()
    }

    class EncryptedChannel(
        private val key: SecretKey,
        private val outboundDirectionTag: Int,
        private val inboundDirectionTag: Int
    ) {
        private var outboundSeq = 0L
        private var inboundSeq = 0L
        private val writeLock = Any()
        private val readLock = Any()

        fun encrypt(plaintext: ByteArray, offset: Int = 0, length: Int = plaintext.size - offset): ByteArray {
            val seq = synchronized(writeLock) { outboundSeq++ }
            val nonce = buildNonce(outboundDirectionTag, seq)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
            return cipher.doFinal(plaintext, offset, length)
        }

        fun decrypt(ciphertext: ByteArray): ByteArray {
            val seq = synchronized(readLock) { inboundSeq++ }
            val nonce = buildNonce(inboundDirectionTag, seq)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
            return cipher.doFinal(ciphertext)
        }

        fun writeEncryptedFrame(dos: DataOutputStream, frameType: Byte, payload: ByteArray, offset: Int = 0, length: Int = payload.size - offset) {
            val plain = ByteArray(1 + length)
            plain[0] = frameType
            if (length > 0) {
                System.arraycopy(payload, offset, plain, 1, length)
            }
            val encrypted = encrypt(plain)
            synchronized(dos) {
                dos.writeInt(encrypted.size)
                dos.write(encrypted)
                dos.flush()
            }
        }

        fun writeEncryptedUtf8Frame(dos: DataOutputStream, frameType: Byte, text: String) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            writeEncryptedFrame(dos, frameType, bytes)
        }

        fun readEncryptedFrame(dis: DataInputStream): Pair<Byte, ByteArray> {
            val cipherLen = dis.readInt()
            if (cipherLen <= 0 || cipherLen > MAX_FRAME_BYTES) {
                throw IOException("Invalid encrypted frame size: $cipherLen")
            }
            val cipherBytes = ByteArray(cipherLen)
            dis.readFully(cipherBytes)
            val plain = decrypt(cipherBytes)
            if (plain.isEmpty()) {
                throw IOException("Decrypted frame is empty")
            }
            val frameType = plain[0]
            val body = if (plain.size > 1) plain.copyOfRange(1, plain.size) else ByteArray(0)
            return frameType to body
        }
    }
}

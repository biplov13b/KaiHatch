package com.biplov.kaihatch.engine

import be.stef.rar4.crypto.Rar4Crypto
import java.security.MessageDigest
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Turns the password into keys. That is slow on purpose, and files in one archive usually share a
 * salt, so finished keys are kept for as long as the archive is open.
 */
internal class RarKeys(private val checkStop: () -> Unit = {}) {

    /** [checksum] is mixed into the file checksums, [check] tells whether the password is right. */
    class Rar5Keys(val aes: ByteArray, val checksum: ByteArray, val check: ByteArray)

    private val rar5Keys = HashMap<String, Rar5Keys>()
    private val rar4Keys = HashMap<String, Pair<ByteArray, ByteArray>>()

    /** @throws RarPasswordException if the archive can tell that the password is wrong */
    fun rar5(password: String, encryption: RarEncryption): Rar5Keys {
        if (encryption.iterationsLog2 > MAX_ITERATIONS_LOG2) {
            throw RarUnsupportedException("The RAR uses an unknown kind of encryption")
        }
        val id = "${encryption.iterationsLog2}:${encryption.salt.joinToString()}:$password"
        val keys = rar5Keys.getOrPut(id) { derive(password, encryption.salt, 1 shl encryption.iterationsLog2) }
        if (isWrong(keys, encryption.passwordCheck)) throw RarPasswordException(isWrong = true)
        return keys
    }

    /** PBKDF2 with HMAC-SHA256. Android has it built in only from version 8. */
    private fun derive(password: String, salt: ByteArray, iterations: Int): Rar5Keys {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.toByteArray(), "HmacSHA256"))
        mac.update(salt)
        val block = mac.doFinal(byteArrayOf(0, 0, 0, 1))
        val sum = block.copyOf()
        var aes = sum
        var checksum = sum
        // The other two keys are the same calculation, 16 and 32 rounds further on
        for (round in 1..iterations + 32) {
            if (round == iterations) aes = sum.copyOf()
            if (round == iterations + 16) checksum = sum.copyOf()
            if (round == iterations + 32) break
            mac.update(block)
            mac.doFinal(block, 0)
            for (i in sum.indices) sum[i] = (sum[i].toInt() xor block[i].toInt()).toByte()
            if (round and 0xFFF == 0) checkStop()
        }
        return Rar5Keys(aes, checksum, sum)
    }

    private fun isWrong(keys: Rar5Keys, stored: ByteArray?): Boolean {
        if (!canCheck(stored)) return false
        val folded = ByteArray(8)
        keys.check.forEachIndexed { i, value -> folded[i % 8] = (folded[i % 8].toInt() xor value.toInt()).toByte() }
        return !folded.contentEquals(stored!!.copyOf(8))
    }

    fun rar4Cipher(password: String, salt: ByteArray, mode: Int = Cipher.DECRYPT_MODE): Cipher {
        // RAR 1.5 and 2 store no salt and use other ciphers
        if (salt.size != 8) throw RarUnsupportedException("Passwords from RAR versions before 3 aren't supported")
        val (key, iv) = rar4Keys.getOrPut("${salt.joinToString()}:$password") {
            checkStop()
            Rar4Crypto.deriveKeyAndIv(password, salt).let { it[0] to it[1] }
        }
        return Cipher.getInstance("AES/CBC/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
    }

    companion object {
        /** The limit in the RAR format, about 500 times slower than usual. */
        private const val MAX_ITERATIONS_LOG2 = 24

        /** Whether the stored check value can prove a password right or wrong. It carries its own checksum. */
        fun canCheck(stored: ByteArray?): Boolean =
            stored != null && stored.size == 12 &&
                MessageDigest.getInstance("SHA-256").digest(stored.copyOf(8)).copyOf(4).contentEquals(stored.copyOfRange(8, 12))

        /** Encrypted RAR5 files can mix a key into their CRC, so that it doesn't reveal the content. */
        fun keyedCrc(crc: Long, key: ByteArray): Long {
            val digest = hmac(key, ByteArray(4) { (crc shr it * 8).toByte() })
            var folded = 0
            digest.forEachIndexed { i, value -> folded = folded xor ((value.toInt() and 0xFF) shl (i and 3) * 8) }
            return folded.toLong() and 0xFFFFFFFFL
        }

        fun hmac(key: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

        /** The block that closes an archive: 8 bytes for RAR5, 7 for RAR4. */
        fun plainEndMarker(isRar5: Boolean): ByteArray = if (isRar5) {
            val body = byteArrayOf(3, 5, 0, 0)
            val crc = CRC32().apply { update(body) }.value
            ByteArray(4) { (crc shr it * 8).toByte() } + body
        } else {
            val body = byteArrayOf(0x7B, 0, 0x40, 7, 0)
            val crc = CRC32().apply { update(body) }.value
            byteArrayOf(crc.toByte(), (crc shr 8).toByte()) + body
        }
    }
}

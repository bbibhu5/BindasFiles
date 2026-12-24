package com.bindasb.cloudglass.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM File Encryption Engine (Solid Explorer Vault equivalent).
 * Format: [4B magic "BENC"][16B salt][12B IV][ciphertext + 16B GCM auth tag]
 */
object FileCryptoEngine {
    const val ENCRYPTED_EXT = ".bindasenc"
    private val MAGIC = byteArrayOf('B'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte())
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 65536
    private const val KEY_BITS = 256

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    suspend fun encryptFile(
        sourceFile: File,
        password: String,
        deleteOriginal: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.isFile) { "Source must be an existing file" }
            require(password.isNotEmpty()) { "Password cannot be empty" }

            val outFile = File(sourceFile.parentFile, "${sourceFile.name}$ENCRYPTED_EXT")
            val rng = SecureRandom()
            val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }

            val key = deriveKey(password.toCharArray(), salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))

            DataOutputStream(FileOutputStream(outFile)).use { dos ->
                dos.write(MAGIC)
                dos.write(salt)
                dos.write(iv)
                dos.flush()
                CipherOutputStream(dos, cipher).use { cos ->
                    FileInputStream(sourceFile).use { fis ->
                        fis.copyTo(cos, bufferSize = 32 * 1024)
                    }
                }
            }
            if (deleteOriginal) sourceFile.delete()
            outFile
        }
    }

    suspend fun decryptFile(
        encryptedFile: File,
        password: String,
        deleteEncrypted: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(encryptedFile.exists() && encryptedFile.isFile) { "Encrypted file not found" }
            require(password.isNotEmpty()) { "Password cannot be empty" }

            val targetName = if (encryptedFile.name.endsWith(ENCRYPTED_EXT, ignoreCase = true)) {
                encryptedFile.name.dropLast(ENCRYPTED_EXT.length)
            } else {
                "decrypted_${encryptedFile.name}"
            }
            val outFile = File(encryptedFile.parentFile, targetName)

            try {
                DataInputStream(FileInputStream(encryptedFile)).use { dis ->
                    val header = ByteArray(4)
                    dis.readFully(header)
                    if (!header.contentEquals(MAGIC)) {
                        error("Not a valid Bindas encrypted file")
                    }
                    val salt = ByteArray(SALT_LEN).also { dis.readFully(it) }
                    val iv = ByteArray(IV_LEN).also { dis.readFully(it) }
                    val key = deriveKey(password.toCharArray(), salt)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))

                    CipherInputStream(dis, cipher).use { cis ->
                        FileOutputStream(outFile).use { fos ->
                            cis.copyTo(fos, bufferSize = 32 * 1024)
                        }
                    }
                }
            } catch (e: Exception) {
                if (outFile.exists()) outFile.delete()
                error("Wrong password or corrupted vault file")
            }

            if (deleteEncrypted) encryptedFile.delete()
            outFile
        }
    }
}

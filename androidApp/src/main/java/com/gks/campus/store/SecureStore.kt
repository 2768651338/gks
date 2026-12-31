package com.gks.campus.store

import android.content.Context
import android.util.Base64
import android.util.Log
import com.google.gson.GsonBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

/**
 * Small local vault for cookies, snapshots and audit entries.
 * Every payload is AES-256-GCM encrypted with a non-exportable Android Keystore key and
 * replaced atomically. No plaintext business data is written to Room/SharedPreferences.
 */
class SecureStore(context: Context) {
    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, "vault").apply { mkdirs() }
    private val gson = GsonBuilder().create()
    private val lock = Any()
    private val random = SecureRandom()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return byteArrayOf(1) + byteArrayOf(iv.size.toByte()) + iv + ct
    }

    private fun open(payload: ByteArray): ByteArray {
        require(payload.size > 4 && payload[0].toInt() == 1) { "Unsupported vault envelope" }
        val ivLen = payload[1].toInt().and(0xff)
        require(ivLen in 12..16 && payload.size > 2 + ivLen) { "Invalid vault envelope" }
        val iv = payload.copyOfRange(2, 2 + ivLen)
        val ct = payload.copyOfRange(2 + ivLen, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    private fun file(name: String): File {
        require(name.matches(Regex("[a-z0-9_\\-]+\\.dat"))) { "Invalid vault entry name" }
        return File(vaultDir, name)
    }

    private fun write(name: String, bytes: ByteArray) {
        synchronized(lock) {
            val target = file(name)
            val tmp = File(vaultDir, "${target.name}.tmp")
            try {
                FileOutputStream(tmp).use { it.write(seal(bytes)); it.fd.sync() }
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (e: IOException) {
                Log.e(TAG, "vault_write_failed entry=$name")
                tmp.delete()
                throw e
            }
        }
    }

    private fun read(name: String): ByteArray? {
        synchronized(lock) {
            val target = file(name)
            if (!target.isFile) return null
            return try {
                open(target.readBytes())
            } catch (e: Exception) {
                // A rotated/invalidated Keystore key makes old ciphertext undecryptable.
                // Fail closed: callers treat it as missing data and prompt a new authorised fetch.
                Log.w(TAG, "vault_read_failed entry=$name type=${e.javaClass.simpleName}")
                null
            }
        }
    }

    fun putText(name: String, value: String) = write(name, value.toByteArray(Charsets.UTF_8))

    fun getText(name: String): String? = read(name)?.toString(Charsets.UTF_8)

    fun <T> putJson(name: String, value: T, clazz: Class<T>) {
        putText(name, gson.toJson(value))
    }

    fun <T> getJson(name: String, clazz: Class<T>): T? {
        val text = getText(name) ?: return null
        return try {
            gson.fromJson(text, clazz)
        } catch (_: Exception) {
            Log.w(TAG, "vault_json_invalid entry=$name")
            null
        }
    }

    fun delete(name: String) {
        synchronized(lock) { file(name).delete() }
    }

    /** Removes every encrypted entry; the Keystore key stays for new empty vaults. */
    fun clearAll() {
        synchronized(lock) {
            vaultDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun has(name: String): Boolean = file(name).isFile

    fun randomHex(bytes: Int = 32): String {
        val data = ByteArray(bytes)
        random.nextBytes(data)
        return Base64.encodeToString(data, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    companion object {
        private const val TAG = "GksVault"
        private const val ALIAS = "gks_vault_key_v1"
    }
}

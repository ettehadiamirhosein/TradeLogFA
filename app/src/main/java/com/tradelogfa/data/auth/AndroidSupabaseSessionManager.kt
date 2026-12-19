package com.tradelogfa.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Keeps the SDK's session outside backups, encrypted with a key scoped to this installation and project. */
internal class AndroidSupabaseSessionManager(context: Context, projectUrl: String) : SessionManager {
    private val store = EncryptedAuthFile(context, "tradelogfa.supabase.session.v1.${supabaseProjectNamespace(projectUrl)}")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true // Preserve the actual expiry time when reopening the session.
    }

    override suspend fun saveSession(session: UserSession) = store.write {
        val stored = session.copy(providerToken = null, providerRefreshToken = null)
        json.encodeToString(UserSession.serializer(), stored).encodeToByteArray()
    }

    override suspend fun loadSession(): UserSession? = store.read {
        json.decodeFromString(UserSession.serializer(), it.decodeToString())
    }

    override suspend fun deleteSession() = store.clear()
}

internal class EncryptedAuthFile(context: Context, private val keyAlias: String) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "$keyAlias.bin"))
    private val mutex = Mutex()

    suspend fun write(encode: () -> ByteArray): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
            check(cipher.iv.size == IV_BYTES)
            val plaintext = encode()
            val encrypted = try {
                cipher.doFinal(plaintext)
            } finally {
                plaintext.fill(0)
            }
            val output = file.startWrite()
            try {
                output.write(cipher.iv)
                output.write(encrypted)
                file.finishWrite(output)
            } catch (error: Throwable) {
                file.failWrite(output)
                throw error
            }
        }
    }

    suspend fun <T> read(decode: (ByteArray) -> T): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val bytes = file.readFully()
                check(bytes.size > IV_BYTES)
                val key = checkNotNull(existingKey())
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_BYTES))
                val plaintext = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
                try {
                    decode(plaintext)
                } finally {
                    plaintext.fill(0)
                }
            } catch (_: FileNotFoundException) {
                null
            } catch (_: Exception) {
                // Corrupt data or an invalidated Keystore key cannot restore an account session.
                file.delete()
                null
            }
        }
    }

    suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Invalidate any encrypted copy left behind even if deleting the file fails.
            val keyStore = loadKeyStore()
            if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
            file.delete()
        }
    }

    private fun existingKey(): SecretKey? = loadKeyStore().getKey(keyAlias, null) as? SecretKey

    private fun encryptionKey(): SecretKey = existingKey() ?: KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        ANDROID_KEYSTORE,
    ).apply {
        init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
    }.generateKey()

    private fun loadKeyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

internal fun supabaseProjectNamespace(projectUrl: String): String = MessageDigest.getInstance("SHA-256")
    .digest(projectUrl.encodeToByteArray())
    .joinToString("") { "%02x".format(it) }

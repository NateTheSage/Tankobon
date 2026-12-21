package me.devsaki.hentoid.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import timber.log.Timber
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tankobon : encrypts small secrets (the LANraragi API key) before they go into the preferences.
 *
 * AES-256-GCM with a key held by the Android Keystore, which never leaves it. Stored values are
 * "ks1:" + Base64(IV + ciphertext). A value without the prefix is a plain value written by an
 * earlier version, and is returned as it is.
 *
 * If the Keystore fails (some devices have a broken one), the value is stored in plain, as
 * before, rather than lost. If a value can't be decrypted (the key is gone, e.g. the app's data
 * was restored on another device), an empty value is returned and the user enters it again.
 */
object SecretStore {
    private const val PREFIX = "ks1:"
    private const val KEY_ALIAS = "tankobon_secrets"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128

    /** Source of the AES key; tests replace it, as Robolectric has no Android Keystore */
    internal var keyProvider: () -> SecretKey = ::keystoreKey

    // Decrypting on every request (e.g. every LRR thumbnail) would be slow
    @Volatile
    private var cache: Pair<String, String>? = null

    fun isEncrypted(stored: String) = stored.startsWith(PREFIX)

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
            val iv = cipher.iv
            val sealed = iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val result = PREFIX + Base64.encodeToString(sealed, Base64.NO_WRAP)
            cache = result to plain
            result
        } catch (e: Exception) {
            Timber.w(e, "Keystore unavailable; storing the secret unencrypted")
            plain
        }
    }

    fun decrypt(stored: String): String {
        if (!isEncrypted(stored)) return stored
        cache?.let { if (it.first == stored) return it.second }
        return try {
            val sealed = Base64.decode(stored.substring(PREFIX.length), Base64.NO_WRAP)
            require(sealed.size > IV_LENGTH)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                keyProvider(),
                GCMParameterSpec(TAG_BITS, sealed, 0, IV_LENGTH)
            )
            val plain = String(
                cipher.doFinal(sealed, IV_LENGTH, sealed.size - IV_LENGTH),
                Charsets.UTF_8
            )
            cache = stored to plain
            plain
        } catch (e: Exception) {
            Timber.w(e, "Couldn't decrypt a stored secret")
            ""
        }
    }

    internal fun clearCache() {
        cache = null
    }

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}

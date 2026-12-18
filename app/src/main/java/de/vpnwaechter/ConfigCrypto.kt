package de.vpnwaechter

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Verschlüsselt die gespeicherten Verbindungen (mit den privaten WireGuard-Schlüsseln).
 *
 * Der AES-256-Schlüssel liegt im Android Keystore (wo vorhanden in der Hardware) und kann nicht
 * aus dem Gerät herausgelesen werden – auch nicht mit Root-Zugriff auf die App-Dateien.
 * Bewusst OHNE Bindung an die Displaysperre: Der Autostart nach dem Booten und das Neuverbinden
 * im Hintergrund müssen die Verbindungen lesen können, und ein Wechsel der PIN darf den
 * Schlüssel nicht ungültig machen.
 */
object ConfigCrypto {
    private const val ALIAS = "profiles"
    private const val PREFIX = "v1:"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    @Synchronized
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key()) // der Keystore erzeugt eine zufällige IV
        val out = c.iv + c.doFinal(plain.toByteArray())
        return PREFIX + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        require(stored.startsWith(PREFIX)) { "unknown format" }
        val data = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, data, 0, IV_LEN))
        return c.doFinal(data, IV_LEN, data.size - IV_LEN).decodeToString()
    }
}

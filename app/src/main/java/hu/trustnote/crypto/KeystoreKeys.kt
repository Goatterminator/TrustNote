package hu.trustnote.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Hardveres (TEE / StrongBox) kulcsok az Android Keystore-ban.
 * Ezek a kulcsok nem exportálhatók: a nyers kulcsanyag soha nem hagyja el a biztonsági chipet,
 * így a titkosított fájlokat egy másik eszközre másolva sem lehet feltörni.
 */
object KeystoreKeys {
    private const val PROVIDER = "AndroidKeyStore"

    /** Eszközhöz kötő kulcs: a jelszóval titkosított mesterkulcsot még egyszer becsomagolja. */
    const val DEVICE_ALIAS = "trustnote_device_key_v1"

    /** Ujjlenyomathoz kötött kulcs: csak sikeres erős biometrikus azonosítás után használható. */
    const val BIO_ALIAS = "trustnote_bio_key_v1"

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    fun getOrCreateDeviceKey(): SecretKey {
        (keyStore().getKey(DEVICE_ALIAS, null) as? SecretKey)?.let { return it }
        return generate(DEVICE_ALIAS, biometric = false)
    }

    fun getDeviceKey(): SecretKey? = keyStore().getKey(DEVICE_ALIAS, null) as? SecretKey

    fun createBioKey(): SecretKey {
        delete(BIO_ALIAS)
        return generate(BIO_ALIAS, biometric = true)
    }

    fun getBioKey(): SecretKey? = keyStore().getKey(BIO_ALIAS, null) as? SecretKey

    fun delete(alias: String) {
        runCatching { keyStore().deleteEntry(alias) }
    }

    fun deleteAll() {
        delete(DEVICE_ALIAS)
        delete(BIO_ALIAS)
    }

    private fun generate(alias: String, biometric: Boolean): SecretKey {
        fun spec(strongBox: Boolean): KeyGenParameterSpec {
            val b = KeyGenParameterSpec.Builder(
                alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
            if (biometric) {
                b.setUserAuthenticationRequired(true)
                b.setInvalidatedByBiometricEnrollment(true)
                if (Build.VERSION.SDK_INT >= 30) {
                    b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                } else {
                    @Suppress("DEPRECATION")
                    b.setUserAuthenticationValidityDurationSeconds(-1)
                }
            }
            if (strongBox && Build.VERSION.SDK_INT >= 28) b.setIsStrongBoxBacked(true)
            return b.build()
        }

        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
                kg.init(spec(strongBox = true))
                return kg.generateKey()
            } catch (_: Exception) {
                // Nincs StrongBox chip – marad a TEE.
                delete(alias)
            }
        }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        kg.init(spec(strongBox = false))
        return kg.generateKey()
    }
}

package hu.trustnote.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM (hitelesített titkosítás) + PBKDF2-HMAC-SHA256 kulcsszármaztatás.
 * Csomagformátum: [12 bájt IV][titkosított adat + 16 bájt GCM tag]
 */
object Crypto {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_LEN = 12
    const val TAG_BITS = 128
    const val KEY_LEN_BYTES = 32

    private val rng = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }

    fun encrypt(key: SecretKey, plain: ByteArray, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (key is SecretKeySpec) {
            // Szoftveres kulcsnál mi adjuk a véletlen IV-t.
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, randomBytes(IV_LEN)))
        } else {
            // Android Keystore kulcsnál a Keystore generálja az IV-t.
            cipher.init(Cipher.ENCRYPT_MODE, key)
        }
        if (aad != null) cipher.updateAAD(aad)
        return pack(cipher.iv, cipher.doFinal(plain))
    }

    /** AEADBadTagException-t dob, ha a kulcs rossz vagy az adatot módosították. */
    fun decrypt(key: SecretKey, packed: ByteArray, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, packed, 0, IV_LEN))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(packed, IV_LEN, packed.size - IV_LEN)
    }

    fun pack(iv: ByteArray, ct: ByteArray): ByteArray {
        require(iv.size == IV_LEN)
        return iv + ct
    }

    fun ivOf(packed: ByteArray): ByteArray = packed.copyOfRange(0, IV_LEN)
    fun ctOf(packed: ByteArray): ByteArray = packed.copyOfRange(IV_LEN, packed.size)

    fun deriveKey(secret: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_LEN_BYTES * 8)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try {
                return SecretKeySpec(raw, "AES")
            } finally {
                raw.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }
}

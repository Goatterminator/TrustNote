package hu.trustnote.crypto

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import org.json.JSONObject
import java.io.File
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class AuthType { PIN, PASSWORD }

sealed interface UnlockResult {
    data object Success : UnlockResult
    data class WrongSecret(val failedAttempts: Int, val attemptsBeforeWipe: Int?) : UnlockResult
    data class LockedOut(val untilMillis: Long) : UnlockResult
    data object Wiped : UnlockResult
}

/**
 * A széf kulcskezelése.
 *
 * Mesterkulcs (DEK): véletlen 256 bites AES kulcs, ezzel van titkosítva minden jegyzet és kép.
 * A DEK két módon van eltárolva (soha nem nyíltan):
 *  1) PIN/jelszó ág:   Keystore_eszközkulcs( AES-GCM( PBKDF2(jelszó, só), DEK ) )
 *     → a jelszó ÉS ez a konkrét telefon (hardveres kulcs) is kell a visszafejtéshez.
 *  2) Ujjlenyomat ág:  Keystore_biometrikus_kulcs( DEK )
 *     → a hardver csak sikeres ujjlenyomat-azonosítás után engedi használni a kulcsot,
 *       új ujjlenyomat felvételekor a kulcs véglegesen érvénytelenné válik.
 */
class Vault(context: Context) {

    val rootDir: File = File(context.noBackupFilesDir, "vault").apply { mkdirs() }
    private val metaFile = File(rootDir, "vault.json")
    private val prefs = context.getSharedPreferences("trustnote_guard", Context.MODE_PRIVATE)

    private var dekBytes: ByteArray? = null
    private var dekKey: SecretKeySpec? = null

    val isSetUp: Boolean get() = metaFile.exists()
    val isUnlocked: Boolean get() = dekKey != null

    fun key(): SecretKeySpec = dekKey ?: throw IllegalStateException("A széf zárolva van")

    // ---------- meta ----------

    private fun readMeta(): JSONObject = JSONObject(metaFile.readText())

    private fun writeMeta(meta: JSONObject) {
        val tmp = File(rootDir, "vault.json.tmp")
        tmp.writeText(meta.toString())
        if (!tmp.renameTo(metaFile)) {
            metaFile.delete()
            tmp.renameTo(metaFile)
        }
    }

    val authType: AuthType
        get() = runCatching { AuthType.valueOf(readMeta().getString("authType")) }.getOrDefault(AuthType.PASSWORD)

    val isBiometricEnabled: Boolean
        get() = isSetUp && readMeta().has("bio") && KeystoreKeys.getBioKey() != null

    // ---------- létrehozás ----------

    fun create(secret: CharArray, type: AuthType) {
        val dek = Crypto.randomBytes(Crypto.KEY_LEN_BYTES)
        val meta = JSONObject().put("v", 1).put("created", System.currentTimeMillis())
        wrapWithSecret(meta, dek, secret, type)
        writeMeta(meta)
        resetFailures()
        setDek(dek)
    }

    private fun wrapWithSecret(meta: JSONObject, dek: ByteArray, secret: CharArray, type: AuthType) {
        val salt = Crypto.randomBytes(16)
        val pwKey = Crypto.deriveKey(secret, salt, ITERATIONS)
        val inner = Crypto.encrypt(pwKey, dek, AAD_PW)
        val outer = Crypto.encrypt(KeystoreKeys.getOrCreateDeviceKey(), inner, AAD_DEVICE)
        meta.put("authType", type.name)
        meta.put("salt", b64(salt))
        meta.put("iter", ITERATIONS)
        meta.put("pw", b64(outer))
    }

    // ---------- feloldás jelszóval / PIN-nel ----------

    fun unlockWithSecret(secret: CharArray): UnlockResult {
        lockoutUntil().let { if (it > System.currentTimeMillis()) return UnlockResult.LockedOut(it) }
        val dek = tryUnwrapWithSecret(secret)
        if (dek != null) {
            resetFailures()
            setDek(dek)
            return UnlockResult.Success
        }
        return registerFailure()
    }

    private fun tryUnwrapWithSecret(secret: CharArray): ByteArray? {
        val meta = readMeta()
        val deviceKey = KeystoreKeys.getDeviceKey()
            ?: throw IllegalStateException("Az eszközkulcs hiányzik – a széf nem nyitható meg.")
        val inner = Crypto.decrypt(deviceKey, unb64(meta.getString("pw")), AAD_DEVICE)
        val pwKey = Crypto.deriveKey(secret, unb64(meta.getString("salt")), meta.getInt("iter"))
        return try {
            Crypto.decrypt(pwKey, inner, AAD_PW)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    // ---------- ujjlenyomat ----------

    /** Visszafejtő Cipher a BiometricPrompt-hoz. Null, ha a biometrikus kulcs érvénytelenné vált. */
    fun biometricDecryptCipher(): Cipher? {
        val bio = runCatching { readMeta().optString("bio", "") }.getOrDefault("")
        val key = KeystoreKeys.getBioKey()
        if (bio.isEmpty() || key == null) return null
        return try {
            Cipher.getInstance(Crypto.TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(Crypto.TAG_BITS, Crypto.ivOf(unb64(bio))))
            }
        } catch (_: KeyPermanentlyInvalidatedException) {
            disableBiometric()
            null
        }
    }

    /** A BiometricPrompt által feloldott Cipher-rel nyitja a széfet. */
    fun unlockWithBiometricCipher(cipher: Cipher): Boolean {
        return try {
            val packed = unb64(readMeta().getString("bio"))
            cipher.updateAAD(AAD_BIO)
            val dek = cipher.doFinal(Crypto.ctOf(packed))
            resetFailures()
            setDek(dek)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Titkosító Cipher az ujjlenyomat bekapcsolásához (a széfnek nyitva kell lennie). */
    fun biometricEncryptCipher(): Cipher {
        val key = KeystoreKeys.createBioKey()
        return Cipher.getInstance(Crypto.TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    fun enableBiometric(authenticatedCipher: Cipher) {
        val dek = dekBytes ?: throw IllegalStateException("A széf zárolva van")
        authenticatedCipher.updateAAD(AAD_BIO)
        val ct = authenticatedCipher.doFinal(dek)
        val meta = readMeta().put("bio", b64(Crypto.pack(authenticatedCipher.iv, ct)))
        writeMeta(meta)
    }

    fun disableBiometric() {
        KeystoreKeys.delete(KeystoreKeys.BIO_ALIAS)
        if (isSetUp) {
            val meta = readMeta()
            meta.remove("bio")
            writeMeta(meta)
        }
    }

    // ---------- jelszócsere ----------

    fun changeSecret(old: CharArray, new: CharArray, type: AuthType): Boolean {
        val dek = tryUnwrapWithSecret(old) ?: return false
        val meta = readMeta()
        wrapWithSecret(meta, dek, new, type)
        writeMeta(meta)
        dek.fill(0)
        return true
    }

    fun verifySecret(secret: CharArray): Boolean = tryUnwrapWithSecret(secret)?.also { it.fill(0) } != null

    // ---------- zárolás / törlés ----------

    fun lock() {
        dekBytes?.fill(0)
        dekBytes = null
        dekKey = null
    }

    /** Végleges megsemmisítés: fájlok felülírása és törlése + hardveres kulcsok törlése. */
    fun wipe() {
        lock()
        KeystoreKeys.deleteAll()
        rootDir.walkBottomUp().forEach { f ->
            if (f.isFile) runCatching {
                // Felülírás véletlen adattal törlés előtt (flash tárolón nem garantált, de a
                // kulcsok törlése miatt a maradék titkosított adat amúgy is visszafejthetetlen).
                val len = f.length().toInt().coerceAtMost(4 * 1024 * 1024)
                f.writeBytes(Crypto.randomBytes(len))
            }
            f.delete()
        }
        rootDir.mkdirs()
        prefs.edit().clear().commit()
    }

    // ---------- brute-force védelem ----------

    var wipeOnTooManyFailures: Boolean
        get() = prefs.getBoolean("wipe_on_fail", false)
        set(value) { prefs.edit().putBoolean("wipe_on_fail", value).apply() }

    val failedAttempts: Int get() = prefs.getInt("fails", 0)

    fun lockoutUntil(): Long = prefs.getLong("lockout_until", 0L)

    private fun resetFailures() {
        prefs.edit().putInt("fails", 0).putLong("lockout_until", 0L).commit()
    }

    private fun registerFailure(): UnlockResult {
        val fails = failedAttempts + 1
        if (wipeOnTooManyFailures && fails >= MAX_FAILS_BEFORE_WIPE) {
            wipe()
            return UnlockResult.Wiped
        }
        val delay = lockoutDelayMs(fails)
        val until = if (delay > 0) System.currentTimeMillis() + delay else 0L
        prefs.edit().putInt("fails", fails).putLong("lockout_until", until).commit()
        val left = if (wipeOnTooManyFailures) MAX_FAILS_BEFORE_WIPE - fails else null
        return UnlockResult.WrongSecret(fails, left)
    }

    private fun setDek(dek: ByteArray) {
        lock()
        dekBytes = dek
        dekKey = SecretKeySpec(dek, "AES")
    }

    companion object {
        const val ITERATIONS = 150_000
        const val MAX_FAILS_BEFORE_WIPE = 10
        private val AAD_PW = "trustnote:pw".toByteArray()
        private val AAD_DEVICE = "trustnote:device".toByteArray()
        private val AAD_BIO = "trustnote:bio".toByteArray()

        /** 5 hibás próbálkozás után: 30 mp, 1 perc, 2 perc ... legfeljebb 1 óra várakozás. */
        fun lockoutDelayMs(fails: Int): Long {
            if (fails < 5) return 0
            val step = (fails - 5).coerceAtMost(7)
            return (30_000L shl step).coerceAtMost(3_600_000L)
        }

        private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
        private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
    }
}

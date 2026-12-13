package hu.trustnote.ui

import android.app.Application
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.trustnote.crypto.AuthType
import hu.trustnote.crypto.UnlockResult
import hu.trustnote.crypto.Vault
import hu.trustnote.data.ImageImport
import hu.trustnote.data.Note
import hu.trustnote.data.NoteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

sealed interface Screen {
    data object List : Screen
    data object Editor : Screen
    data object Settings : Screen
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val vault = Vault(app)
    private val store = NoteStore(vault.rootDir) { vault.key() }

    var isSetUp by mutableStateOf(vault.isSetUp)
        private set
    var unlocked by mutableStateOf(false)
        private set
    var notes by mutableStateOf<List<Note>>(emptyList())
        private set
    var screen by mutableStateOf<Screen>(Screen.List)
        private set
    var draft by mutableStateOf<Note?>(null)
        private set
    var importing by mutableIntStateOf(0)
        private set
    var biometricEnabled by mutableStateOf(vault.isBiometricEnabled)
        private set
    var wipeOnFail by mutableStateOf(vault.wipeOnTooManyFailures)
        private set
    var lockGeneration by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    /** Igaz, amíg a rendszer képválasztója van előtérben (ekkor nem zárolunk azonnal). */
    @Volatile var externalActivityActive = false

    private val imageCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    // ---------------- létrehozás / feloldás ----------------

    suspend fun create(secret: CharArray, type: AuthType) {
        withContext(Dispatchers.Default) { vault.create(secret, type) }
        secret.fill('\u0000')
        isSetUp = true
        onUnlocked()
    }

    suspend fun unlock(secret: CharArray): UnlockResult {
        val r = withContext(Dispatchers.Default) { vault.unlockWithSecret(secret) }
        secret.fill('\u0000')
        when (r) {
            UnlockResult.Success -> onUnlocked()
            UnlockResult.Wiped -> {
                isSetUp = false
                biometricEnabled = false
                wipeOnFail = false
                message = "Túl sok hibás próbálkozás – a széf megsemmisült."
            }
            else -> Unit
        }
        return r
    }

    fun biometricDecryptCipher(): Cipher? = vault.biometricDecryptCipher().also {
        if (it == null) biometricEnabled = vault.isBiometricEnabled
    }

    fun unlockWithBiometric(cipher: Cipher): Boolean {
        val ok = vault.unlockWithBiometricCipher(cipher)
        if (ok) viewModelScope.launch { onUnlocked() }
        return ok
    }

    private suspend fun onUnlocked() {
        val loaded = withContext(Dispatchers.IO) { store.loadAll() }
        notes = loaded.sortedForList()
        biometricEnabled = vault.isBiometricEnabled
        wipeOnFail = vault.wipeOnTooManyFailures
        screen = Screen.List
        unlocked = true
    }

    fun lock() {
        if (!unlocked) return
        runCatching { saveDraft() }
        draft = null
        vault.lock()
        notes = emptyList()
        imageCache.evictAll()
        unlocked = false
        screen = Screen.List
        lockGeneration++
    }

    // ---------------- ujjlenyomat ----------------

    fun biometricEncryptCipher(): Cipher = vault.biometricEncryptCipher()

    fun enableBiometric(cipher: Cipher) {
        runCatching { vault.enableBiometric(cipher) }
            .onFailure { message = "Az ujjlenyomat bekapcsolása nem sikerült." }
        biometricEnabled = vault.isBiometricEnabled
    }

    fun disableBiometric() {
        vault.disableBiometric()
        biometricEnabled = false
    }

    // ---------------- beállítások ----------------

    suspend fun changeSecret(old: CharArray, new: CharArray, type: AuthType): Boolean {
        val ok = withContext(Dispatchers.Default) { vault.changeSecret(old, new, type) }
        old.fill('\u0000'); new.fill('\u0000')
        return ok
    }

    fun updateWipeOnFail(enabled: Boolean) {
        vault.wipeOnTooManyFailures = enabled
        wipeOnFail = enabled
    }

    suspend fun wipeAll(secret: CharArray): Boolean {
        val ok = withContext(Dispatchers.Default) { vault.verifySecret(secret) }
        secret.fill('\u0000')
        if (!ok) return false
        draft = null
        withContext(Dispatchers.IO) { vault.wipe() }
        notes = emptyList()
        imageCache.evictAll()
        unlocked = false
        isSetUp = false
        biometricEnabled = false
        wipeOnFail = false
        screen = Screen.List
        message = "Minden adat véglegesen törölve."
        return true
    }

    fun openSettings() { screen = Screen.Settings }
    fun backToList() { screen = Screen.List }

    // ---------------- jegyzetek ----------------

    fun newNote() {
        draft = Note()
        screen = Screen.Editor
    }

    fun openNote(note: Note) {
        draft = note
        screen = Screen.Editor
    }

    fun editDraft(transform: (Note) -> Note) {
        draft = draft?.let(transform)
    }

    fun closeEditor() {
        saveDraft()
        draft = null
        screen = Screen.List
    }

    /** Elmenti a piszkozatot, ha változott. Az üres új jegyzetet eldobja. */
    fun saveDraft() {
        val d = draft ?: return
        val stored = notes.firstOrNull { it.id == d.id }
        if (d.isEmpty) {
            if (stored != null) {
                store.delete(stored)
                notes = notes.filterNot { it.id == d.id }
            }
            return
        }
        val changed = stored == null || stored.copy(updatedAt = 0) != d.copy(updatedAt = 0)
        if (!changed) return
        val toSave = d.copy(updatedAt = System.currentTimeMillis())
        store.save(toSave)
        draft = toSave
        notes = (notes.filterNot { it.id == d.id } + toSave).sortedForList()
    }

    fun deleteDraftNote() {
        val d = draft ?: return
        store.delete(d)
        notes = notes.filterNot { it.id == d.id }
        draft = null
        screen = Screen.List
    }

    fun togglePinDraft() {
        editDraft { it.copy(pinned = !it.pinned) }
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing += uris.size
            for (uri in uris) {
                try {
                    val id = withContext(Dispatchers.IO) {
                        val bytes = ImageImport.load(getApplication(), uri)
                        try { store.saveImage(bytes) } finally { bytes.fill(0) }
                    }
                    if (draft != null) {
                        editDraft { it.copy(images = it.images + id) }
                        saveDraft()
                    } else {
                        withContext(Dispatchers.IO) { store.deleteImage(id) }
                    }
                } catch (_: Exception) {
                    message = "Egy képet nem sikerült beolvasni."
                } finally {
                    importing--
                }
            }
        }
    }

    fun removeImage(id: String) {
        editDraft { it.copy(images = it.images - id) }
        store.deleteImage(id)
        imageCache.remove("$id/t"); imageCache.remove("$id/f")
        saveDraft()
    }

    suspend fun loadImage(id: String, full: Boolean): ImageBitmap? {
        val cacheKey = if (full) "$id/f" else "$id/t"
        imageCache.get(cacheKey)?.let { return it }
        if (!unlocked) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = store.loadImage(id)
                try {
                    ImageImport.decode(bytes, if (full) 2560 else 480)?.asImageBitmap()
                } finally {
                    bytes.fill(0)
                }
            }.getOrNull()
        }?.also { if (unlocked) imageCache.put(cacheKey, it) }
    }

    fun consumeMessage(): String? = message.also { message = null }

    override fun onCleared() {
        lock()
        super.onCleared()
    }

    private fun List<Note>.sortedForList() =
        sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
}

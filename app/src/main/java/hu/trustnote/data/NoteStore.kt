package hu.trustnote.data

import hu.trustnote.crypto.Crypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey

data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val images: List<String> = emptyList(),
    val pinned: Boolean = false,
) {
    val isEmpty: Boolean get() = title.isBlank() && content.isBlank() && images.isEmpty()

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("content", content)
        .put("createdAt", createdAt).put("updatedAt", updatedAt)
        .put("pinned", pinned)
        .put("images", JSONArray(images))

    companion object {
        fun fromJson(o: JSONObject): Note {
            val arr = o.optJSONArray("images") ?: JSONArray()
            return Note(
                id = o.getString("id"),
                title = o.optString("title"),
                content = o.optString("content"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                images = List(arr.length()) { arr.getString(it) },
                pinned = o.optBoolean("pinned"),
            )
        }
    }
}

/**
 * Titkosított fájltároló. Minden jegyzet és kép külön fájl, AES-256-GCM-mel titkosítva.
 * A fájlnév (azonosító) hitelesített kiegészítő adatként (AAD) bele van kötve a titkosításba,
 * így a fájlok felcserélése vagy módosítása is észlelhető.
 * Nyílt (titkosítatlan) tartalom soha nem kerül a lemezre.
 */
class NoteStore(root: File, private val key: () -> SecretKey) {
    private val notesDir = File(root, "notes").apply { mkdirs() }
    private val imagesDir = File(root, "images").apply { mkdirs() }

    fun loadAll(): List<Note> = notesDir.listFiles { f -> f.name.endsWith(EXT) }.orEmpty().mapNotNull { f ->
        runCatching {
            val id = f.name.removeSuffix(EXT)
            val plain = Crypto.decrypt(key(), readPacked(f), aad("note", id))
            Note.fromJson(JSONObject(String(plain, Charsets.UTF_8)))
        }.getOrNull()
    }

    fun save(note: Note) {
        val plain = note.toJson().toString().toByteArray(Charsets.UTF_8)
        writeAtomic(File(notesDir, note.id + EXT), Crypto.encrypt(key(), plain, aad("note", note.id)))
        plain.fill(0)
    }

    fun delete(note: Note) {
        note.images.forEach { deleteImage(it) }
        File(notesDir, note.id + EXT).delete()
    }

    fun saveImage(bytes: ByteArray): String {
        val id = UUID.randomUUID().toString()
        writeAtomic(File(imagesDir, id + EXT), Crypto.encrypt(key(), bytes, aad("img", id)))
        return id
    }

    fun loadImage(id: String): ByteArray =
        Crypto.decrypt(key(), readPacked(File(imagesDir, id + EXT)), aad("img", id))

    fun deleteImage(id: String) {
        File(imagesDir, id + EXT).delete()
    }

    private fun aad(kind: String, id: String) = "trustnote:$kind:$id".toByteArray()

    private fun readPacked(f: File): ByteArray {
        val all = f.readBytes()
        require(all.isNotEmpty() && all[0] == FORMAT_VERSION) { "Ismeretlen fájlformátum" }
        return all.copyOfRange(1, all.size)
    }

    private fun writeAtomic(target: File, packed: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { it.write(byteArrayOf(FORMAT_VERSION)); it.write(packed) }
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    private companion object {
        const val EXT = ".tn"
        const val FORMAT_VERSION: Byte = 1
    }
}

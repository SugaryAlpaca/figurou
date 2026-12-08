package com.figurou.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Guarda os pacotes no armazenamento interno do app:
 * files/packs/<id>/pack.json, tray.png e os arquivos .webp das figurinhas.
 */
class StickerRepository(context: Context) {

    private val root = File(context.applicationContext.filesDir, "packs").apply { mkdirs() }

    private fun dir(id: String) = File(root, id)

    /** Devolve o arquivo só se ele estiver realmente dentro da pasta do pacote. */
    fun fileOf(packId: String, name: String): File? {
        val base = dir(packId)
        val f = File(base, name)
        return try {
            if (f.isFile && f.canonicalPath.startsWith(base.canonicalPath + File.separator)) f else null
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun listPacks(): List<StickerPack> =
        (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory }
            .mapNotNull { readPack(it) }
            .sortedByDescending { it.created }

    @Synchronized
    fun getPack(id: String): StickerPack? = readPack(dir(id))

    @Synchronized
    fun createPack(name: String, animated: Boolean): StickerPack {
        val id = "figurou_" + UUID.randomUUID().toString().replace("-", "").take(16)
        dir(id).mkdirs()
        val pack = StickerPack(
            id = id,
            name = name.take(40),
            animated = animated,
            version = 1,
            created = System.currentTimeMillis(),
            stickers = emptyList(),
        )
        writePack(pack)
        return pack
    }

    @Synchronized
    fun addSticker(packId: String, bytes: ByteArray, preview: Bitmap, emojis: List<String>): StickerPack {
        val pack = readPack(dir(packId)) ?: error("Pacote não encontrado")
        check(pack.stickers.size < StickerPack.MAX_STICKERS) { "Esse pacote já está cheio (30 figurinhas)" }
        val fileName = "s_${System.currentTimeMillis()}.webp"
        File(dir(packId), fileName).writeBytes(bytes)
        if (!File(dir(packId), TRAY).exists()) writeTray(packId, preview)
        val updated = pack.copy(
            version = pack.version + 1,
            stickers = pack.stickers + Sticker(fileName, emojis.take(3)),
        )
        writePack(updated)
        return updated
    }

    @Synchronized
    fun removeSticker(packId: String, fileName: String) {
        val pack = readPack(dir(packId)) ?: return
        File(dir(packId), fileName).delete()
        val remaining = pack.stickers.filterNot { it.file == fileName }
        writePack(pack.copy(version = pack.version + 1, stickers = remaining))
        val first = remaining.firstOrNull()
        if (first == null) {
            File(dir(packId), TRAY).delete()
        } else {
            trayFromSticker(packId, File(dir(packId), first.file))
        }
    }

    @Synchronized
    fun deletePack(packId: String) {
        dir(packId).deleteRecursively()
    }

    // ---------- internos ----------

    private fun writeTray(packId: String, bmp: Bitmap) {
        val small = Bitmap.createScaledBitmap(bmp, 96, 96, true)
        File(dir(packId), TRAY).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun trayFromSticker(packId: String, file: File) {
        try {
            val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            writeTray(packId, bmp)
        } catch (e: Exception) {
            // se falhar, mantém a bandeja antiga
        }
    }

    private fun readPack(dir: File): StickerPack? {
        val f = File(dir, "pack.json")
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            val arr = o.getJSONArray("stickers")
            val stickers = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val e = s.getJSONArray("emojis")
                Sticker(s.getString("file"), (0 until e.length()).map { e.getString(it) })
            }
            StickerPack(
                id = o.getString("id"),
                name = o.getString("name"),
                animated = o.getBoolean("animated"),
                version = o.getInt("version"),
                created = o.optLong("created"),
                stickers = stickers,
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun writePack(p: StickerPack) {
        val o = JSONObject()
            .put("id", p.id)
            .put("name", p.name)
            .put("animated", p.animated)
            .put("version", p.version)
            .put("created", p.created)
        val arr = JSONArray()
        p.stickers.forEach { s ->
            arr.put(JSONObject().put("file", s.file).put("emojis", JSONArray(s.emojis)))
        }
        o.put("stickers", arr)
        File(dir(p.id), "pack.json").writeText(o.toString())
    }

    companion object {
        const val TRAY = "tray.png"
    }
}

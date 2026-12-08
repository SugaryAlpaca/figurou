package com.figurou.app.sticker

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.figurou.app.data.StickerPack
import com.figurou.app.data.StickerRepository
import java.io.FileNotFoundException

/**
 * Contrato oficial do WhatsApp pra pacotes de figurinhas de terceiros.
 * O WhatsApp consulta este provider pra ler os metadados e os arquivos.
 */
class StickerContentProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private val repo by lazy { StickerRepository(context!!.applicationContext) }

    override fun onCreate(): Boolean {
        matcher.addURI(AUTHORITY, "metadata", METADATA_ALL)
        matcher.addURI(AUTHORITY, "metadata/*", METADATA_ONE)
        matcher.addURI(AUTHORITY, "stickers/*", STICKERS_LIST)
        matcher.addURI(AUTHORITY, "stickers_asset/*/*", ASSET)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? {
        val cursor = when (matcher.match(uri)) {
            METADATA_ALL -> packsCursor(repo.listPacks().filter { it.isReady })
            METADATA_ONE -> packsCursor(listOfNotNull(repo.getPack(uri.lastPathSegment ?: "")))
            STICKERS_LIST -> stickersCursor(repo.getPack(uri.lastPathSegment ?: ""))
            else -> throw IllegalArgumentException("URI desconhecida: $uri")
        }
        cursor.setNotificationUri(context!!.contentResolver, uri)
        return cursor
    }

    private fun packsCursor(packs: List<StickerPack>): Cursor {
        val c = MatrixCursor(
            arrayOf(
                "sticker_pack_identifier",
                "sticker_pack_name",
                "sticker_pack_publisher",
                "sticker_pack_icon",
                "android_play_store_link",
                "ios_app_store_link",
                "sticker_pack_publisher_email",
                "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website",
                "sticker_pack_license_agreement_website",
                "image_data_version",
                "whatsapp_will_not_cache_stickers",
                "animated_sticker_pack",
            )
        )
        packs.forEach { p ->
            c.newRow()
                .add(p.id)
                .add(p.name)
                .add("Figurou")
                .add(StickerRepository.TRAY)
                .add("")
                .add("")
                .add("")
                .add("")
                .add("")
                .add("")
                .add(p.version.toString())
                .add(0)
                .add(if (p.animated) 1 else 0)
        }
        return c
    }

    private fun stickersCursor(pack: StickerPack?): Cursor {
        val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
        pack?.stickers?.forEach { s ->
            c.newRow()
                .add(s.file)
                .add(s.emojis.joinToString(","))
                .add("Figurinha de ${pack.name}")
        }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != ASSET) return null
        val seg = uri.pathSegments
        val packId = seg[seg.size - 2]
        val name = seg.last()
        if (!name.endsWith(".webp") && !name.endsWith(".png")) throw FileNotFoundException(uri.toString())
        val file = repo.fileOf(packId, name) ?: throw FileNotFoundException(uri.toString())
        return AssetFileDescriptor(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
            0,
            AssetFileDescriptor.UNKNOWN_LENGTH,
        )
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        METADATA_ALL -> "vnd.android.cursor.dir/vnd.$AUTHORITY.metadata"
        METADATA_ONE -> "vnd.android.cursor.item/vnd.$AUTHORITY.metadata"
        STICKERS_LIST -> "vnd.android.cursor.dir/vnd.$AUTHORITY.stickers"
        ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("URI desconhecida: $uri")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Somente leitura")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException("Somente leitura")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException("Somente leitura")

    companion object {
        const val AUTHORITY = "com.figurou.app.stickercontentprovider"
        private const val METADATA_ALL = 1
        private const val METADATA_ONE = 2
        private const val STICKERS_LIST = 3
        private const val ASSET = 4
    }
}

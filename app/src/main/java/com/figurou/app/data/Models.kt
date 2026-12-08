package com.figurou.app.data

data class Sticker(
    val file: String,
    val emojis: List<String>,
)

data class StickerPack(
    val id: String,
    val name: String,
    val animated: Boolean,
    val version: Int,
    val created: Long,
    val stickers: List<Sticker>,
) {
    val isReady: Boolean get() = stickers.size >= MIN_STICKERS

    companion object {
        const val MIN_STICKERS = 3
        const val MAX_STICKERS = 30
    }
}

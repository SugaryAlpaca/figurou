package com.figurou.app.sticker

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max
import kotlin.math.roundToInt

data class VideoInfo(val durationMs: Long, val width: Int, val height: Int)

object VideoFrames {

    fun info(context: Context, uri: Uri): VideoInfo {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (d <= 0L) error("Vídeo inválido")
            return VideoInfo(d, w, h)
        } finally {
            r.release()
        }
    }

    /** Um quadro do vídeo (pra mostrar no editor). */
    fun frameAt(context: Context, uri: Uri, timeMs: Long, maxSide: Int = 720): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val b = r.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
            return downscale(b, maxSide)
        } finally {
            r.release()
        }
    }

    /**
     * Extrai os quadros do trecho e já devolve cada um renderizado como figurinha
     * (512x512), descartando o quadro original pra poupar memória.
     */
    fun extractRendered(
        context: Context,
        uri: Uri,
        startMs: Long,
        durationMs: Long,
        fps: Int,
        render: (Bitmap) -> Bitmap,
    ): List<Bitmap> {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val n = (durationMs * fps / 1000L).toInt().coerceIn(4, 60)
            val out = ArrayList<Bitmap>(n)
            for (i in 0 until n) {
                val t = (startMs + i * 1000L / fps) * 1000L
                val raw = r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                val src = downscale(raw, 768)
                val rendered = render(src)
                if (rendered !== src) src.recycle()
                out.add(rendered)
            }
            if (out.size < 2) error("Não consegui ler os quadros do vídeo")
            return out
        } finally {
            r.release()
        }
    }

    private fun downscale(b: Bitmap, maxSide: Int): Bitmap {
        val big = max(b.width, b.height)
        if (big <= maxSide) return b
        val f = maxSide.toFloat() / big
        val s = Bitmap.createScaledBitmap(b, (b.width * f).roundToInt(), (b.height * f).roundToInt(), true)
        if (s !== b) b.recycle()
        return s
    }
}

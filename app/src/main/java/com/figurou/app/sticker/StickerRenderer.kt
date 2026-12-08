package com.figurou.app.sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class StickerShape(val label: String) {
    ROUNDED("Arredondada"),
    CIRCLE("Círculo"),
    HEART("Coração"),
    SQUARE("Quadrada"),
}

enum class StickerFilter(val label: String) {
    NONE("Original"),
    BW("P&B"),
    SEPIA("Sépia"),
    VIVID("Vívido"),
    COOL("Gelado");

    fun colorFilter(): ColorMatrixColorFilter? = when (this) {
        NONE -> null
        BW -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        SEPIA -> ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        VIVID -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.6f) })
        COOL -> ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    0.9f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1.15f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
}

enum class AnimEffect(val label: String) {
    PULSE("Pulso"),
    WIGGLE("Balanço"),
    BOUNCE("Pulo"),
    SPIN("Giro"),
    SHAKE("Tremor"),
}

/** Enquadramento: zoom e deslocamento (em frações do tamanho da caixa). */
data class Framing(val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f) {
    fun clamped(srcW: Int, srcH: Int): Framing {
        val s = scale.coerceIn(1f, 4f)
        val base = max(1f / srcW, 1f / srcH)
        val maxDx = max(0f, (srcW * base * s - 1f) / 2f)
        val maxDy = max(0f, (srcH * base * s - 1f) / 2f)
        return Framing(s, dx.coerceIn(-maxDx, maxDx), dy.coerceIn(-maxDy, maxDy))
    }
}

data class StickerStyle(
    val shape: StickerShape = StickerShape.ROUNDED,
    val filter: StickerFilter = StickerFilter.NONE,
    val outline: Boolean = true,
    val caption: String = "",
    val captionColor: Int = Color.WHITE,
)

/** Transformação de um quadro da animação (valores em fração do tamanho da figurinha). */
data class Fx(
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val sx: Float = 1f,
    val sy: Float = 1f,
)

object StickerRenderer {

    const val SIZE = 512
    private const val OUTLINE_MARGIN = 18f

    /** Lê a foto já reduzida (lado maior <= maxSide), respeitando a orientação. */
    fun loadBitmap(context: Context, uri: Uri, maxSide: Int = 1280): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val big = max(info.size.width, info.size.height)
            if (big > maxSide) {
                val f = maxSide.toFloat() / big
                decoder.setTargetSize(
                    (info.size.width * f).roundToInt().coerceAtLeast(1),
                    (info.size.height * f).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    /** Desenha a figurinha final (512x512, fundo transparente). */
    fun renderStatic(src: Bitmap, framing: Framing, style: StickerStyle): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val m = if (style.outline) OUTLINE_MARGIN else 0f
        val inner = RectF(m, m, SIZE - m, SIZE - m)
        val path = shapePath(style.shape, inner)

        if (style.outline) {
            val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                this.style = Paint.Style.FILL_AND_STROKE
                strokeWidth = m * 1.8f
                strokeJoin = Paint.Join.ROUND
            }
            c.drawPath(path, outline)
        }

        // Foto dentro da forma, com borda suave (máscara DST_IN)
        val layer = c.saveLayer(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), null)
        drawCover(c, src, inner, framing, style.filter)
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            color = Color.BLACK
        }
        c.drawPath(path, mask)
        c.restoreToCount(layer)

        drawCaption(c, style.caption, style.captionColor, m)
        return out
    }

    private fun drawCover(c: Canvas, src: Bitmap, box: RectF, f: Framing, filter: StickerFilter) {
        val base = max(box.width() / src.width, box.height() / src.height)
        val s = base * f.scale
        val w = src.width * s
        val h = src.height * s
        val cx = box.centerX() + f.dx * box.width()
        val cy = box.centerY() + f.dy * box.height()
        val dst = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = filter.colorFilter()
        }
        c.drawBitmap(src, null, dst, paint)
    }

    private fun drawCaption(c: Canvas, text: String, color: Int, bottomMargin: Float) {
        if (text.isBlank()) return
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        var size = 84f
        fill.textSize = size
        val maxW = SIZE - 56f
        while (fill.measureText(text) > maxW && size > 28f) {
            size -= 4f
            fill.textSize = size
        }
        val stroke = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.18f
            strokeJoin = Paint.Join.ROUND
            this.color = Color.BLACK
        }
        val y = SIZE - bottomMargin - 26f
        c.drawText(text, SIZE / 2f, y, stroke)
        c.drawText(text, SIZE / 2f, y, fill)
    }

    private fun shapePath(shape: StickerShape, r: RectF): Path {
        val p = Path()
        when (shape) {
            StickerShape.ROUNDED -> p.addRoundRect(r, r.width() * 0.22f, r.width() * 0.22f, Path.Direction.CW)
            StickerShape.CIRCLE -> p.addOval(r, Path.Direction.CW)
            StickerShape.SQUARE -> p.addRect(r, Path.Direction.CW)
            StickerShape.HEART -> {
                val w = r.width()
                val h = r.height()
                val x = r.left
                val y = r.top
                p.moveTo(x + w * 0.5f, y + h * 0.95f)
                p.cubicTo(x + w * 0.05f, y + h * 0.62f, x - w * 0.02f, y + h * 0.25f, x + w * 0.25f, y + h * 0.12f)
                p.cubicTo(x + w * 0.40f, y + h * 0.05f, x + w * 0.50f, y + h * 0.15f, x + w * 0.50f, y + h * 0.22f)
                p.cubicTo(x + w * 0.50f, y + h * 0.15f, x + w * 0.60f, y + h * 0.05f, x + w * 0.75f, y + h * 0.12f)
                p.cubicTo(x + w * 1.02f, y + h * 0.25f, x + w * 0.95f, y + h * 0.62f, x + w * 0.50f, y + h * 0.95f)
                p.close()
            }
        }
        return p
    }

    // ---------- Animação a partir de uma foto ----------

    /** Escala base: deixa folga pra o movimento não cortar nas bordas. */
    fun baseScale(effect: AnimEffect): Float = if (effect == AnimEffect.SPIN) 0.70f else 0.88f

    /** Transformação no ponto [p] (0..1) do ciclo. Usada no preview e na geração dos quadros. */
    fun effectAt(effect: AnimEffect, p: Float): Fx {
        val tau = (2.0 * PI).toFloat()
        return when (effect) {
            AnimEffect.PULSE -> Fx(scale = 1f + 0.07f * sin(tau * p))
            AnimEffect.WIGGLE -> Fx(rotation = 9f * sin(tau * p))
            AnimEffect.BOUNCE -> {
                val b = abs(sin(PI.toFloat() * p))
                Fx(ty = -0.08f * b, sx = 1f + 0.04f * (1f - b), sy = 1f - 0.06f * (1f - b))
            }
            AnimEffect.SPIN -> Fx(rotation = 360f * p)
            AnimEffect.SHAKE -> Fx(tx = 0.03f * sin(tau * p * 3f), rotation = 3f * sin(tau * p * 3f))
        }
    }

    fun renderEffectFrames(base: Bitmap, effect: AnimEffect, count: Int): List<Bitmap> {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val bs = baseScale(effect)
        return List(count) { i ->
            val fx = effectAt(effect, i.toFloat() / count)
            val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.translate(SIZE / 2f + fx.tx * SIZE, SIZE / 2f + fx.ty * SIZE)
            c.rotate(fx.rotation)
            c.scale(bs * fx.scale * fx.sx, bs * fx.scale * fx.sy)
            c.drawBitmap(base, -SIZE / 2f, -SIZE / 2f, paint)
            bmp
        }
    }
}

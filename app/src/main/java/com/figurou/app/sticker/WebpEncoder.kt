package com.figurou.app.sticker

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream

/**
 * Gera os arquivos WebP no formato que o WhatsApp exige.
 *
 * O Android só sabe gravar WebP de um quadro. Pra animar, pegamos os dados de
 * cada quadro (chunks ALPH + VP8) e montamos nós mesmos o contêiner WebP animado
 * (VP8X + ANIM + um ANMF por quadro).
 */
object WebpEncoder {

    private const val MAX_STATIC = 100 * 1024
    private const val MAX_ANIMATED = 500 * 1024

    @Suppress("DEPRECATION")
    private fun compress(bmp: Bitmap, quality: Int): ByteArray {
        val bos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        bmp.compress(format, quality, bos)
        return bos.toByteArray()
    }

    /** Figurinha estática: 512x512, no máximo 100 KB. */
    fun encodeStatic(bmp: Bitmap): ByteArray {
        var q = 92
        while (q >= 20) {
            val bytes = compress(bmp, q)
            if (bytes.size <= MAX_STATIC - 2 * 1024) return bytes
            q -= 8
        }
        error("Não consegui deixar a figurinha abaixo de 100 KB")
    }

    /** Figurinha animada: 512x512, no máximo 500 KB, até 10 s. */
    fun encodeAnimated(frames: List<Bitmap>, frameMs: Int): ByteArray {
        require(frames.size >= 2) { "A animação precisa de pelo menos 2 quadros" }
        var list = frames
        var ms = frameMs
        val limit = MAX_ANIMATED - 12 * 1024
        while (true) {
            for (q in intArrayOf(80, 66, 54, 44, 34, 26)) {
                // estimativa rápida com 3 quadros antes de comprimir tudo
                val sample = listOf(list.first(), list[list.size / 2], list.last())
                val estimate = sample.sumOf { frameChunks(compress(it, q)).size + 32 } / 3.0 * list.size
                if (estimate > limit * 1.25) continue
                val chunks = list.map { frameChunks(compress(it, q)) }
                val total = chunks.sumOf { it.size + 32 } + 100
                if (total <= limit) return mux(chunks, ms, StickerRenderer.SIZE, StickerRenderer.SIZE)
            }
            if (list.size <= 8 || ms >= 250) break
            list = list.filterIndexed { i, _ -> i % 2 == 0 }
            ms *= 2
        }
        throw IllegalStateException(
            "A figurinha ficou pesada demais. Tente uma duração menor ou um trecho com menos movimento."
        )
    }

    // ---------- contêiner WebP ----------

    /** Extrai só os chunks de imagem (ALPH, VP8, VP8L) de um WebP de um quadro. */
    private fun frameChunks(webp: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = 12 // pula "RIFF" + tamanho + "WEBP"
        while (pos + 8 <= webp.size) {
            val tag = String(webp, pos, 4, Charsets.US_ASCII)
            val size = readLE32(webp, pos + 4)
            if (size < 0 || pos + 8 + size > webp.size) break
            if (tag == "ALPH" || tag == "VP8 " || tag == "VP8L") {
                out.write(webp, pos, 8 + size)
                if (size % 2 == 1) out.write(0)
            }
            pos += 8 + size + (size and 1)
        }
        return out.toByteArray()
    }

    private fun mux(frames: List<ByteArray>, frameMs: Int, w: Int, h: Int): ByteArray {
        val body = ByteArrayOutputStream()

        // VP8X: flags (alpha + animação) e tamanho da tela
        val vp8x = ByteArray(10)
        vp8x[0] = 0x12
        put24(vp8x, 4, w - 1)
        put24(vp8x, 7, h - 1)
        writeChunk(body, "VP8X", vp8x)

        // ANIM: cor de fundo (0) + repetições (0 = infinito)
        writeChunk(body, "ANIM", ByteArray(6))

        for (fc in frames) {
            val payload = ByteArray(16 + fc.size)
            // X e Y = 0 (bytes 0..5)
            put24(payload, 6, w - 1)
            put24(payload, 9, h - 1)
            put24(payload, 12, frameMs)
            payload[15] = 0x02 // sem blend: o quadro substitui o anterior
            System.arraycopy(fc, 0, payload, 16, fc.size)
            writeChunk(body, "ANMF", payload)
        }

        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeLE32(out, body.size() + 4)
        out.write("WEBP".toByteArray(Charsets.US_ASCII))
        body.writeTo(out)
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, tag: String, payload: ByteArray) {
        out.write(tag.toByteArray(Charsets.US_ASCII))
        writeLE32(out, payload.size)
        out.write(payload)
        if (payload.size % 2 == 1) out.write(0)
    }

    private fun writeLE32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
    }

    private fun put24(a: ByteArray, off: Int, v: Int) {
        a[off] = (v and 0xFF).toByte()
        a[off + 1] = ((v shr 8) and 0xFF).toByte()
        a[off + 2] = ((v shr 16) and 0xFF).toByte()
    }

    private fun readLE32(a: ByteArray, off: Int): Int =
        (a[off].toInt() and 0xFF) or
            ((a[off + 1].toInt() and 0xFF) shl 8) or
            ((a[off + 2].toInt() and 0xFF) shl 16) or
            ((a[off + 3].toInt() and 0xFF) shl 24)
}

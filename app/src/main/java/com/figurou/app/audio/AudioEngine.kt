package com.figurou.app.audio

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.figurou.app.util.FileNames
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Erro com mensagem já pronta pra mostrar ao usuário. */
class AudioToolException(message: String) : Exception(message)

enum class OutFormat(val label: String, val ext: String, val mime: String) {
    M4A("M4A (AAC)", "m4a", "audio/mp4"),
    WAV("WAV", "wav", "audio/x-wav"),
}

/** Áudio carregado: nome, duração e a "forma de onda" (picos normalizados de 0 a 1). */
class AudioSource(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val peaks: FloatArray,
)

class ExportOptions(
    val fileName: String,
    val startMs: Long,
    val endMs: Long,
    val fadeInMs: Long,
    val fadeOutMs: Long,
    val format: OutFormat,
    val bitrateKbps: Int,
)

object AudioEngine {

    const val BUCKETS = 220

    /**
     * Ganho (0..1) num ponto do trecho. [relMs] é a posição dentro do trecho cortado.
     * Usado igualmente na prévia, no desenho da onda e na exportação.
     */
    fun gain(relMs: Double, totalMs: Double, fadeInMs: Double, fadeOutMs: Double): Float {
        var g = 1.0
        if (fadeInMs > 0.0 && relMs < fadeInMs) g *= curve(relMs / fadeInMs)
        val left = totalMs - relMs
        if (fadeOutMs > 0.0 && left < fadeOutMs) g *= curve(left / fadeOutMs)
        return g.toFloat()
    }

    /** Curva suave (smoothstep): começa e termina devagar, soa mais natural que uma reta. */
    private fun curve(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    fun displayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) return n
                }
            }
        } catch (_: Exception) {
            // cai no nome padrão
        }
        return "audio"
    }

    /** Lê o arquivo, descobre a duração e calcula a forma de onda. */
    fun load(context: Context, uri: Uri, cancelled: () -> Boolean = { false }): AudioSource {
        val durationMs = readDurationMs(context, uri)
        if (durationMs <= 0L) throw AudioToolException("Não consegui ler a duração desse arquivo.")

        val dec = PcmDecoder(context, uri)
        try {
            val peaks = FloatArray(BUCKETS)
            val totalFrames = (durationMs / 1000.0 * dec.sampleRate).toLong().coerceAtLeast(1L)
            dec.decode(0L, Long.MAX_VALUE, cancelled) { pcm, frames, first ->
                val ch = dec.channels
                for (i in 0 until frames) {
                    val b = (((first + i) * BUCKETS) / totalFrames).toInt().coerceIn(0, BUCKETS - 1)
                    var m = 0
                    for (c in 0 until ch) {
                        val v = abs(pcm[i * ch + c].toInt())
                        if (v > m) m = v
                    }
                    val f = m / 32768f
                    if (f > peaks[b]) peaks[b] = f
                }
                true
            }
            var max = 0f
            for (p in peaks) if (p > max) max = p
            if (max <= 0f) throw AudioToolException("Esse arquivo parece não ter som.")
            // raiz quadrada: deixa as partes baixas visíveis no desenho
            for (i in peaks.indices) peaks[i] = sqrt(peaks[i] / max)
            return AudioSource(uri, displayName(context, uri), durationMs, peaks)
        } finally {
            dec.close()
        }
    }

    private fun readDurationMs(context: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    /** Corta, aplica os fades e salva em Música/Audiou. Devolve o endereço do arquivo salvo. */
    fun export(
        context: Context,
        source: AudioSource,
        o: ExportOptions,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): Uri {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw AudioToolException("É necessário Android 10 ou superior pra salvar o áudio.")
        }
        if (o.endMs - o.startMs < 200L) throw AudioToolException("O trecho escolhido é curto demais.")

        // Nome escolhido pelo usuário; se vier vazio, cai no nome do arquivo original.
        val base = FileNames.sanitize(o.fileName)
            .ifBlank { FileNames.sanitize(source.name.substringBeforeLast('.')) }
            .ifBlank { "audio" }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$base.${o.format.ext}")
            put(MediaStore.Audio.Media.MIME_TYPE, o.format.mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Audiou")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val out = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw AudioToolException("Não consegui criar o arquivo na pasta Música.")

        try {
            val pfd = context.contentResolver.openFileDescriptor(out, "rw")
                ?: throw AudioToolException("Não consegui abrir o arquivo de destino.")
            pfd.use { render(context, source.uri, o, it.fileDescriptor, onProgress, cancelled) }
            val ready = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            context.contentResolver.update(out, ready, null, null)
            return out
        } catch (e: Exception) {
            context.contentResolver.delete(out, null, null)
            throw e
        }
    }

    private fun render(
        context: Context,
        uri: Uri,
        o: ExportOptions,
        fd: FileDescriptor,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ) {
        val dec = PcmDecoder(context, uri)
        var sink: PcmSink? = null
        try {
            val totalMs = (o.endMs - o.startMs).toDouble()
            var startFrame = 0L
            var endFrame = 0L
            var outCh = 1
            var chunk = ByteArray(0)

            dec.decode(o.startMs * 1000L, o.endMs * 1000L, cancelled) { pcm, frames, first ->
                val rate = dec.sampleRate
                val ch = dec.channels
                if (sink == null) {
                    outCh = if (ch >= 2) 2 else 1
                    startFrame = (o.startMs * rate / 1000.0).roundToLong()
                    endFrame = (o.endMs * rate / 1000.0).roundToLong()
                    sink = when (o.format) {
                        OutFormat.M4A -> AacSink(fd, rate, outCh, o.bitrateKbps * 1000)
                        OutFormat.WAV -> WavSink(fd, rate, outCh)
                    }
                }
                val needed = frames * outCh * 2
                if (chunk.size < needed) chunk = ByteArray(needed)

                var n = 0
                var keepGoing = true
                for (i in 0 until frames) {
                    val abs = first + i
                    if (abs < startFrame) continue
                    if (abs >= endFrame) {
                        keepGoing = false
                        break
                    }
                    val g = gain((abs - startFrame) * 1000.0 / rate, totalMs, o.fadeInMs.toDouble(), o.fadeOutMs.toDouble())
                    for (c in 0 until outCh) {
                        val s = (pcm[i * ch + c] * g).toInt().coerceIn(-32768, 32767)
                        chunk[n++] = s.toByte()
                        chunk[n++] = (s shr 8).toByte()
                    }
                }
                if (n > 0) sink!!.write(chunk, n)
                val done = ((first + frames - startFrame).toFloat() / (endFrame - startFrame).coerceAtLeast(1L)).coerceIn(0f, 1f)
                onProgress(done)
                keepGoing
            }

            val s = sink ?: throw AudioToolException("Não encontrei áudio nesse trecho.")
            s.finish()
            sink = null
            onProgress(1f)
        } finally {
            sink?.abort()
            dec.close()
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Decodificação: arquivo -> PCM de 16 bits
// ---------------------------------------------------------------------------------------------

private class PcmDecoder(context: Context, uri: Uri) {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private var floatPcm = false

    var sampleRate: Int
    var channels: Int

    init {
        try {
            extractor.setDataSource(context, uri, null)
        } catch (e: Exception) {
            extractor.release()
            throw AudioToolException("Não consegui abrir esse arquivo.")
        }
        var idx = -1
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                idx = i
                break
            }
        }
        if (idx < 0) {
            extractor.release()
            throw AudioToolException("Esse arquivo não tem faixa de áudio.")
        }
        val fmt = extractor.getTrackFormat(idx)
        sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        extractor.selectTrack(idx)
        try {
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(fmt, null, null, 0)
            codec.start()
        } catch (e: Exception) {
            extractor.release()
            throw AudioToolException("O Android não consegue decodificar o áudio desse arquivo.")
        }
    }

    /**
     * Decodifica de [startUs] até [endUs] e entrega blocos de PCM intercalado (16 bits).
     * [onBlock] recebe (amostras, quantidade de quadros, índice absoluto do primeiro quadro)
     * e devolve false pra parar.
     */
    fun decode(
        startUs: Long,
        endUs: Long,
        cancelled: () -> Boolean,
        onBlock: (ShortArray, Int, Long) -> Boolean,
    ) {
        if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var block = ShortArray(0)

        while (!outputDone) {
            if (cancelled()) throw CancellationException()

            if (!inputDone) {
                val ii = codec.dequeueInputBuffer(5_000)
                if (ii >= 0) {
                    val buf = codec.getInputBuffer(ii)!!
                    val size = extractor.readSampleData(buf, 0)
                    val t = extractor.sampleTime
                    if (size < 0 || t < 0L || t > endUs) {
                        codec.queueInputBuffer(ii, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(ii, 0, size, t, 0)
                        extractor.advance()
                    }
                }
            }

            val oi = codec.dequeueOutputBuffer(info, 5_000)
            when {
                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = codec.outputFormat
                    sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = Build.VERSION.SDK_INT >= 24 &&
                        f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                }

                oi >= 0 -> {
                    if (info.size > 0) {
                        val out = codec.getOutputBuffer(oi)!!
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        out.order(ByteOrder.nativeOrder())
                        val bytesPer = if (floatPcm) 4 else 2
                        val samples = info.size / bytesPer
                        val frames = samples / channels
                        if (block.size < samples) block = ShortArray(samples)
                        if (floatPcm) {
                            val fb = out.asFloatBuffer()
                            for (i in 0 until samples) {
                                block[i] = (fb.get(i) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                            }
                        } else {
                            out.asShortBuffer().get(block, 0, samples)
                        }
                        val first = (info.presentationTimeUs * sampleRate / 1_000_000.0).roundToLong()
                        if (!onBlock(block, frames, first)) outputDone = true
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
    }

    fun close() {
        try {
            codec.stop()
        } catch (_: Exception) {
        }
        try {
            codec.release()
        } catch (_: Exception) {
        }
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Saída: PCM -> arquivo
// ---------------------------------------------------------------------------------------------

private interface PcmSink {
    fun write(data: ByteArray, len: Int)
    fun finish()
    fun abort()
}

/** WAV sem compressão: cabeçalho de 44 bytes + PCM 16 bits. O cabeçalho final é gravado no fim. */
private class WavSink(fd: FileDescriptor, private val rate: Int, private val ch: Int) : PcmSink {
    private val stream = FileOutputStream(fd)
    private var bytes = 0L

    init {
        stream.write(ByteArray(44))
    }

    override fun write(data: ByteArray, len: Int) {
        stream.write(data, 0, len)
        bytes += len
    }

    override fun finish() {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray(Charsets.US_ASCII))
        h.putInt((36L + bytes).toInt())
        h.put("WAVE".toByteArray(Charsets.US_ASCII))
        h.put("fmt ".toByteArray(Charsets.US_ASCII))
        h.putInt(16)
        h.putShort(1.toShort())
        h.putShort(ch.toShort())
        h.putInt(rate)
        h.putInt(rate * ch * 2)
        h.putShort((ch * 2).toShort())
        h.putShort(16.toShort())
        h.put("data".toByteArray(Charsets.US_ASCII))
        h.putInt(bytes.toInt())
        h.flip()
        val channel = stream.channel
        channel.position(0L)
        while (h.hasRemaining()) channel.write(h)
    }

    override fun abort() {
        // o arquivo incompleto é apagado por quem chamou
    }
}

/** M4A: codifica o PCM em AAC com MediaCodec e grava num MP4 com MediaMuxer. */
private class AacSink(
    fd: FileDescriptor,
    private val rate: Int,
    private val ch: Int,
    bitrate: Int,
) : PcmSink {
    private val codec: MediaCodec
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var started = false
    private var frames = 0L
    private var released = false

    init {
        if (rate > 48_000) throw AudioToolException("Taxa de amostragem não suportada ($rate Hz). Use o formato WAV.")
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, ch).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (e: Exception) {
            throw AudioToolException("O Android não conseguiu preparar o codificador M4A. Tente o formato WAV.")
        }
        muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    override fun write(data: ByteArray, len: Int) {
        val frameBytes = 2 * ch
        var off = 0
        while (off < len) {
            val idx = codec.dequeueInputBuffer(10_000)
            if (idx < 0) {
                drain(false)
                continue
            }
            val buf = codec.getInputBuffer(idx)!!
            buf.clear()
            val n = (minOf(buf.remaining(), len - off) / frameBytes) * frameBytes
            if (n <= 0) {
                codec.queueInputBuffer(idx, 0, 0, frames * 1_000_000L / rate, 0)
                continue
            }
            buf.put(data, off, n)
            codec.queueInputBuffer(idx, 0, n, frames * 1_000_000L / rate, 0)
            frames += n / frameBytes
            off += n
            drain(false)
        }
    }

    override fun finish() {
        var idx = codec.dequeueInputBuffer(10_000)
        while (idx < 0) {
            drain(false)
            idx = codec.dequeueInputBuffer(10_000)
        }
        codec.queueInputBuffer(idx, 0, 0, frames * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        if (started) muxer.stop()
        release()
    }

    override fun abort() {
        release()
    }

    private fun release() {
        if (released) return
        released = true
        try {
            codec.stop()
        } catch (_: Exception) {
        }
        try {
            codec.release()
        } catch (_: Exception) {
        }
        try {
            muxer.release()
        } catch (_: Exception) {
        }
    }

    /** Esvazia o que o codificador já produziu. Com [untilEos], espera o fim do fluxo. */
    private fun drain(untilEos: Boolean) {
        var waits = 0
        while (true) {
            val oi = codec.dequeueOutputBuffer(info, if (untilEos) 10_000 else 0)
            when {
                oi == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!untilEos) return
                    if (++waits > 500) throw AudioToolException("O codificador de áudio travou. Tente o formato WAV.")
                }

                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    started = true
                }

                oi >= 0 -> {
                    waits = 0
                    val buf = codec.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(track, buf, info)
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }
}

package com.figurou.app.sticker

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.nio.ByteBuffer

/**
 * Prepara um MP4 curto com vídeo e áudio para o usuário finalizar como Sound Sticker
 * no editor nativo do WhatsApp. O WhatsApp ainda não oferece uma API pública para
 * aplicativos de terceiros criarem diretamente esse formato de figurinha.
 */
object VideoWithAudioExporter {

    fun exportToGallery(
        context: Context,
        videoUri: Uri,
        audioUri: Uri?,
        startMs: Long,
        durationMs: Long,
    ): Uri {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "É necessário Android 10 ou superior para salvar o vídeo automaticamente."
        }
        require(startMs >= 0L && durationMs in 500L..10_000L) {
            "Escolha um trecho entre 0,5 e 10 segundos."
        }

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Figurou-${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Figurou")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val outputUri = context.contentResolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            values,
        ) ?: error("Não consegui criar o vídeo na galeria.")

        try {
            context.contentResolver.openFileDescriptor(outputUri, "rw")?.use { pfd ->
                remux(
                    context = context,
                    videoUri = videoUri,
                    audioUri = audioUri,
                    startUs = startMs * 1_000L,
                    durationUs = durationMs * 1_000L,
                    outputFd = pfd.fileDescriptor,
                )
            } ?: error("Não consegui abrir o arquivo de destino.")

            val ready = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            context.contentResolver.update(outputUri, ready, null, null)
            return outputUri
        } catch (e: Exception) {
            context.contentResolver.delete(outputUri, null, null)
            throw e
        }
    }

    private fun remux(
        context: Context,
        videoUri: Uri,
        audioUri: Uri?,
        startUs: Long,
        durationUs: Long,
        outputFd: java.io.FileDescriptor,
    ) {
        val videoExtractor = MediaExtractor()
        val separateAudioExtractor = if (audioUri == null) null else MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(context, videoUri, null)
            separateAudioExtractor?.setDataSource(context, audioUri!!, null)

            val videoTrack = findTrack(videoExtractor, "video/")
                ?: error("O arquivo selecionado não contém vídeo.")
            val audioExtractor = separateAudioExtractor ?: videoExtractor
            val audioTrack = findTrack(audioExtractor, "audio/")
                ?: error(
                    if (separateAudioExtractor == null) {
                        "Esse vídeo não tem áudio. Escolha um arquivo M4A/AAC."
                    } else {
                        "O arquivo escolhido não contém uma faixa de áudio."
                    }
                )

            val audioMime = audioExtractor.getTrackFormat(audioTrack)
                .getString(MediaFormat.KEY_MIME)
            require(audioMime == "audio/mp4a-latm") {
                "A faixa de áudio não é AAC compatível com MP4. Escolha um vídeo com áudio AAC ou um arquivo M4A/AAC."
            }

            val videoFormat = videoExtractor.getTrackFormat(videoTrack)
            val audioFormat = audioExtractor.getTrackFormat(audioTrack)
            muxer = MediaMuxer(outputFd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            // O MediaMuxer não copia a orientação sozinho: sem isso, vídeos gravados em pé saem deitados.
            val rotation = videoRotation(context, videoUri)
            if (rotation != 0) muxer.setOrientationHint(rotation)
            val outputVideoTrack = muxer.addTrack(videoFormat)
            val outputAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val copiedVideoSamples = copyTrack(
                extractor = videoExtractor,
                sourceTrack = videoTrack,
                muxer = muxer,
                outputTrack = outputVideoTrack,
                startUs = startUs,
                durationUs = durationUs,
                keepPreviousSyncFrame = true,
            )
            require(copiedVideoSamples > 0) { "Não encontrei quadros no trecho selecionado." }

            val audioStartUs = if (separateAudioExtractor == null) startUs else 0L
            val copiedAudioSamples = copyTrack(
                extractor = audioExtractor,
                sourceTrack = audioTrack,
                muxer = muxer,
                outputTrack = outputAudioTrack,
                startUs = audioStartUs,
                durationUs = durationUs,
                keepPreviousSyncFrame = false,
            )
            require(copiedAudioSamples > 0) {
                "Não encontrei áudio no trecho. Escolha outro trecho ou outro arquivo de áudio."
            }

            muxer.stop()
        } finally {
            try {
                muxer?.release()
            } catch (_: Exception) {
                // A exceção principal, se houver, deve ser preservada.
            }
            videoExtractor.release()
            separateAudioExtractor?.release()
        }
    }

    private fun videoRotation(context: Context, uri: Uri): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        } finally {
            retriever.release()
        }
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int? {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return index
        }
        return null
    }

    private fun copyTrack(
        extractor: MediaExtractor,
        sourceTrack: Int,
        muxer: MediaMuxer,
        outputTrack: Int,
        startUs: Long,
        durationUs: Long,
        keepPreviousSyncFrame: Boolean,
    ): Int {
        extractor.selectTrack(sourceTrack)
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        val maxInput = try {
            extractor.getTrackFormat(sourceTrack).getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } catch (_: Exception) {
            0
        }
        val buffer = ByteBuffer.allocate(maxOf(2 * 1024 * 1024, maxInput))
        val info = MediaCodec.BufferInfo()
        var firstPts = -1L
        val endUs = startUs + durationUs
        var copied = 0

        while (true) {
            if (extractor.sampleTrackIndex != sourceTrack) break
            val pts = extractor.sampleTime
            if (pts < 0L || pts >= endUs) break
            if (pts < startUs && !keepPreviousSyncFrame) {
                if (!extractor.advance()) break
                continue
            }
            if (firstPts < 0L) firstPts = pts

            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break

            info.set(
                0,
                size,
                (pts - firstPts).coerceAtLeast(0L),
                extractor.sampleFlags,
            )
            muxer.writeSampleData(outputTrack, buffer, info)
            copied++
            if (!extractor.advance()) break
        }

        extractor.unselectTrack(sourceTrack)
        return copied
    }
}

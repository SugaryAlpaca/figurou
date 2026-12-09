package com.figurou.app.download

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.figurou.app.util.FileNames
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/** Erro com mensagem já pronta pra mostrar ao usuário. */
class DownloadException(message: String) : Exception(message)

class VideoMeta(
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val durationSec: Int,
)

/** [maxHeight] = 0 significa "melhor qualidade". */
class DownloadChoice(
    val audioOnly: Boolean,
    val maxHeight: Int,
    val audioFormat: String,
)

class SavedFile(val uri: Uri, val audio: Boolean, val mime: String, val folder: String)

/**
 * Baixa vídeos do YouTube, TikTok e Instagram usando o yt-dlp embutido no app
 * (biblioteca youtubedl-android) e o ffmpeg pra juntar vídeo e áudio.
 */
object Downloader {

    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    private val HOSTS = listOf(
        "youtube.com", "youtu.be",
        "tiktok.com",
        "instagram.com", "instagr.am",
    )

    private var ready = false

    /** Pega o primeiro link do texto colado (o botão "compartilhar" costuma trazer texto junto). */
    fun extractUrl(text: String): String? {
        val t = text.trim()
        URL_REGEX.find(t)?.let { return it.value.trimEnd(',', '.', ')', ']', '"', '\'') }
        return if (t.contains('.') && !t.contains(' ')) "https://$t" else null
    }

    fun isSupported(url: String): Boolean {
        val host = try {
            Uri.parse(url).host?.lowercase()
        } catch (_: Exception) {
            null
        } ?: return false
        return HOSTS.any { host == it || host.endsWith(".$it") }
    }

    /** Liga o yt-dlp e o ffmpeg. Na primeira vez também tenta atualizar o yt-dlp (os sites mudam o tempo todo). */
    @Synchronized
    fun ensureReady(app: Application) {
        if (ready) return
        try {
            YoutubeDL.getInstance().init(app)
            FFmpeg.getInstance().init(app)
        } catch (e: Exception) {
            throw DownloadException("Não consegui preparar o motor de download neste aparelho.")
        }
        ready = true
        try {
            YoutubeDL.getInstance().updateYoutubeDL(app)
        } catch (_: Exception) {
            // sem internet ou sem atualização: segue com a versão que veio no app
        }
    }

    /** Atualiza o yt-dlp quando o usuário pede. Devolve um texto pra mostrar. */
    fun updateEngine(app: Application): String {
        ensureReady(app)
        return try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(app)
            if (status == null) "Já está na versão mais recente." else "Motor atualizado ($status)."
        } catch (e: Exception) {
            throw DownloadException("Não consegui atualizar. Confira a internet e tente de novo.")
        }
    }

    fun fetchInfo(app: Application, url: String): VideoMeta {
        ensureReady(app)
        try {
            val req = YoutubeDLRequest(url)
            req.addOption("--no-playlist")
            val info = YoutubeDL.getInstance().getInfo(req)
            return VideoMeta(
                title = info.title ?: "video",
                uploader = info.uploader ?: "",
                thumbnail = info.thumbnail,
                durationSec = info.duration.toInt(),
            )
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    fun cancel(processId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Exception) {
        }
    }

    /** Baixa, e guarda o arquivo final em Filmes/Baixou (vídeo) ou Música/Baixou (áudio). */
    fun download(
        app: Application,
        url: String,
        choice: DownloadChoice,
        fileName: String,
        processId: String,
        onProgress: (percent: Float, etaSec: Long) -> Unit,
    ): SavedFile {
        ensureReady(app)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw DownloadException("É necessário Android 10 ou superior pra salvar o arquivo.")
        }

        val dir = File(app.cacheDir, "dl/$processId")
        dir.deleteRecursively()
        dir.mkdirs()
        try {
            val req = YoutubeDLRequest(url)
            req.addOption("--no-playlist")
            req.addOption("--no-mtime")
            req.addOption("-o", File(dir, "out.%(ext)s").absolutePath)
            if (choice.audioOnly) {
                req.addOption("-f", "ba/b")
                req.addOption("-x")
                req.addOption("--audio-format", choice.audioFormat)
                req.addOption("--audio-quality", "0")
            } else {
                // Prefere H.264 + AAC (toca em qualquer celular); cai pra outros formatos se não houver.
                val h = if (choice.maxHeight > 0) "[height<=${choice.maxHeight}]" else ""
                req.addOption("-f", "bv*[vcodec^=avc1]$h+ba[ext=m4a]/b[ext=mp4]$h/bv*$h+ba/b$h")
                req.addOption("--merge-output-format", "mp4")
            }

            try {
                YoutubeDL.getInstance().execute(req, processId) { progress, eta, _ ->
                    onProgress(progress, eta)
                }
            } catch (e: Exception) {
                throw friendly(e)
            }

            val file = dir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.contains(".temp") }
                ?.maxByOrNull { it.length() }
                ?: throw DownloadException("O download terminou, mas não achei o arquivo.")

            return saveToGallery(app, file, choice.audioOnly, fileName)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun saveToGallery(app: Application, file: File, audio: Boolean, name: String): SavedFile {
        val ext = file.extension.lowercase().ifBlank { if (audio) "m4a" else "mp4" }
        val base = FileNames.sanitize(name).ifBlank { if (audio) "audio" else "video" }
        val mime = mimeFor(ext, audio)
        val collection = if (audio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val folder = if (audio) "Music/Baixou" else "Movies/Baixou"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.$ext")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = app.contentResolver
        val out = resolver.insert(collection, values)
            ?: throw DownloadException("Não consegui criar o arquivo na galeria.")
        try {
            val stream = resolver.openOutputStream(out)
                ?: throw DownloadException("Não consegui abrir o arquivo de destino.")
            stream.use { os -> file.inputStream().use { it.copyTo(os) } }
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(out, ready, null, null)
            return SavedFile(out, audio, mime, if (audio) "Música/Baixou" else "Filmes/Baixou")
        } catch (e: Exception) {
            resolver.delete(out, null, null)
            throw e
        }
    }

    private fun mimeFor(ext: String, audio: Boolean): String = when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> if (audio) "audio/webm" else "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "aac" -> "audio/aac"
        "wav" -> "audio/x-wav"
        else -> if (audio) "audio/mpeg" else "video/mp4"
    }

    /** Traduz as mensagens (em inglês) do yt-dlp pra algo que o usuário entenda. */
    fun friendly(e: Exception): DownloadException {
        if (e is DownloadException) return e
        val m = (e.message ?: "").lowercase()
        val text = when {
            "login" in m || "sign in" in m || "cookies" in m || "rate-limit" in m ->
                "Esse vídeo exige login (muito comum no Instagram e em vídeos com restrição de idade). Não dá pra baixar sem entrar na conta."
            "private" in m -> "Esse vídeo é privado."
            "not available" in m || "unavailable" in m || "removed" in m || "does not exist" in m ->
                "Esse vídeo não está disponível."
            "unsupported url" in m -> "Esse link não é de um vídeo."
            "unable to resolve host" in m || "network" in m || "timed out" in m || "connection" in m ->
                "Sem conexão com a internet."
            "403" in m || "429" in m ->
                "O site recusou o download. Tente de novo mais tarde ou use \"Atualizar motor\"."
            else ->
                "Não consegui baixar esse vídeo. O site pode ter mudado: toque em \"Atualizar motor\" e tente de novo."
        }
        return DownloadException(text)
    }
}

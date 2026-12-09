package com.figurou.app.download

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.figurou.app.util.FileNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Estado da aba Baixou. Vive no ViewModel e usa o escopo dele, então o download
 * continua mesmo se você trocar de aba.
 */
class DownloadState(
    private val app: Application,
    private val scope: CoroutineScope,
) {
    var link by mutableStateOf("")
    var info by mutableStateOf<VideoMeta?>(null)
    var audioOnly by mutableStateOf(false)

    /** 0 = melhor qualidade. */
    var quality by mutableIntStateOf(720)
    var audioFormat by mutableStateOf("m4a")

    /** Nome com que o arquivo será salvo (sem a extensão). */
    var fileName by mutableStateOf("")

    /** Texto do que está acontecendo (buscando, atualizando...), ou null. */
    var working by mutableStateOf<String?>(null)
    var downloading by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var etaSec by mutableLongStateOf(-1L)
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var saved by mutableStateOf<SavedFile?>(null)

    val busy: Boolean get() = working != null || downloading

    private var job: Job? = null
    private var processId = ""
    private var resolvedUrl = ""

    fun onLinkChange(text: String) {
        link = text
        // trocou o link: a informação antiga não vale mais
        if (info != null) info = null
    }

    /** Valida o link e busca título, miniatura e duração. */
    fun fetch() {
        if (busy) return
        val url = Downloader.extractUrl(link)
        if (url == null || !Downloader.isSupported(url)) {
            error = "Cole um link do YouTube, TikTok ou Instagram."
            return
        }
        resolvedUrl = url
        link = url
        info = null
        working = "Buscando o vídeo…"
        job = scope.launch {
            try {
                val meta = withContext(Dispatchers.IO) { Downloader.fetchInfo(app, url) }
                info = meta
                fileName = FileNames.sanitize(meta.title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = Downloader.friendly(e).message
            } finally {
                working = null
            }
        }
    }

    fun startDownload() {
        if (busy || info == null) return
        val url = resolvedUrl
        val choice = DownloadChoice(audioOnly, quality, audioFormat)
        val name = fileName
        val pid = "dl-${System.currentTimeMillis()}"
        processId = pid
        progress = 0f
        etaSec = -1L
        downloading = true
        job = scope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    Downloader.download(app, url, choice, name, pid) { percent, eta ->
                        progress = (percent / 100f).coerceIn(0f, 1f)
                        etaSec = eta
                    }
                }
                saved = out
            } catch (e: CancellationException) {
                // cancelado pelo usuário
            } catch (e: Exception) {
                error = Downloader.friendly(e).message
            } finally {
                downloading = false
            }
        }
    }

    fun cancelDownload() {
        Downloader.cancel(processId)
        job?.cancel()
    }

    fun updateEngine() {
        if (busy) return
        working = "Atualizando o motor de download…"
        job = scope.launch {
            try {
                message = withContext(Dispatchers.IO) { Downloader.updateEngine(app) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = Downloader.friendly(e).message
            } finally {
                working = null
            }
        }
    }
}

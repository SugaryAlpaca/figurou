package com.figurou.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.figurou.app.audio.AudioToolState
import com.figurou.app.download.DownloadState
import com.figurou.app.data.StickerPack
import com.figurou.app.data.StickerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Mode { PHOTO_STATIC, PHOTO_ANIMATED, VIDEO_ANIMATED }

sealed interface Screen {
    data object Home : Screen
    data object Audio : Screen
    data object Download : Screen
    data class Create(val mode: Mode, val packId: String? = null) : Screen
    data class Pack(val id: String) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = StickerRepository(app)

    private val _packs = MutableStateFlow<List<StickerPack>>(emptyList())
    val packs: StateFlow<List<StickerPack>> = _packs

    var screen by mutableStateOf<Screen>(Screen.Home)

    /** Estado do editor de áudio (aba Audiou). */
    val audio = AudioToolState()

    /** Estado da aba Baixou. Usa o escopo do ViewModel: o download não para ao trocar de aba. */
    val download = DownloadState(app, viewModelScope)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) { _packs.value = repo.listPacks() }
    }

    fun fileOf(packId: String, name: String): File? = repo.fileOf(packId, name)

    /** Salva a figurinha (criando o pacote se [packId] for nulo) e devolve o id do pacote. */
    suspend fun saveSticker(
        packId: String?,
        newName: String,
        animated: Boolean,
        bytes: ByteArray,
        preview: Bitmap,
        emojis: List<String>,
    ): String = withContext(Dispatchers.IO) {
        val id = packId ?: repo.createPack(newName, animated).id
        repo.addSticker(id, bytes, preview, emojis)
        _packs.value = repo.listPacks()
        id
    }

    fun removeSticker(packId: String, file: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.removeSticker(packId, file)
            _packs.value = repo.listPacks()
        }
    }

    fun deletePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deletePack(packId)
            _packs.value = repo.listPacks()
        }
    }
}

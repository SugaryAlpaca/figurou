package com.figurou.app.audio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.figurou.app.util.FileNames

/**
 * Estado do editor de áudio. Fica no ViewModel pra não perder o arquivo carregado
 * quando você troca de aba.
 */
class AudioToolState {
    var source by mutableStateOf<AudioSource?>(null)
    var startMs by mutableFloatStateOf(0f)
    var endMs by mutableFloatStateOf(0f)
    var fadeInMs by mutableFloatStateOf(0f)
    var fadeOutMs by mutableFloatStateOf(0f)
    var format by mutableStateOf(OutFormat.M4A)
    var bitrate by mutableIntStateOf(192)

    /** Nome com que o áudio será salvo (sem a extensão). */
    var fileName by mutableStateOf("")

    /** Verdadeiro enquanto lê ou salva: a barra de abas fica travada pra não cancelar sem querer. */
    var busy by mutableStateOf(false)

    fun load(s: AudioSource) {
        source = s
        startMs = 0f
        endMs = s.durationMs.toFloat()
        fadeInMs = 0f
        fadeOutMs = 0f
        fileName = FileNames.sanitize(s.name.substringBeforeLast('.'))
    }
}

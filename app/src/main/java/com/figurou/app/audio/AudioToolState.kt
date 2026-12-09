package com.figurou.app.audio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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

    fun load(s: AudioSource) {
        source = s
        startMs = 0f
        endMs = s.durationMs.toFloat()
        fadeInMs = 0f
        fadeOutMs = 0f
    }
}

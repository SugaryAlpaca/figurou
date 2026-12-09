package com.figurou.app.ui

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurou.app.audio.AudioEngine
import com.figurou.app.audio.AudioToolException
import com.figurou.app.audio.AudioToolState
import com.figurou.app.audio.ExportOptions
import com.figurou.app.audio.OutFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MAX_FADE_MS = 10_000f

private val BITRATES = listOf(128, 192, 256)

private class PreviewHolder {
    var mp: MediaPlayer? = null

    fun release() {
        try {
            mp?.release()
        } catch (_: Exception) {
        }
        mp = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioScreen(st: AudioToolState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var previewing by remember { mutableStateOf(false) }
    var playheadMs by remember { mutableFloatStateOf(-1f) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var askName by remember { mutableStateOf(false) }
    val preview = remember { PreviewHolder() }

    DisposableEffect(Unit) { onDispose { preview.release() } }

    // Enquanto lê ou salva, trava a barra de abas e o botão voltar pra não cancelar sem querer.
    LaunchedEffect(loading, exporting) { st.busy = loading || exporting }
    DisposableEffect(Unit) { onDispose { st.busy = false } }
    BackHandler(enabled = loading || exporting) { }

    fun friendly(e: Exception): String =
        if (e is AudioToolException) e.message ?: "Algo deu errado."
        else "Não consegui ler esse arquivo. Tente outro vídeo ou áudio."

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            previewing = false
            scope.launch {
                loading = true
                try {
                    val s = withContext(Dispatchers.IO) { AudioEngine.load(ctx, uri) { !isActive } }
                    st.load(s)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = friendly(e)
                } finally {
                    loading = false
                }
            }
        }
    }
    fun pickFile() = picker.launch(arrayOf("video/*", "audio/*"))

    // ---- prévia: toca só o trecho escolhido, com os fades aplicados no volume ----
    LaunchedEffect(previewing) {
        if (!previewing) return@LaunchedEffect
        val src = st.source ?: run { previewing = false; return@LaunchedEffect }
        try {
            val mp = withContext(Dispatchers.IO) {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(ctx, src.uri)
                    prepare()
                }
            }
            preview.mp = mp
            mp.setVolume(0f, 0f)
            mp.seekTo(st.startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
            mp.start()
            while (isActive) {
                val pos = mp.currentPosition.toFloat()
                if (pos >= st.endMs || !mp.isPlaying) break
                if (pos >= st.startMs - 100f) {
                    val total = st.endMs - st.startMs
                    val maxFade = minOf(MAX_FADE_MS, total / 2f)
                    val g = AudioEngine.gain(
                        (pos - st.startMs).toDouble(),
                        total.toDouble(),
                        st.fadeInMs.coerceAtMost(maxFade).toDouble(),
                        st.fadeOutMs.coerceAtMost(maxFade).toDouble(),
                    )
                    mp.setVolume(g, g)
                    playheadMs = pos
                }
                delay(30)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Não consegui tocar a prévia."
        } finally {
            preview.release()
            previewing = false
            playheadMs = -1f
        }
    }

    fun startExport() {
        val s = st.source ?: return
        val dur = s.durationMs.toFloat()
        val start = st.startMs.coerceIn(0f, dur)
        val end = st.endMs.coerceIn(start, dur)
        val maxFade = minOf(MAX_FADE_MS, (end - start) / 2f)
        val opts = ExportOptions(
            fileName = st.fileName,
            startMs = start.toLong(),
            endMs = end.toLong(),
            fadeInMs = st.fadeInMs.coerceAtMost(maxFade).toLong(),
            fadeOutMs = st.fadeOutMs.coerceAtMost(maxFade).toLong(),
            format = st.format,
            bitrateKbps = st.bitrate,
        )
        previewing = false
        progress = 0f
        exporting = true
        exportJob = scope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    AudioEngine.export(ctx, s, opts, { progress = it }) { !isActive }
                }
                saved = out
            } catch (e: CancellationException) {
                // cancelado pelo usuário
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                exporting = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            AudioHeader(hasFile = st.source != null, onPick = { pickFile() })

            val src = st.source
            if (src == null) {
                EmptyState(onPick = { pickFile() })
            } else {
                Editor(
                    st = st,
                    name = src.name,
                    peaks = src.peaks,
                    durationMs = src.durationMs.toFloat(),
                    previewing = previewing,
                    playheadMs = playheadMs,
                    onPreview = { previewing = !previewing },
                    onSave = { askName = true },
                    exporting = exporting,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (loading || exporting) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0A0614))
                    .clickable(enabled = true) { },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 40.dp),
                ) {
                    if (exporting) {
                        Text("Salvando seu áudio…", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = Fig.Teal,
                            trackColor = Color(0x33FFFFFF),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("${(progress * 100).roundToInt()}%", color = Fig.TextDim, fontSize = 13.sp)
                        TextButton(onClick = { exportJob?.cancel() }) {
                            Text("Cancelar", color = Fig.Pink, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        CircularProgressIndicator(color = Fig.Teal)
                        Spacer(Modifier.height(16.dp))
                        Text("Lendo o áudio…", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Arquivos longos podem levar alguns segundos",
                            color = Fig.TextDim,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    if (askName) {
        NameDialog(
            title = "Salvar áudio como…",
            name = st.fileName,
            ext = st.format.ext,
            confirm = "Salvar",
            onConfirm = { n ->
                st.fileName = n
                askName = false
                startExport()
            },
            onDismiss = { askName = false },
        )
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = Fig.Pink) } },
            title = { Text("Ops") },
            text = { Text(msg) },
            containerColor = Color(0xFF1B1430),
        )
    }

    saved?.let { uri ->
        AlertDialog(
            onDismissRequest = { saved = null },
            title = { Text("Áudio salvo!") },
            text = { Text("O arquivo está na pasta Música/Audiou do seu celular.") },
            confirmButton = {
                TextButton(onClick = {
                    saved = null
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = st.format.mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(send, "Compartilhar áudio"))
                }) { Text("Compartilhar", color = Fig.Pink, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { saved = null }) { Text("Fechar", color = Fig.TextDim) }
            },
            containerColor = Color(0xFF1B1430),
        )
    }
}

@Composable
private fun AudioHeader(hasFile: Boolean, onPick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Fig.AudioBrand),
            contentAlignment = Alignment.Center,
        ) {
            Text("♪", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Audiou",
                style = TextStyle(
                    brush = Fig.AudioBrand,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                ),
            )
            Text("Vídeo vira áudio, com corte e fade", color = Fig.TextDim, fontSize = 14.sp)
        }
        if (hasFile) FigChip("Trocar", false, onPick)
    }
}

@Composable
private fun EmptyState(onPick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GlassCard(Modifier.fillMaxWidth(), onClick = onPick) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🎧", fontSize = 56.sp)
                Spacer(Modifier.height(12.dp))
                Text("Escolher vídeo", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Toque pra escolher um vídeo (ou um áudio) do seu celular",
                    color = Fig.TextDim,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FigChip("✂️ Cortar", false) {}
            FigChip("📉 Fade in e out", false) {}
            FigChip("🎵 M4A ou WAV", false) {}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(
    st: AudioToolState,
    name: String,
    peaks: FloatArray,
    durationMs: Float,
    previewing: Boolean,
    playheadMs: Float,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    exporting: Boolean,
    modifier: Modifier = Modifier,
) {
    val minSel = minOf(500f, durationMs)
    val start = st.startMs.coerceIn(0f, durationMs)
    val end = st.endMs.coerceIn(start, durationMs)
    val sel = end - start
    val maxFade = minOf(MAX_FADE_MS, sel / 2f).coerceAtLeast(1f)
    val fadeIn = st.fadeInMs.coerceIn(0f, maxFade)
    val fadeOut = st.fadeOutMs.coerceIn(0f, maxFade)

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // ---- arquivo ----
            Column {
                Text(
                    name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("Duração total ${fmt(durationMs)}", color = Fig.TextDim, fontSize = 13.sp)
            }

            // ---- forma de onda + corte ----
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Waveform(
                        peaks = peaks,
                        startFrac = start / durationMs,
                        endFrac = end / durationMs,
                        selectionMs = sel,
                        fadeIn = fadeIn,
                        fadeOut = fadeOut,
                        playFrac = if (playheadMs >= 0f) playheadMs / durationMs else -1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                    )
                    RangeSlider(
                        value = start..end,
                        onValueChange = { r ->
                            if (r.endInclusive - r.start >= minSel) {
                                st.startMs = r.start
                                st.endMs = r.endInclusive
                            }
                        },
                        valueRange = 0f..durationMs,
                        colors = SliderDefaults.colors(
                            thumbColor = Fig.Teal,
                            activeTrackColor = Fig.Teal,
                            inactiveTrackColor = Color(0x33FFFFFF),
                        ),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TimeNudge("Início", start) {
                            st.startMs = (start + it).coerceIn(0f, end - minSel)
                        }
                        TimeNudge("Fim", end) {
                            st.endMs = (end + it).coerceIn(start + minSel, durationMs)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Trecho escolhido: ${fmt(sel)}",
                        color = Fig.TextDim,
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            GradientButton(
                text = if (previewing) "■  Parar" else "▶  Ouvir prévia",
                onClick = onPreview,
                modifier = Modifier.fillMaxWidth(),
                brush = Fig.AudioBrand,
            )

            // ---- fades ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Fade in")
                Text(seconds(fadeIn), color = Color.White, fontSize = 14.sp)
                Slider(
                    value = fadeIn,
                    onValueChange = { st.fadeInMs = it },
                    valueRange = 0f..maxFade,
                    colors = audioSliderColors(),
                )
                SectionTitle("Fade out")
                Text(seconds(fadeOut), color = Color.White, fontSize = 14.sp)
                Slider(
                    value = fadeOut,
                    onValueChange = { st.fadeOutMs = it },
                    valueRange = 0f..maxFade,
                    colors = audioSliderColors(),
                )
            }

            // ---- formato ----
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Formato")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutFormat.entries.forEach { f ->
                        FigChip(f.label, st.format == f) { st.format = f }
                    }
                }
                if (st.format == OutFormat.M4A) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BITRATES.forEach { b ->
                            FigChip("$b kbps", st.bitrate == b) { st.bitrate = b }
                        }
                    }
                } else {
                    Text(
                        "WAV não perde qualidade, mas o arquivo fica bem maior.",
                        color = Fig.TextDim,
                        fontSize = 12.sp,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        Box(Modifier.padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 8.dp)) {
            GradientButton(
                text = "Salvar áudio",
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                brush = Fig.AudioBrand,
                enabled = !exporting,
            )
        }
    }
}

/** Mostra um tempo com botões de −0,1 s e +0,1 s pra acertar o corte com precisão. */
@Composable
private fun TimeNudge(label: String, valueMs: Float, onNudge: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = Fig.TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            NudgeButton("−") { onNudge(-100f) }
            Text(
                fmt(valueMs),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            NudgeButton("+") { onNudge(100f) }
        }
    }
}

@Composable
private fun NudgeButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .pressScale(onClick)
            .clip(CircleShape)
            .background(Color(0x22FFFFFF)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Desenha a onda: barras coloridas no trecho escolhido, apagadas fora dele, e os fades como degradê. */
@Composable
private fun Waveform(
    peaks: FloatArray,
    startFrac: Float,
    endFrac: Float,
    selectionMs: Float,
    fadeIn: Float,
    fadeOut: Float,
    playFrac: Float,
    modifier: Modifier,
) {
    val outside = Color(0x30FFFFFF)
    Canvas(modifier) {
        val n = peaks.size
        val step = size.width / n
        val barW = step * 0.6f
        val brush = Brush.horizontalGradient(
            colors = listOf(Fig.Teal, Fig.Sky, Fig.Violet, Fig.Pink),
            startX = 0f,
            endX = size.width,
        )
        val minH = 4.dp.toPx()
        for (i in 0 until n) {
            val frac = (i + 0.5f) / n
            val h = maxOf(minH, peaks[i] * size.height * 0.95f)
            val x = i * step + (step - barW) / 2f
            val y = (size.height - h) / 2f
            if (frac in startFrac..endFrac) {
                val rel = if (endFrac > startFrac) (frac - startFrac) / (endFrac - startFrac) else 0f
                val g = AudioEngine.gain(
                    (rel * selectionMs).toDouble(),
                    selectionMs.toDouble(),
                    fadeIn.toDouble(),
                    fadeOut.toDouble(),
                )
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f),
                    alpha = maxOf(0.12f, g),
                )
            } else {
                drawRoundRect(
                    color = outside,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f),
                )
            }
        }
        if (playFrac >= 0f) {
            val px = playFrac * size.width
            drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun audioSliderColors() = SliderDefaults.colors(
    thumbColor = Fig.Teal,
    activeTrackColor = Fig.Teal,
    inactiveTrackColor = Color(0x33FFFFFF),
)

private fun fmt(ms: Float): String {
    val tenths = (ms / 100f).roundToInt()
    val totalS = tenths / 10
    return "%d:%02d.%d".format(totalS / 60, totalS % 60, tenths % 10)
}

private fun seconds(ms: Float): String = if (ms < 50f) "Sem fade" else "%.1f s".format(ms / 1000f)

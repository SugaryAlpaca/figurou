package com.figurou.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurou.app.AppViewModel
import com.figurou.app.Mode
import com.figurou.app.data.StickerPack
import com.figurou.app.sticker.AnimEffect
import com.figurou.app.sticker.Framing
import com.figurou.app.sticker.StickerFilter
import com.figurou.app.sticker.StickerRenderer
import com.figurou.app.sticker.StickerShape
import com.figurou.app.sticker.StickerStyle
import com.figurou.app.sticker.VideoFrames
import com.figurou.app.sticker.VideoInfo
import com.figurou.app.sticker.VideoWithAudioExporter
import com.figurou.app.sticker.WhatsAppLauncher
import com.figurou.app.sticker.WebpEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NEW_PACK = "__new__"

private val EMOJIS = listOf(
    "😀", "😂", "🤣", "😍", "🥰", "😎", "🤩", "🥳",
    "😭", "😡", "🤔", "🙄", "😴", "🤯", "🥺", "😱",
    "👍", "🙏", "💪", "🔥", "❤️", "💀", "🎉", "✨",
)

private val CAPTION_COLORS = listOf(
    0xFFFFFFFF.toInt(),
    0xFFFFE14D.toInt(),
    0xFFFF6BB5.toInt(),
    0xFF4DF5C8.toInt(),
    0xFF111111.toInt(),
)

private class Built(val bytes: ByteArray, val preview: Bitmap)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatorScreen(
    vm: AppViewModel,
    mode: Mode,
    packId: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val packs by vm.packs.collectAsState()
    val animatedKind = mode != Mode.PHOTO_STATIC

    var uri by remember { mutableStateOf<Uri?>(null) }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var videoInfo by remember { mutableStateOf<VideoInfo?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var exportingSoundSticker by remember { mutableStateOf(false) }
    var soundStickerReady by remember { mutableStateOf(false) }
    var exportedSoundVideo by remember { mutableStateOf<Uri?>(null) }
    var framing by remember { mutableStateOf(Framing()) }
    var style by remember { mutableStateOf(StickerStyle()) }
    var effect by remember { mutableStateOf(AnimEffect.PULSE) }
    var emojis by remember { mutableStateOf(listOf("😀")) }
    var startMs by remember { mutableFloatStateOf(0f) }
    var durS by remember { mutableFloatStateOf(3f) }
    var fps by remember { mutableIntStateOf(10) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Built?>(null) }

    // ---- escolher a mídia ----
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked == null) {
            if (uri == null) onBack()
        } else {
            source = null
            videoInfo = null
            audioUri = null
            exportedSoundVideo = null
            soundStickerReady = false
            framing = Framing()
            uri = picked
        }
    }
    val pickRequest = PickVisualMediaRequest(
        if (mode == Mode.VIDEO_ANIMATED) ActivityResultContracts.PickVisualMedia.VideoOnly
        else ActivityResultContracts.PickVisualMedia.ImageOnly
    )
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picked ->
        audioUri = picked
    }
    LaunchedEffect(Unit) { picker.launch(pickRequest) }

    // ---- carregar a mídia escolhida ----
    LaunchedEffect(uri) {
        val u = uri ?: return@LaunchedEffect
        try {
            if (mode == Mode.VIDEO_ANIMATED) {
                val info = withContext(Dispatchers.IO) { VideoFrames.info(ctx, u) }
                val first = withContext(Dispatchers.IO) { VideoFrames.frameAt(ctx, u, 0L) }
                    ?: throw IllegalStateException("Não consegui ler o vídeo")
                startMs = 0f
                durS = minOf(3f, info.durationMs / 1000f).coerceAtLeast(0.5f)
                videoInfo = info
                source = first
            } else {
                source = withContext(Dispatchers.IO) { StickerRenderer.loadBitmap(ctx, u) }
            }
        } catch (e: Exception) {
            error = "Não consegui abrir esse arquivo."
        }
    }

    // ---- quadro do vídeo acompanha o início escolhido ----
    LaunchedEffect(uri, startMs) {
        val u = uri
        if (mode == Mode.VIDEO_ANIMATED && u != null && videoInfo != null) {
            delay(250)
            val frame = withContext(Dispatchers.IO) { VideoFrames.frameAt(ctx, u, startMs.toLong()) }
            if (frame != null) source = frame
        }
    }

    // ---- preview da figurinha ----
    LaunchedEffect(source, framing, style) {
        val s = source ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) { StickerRenderer.renderStatic(s, framing, style) }
    }

    val inf = rememberInfiniteTransition(label = "fx")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1280, easing = LinearEasing)),
        label = "phase",
    )

    fun prepareSoundSticker() {
        val video = uri ?: return
        if (videoInfo == null) return
        exportingSoundSticker = true
        scope.launch {
            try {
                val output = withContext(Dispatchers.IO) {
                    VideoWithAudioExporter.exportToGallery(
                        context = ctx,
                        videoUri = video,
                        audioUri = audioUri,
                        startMs = startMs.toLong(),
                        durationMs = (durS * 1000f).toLong(),
                    )
                }
                exportedSoundVideo = output
                soundStickerReady = true
            } catch (e: Exception) {
                error = e.message ?: "Não consegui preparar o vídeo com áudio."
            } finally {
                exportingSoundSticker = false
            }
        }
    }

    fun create() {
        val src = source ?: return
        val u = uri ?: return
        val f = framing
        val st = style
        val fx = effect
        val start = startMs.toLong()
        val durMs = (durS * 1000f).toLong()
        val rate = fps
        busy = true
        scope.launch {
            try {
                val built = withContext(Dispatchers.Default) {
                    when (mode) {
                        Mode.PHOTO_STATIC -> {
                            val bmp = StickerRenderer.renderStatic(src, f, st)
                            Built(WebpEncoder.encodeStatic(bmp), bmp)
                        }

                        Mode.PHOTO_ANIMATED -> {
                            val base = StickerRenderer.renderStatic(src, f, st)
                            val frames = StickerRenderer.renderEffectFrames(base, fx, 16)
                            Built(WebpEncoder.encodeAnimated(frames, 80), base)
                        }

                        Mode.VIDEO_ANIMATED -> {
                            val frames = VideoFrames.extractRendered(ctx, u, start, durMs, rate) {
                                StickerRenderer.renderStatic(it, f, st)
                            }
                            Built(WebpEncoder.encodeAnimated(frames, 1000 / rate), frames.first())
                        }
                    }
                }
                pending = built
            } catch (e: OutOfMemoryError) {
                error = "Faltou memória. Tente um trecho mais curto."
            } catch (e: Exception) {
                error = e.message ?: "Algo deu errado ao criar a figurinha."
            }
            busy = false
        }
    }

    val title = when (mode) {
        Mode.PHOTO_STATIC -> "Nova figurinha"
        Mode.PHOTO_ANIMATED -> "Foto animada"
        Mode.VIDEO_ANIMATED -> "Vídeo animado"
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            FigTopBar(title, onBack)

            val src = source
            if (src == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (error == null && uri != null) CircularProgressIndicator(color = Fig.Pink)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // ---- prévia com gestos ----
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(32.dp))
                            .checker()
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(32.dp))
                            .pointerInput(src) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val w = size.width.toFloat()
                                    framing = Framing(
                                        framing.scale * zoom,
                                        framing.dx + pan.x / w,
                                        framing.dy + pan.y / w,
                                    ).clamped(src.width, src.height)
                                }
                            }
                    ) {
                        val shown = preview
                        if (shown != null) {
                            val img = remember(shown) { shown.asImageBitmap() }
                            Image(
                                bitmap = img,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (mode == Mode.PHOTO_ANIMATED) {
                                            val fx = StickerRenderer.effectAt(effect, phase)
                                            val bs = StickerRenderer.baseScale(effect)
                                            scaleX = bs * fx.scale * fx.sx
                                            scaleY = bs * fx.scale * fx.sy
                                            rotationZ = fx.rotation
                                            translationX = fx.tx * size.width
                                            translationY = fx.ty * size.height
                                        }
                                    },
                            )
                        }
                    }
                    Text(
                        "Arraste e use dois dedos pra ajustar o enquadramento",
                        color = Fig.TextDim,
                        fontSize = 12.sp,
                    )

                    // ---- vídeo: trecho ----
                    val info = videoInfo
                    if (mode == Mode.VIDEO_ANIMATED && info != null) {
                        val totalS = info.durationMs / 1000f
                        val maxDur = minOf(5f, totalS)
                        val maxStart = (info.durationMs - durS * 1000f).coerceAtLeast(0f)
                        Section("Trecho do vídeo") {
                            if (maxStart > 500f) {
                                Text("Início: ${"%.1f".format(startMs / 1000f)} s", color = Color.White, fontSize = 14.sp)
                                Slider(
                                    value = startMs.coerceIn(0f, maxStart),
                                    onValueChange = { startMs = it },
                                    valueRange = 0f..maxStart,
                                    colors = sliderColors(),
                                )
                            }
                            if (maxDur > 1.2f) {
                                Text("Duração: ${"%.1f".format(durS)} s", color = Color.White, fontSize = 14.sp)
                                Slider(
                                    value = durS.coerceIn(1f, maxDur),
                                    onValueChange = { durS = it },
                                    valueRange = 1f..maxDur,
                                    colors = sliderColors(),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(8, 10, 12).forEach { r ->
                                    FigChip("$r quadros/s", fps == r) { fps = r }
                                }
                            }
                            Text(
                                "Mais duração e mais quadros deixam o arquivo pesado, e o app reduz a qualidade sozinho pra caber nos 500 KB do WhatsApp.",
                                color = Fig.TextDim,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }

                    // ---- áudio para a futura figurinha sonora do WhatsApp ----
                    if (mode == Mode.VIDEO_ANIMATED) {
                        Section("Áudio da figurinha") {
                            Text(
                                if (audioUri == null) {
                                    "Será usado o áudio original do vídeo."
                                } else {
                                    "Áudio personalizado selecionado. Ele substituirá o som original."
                                },
                                color = Fig.TextDim,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FigChip("Escolher áudio M4A", audioUri != null) {
                                    audioPicker.launch("audio/*")
                                }
                                if (audioUri != null) {
                                    FigChip("Usar som do vídeo", false) { audioUri = null }
                                }
                            }
                            Text(
                                "O Figurou prepara um vídeo curto com o áudio. Depois, no WhatsApp, abra Figurinhas → Criar, escolha o vídeo salvo e use o botão de som para finalizar a figurinha.",
                                color = Fig.TextDim,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }

                    // ---- foto animada: efeito ----
                    if (mode == Mode.PHOTO_ANIMATED) {
                        Section("Efeito") {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimEffect.entries.forEach { e ->
                                    FigChip(e.label, effect == e) { effect = e }
                                }
                            }
                        }
                    }

                    Section("Forma") {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StickerShape.entries.forEach { s ->
                                FigChip(s.label, style.shape == s) { style = style.copy(shape = s) }
                            }
                        }
                    }

                    Section("Filtro") {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StickerFilter.entries.forEach { f ->
                                FigChip(f.label, style.filter == f) { style = style.copy(filter = f) }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Contorno branco",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = style.outline,
                            onCheckedChange = { style = style.copy(outline = it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = Fig.Pink,
                                checkedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0x33FFFFFF),
                                uncheckedThumbColor = Color.White,
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }

                    Section("Legenda") {
                        OutlinedTextField(
                            value = style.caption,
                            onValueChange = { if (it.length <= 24) style = style.copy(caption = it) },
                            singleLine = true,
                            placeholder = { Text("Ex.: kkkkkk", color = Fig.TextDim) },
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Fig.Pink,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Fig.Pink,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (style.caption.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CAPTION_COLORS.forEach { c ->
                                    val sel = style.captionColor == c
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(c))
                                            .border(if (sel) 3.dp else 1.dp, if (sel) Fig.Pink else Color(0x55FFFFFF), CircleShape)
                                            .clickable { style = style.copy(captionColor = c) }
                                    )
                                }
                            }
                        }
                    }

                    Section("Emojis da figurinha (até 3)") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EMOJIS.forEach { e ->
                                val sel = e in emojis
                                val shape = RoundedCornerShape(14.dp)
                                Box(
                                    Modifier
                                        .size(46.dp)
                                        .clip(shape)
                                        .background(if (sel) Color(0x33FF4D9D) else Color(0x14FFFFFF))
                                        .then(if (sel) Modifier.border(2.dp, Fig.Pink, shape) else Modifier)
                                        .clickable {
                                            emojis = if (sel) {
                                                if (emojis.size > 1) emojis - e else emojis
                                            } else {
                                                (emojis + e).takeLast(3)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) { Text(e, fontSize = 24.sp) }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                Column(
                    Modifier.padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GradientButton(
                        text = "Criar figurinha",
                        onClick = { create() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && !exportingSoundSticker && preview != null,
                    )
                    if (mode == Mode.VIDEO_ANIMATED) {
                        TextButton(
                            onClick = { prepareSoundSticker() },
                            enabled = !busy && !exportingSoundSticker && videoInfo != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (exportingSoundSticker) {
                                CircularProgressIndicator(color = Fig.Pink, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Preparar figurinha com áudio", color = Fig.Pink, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (busy || exportingSoundSticker) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0A0614))
                    .clickable(enabled = true) { },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Fig.Pink)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (exportingSoundSticker) "Preparando vídeo com áudio…" else "Montando sua figurinha…",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    if (mode == Mode.VIDEO_ANIMATED) {
                        Text("Vídeos podem levar alguns segundos", color = Fig.TextDim, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    // ---- vídeo pronto para finalizar como figurinha sonora no WhatsApp ----
    if (soundStickerReady && exportedSoundVideo != null) {
        AlertDialog(
            onDismissRequest = { soundStickerReady = false },
            title = { Text("Vídeo com áudio pronto!") },
            text = {
                Text(
                    "Salvei em Filmes/Figurou. Agora abra o WhatsApp, entre no criador de figurinhas, escolha esse vídeo e toque no botão de áudio para confirmar o som. A opção de figurinhas sonoras depende da versão/conta do WhatsApp."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    soundStickerReady = false
                    val whatsapp = WhatsAppLauncher.installedPackage(ctx)
                    val launchIntent = whatsapp?.let { ctx.packageManager.getLaunchIntentForPackage(it) }
                    if (launchIntent != null) {
                        ctx.startActivity(launchIntent)
                    } else {
                        error = "Não encontrei o WhatsApp instalado neste aparelho. O vídeo continua salvo em Filmes/Figurou."
                    }
                }) { Text("Abrir WhatsApp", color = Fig.Pink) }
            },
            dismissButton = {
                TextButton(onClick = { soundStickerReady = false }) { Text("Depois", color = Fig.TextDim) }
            },
            containerColor = Color(0xFF1B1430),
        )
    }

    // ---- erro ----
    error?.let { msg ->
        AlertDialog(
            onDismissRequest = {
                error = null
                if (source == null) onBack()
            },
            confirmButton = {
                TextButton(onClick = {
                    error = null
                    if (source == null) onBack()
                }) { Text("OK", color = Fig.Pink) }
            },
            title = { Text("Ops") },
            text = { Text(msg) },
            containerColor = Color(0xFF1B1430),
        )
    }

    // ---- em qual pacote salvar ----
    pending?.let { built ->
        val compatible = remember(packs) {
            packs.filter { it.animated == animatedKind && it.stickers.size < StickerPack.MAX_STICKERS }
        }
        var choice by remember {
            mutableStateOf(
                compatible.firstOrNull { it.id == packId }?.id
                    ?: compatible.firstOrNull()?.id
                    ?: NEW_PACK
            )
        }
        var newName by remember { mutableStateOf("Meu pacote ${packs.size + 1}") }

        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Salvar em qual pacote?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    compatible.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { choice = p.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = choice == p.id,
                                onClick = { choice = p.id },
                                colors = RadioButtonDefaults.colors(selectedColor = Fig.Pink),
                            )
                            Text("${p.name} (${p.stickers.size}/${StickerPack.MAX_STICKERS})")
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { choice = NEW_PACK },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = choice == NEW_PACK,
                            onClick = { choice = NEW_PACK },
                            colors = RadioButtonDefaults.colors(selectedColor = Fig.Pink),
                        )
                        Text("Novo pacote")
                    }
                    if (choice == NEW_PACK) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { if (it.length <= 30) newName = it },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Fig.Pink,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Fig.Pink,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (animatedKind) {
                        Text(
                            "Pacotes animados só aceitam figurinhas animadas.",
                            color = Fig.TextDim,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val id = vm.saveSticker(
                                packId = if (choice == NEW_PACK) null else choice,
                                newName = newName.trim().ifBlank { "Meu pacote" },
                                animated = animatedKind,
                                bytes = built.bytes,
                                preview = built.preview,
                                emojis = emojis,
                            )
                            pending = null
                            onSaved(id)
                        } catch (e: Exception) {
                            pending = null
                            error = e.message ?: "Não consegui salvar a figurinha."
                        }
                    }
                }) { Text("Salvar", color = Fig.Pink, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Cancelar", color = Fig.TextDim) }
            },
            containerColor = Color(0xFF1B1430),
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(title)
        content()
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Fig.Pink,
    activeTrackColor = Fig.Pink,
    inactiveTrackColor = Color(0x33FFFFFF),
)

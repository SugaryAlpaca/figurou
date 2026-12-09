package com.figurou.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurou.app.Mode
import com.figurou.app.data.StickerPack
import java.io.File

@Composable
fun HomeScreen(
    packs: List<StickerPack>,
    fileOf: (String, String) -> File?,
    onMode: (Mode) -> Unit,
    onPack: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Header() }

        item {
            ModeCard(
                modifier = Modifier.fillMaxWidth().height(172.dp),
                emoji = "🖼️",
                title = "Foto → Figurinha",
                subtitle = "Recorte, escolha a forma, filtro e legenda",
                colors = listOf(Fig.Violet, Fig.Pink),
            ) { onMode(Mode.PHOTO_STATIC) }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ModeCard(
                    modifier = Modifier.weight(1f).height(190.dp),
                    emoji = "✨",
                    title = "Foto animada",
                    subtitle = "Pulo, giro, tremor e mais",
                    colors = listOf(Fig.Pink, Fig.Orange),
                ) { onMode(Mode.PHOTO_ANIMATED) }
                ModeCard(
                    modifier = Modifier.weight(1f).height(190.dp),
                    emoji = "🎬",
                    title = "Vídeo animado",
                    subtitle = "Vídeo, recorte e áudio para o WhatsApp",
                    colors = listOf(Fig.Teal, Fig.Sky),
                ) { onMode(Mode.VIDEO_ANIMATED) }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔊", fontSize = 22.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "O WhatsApp está liberando figurinhas com som. Prepare o vídeo aqui e finalize no criador de figurinhas do WhatsApp.",
                        color = Fig.TextDim,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }

        item {
            Text(
                "Meus pacotes",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (packs.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🫥", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Nenhum pacote ainda. Crie sua primeira figurinha acima!",
                            color = Fig.TextDim,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
        } else {
            items(packs, key = { it.id }) { pack ->
                PackRow(pack, fileOf) { onPack(pack.id) }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Fig.Brand),
            contentAlignment = Alignment.Center,
        ) {
            Text("✦", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                "Figurou",
                style = TextStyle(
                    brush = Fig.Brand,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                ),
            )
            Text("Fotos e vídeos viram figurinhas", color = Fig.TextDim, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ModeCard(
    modifier: Modifier,
    emoji: String,
    title: String,
    subtitle: String,
    colors: List<Color>,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .pressScale(onClick)
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(colors))
            .drawBehind {
                drawCircle(
                    Color.White.copy(alpha = 0.12f),
                    radius = size.minDimension * 0.55f,
                    center = Offset(size.width * 0.95f, size.height * 0.05f),
                )
                drawCircle(
                    Color.White.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.35f,
                    center = Offset(size.width * 0.10f, size.height),
                )
            }
            .padding(20.dp),
    ) {
        Text(emoji, fontSize = 40.sp, modifier = Modifier.align(Alignment.TopStart))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(
                title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 24.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun PackRow(pack: StickerPack, fileOf: (String, String) -> File?, onClick: () -> Unit) {
    val thumb = remember(pack.id, pack.version) {
        pack.stickers.firstOrNull()?.let { fileOf(pack.id, it.file) }
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .checker(),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) StickerImage(thumb, Modifier.fillMaxSize().padding(4.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    pack.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val kind = if (pack.animated) "Animado" else "Estático"
                val status = if (pack.isReady) "pronto pro WhatsApp" else "faltam ${StickerPack.MIN_STICKERS - pack.stickers.size}"
                Text(
                    "$kind • ${pack.stickers.size}/${StickerPack.MAX_STICKERS} • $status",
                    color = Fig.TextDim,
                    fontSize = 13.sp,
                )
            }
            Text("›", color = Fig.TextDim, fontSize = 28.sp)
        }
    }
}

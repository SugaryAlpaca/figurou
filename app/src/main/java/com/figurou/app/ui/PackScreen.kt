package com.figurou.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurou.app.AppViewModel
import com.figurou.app.Mode
import com.figurou.app.data.StickerPack
import com.figurou.app.sticker.WhatsAppLauncher

@Composable
fun PackScreen(
    vm: AppViewModel,
    packId: String,
    onBack: () -> Unit,
    onAdd: (Mode) -> Unit,
) {
    val ctx = LocalContext.current
    val packs by vm.packs.collectAsState()
    val pack = packs.firstOrNull { it.id == packId }

    var confirmDelete by remember { mutableStateOf(false) }
    var chooseKind by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val err = res.data?.getStringExtra("validation_error")
        if (res.resultCode != Activity.RESULT_OK && err != null) {
            Toast.makeText(ctx, "WhatsApp recusou o pacote: $err", Toast.LENGTH_LONG).show()
        }
    }

    if (pack == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        FigTopBar(
            title = pack.name,
            onBack = onBack,
            trailing = {
                Box(
                    Modifier
                        .size(44.dp)
                        .pressScale({ confirmDelete = true })
                        .clip(CircleShape)
                        .background(Color(0x1FFFFFFF)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Apagar pacote", tint = Color.White)
                }
            },
        )

        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FigChip(if (pack.animated) "Animado" else "Estático", selected = true) {}
            FigChip("${pack.stickers.size}/${StickerPack.MAX_STICKERS}", selected = false) {}
        }

        Spacer(Modifier.height(14.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pack.stickers, key = { it.file }) { s ->
                val file = remember(pack.id, s.file) { vm.fileOf(pack.id, s.file) }
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .checker(),
                ) {
                    StickerImage(file, Modifier.fillMaxSize().padding(4.dp))
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA000000))
                            .clickable { vm.removeSticker(pack.id, s.file) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remover", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        s.emojis.joinToString(""),
                        fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                    )
                }
            }
            if (pack.stickers.size < StickerPack.MAX_STICKERS) {
                item {
                    GlassCard(
                        Modifier.aspectRatio(1f),
                        onClick = { if (pack.animated) chooseKind = true else onAdd(Mode.PHOTO_STATIC) },
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Adicionar figurinha",
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.Center).size(34.dp),
                        )
                    }
                }
            }
        }

        Column(
            Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!pack.isReady) {
                val missing = StickerPack.MIN_STICKERS - pack.stickers.size
                Text(
                    "Faltam $missing figurinha${if (missing > 1) "s" else ""} (o WhatsApp exige no mínimo ${StickerPack.MIN_STICKERS})",
                    color = Fig.TextDim,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            GradientButton(
                text = "Adicionar ao WhatsApp",
                onClick = {
                    val wa = WhatsAppLauncher.installedPackage(ctx)
                    if (wa == null) {
                        Toast.makeText(ctx, "WhatsApp não encontrado neste celular", Toast.LENGTH_LONG).show()
                    } else {
                        try {
                            launcher.launch(WhatsAppLauncher.buildIntent(pack, wa))
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(ctx, "Atualize o WhatsApp pra adicionar figurinhas", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                brush = Fig.WhatsApp,
                icon = Icons.AutoMirrored.Rounded.Send,
                enabled = pack.isReady,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar pacote?") },
            text = { Text("\"${pack.name}\" e todas as figurinhas dele serão apagados do app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deletePack(pack.id)
                    onBack()
                }) { Text("Apagar", color = Fig.Pink, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar", color = Fig.TextDim) }
            },
            containerColor = Color(0xFF1B1430),
        )
    }

    if (chooseKind) {
        AlertDialog(
            onDismissRequest = { chooseKind = false },
            title = { Text("Adicionar a partir de…") },
            text = {
                Column {
                    TextButton(onClick = { chooseKind = false; onAdd(Mode.PHOTO_ANIMATED) }) {
                        Text("✨ Foto animada (com efeito)", color = Color.White)
                    }
                    TextButton(onClick = { chooseKind = false; onAdd(Mode.VIDEO_ANIMATED) }) {
                        Text("🎬 Trecho de vídeo", color = Color.White)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { chooseKind = false }) { Text("Cancelar", color = Fig.TextDim) }
            },
            containerColor = Color(0xFF1B1430),
        )
    }
}

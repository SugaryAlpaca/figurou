package com.figurou.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.figurou.app.download.DownloadState
import kotlin.math.roundToInt

private val QUALITIES = listOf(0 to "Melhor", 1080 to "1080p", 720 to "720p", 480 to "480p")
private val AUDIO_FORMATS = listOf("m4a" to "M4A", "mp3" to "MP3")

@Composable
fun DownloadScreen(st: DownloadState) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var askName by remember { mutableStateOf(false) }

    // Enquanto busca ou baixa, o botão voltar não faz nada (o download continua se trocar de aba).
    BackHandler(enabled = st.busy) { }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            DownloadHeader()

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // ---- link ----
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Link do vídeo")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FigTextField(
                            value = st.link,
                            onValueChange = { st.onLinkChange(it) },
                            modifier = Modifier.weight(1f),
                            placeholder = "Cole o link aqui",
                        )
                        Spacer(Modifier.width(8.dp))
                        FigChip("Colar", false) {
                            val pasted = clipboard.getText()?.text
                            if (!pasted.isNullOrBlank()) {
                                st.onLinkChange(pasted)
                                st.fetch()
                            }
                        }
                    }
                    GradientButton(
                        text = "Buscar vídeo",
                        onClick = { st.fetch() },
                        modifier = Modifier.fillMaxWidth(),
                        brush = Fig.DownloadBrand,
                        enabled = st.link.isNotBlank() && !st.busy,
                    )
                    Text(
                        "Funciona com YouTube, TikTok e Instagram.",
                        color = Fig.TextDim,
                        fontSize = 12.sp,
                    )
                }

                val info = st.info
                if (info != null) {
                    // ---- prévia ----
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column {
                            if (info.thumbnail != null) {
                                AsyncImage(
                                    model = info.thumbnail,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .background(Color(0x22FFFFFF)),
                                )
                            }
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    info.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = listOfNotNull(
                                    info.uploader.takeIf { it.isNotBlank() },
                                    info.durationSec.takeIf { it > 0 }?.let { duration(it) },
                                ).joinToString("  •  ")
                                if (sub.isNotBlank()) Text(sub, color = Fig.TextDim, fontSize = 13.sp)
                            }
                        }
                    }

                    // ---- opções ----
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle("O que baixar")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FigChip("🎬 Vídeo", !st.audioOnly) { st.audioOnly = false }
                            FigChip("🎧 Só áudio", st.audioOnly) { st.audioOnly = true }
                        }
                        if (st.audioOnly) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AUDIO_FORMATS.forEach { (id, label) ->
                                    FigChip(label, st.audioFormat == id) { st.audioFormat = id }
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QUALITIES.forEach { (h, label) ->
                                    FigChip(label, st.quality == h) { st.quality = h }
                                }
                            }
                            Text(
                                "Se o vídeo não tiver essa qualidade, o app baixa a mais próxima.",
                                color = Fig.TextDim,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    GradientButton(
                        text = "Baixar",
                        onClick = { askName = true },
                        modifier = Modifier.fillMaxWidth(),
                        brush = Fig.DownloadBrand,
                        enabled = !st.busy,
                    )
                }

                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { st.updateEngine() }, enabled = !st.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Atualizar motor de download", color = Fig.TextDim, fontSize = 13.sp)
                }
                Text(
                    "Baixe só o que você tem direito de usar. Mantenha o app aberto durante o download.",
                    color = Fig.TextDim,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        if (st.busy) {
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
                    if (st.downloading) {
                        Text("Baixando…", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { st.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = Fig.Orange,
                            trackColor = Color(0x33FFFFFF),
                        )
                        Spacer(Modifier.height(8.dp))
                        val eta = if (st.etaSec > 0) "  •  faltam ${duration(st.etaSec.toInt())}" else ""
                        Text("${(st.progress * 100).roundToInt()}%$eta", color = Fig.TextDim, fontSize = 13.sp)
                        TextButton(onClick = { st.cancelDownload() }) {
                            Text("Cancelar", color = Fig.Pink, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        CircularProgressIndicator(color = Fig.Orange)
                        Spacer(Modifier.height(16.dp))
                        Text(st.working ?: "", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Na primeira vez, preparar o motor leva um tempinho",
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
            title = "Salvar como…",
            name = st.fileName,
            ext = if (st.audioOnly) st.audioFormat else "mp4",
            confirm = "Baixar",
            onConfirm = { n ->
                st.fileName = n
                askName = false
                st.startDownload()
            },
            onDismiss = { askName = false },
        )
    }

    st.error?.let { msg ->
        AlertDialog(
            onDismissRequest = { st.error = null },
            confirmButton = { TextButton(onClick = { st.error = null }) { Text("OK", color = Fig.Pink) } },
            title = { Text("Ops") },
            text = { Text(msg) },
            containerColor = Color(0xFF1B1430),
        )
    }

    st.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { st.message = null },
            confirmButton = { TextButton(onClick = { st.message = null }) { Text("OK", color = Fig.Pink) } },
            text = { Text(msg) },
            containerColor = Color(0xFF1B1430),
        )
    }

    st.saved?.let { file ->
        AlertDialog(
            onDismissRequest = { st.saved = null },
            title = { Text("Download concluído!") },
            text = { Text("Salvei na pasta ${file.folder} do seu celular.") },
            confirmButton = {
                TextButton(onClick = {
                    st.saved = null
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = file.mime
                        putExtra(Intent.EXTRA_STREAM, file.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(send, "Compartilhar"))
                }) { Text("Compartilhar", color = Fig.Pink, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        st.saved = null
                        val view = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(file.uri, file.mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            ctx.startActivity(view)
                        } catch (_: ActivityNotFoundException) {
                            st.error = "Não achei um app pra abrir esse arquivo."
                        }
                    }) { Text("Abrir", color = Fig.TextDim) }
                    TextButton(onClick = { st.saved = null }) { Text("Fechar", color = Fig.TextDim) }
                }
            },
            containerColor = Color(0xFF1B1430),
        )
    }
}

@Composable
private fun DownloadHeader() {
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
                .background(Fig.DownloadBrand),
            contentAlignment = Alignment.Center,
        ) {
            Text("⬇", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                "Baixou",
                style = TextStyle(
                    brush = Fig.DownloadBrand,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                ),
            )
            Text("Vídeos do YouTube, TikTok e Instagram", color = Fig.TextDim, fontSize = 14.sp)
        }
    }
}

private fun duration(totalSec: Int): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

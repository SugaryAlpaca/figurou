package com.figurou.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder

/** Fundo escuro com "auroras" coloridas se movendo devagar. */
@Composable
fun AuroraBackground(content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "aurora")
    val a by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "a",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Fig.Bg)
            .drawBehind {
                val w = size.width
                val h = size.height
                blob(Fig.Violet.copy(alpha = 0.40f), w * (0.10f + 0.50f * a), h * 0.10f, w * 0.95f)
                blob(Fig.Pink.copy(alpha = 0.26f), w * (0.95f - 0.50f * a), h * 0.45f, w * 0.85f)
                blob(Fig.Teal.copy(alpha = 0.18f), w * (0.20f + 0.40f * a), h * 0.95f, w * 0.90f)
            },
        content = content,
    )
}

private fun DrawScope.blob(color: Color, cx: Float, cy: Float, r: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(cx, cy), radius = r),
        radius = r,
        center = Offset(cx, cy),
    )
}

/** Clique com "mola": encolhe um pouquinho ao apertar. */
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "press",
    )
    this
        .scale(s)
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** Fundo xadrez escuro (mostra onde a figurinha é transparente). */
fun Modifier.checker(): Modifier = drawBehind {
    val s = 20.dp.toPx()
    val c1 = Color(0xFF1B1430)
    val c2 = Color(0xFF241B3D)
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = 0f
        var col = 0
        while (x < size.width) {
            drawRect(if ((row + col) % 2 == 0) c1 else c2, Offset(x, y), Size(s, s))
            x += s
            col++
        }
        y += s
        row++
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val base = modifier
        .clip(shape)
        .background(Fig.Card)
        .border(1.dp, Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x11FFFFFF))), shape)
    Box(if (onClick != null) base.pressScale(onClick) else base, content = content)
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    brush: Brush = Fig.Brand,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .pressScale(onClick, enabled)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(brush)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
    }
}

@Composable
fun FigChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        fontSize = 14.sp,
        modifier = Modifier
            .pressScale(onClick)
            .clip(CircleShape)
            .background(if (selected) Fig.Brand else Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x1FFFFFFF))))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

/** Barra de abas de baixo: troca entre o Figurou (figurinhas) e o Audiou (vídeo em áudio). */
@Composable
fun BottomTabs(current: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color(0xE617102B))
                .border(1.dp, Color(0x33FFFFFF), CircleShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TabItem("✦ Figurou", current == 0, Fig.Brand, Modifier.weight(1f)) { if (enabled) onSelect(0) }
            TabItem("🎧 Audiou", current == 1, Fig.AudioBrand, Modifier.weight(1f)) { if (enabled) onSelect(1) }
            TabItem("⬇ Baixou", current == 2, Fig.DownloadBrand, Modifier.weight(1f)) { if (enabled) onSelect(2) }
        }
    }
}

@Composable
private fun TabItem(label: String, selected: Boolean, brush: Brush, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .pressScale(onClick)
            .clip(CircleShape)
            .then(if (selected) Modifier.background(brush) else Modifier)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Fig.TextDim,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

/** Campo de texto no estilo do app. */
@Composable
fun FigTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    suffix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(placeholder, color = Fig.TextDim) },
        suffix = if (suffix != null) ({ Text(suffix, color = Fig.TextDim) }) else null,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Fig.Pink,
            unfocusedBorderColor = Color(0x33FFFFFF),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Fig.Pink,
        ),
        modifier = modifier,
    )
}

/** Janela "Salvar como…": deixa mudar o nome com que o arquivo vai ser salvo. */
@Composable
fun NameDialog(
    title: String,
    name: String,
    ext: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("Nome do arquivo", color = Fig.TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                FigTextField(
                    value = text,
                    onValueChange = { text = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "Nome",
                    suffix = ".$ext",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) {
                Text(confirm, color = Fig.Pink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = Fig.TextDim) }
        },
        containerColor = Color(0xFF1B1430),
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = Fig.TextDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
    )
}

@Composable
fun FigTopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .pressScale(onBack)
                .clip(CircleShape)
                .background(Color(0x1FFFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** Loader do Coil que sabe tocar WebP animado. */
@Composable
fun rememberStickerLoader(): ImageLoader {
    val ctx = LocalContext.current
    return remember { ImageLoader.Builder(ctx).components { add(ImageDecoderDecoder.Factory()) }.build() }
}

@Composable
fun StickerImage(model: Any?, modifier: Modifier = Modifier) {
    AsyncImage(
        model = model,
        imageLoader = rememberStickerLoader(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}

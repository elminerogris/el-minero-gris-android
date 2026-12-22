package com.elminerogris.agente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

data class MgPalette(
    val bg: Color,
    val topBar: Color,
    val card: Color,
    val well: Color,
    val wellDeep: Color,
    val border: Color,
    val borderSubtle: Color,
    val textMain: Color,
    val textSec: Color,
    val textMuted: Color,
    val blue: Color,
    val cyan: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val gold: Color,
    val purple: Color
)

fun paletteFor(light: Boolean): MgPalette = if (light) {
    MgPalette(
        bg = Color(0xFFF1F5F9),
        topBar = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        well = Color(0xFFF8FAFC),
        wellDeep = Color(0xFFE2E8F0),
        border = Color(0xFFCBD5E1),
        borderSubtle = Color(0xFFE2E8F0),
        textMain = Color(0xFF0F172A),
        textSec = Color(0xFF334155),
        textMuted = Color(0xFF64748B),
        blue = Color(0xFF2563EB),
        cyan = Color(0xFF0284C7),
        green = Color(0xFF059669),
        amber = Color(0xFFD97706),
        red = Color(0xFFDC2626),
        gold = Color(0xFFB45309),
        purple = Color(0xFF7C3AED)
    )
} else {
    MgPalette(
        bg = Color(0xFF06080F),
        topBar = Color(0xFF0A0D16),
        card = Color(0xFF0E131E),
        well = Color(0xFF080B12),
        wellDeep = Color(0xFF05070C),
        border = Color(0xFF1C2436),
        borderSubtle = Color(0xFF131926),
        textMain = Color(0xFFF8FAFC),
        textSec = Color(0xFFCBD5E1),
        textMuted = Color(0xFF94A3B8),
        blue = Color(0xFF3366FF),
        cyan = Color(0xFF38BDF8),
        green = Color(0xFF00E676),
        amber = Color(0xFFFFB300),
        red = Color(0xFFFF5252),
        gold = Color(0xFFFFD54F),
        purple = Color(0xFFC084FC)
    )
}

@Composable
fun PageHeaderBanner(
    icon: MgIconType,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color? = null,
    palette: MgPalette,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(palette.blue.copy(alpha = 0.22f), palette.cyan.copy(alpha = 0.14f))
                        )
                    )
                    .border(1.dp, palette.cyan.copy(alpha = 0.4f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                MgVectorIcon(icon = icon, tint = palette.cyan, size = 18.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = title,
                        color = palette.textMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrEmpty() && badgeColor != null) {
                        StatusPillBadge(text = badgeText, color = badgeColor, showDot = true)
                    }
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StatusPillBadge(text: String, color: Color, showDot: Boolean = true) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun ProKpiCard(
    modifier: Modifier = Modifier,
    icon: MgIconType,
    iconTint: Color,
    title: String,
    value: String,
    sub: String,
    valueColor: Color,
    palette: MgPalette,
    progressFraction: Float? = null,
    progressColor: Color? = null,
    onClick: (() -> Unit)? = null,
    customBody: (@Composable ColumnScope.() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(13.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                MgVectorIcon(icon = icon, tint = iconTint, size = 13.dp)
            }
            Text(
                text = title,
                color = palette.textMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (customBody != null) {
            customBody()
        } else {
            Text(
                text = value,
                color = valueColor,
                fontSize = 17.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    color = palette.textSec,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (progressFraction != null) {
            val f = progressFraction.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.wellDeep)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(progressColor ?: valueColor)
                )
            }
        }
    }
}

@Composable
fun SectionCard(
    palette: MgPalette,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(palette.card)
            .border(1.dp, borderColor ?: palette.border, RoundedCornerShape(15.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun VectorActionPill(
    icon: MgIconType,
    palette: MgPalette,
    tint: Color = palette.textMain,
    highlightBorder: Color? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.well)
            .border(1.dp, highlightBorder ?: palette.border, RoundedCornerShape(9.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        MgVectorIcon(icon = icon, tint = tint, size = 17.dp)
    }
}

@Composable
fun GradientActionButton(
    icon: MgIconType,
    label: String,
    palette: MgPalette,
    accent: Color = palette.blue,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.24f), palette.blue.copy(alpha = 0.18f))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(9.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MgVectorIcon(icon = icon, tint = accent, size = 15.dp)
        Text(label, color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun FilterPill(label: String, active: Boolean, palette: MgPalette, accent: Color = palette.blue, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accent.copy(alpha = 0.18f) else palette.well)
            .border(1.dp, if (active) accent else palette.border, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) accent else palette.textMuted,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun ControlActionTile(
    modifier: Modifier = Modifier,
    icon: MgIconType,
    label: String,
    accent: Color,
    palette: MgPalette,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent.copy(alpha = 0.24f) else accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = if (active) 0.85f else 0.45f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        MgVectorIcon(icon = icon, tint = accent, size = 15.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    palette: MgPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, color = palette.textMuted, fontSize = 11.sp, lineHeight = 14.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.blue,
                uncheckedThumbColor = palette.textMuted,
                uncheckedTrackColor = palette.wellDeep
            )
        )
    }
}

@Composable
fun InfoPairRow(label: String, value: String, palette: MgPalette, valueColor: Color = palette.textMain) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textMuted, fontSize = 12.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    label: String? = null,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!label.isNullOrEmpty()) {
            Text(label, color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.well)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(placeholder, color = palette.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textMain, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(palette.blue),
                    visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
                        imeAction = imeAction
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
    }
}

data class InfoTipData(
    val titulo: String,
    val desc: String,
    val rango: String = "",
    val accion: String = ""
)

@Composable
fun SmartInfoTooltipDialog(
    tip: InfoTipData,
    palette: MgPalette,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.card)
                .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tip.titulo,
                    color = palette.textMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "✕",
                    color = palette.textMuted,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable { onDismiss() }.padding(start = 8.dp, top = 2.dp, bottom = 2.dp)
                )
            }
            Text(
                text = tip.desc,
                color = palette.textSec,
                fontSize = 12.sp,
                lineHeight = 16.5.sp
            )
            if (tip.rango.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.blue.copy(alpha = 0.10f))
                        .border(1.dp, palette.blue.copy(alpha = 0.30f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tip.rango,
                        color = palette.cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 15.sp
                    )
                }
            }
            if (tip.accion.isNotEmpty()) {
                Text(
                    text = tip.accion,
                    color = palette.green,
                    fontSize = 10.8.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Entendido", color = palette.cyan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Indicador de deslizamiento horizontal: 3 flechas mirando a la izquierda (< < <)
 * encendiéndose en ola derecha -> izquierda: 3ra -> 2da -> 1ra -> 3ra.
 * Desaparece en cuanto el usuario recorre la fila hacia la derecha y vuelve a aparecer al recargar.
 */
@Composable
fun BlinkingLeftChevrons(
    scrollState: ScrollState,
    reloadKey: Any,
    fadeBg: Color,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var dismissed by remember(reloadKey) { mutableStateOf(false) }
    LaunchedEffect(scrollState.value) {
        if (scrollState.value > 12) {
            dismissed = true
        }
    }
    var blinkStep by remember(reloadKey) { mutableStateOf(0) }
    LaunchedEffect(dismissed) {
        if (dismissed) return@LaunchedEffect
        while (true) {
            delay(320L)
            blinkStep = (blinkStep + 1) % 3
        }
    }

    if (!dismissed && scrollState.maxValue > 8) {
        val litIdx = 2 - blinkStep // 2 (3ra) -> 1 (2da) -> 0 (1ra) -> 2 (3ra)
        Row(
            modifier = modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, fadeBg.copy(alpha = 0.94f), fadeBg)
                    )
                )
                .clickable {
                    scope.launch {
                        val target = (scrollState.value + 240).coerceAtMost(scrollState.maxValue)
                        scrollState.animateScrollTo(target)
                    }
                }
                .padding(start = 14.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            for (idxArrow in 0 until 3) {
                val isLit = (litIdx == idxArrow)
                val arrowCol = if (isLit) tint else tint.copy(alpha = 0.28f)
                Canvas(modifier = Modifier.size(width = 7.dp, height = 12.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.8f, size.height * 0.15f)
                        lineTo(size.width * 0.18f, size.height * 0.5f)
                        lineTo(size.width * 0.8f, size.height * 0.85f)
                    }
                    drawPath(
                        path = p,
                        color = arrowCol,
                        style = Stroke(width = if (isLit) 2.1.dp.toPx() else 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

data class QuickRailItem(
    val indexTag: String,
    val label: String,
    val icon: MgIconType,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun HairlineQuickActionRail(
    items: List<QuickRailItem>,
    palette: MgPalette,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
    ) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(palette.borderSubtle)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { item.onClick() }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.indexTag,
                        color = palette.cyan.copy(alpha = 0.85f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(item.tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = item.icon, tint = item.tint, size = 12.dp)
                    }
                }
                Text(
                    text = item.label,
                    color = palette.textMain,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ProMetallicButton(
    text: String,
    onClick: () -> Unit,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true
) {
    val active = enabled && !loading
    val borderBrush = Brush.horizontalGradient(
        colors = listOf(palette.blue, palette.cyan, Color(0xFF818CF8), palette.blue)
    )
    val surfaceBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFF0A1328), Color(0xFF102042), Color(0xFF0B152A))
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(borderBrush)
            .padding(1.2.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(surfaceBrush)
            .clickable(enabled = active) { onClick() }
            .padding(start = 20.dp, end = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = text,
                color = if (active) Color.White else Color.White.copy(alpha = 0.7f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(palette.cyan, palette.blue)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = Color(0xFF05070C),
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Canvas(modifier = Modifier.size(15.dp)) {
                        val cy = size.height * 0.5f
                        drawLine(
                            color = Color(0xFF05070C),
                            start = Offset(size.width * 0.16f, cy),
                            end = Offset(size.width * 0.82f, cy),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val head = Path().apply {
                            moveTo(size.width * 0.56f, size.height * 0.22f)
                            lineTo(size.width * 0.84f, cy)
                            lineTo(size.width * 0.56f, size.height * 0.78f)
                        }
                        drawPath(
                            path = head,
                            color = Color(0xFF05070C),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FleetPowerTelemetryCard(
    palette: MgPalette,
    dash: AppDashboardData,
    onOpenMiner: (MineroItem) -> Unit,
    onGoToMineros: () -> Unit
) {
    val r = dash.resumen
    val allMiners = dash.mineros
    val onlineList = remember(allMiners) { allMiners.filter { it.online }.sortedByDescending { it.hashrate } }
    val warnList = remember(onlineList) { onlineList.filter { it.tempMax >= 78 || it.wdCuarentena } }
    val optimalCount = (onlineList.size - warnList.size).coerceAtLeast(0)
    val warnCount = warnList.size
    val offlineCount = (allMiners.size - onlineList.size).coerceAtLeast(0)
    val totalCount = allMiners.size.coerceAtLeast(1)
    val effJTh = if (r.hashrateTh > 0.1) (r.consumoKw * 1000.0) / r.hashrateTh else 0.0
    val maxTempOnline = onlineList.maxOfOrNull { it.tempMax } ?: 0
    val avgTempOnline = if (onlineList.isNotEmpty()) onlineList.map { it.tempMax }.average().toInt() else 0
    val maxMinerHr = (onlineList.firstOrNull()?.hashrate ?: 1.0).coerceAtLeast(1.0)

    SectionCard(palette = palette) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TELEMETRÍA DE FLOTA EN VIVO",
                    color = palette.cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = "Salud térmica y carga por ASIC",
                    color = palette.textMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            StatusPillBadge(
                text = "${r.online}/${r.total} ACTIVOS",
                color = if (r.online > 0) palette.green else palette.red
            )
        }

        // Segmented Fleet Distribution Canvas Bar
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.wellDeep)
            ) {
                val w = size.width
                val h = size.height
                if (allMiners.isEmpty()) {
                    drawRoundRect(
                        color = palette.border,
                        cornerRadius = CornerRadius(h / 2f, h / 2f)
                    )
                } else {
                    var xCursor = 0f
                    val segs = listOf(
                        optimalCount to palette.green,
                        warnCount to palette.amber,
                        offlineCount to palette.red.copy(alpha = 0.45f)
                    )
                    segs.forEach { (count, col) ->
                        if (count > 0) {
                            val segW = (w * (count.toFloat() / totalCount.toFloat())).coerceAtLeast(4f)
                            drawRect(
                                color = col,
                                topLeft = Offset(xCursor, 0f),
                                size = Size(segW.coerceAtMost(w - xCursor), h)
                            )
                            xCursor += segW
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Óptimos: $optimalCount", color = palette.green, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Text("Alerta térmica: $warnCount", color = if (warnCount > 0) palette.amber else palette.textMuted, fontSize = 10.5.sp)
                Text("Offline: $offlineCount", color = if (offlineCount > 0) palette.red else palette.textMuted, fontSize = 10.5.sp)
            }
        }

        if (onlineList.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                onlineList.take(4).forEach { m ->
                    val frac = (m.hashrate / maxMinerHr).toFloat().coerceIn(0.08f, 1f)
                    val tempCol = when {
                        m.tempMax >= 80 -> palette.red
                        m.tempMax >= 72 -> palette.amber
                        else -> palette.green
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMiner(m) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = m.nombre.ifBlank { m.ip },
                            color = palette.textMain,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(64.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.wellDeep)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(listOf(palette.blue, palette.cyan))
                                    )
                            )
                        }
                        Text(
                            text = "${String.format(Locale.US, "%.1f", m.hashrate)} TH",
                            color = palette.cyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${m.tempMax}°C",
                            color = tempCol,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                if (onlineList.size > 4) {
                    Text(
                        text = "+ ${onlineList.size - 4} mineros activos más ›",
                        color = palette.cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onGoToMineros() }
                    )
                }
            }
        }

        // Hairline 3-col technical readout
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.well)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
        ) {
            listOf(
                Triple("POTENCIA", "${String.format(Locale.US, "%.2f", r.consumoKw)} kW", palette.purple),
                Triple("EFICIENCIA", if (effJTh > 0.0) "${String.format(Locale.US, "%.1f", effJTh)} J/TH" else "-- J/TH", palette.cyan),
                Triple("TEMP MED/MÁX", "${avgTempOnline}°/${maxTempOnline}°C", if (maxTempOnline >= 80) palette.red else palette.green)
            ).forEachIndexed { idx, (k, v, c) ->
                if (idx > 0) {
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.borderSubtle))
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(k, color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(v, color = c, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
        }
    }
}

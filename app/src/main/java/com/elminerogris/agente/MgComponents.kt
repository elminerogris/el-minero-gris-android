package com.elminerogris.agente

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
        bg = Color(0xFF0D0F17),
        topBar = Color(0xFF12141F),
        card = Color(0xFF161926),
        well = Color(0xFF0A0C12),
        wellDeep = Color(0xFF07090F),
        border = Color(0xFF25283A),
        borderSubtle = Color(0xFF1E2233),
        textMain = Color(0xFFFFFFFF),
        textSec = Color(0xFFCBD5E1),
        textMuted = Color(0xFF9499B0),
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
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, borderColor ?: palette.border, RoundedCornerShape(14.dp))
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!label.isNullOrEmpty()) {
            Text(label, color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.well)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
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
    }
}

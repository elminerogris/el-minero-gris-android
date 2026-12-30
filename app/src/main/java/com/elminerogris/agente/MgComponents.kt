package com.elminerogris.agente

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text as semanticsText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
private fun SingleLineAutoFitLayout(
    candidates: List<AnnotatedString>,
    baseColor: Color,
    maxFontSize: TextUnit,
    minFontSize: TextUnit,
    fontWeight: FontWeight,
    fontFamily: FontFamily?,
    textAlign: TextAlign,
    letterSpacing: TextUnit,
    textDecoration: TextDecoration?,
    style: TextStyle,
    safetyPaddingDp: Dp,
    modifier: Modifier
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 24)
    val density = LocalDensity.current
    val cleanCands = remember(candidates) {
        candidates.filter { it.isNotEmpty() }.ifEmpty { listOf(AnnotatedString("")) }
    }
    val padPx = with(density) { safetyPaddingDp.toPx() }
    val lastLayoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    val lastTextRef = remember(cleanCands) { arrayOf(cleanCands.first()) }

    val measurePolicy = remember(
        cleanCands,
        baseColor,
        maxFontSize,
        minFontSize,
        fontWeight,
        fontFamily,
        textAlign,
        letterSpacing,
        textDecoration,
        style,
        padPx
    ) {
        val maxV = maxFontSize.value
        val minV = minFontSize.value.coerceAtMost(maxV)

        fun buildStyle(spSize: Float): TextStyle = style.merge(
            TextStyle(
                color = baseColor,
                fontSize = spSize.sp,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                letterSpacing = letterSpacing,
                textDecoration = textDecoration
            )
        )

        fun fitLayout(availWidthPx: Int): Pair<AnnotatedString, TextLayoutResult> {
            val hasBound = availWidthPx > 0 && availWidthPx < Int.MAX_VALUE / 2
            if (!hasBound) {
                val firstCand = cleanCands.first()
                val res = textMeasurer.measure(
                    text = firstCand,
                    style = buildStyle(maxV),
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints()
                )
                return firstCand to res
            }
            val limitPx = (availWidthPx - padPx).coerceAtLeast(1f)
            for (cand in cleanCands) {
                var cur = maxV
                while (cur >= minV - 0.01f) {
                    val res = textMeasurer.measure(
                        text = cand,
                        style = buildStyle(cur),
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints()
                    )
                    if (res.size.width <= limitPx) {
                        return cand to res
                    }
                    cur -= 0.35f
                }
            }
            val fallbackCand = cleanCands.last()
            val fallbackRes = textMeasurer.measure(
                text = fallbackCand,
                style = buildStyle(minV),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = limitPx.toInt().coerceAtLeast(1))
            )
            return fallbackCand to fallbackRes
        }

        object : MeasurePolicy {
            override fun MeasureScope.measure(
                measurables: List<Measurable>,
                constraints: Constraints
            ): MeasureResult {
                val availW = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
                val (cand, lr) = fitLayout(availW)
                lastTextRef[0] = cand
                lastLayoutRef[0] = lr
                val w = lr.size.width.coerceIn(constraints.minWidth, constraints.maxWidth)
                val h = lr.size.height.coerceIn(constraints.minHeight, constraints.maxHeight)
                val firstBase = lr.firstBaseline.roundToInt()
                val lastBase = lr.lastBaseline.roundToInt()
                return layout(
                    width = w,
                    height = h,
                    alignmentLines = mapOf(
                        FirstBaseline to firstBase,
                        LastBaseline to lastBase
                    )
                ) {}
            }

            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int
            ): Int {
                val minW = textMeasurer.measure(
                    text = cleanCands.last(),
                    style = buildStyle(minV),
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints()
                ).size.width
                return minW + padPx.roundToInt().coerceAtLeast(0)
            }

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int
            ): Int {
                val maxW = textMeasurer.measure(
                    text = cleanCands.first(),
                    style = buildStyle(maxV),
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints()
                ).size.width
                return maxW + padPx.roundToInt().coerceAtLeast(0)
            }

            override fun IntrinsicMeasureScope.minIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int
            ): Int {
                val availW = if (width == Constraints.Infinity || width <= 0) Int.MAX_VALUE else width
                return fitLayout(availW).second.size.height
            }

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int
            ): Int = minIntrinsicHeight(measurables, width)
        }
    }

    Layout(
        measurePolicy = measurePolicy,
        modifier = modifier
            .semantics { semanticsText = lastTextRef[0] }
            .drawBehind {
                val lr = lastLayoutRef[0] ?: return@drawBehind
                val xOff = when (textAlign) {
                    TextAlign.Center -> ((size.width - lr.size.width) / 2f).coerceAtLeast(0f)
                    TextAlign.End -> (size.width - lr.size.width).coerceAtLeast(0f)
                    else -> 0f
                }
                val yOff = ((size.height - lr.size.height) / 2f).coerceAtLeast(0f)
                drawText(textLayoutResult = lr, topLeft = Offset(xOff, yOff))
            }
    )
}

@Composable
fun MgCloseIconButton(
    palette: MgPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    tint: Color = palette.textSec
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.well)
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(13.dp)) {
            val s = StrokeCap.Round
            val sw = 2.1.dp.toPx()
            drawLine(
                color = tint,
                start = Offset(1.5f, 1.5f),
                end = Offset(this.size.width - 1.5f, this.size.height - 1.5f),
                strokeWidth = sw,
                cap = s
            )
            drawLine(
                color = tint,
                start = Offset(this.size.width - 1.5f, 1.5f),
                end = Offset(1.5f, this.size.height - 1.5f),
                strokeWidth = sw,
                cap = s
            )
        }
    }
}

@Composable
fun ProportionalAutoRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 5.dp,
    fillWidth: Boolean = true,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }
        val n = measurables.size
        val gapPx = spacing.roundToPx().coerceAtLeast(0)
        val totalGapPx = gapPx * (n - 1).coerceAtLeast(0)
        val availW = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - totalGapPx).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }
        val maxChildH = if (constraints.hasBoundedHeight) constraints.maxHeight else Constraints.Infinity
        val prefWidths = IntArray(n) { i ->
            measurables[i].maxIntrinsicWidth(maxChildH).coerceAtLeast(1)
        }
        val sumPref = prefWidths.sum()
        val shouldExpand = fillWidth && constraints.hasFixedWidth && availW != Int.MAX_VALUE
        val allocated = IntArray(n)
        if (availW == Int.MAX_VALUE || (sumPref <= availW && !shouldExpand)) {
            for (i in 0 until n) allocated[i] = prefWidths[i]
        } else if (sumPref <= availW) {
            val extra = availW - sumPref
            var used = 0
            for (i in 0 until n) {
                if (i == n - 1) {
                    allocated[i] = (availW - used).coerceAtLeast(1)
                } else {
                    val share = ((extra.toLong() * prefWidths[i]) / sumPref.coerceAtLeast(1)).toInt()
                    allocated[i] = (prefWidths[i] + share).coerceAtLeast(1)
                    used += allocated[i]
                }
            }
        } else {
            var used = 0
            for (i in 0 until n) {
                if (i == n - 1) {
                    allocated[i] = (availW - used).coerceAtLeast(1)
                } else {
                    val share = ((availW.toLong() * prefWidths[i]) / sumPref.coerceAtLeast(1)).toInt()
                    allocated[i] = share.coerceAtLeast(1)
                    used += allocated[i]
                }
            }
        }
        val useBoundedMin = availW != Int.MAX_VALUE && (shouldExpand || sumPref > availW)
        val placeables = measurables.mapIndexed { idx, m ->
            val w = allocated[idx].coerceAtLeast(1)
            m.measure(
                Constraints(
                    minWidth = if (useBoundedMin) w else 0,
                    maxWidth = w,
                    minHeight = constraints.minHeight,
                    maxHeight = maxChildH
                )
            )
        }
        val rowHeight = placeables.maxOfOrNull { it.height }?.coerceIn(constraints.minHeight, maxChildH) ?: constraints.minHeight
        val layoutWidth = if (shouldExpand) {
            constraints.maxWidth
        } else {
            val rawW = (placeables.sumOf { it.width } + totalGapPx)
            if (constraints.hasBoundedWidth) rawW.coerceIn(constraints.minWidth, constraints.maxWidth)
            else rawW.coerceAtLeast(constraints.minWidth)
        }
        layout(layoutWidth, rowHeight) {
            var x = 0
            placeables.forEach { p ->
                val y = verticalAlignment.align(p.height, rowHeight)
                p.placeRelative(x, y)
                x += p.width + gapPx
            }
        }
    }
}

@Composable
fun AutoSizeSingleLineText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    minFontSize: TextUnit = 8.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    fontFamily: FontFamily? = null,
    textAlign: TextAlign = TextAlign.Start,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    style: TextStyle = TextStyle.Default,
    safetyPaddingDp: Dp = 1.dp,
    modifier: Modifier = Modifier
) {
    val cands = remember(text) { listOf(AnnotatedString(text)) }
    SingleLineAutoFitLayout(
        candidates = cands,
        baseColor = color,
        maxFontSize = maxFontSize,
        minFontSize = minFontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        textAlign = textAlign,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        style = style,
        safetyPaddingDp = safetyPaddingDp,
        modifier = modifier
    )
}

@Composable
fun AutoSizeSingleLineAnnotatedText(
    text: AnnotatedString,
    maxFontSize: TextUnit,
    minFontSize: TextUnit = 8.5.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    fontFamily: FontFamily? = null,
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle = TextStyle.Default,
    safetyPaddingDp: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val cands = remember(text) { listOf(text) }
    SingleLineAutoFitLayout(
        candidates = cands,
        baseColor = Color.Unspecified,
        maxFontSize = maxFontSize,
        minFontSize = minFontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        textAlign = textAlign,
        letterSpacing = TextUnit.Unspecified,
        textDecoration = null,
        style = style,
        safetyPaddingDp = safetyPaddingDp,
        modifier = modifier
    )
}

@Composable
fun AdaptiveCandidateText(
    candidates: List<String>,
    color: Color,
    maxFontSize: TextUnit,
    minFontSize: TextUnit = 7.2.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    fontFamily: FontFamily? = null,
    textAlign: TextAlign = TextAlign.Start,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    safetyPaddingDp: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val cands = remember(candidates) { candidates.map { AnnotatedString(it) } }
    SingleLineAutoFitLayout(
        candidates = cands,
        baseColor = color,
        maxFontSize = maxFontSize,
        minFontSize = minFontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        textAlign = textAlign,
        letterSpacing = letterSpacing,
        textDecoration = null,
        style = TextStyle.Default,
        safetyPaddingDp = safetyPaddingDp,
        modifier = modifier
    )
}

@Composable
fun ThemedInlineAnnouncementBanner(
    visible: Boolean,
    icon: MgIconType,
    title: String,
    message: String,
    badgeText: String = "",
    accent: Color,
    palette: MgPalette,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(180)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.13f))
                .border(1.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                MgVectorIcon(icon = icon, tint = accent, size = 15.dp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badgeText.isNotEmpty()) {
                        Text(
                            text = badgeText,
                            color = accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent.copy(alpha = 0.18f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = message,
                    color = palette.textSec,
                    fontSize = 10.5.sp,
                    lineHeight = 13.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.well.copy(alpha = 0.7f))
                    .clickable { onDismiss() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                MgVectorIcon(icon = MgIconType.CLOSE, tint = palette.textMuted, size = 12.dp)
            }
        }
    }
}

enum class HwSeverity { NORMAL, WARNING, CRITICAL }

data class HwRateInfo(
    val count: Int,
    val deltaSec: Long,
    val perSec: Double,
    val perMin: Double,
    val perHour: Double,
    val hwPct: Double?,
    val severity: HwSeverity,
    val rateOnlyText: String,
    val compactText: String,
    val pctText: String?,
    val severityLabel: String
)

fun computeHwErrorPercentage(
    errCount: Int,
    deltaSec: Long,
    hashrate: Double,
    unidad: String
): Double? {
    if (errCount < 0 || deltaSec <= 0L || hashrate <= 0.0) return null
    val uLow = unidad.trim().lowercase()
    val diff1PerUnitSec = when {
        uLow.startsWith("th") -> 232.83064365386963 // 10^12 / 2^32
        uLow.startsWith("gh") -> 0.23283064365386963 // 10^9 / 2^32
        uLow.startsWith("mh") -> 0.00023283064365386963 // 10^6 / 2^32
        else -> return null
    }
    val expectedDiff1Work = hashrate * diff1PerUnitSec * deltaSec.toDouble()
    if (expectedDiff1Work <= 0.0) return null
    return (errCount.toDouble() / (expectedDiff1Work + errCount.toDouble())) * 100.0
}

fun formatHwPercentage(hwPct: Double?): String? {
    if (hwPct == null) return null
    return when {
        hwPct <= 0.0 -> "0%"
        hwPct < 0.0001 -> "<0.0001%"
        hwPct < 0.01 -> String.format(Locale.US, "%.4f%%", hwPct)
        hwPct < 1.0 -> String.format(Locale.US, "%.3f%%", hwPct)
        else -> String.format(Locale.US, "%.2f%%", hwPct)
    }
}

fun computeHwRateInfo(
    errCount: Int,
    deltaSec: Long,
    hashrate: Double = 0.0,
    unidad: String = "TH/s"
): HwRateInfo {
    val safeErr = errCount.coerceAtLeast(0)
    val safeSec = deltaSec.coerceAtLeast(1L)
    val perSec = safeErr.toDouble() / safeSec.toDouble()
    val perMin = perSec * 60.0
    val perHour = perSec * 3600.0

    val hwPct = computeHwErrorPercentage(safeErr, safeSec, hashrate, unidad)
    val pctText = formatHwPercentage(hwPct)

    val severity = when {
        perSec > 2.0 || (hwPct != null && hwPct >= 0.5) -> HwSeverity.CRITICAL
        perSec >= 0.5 || (hwPct != null && hwPct >= 0.05) -> HwSeverity.WARNING
        else -> HwSeverity.NORMAL
    }

    val rateOnlyText = when {
        safeErr == 0 -> "0/min"
        perSec >= 1.0 -> "${String.format(Locale.US, "%.1f", perSec)}/s"
        perMin >= 1.0 -> {
            val rounded = perMin.roundToInt()
            if (abs(perMin - rounded) < 0.05) "${rounded}/min"
            else "${String.format(Locale.US, "%.1f", perMin)}/min"
        }
        perMin >= 0.1 -> "${String.format(Locale.US, "%.1f", perMin)}/min"
        else -> "${perHour.roundToInt().coerceAtLeast(1)}/h"
    }

    val compactText = "$safeErr ($rateOnlyText)"
    val sevLbl = when (severity) {
        HwSeverity.CRITICAL -> mTr("Crítico")
        HwSeverity.WARNING -> mTr("Revisar")
        HwSeverity.NORMAL -> mTr("Normal")
    }

    return HwRateInfo(
        count = safeErr,
        deltaSec = safeSec,
        perSec = perSec,
        perMin = perMin,
        perHour = perHour,
        hwPct = hwPct,
        severity = severity,
        rateOnlyText = rateOnlyText,
        compactText = compactText,
        pctText = pctText,
        severityLabel = sevLbl
    )
}

fun hwSeverityColor(
    severity: HwSeverity,
    palette: MgPalette,
    count: Int = 0,
    isLightTheme: Boolean = false
): Color = when (severity) {
    HwSeverity.CRITICAL -> palette.red
    HwSeverity.WARNING -> palette.amber
    HwSeverity.NORMAL -> if (count <= 0) palette.textMuted else if (isLightTheme) Color(0xFF059669) else Color(0xFF34D399)
}

fun parseUptimeToSeconds(uptime: String): Long? {
    val clean = uptime.trim().lowercase()
    if (clean.isEmpty() || clean == "-") return null
    var total = 0L
    var matched = false
    Regex("(\\d+)\\s*d").find(clean)?.let {
        total += (it.groupValues[1].toLongOrNull() ?: 0L) * 86400L
        matched = true
    }
    Regex("(\\d+)\\s*h").find(clean)?.let {
        total += (it.groupValues[1].toLongOrNull() ?: 0L) * 3600L
        matched = true
    }
    Regex("(\\d+)\\s*m").find(clean)?.let {
        total += (it.groupValues[1].toLongOrNull() ?: 0L) * 60L
        matched = true
    }
    Regex("(\\d+)\\s*s").find(clean)?.let {
        total += (it.groupValues[1].toLongOrNull() ?: 0L)
        matched = true
    }
    return if (matched && total > 0L) total else null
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AutoSizeSingleLineText(
                        text = title,
                        color = palette.textMain,
                        maxFontSize = 15.sp,
                        minFontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (!badgeText.isNullOrEmpty() && badgeColor != null) {
                        StatusPillBadge(text = badgeText, color = badgeColor, showDot = true)
                    }
                }
                if (subtitle.isNotEmpty()) {
                    AutoSizeSingleLineText(
                        text = subtitle,
                        color = palette.textMuted,
                        maxFontSize = 11.sp,
                        minFontSize = 9.sp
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
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
            fontSize = 9.8.sp,
            fontWeight = FontWeight.Bold,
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
    titleCandidates: List<String> = emptyList(),
    onClick: (() -> Unit)? = null,
    customBody: (@Composable ColumnScope.() -> Unit)? = null
) {
    val labelOpts = remember(title, titleCandidates) {
        if (titleCandidates.isNotEmpty()) titleCandidates else listOf(title)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(13.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            AdaptiveCandidateText(
                candidates = labelOpts,
                color = palette.textMuted,
                maxFontSize = 10.5.sp,
                minFontSize = 7.8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }
        if (customBody != null) {
            customBody()
        } else {
            AutoSizeSingleLineText(
                text = value,
                color = valueColor,
                maxFontSize = 17.5.sp,
                minFontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            if (sub.isNotEmpty()) {
                AutoSizeSingleLineText(
                    text = sub,
                    color = palette.textSec,
                    maxFontSize = 11.sp,
                    minFontSize = 8.8.sp
                )
            }
        }
        if (progressFraction != null) {
            val animF by animateFloatAsState(
                targetValue = progressFraction.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                label = "kpiProgress"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.wellDeep)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animF)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(progressColor ?: valueColor)
                )
            }
        }
    }
}

@Composable
fun CompactResumenKpiCard(
    modifier: Modifier = Modifier,
    icon: MgIconType,
    iconTint: Color,
    titleCandidates: List<String>,
    value: String,
    sub: String,
    valueColor: Color,
    palette: MgPalette,
    progressFraction: Float? = null,
    progressColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AdaptiveCandidateText(
                candidates = titleCandidates,
                color = palette.textMuted,
                maxFontSize = 9.5.sp,
                minFontSize = 7.0.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                MgVectorIcon(icon = icon, tint = iconTint, size = 12.dp)
            }
        }
        AutoSizeSingleLineText(
            text = value,
            color = valueColor,
            maxFontSize = 16.sp,
            minFontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Spacer(modifier = Modifier.weight(1f, fill = true))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (sub.isNotEmpty()) {
                AutoSizeSingleLineText(
                    text = sub,
                    color = palette.textSec,
                    maxFontSize = 10.sp,
                    minFontSize = 7.2.sp
                )
            }
            if (progressFraction != null) {
                val animF by animateFloatAsState(
                    targetValue = progressFraction.coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "compactKpiProgress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.wellDeep)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animF)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(progressColor ?: valueColor)
                    )
                }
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
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        MgVectorIcon(icon = icon, tint = accent, size = 14.dp)
        Text(label, color = palette.textMain, fontSize = 11.2.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) accent else palette.textMuted,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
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
        AutoSizeSingleLineText(
            text = label,
            color = accent,
            maxFontSize = 12.sp,
            minFontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false)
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
        AutoSizeSingleLineText(
            text = label,
            color = palette.textMuted,
            maxFontSize = 12.sp,
            minFontSize = 9.5.sp,
            modifier = Modifier.weight(0.95f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        AutoSizeSingleLineText(
            text = value,
            color = valueColor,
            maxFontSize = 12.sp,
            minFontSize = 9.5.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.05f)
        )
    }
}

@Suppress("DEPRECATION")
@Composable
fun ProInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    label: String? = null,
    isPassword: Boolean = false,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    autoCorrect: Boolean? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onNext: (() -> Unit)? = null,
    onDone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    val resolvedAutoCorrect = autoCorrect ?: (!isPassword &&
        keyboardType != KeyboardType.Email &&
        keyboardType != KeyboardType.Password &&
        keyboardType != KeyboardType.Uri &&
        keyboardType != KeyboardType.Number)
    val effectiveKbType = if (isPassword) KeyboardType.Password else keyboardType
    fun triggerNext() {
        if (onNext != null) onNext() else focusManager.moveFocus(FocusDirection.Down)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!label.isNullOrEmpty()) {
            Text(label, color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.well)
                .border(1.dp, if (isError) palette.red.copy(alpha = 0.7f) else palette.border, RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    try { focusRequester.requestFocus() } catch (_: Exception) {}
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(modifier = Modifier.width(8.dp))
            }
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
                        capitalization = capitalization,
                        autoCorrect = resolvedAutoCorrect,
                        keyboardType = effectiveKbType,
                        imeAction = imeAction
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { triggerNext() },
                        onDone = { onDone?.invoke() ?: focusManager.clearFocus() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { kev ->
                            if (kev.type == KeyEventType.KeyUp && (kev.key == Key.Enter || kev.key == Key.NumPadEnter)) {
                                if (imeAction == ImeAction.Done) {
                                    onDone?.invoke()
                                } else {
                                    triggerNext()
                                }
                                true
                            } else {
                                false
                            }
                        }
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

class InfoAnchorState {
    var lastTapWindowPos: Offset? by mutableStateOf(null)
}

val LocalInfoAnchorState = compositionLocalOf<InfoAnchorState?> { null }

@Composable
fun TrackInfoTapHost(
    anchorState: InfoAnchorState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = modifier
            .onGloballyPositioned { rootCoords = it }
            .pointerInput(anchorState) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val down = ev.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) {
                            val c = rootCoords
                            anchorState.lastTapWindowPos = if (c != null && c.isAttached) {
                                c.localToWindow(down.position)
                            } else {
                                down.position
                            }
                        }
                    }
                }
            },
        content = content
    )
}

private class TooltipPlacementMeta {
    var placedAbove: Boolean = true
    var caretLocalX: Float = 0f
}

@Composable
fun SmartInfoTooltipDialog(
    tip: InfoTipData,
    palette: MgPalette,
    onDismiss: () -> Unit
) {
    val anchorState = LocalInfoAnchorState.current
    val tapSnapshot = remember(tip) { anchorState?.lastTapWindowPos }
    val density = LocalDensity.current
    val placementMeta = remember(tip) { TooltipPlacementMeta() }

    val gapPx = with(density) { 6.dp.toPx().roundToInt() }
    val halfTargetPx = with(density) { 12.dp.toPx().roundToInt() }
    val sideMarginPx = with(density) { 12.dp.toPx().roundToInt() }
    val safeTopPx = with(density) { 46.dp.toPx().roundToInt() }
    val caretGuardPx = with(density) { 18.dp.toPx() }
    val fallbackTopPx = with(density) { 78.dp.toPx().roundToInt() }

    val posProvider = remember(tapSnapshot, density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                if (tapSnapshot == null) {
                    val xCenter = ((windowSize.width - popupContentSize.width) / 2)
                        .coerceIn(sideMarginPx, (windowSize.width - popupContentSize.width - sideMarginPx).coerceAtLeast(sideMarginPx))
                    placementMeta.placedAbove = true
                    placementMeta.caretLocalX = -1f
                    return IntOffset(xCenter, fallbackTopPx)
                }
                val ax = tapSnapshot.x.roundToInt()
                val anchorTopY = tapSnapshot.y.roundToInt() - halfTargetPx
                val anchorBotY = tapSnapshot.y.roundToInt() + halfTargetPx
                val desiredAboveY = anchorTopY - popupContentSize.height - gapPx
                val maxBelowY = (windowSize.height - popupContentSize.height - sideMarginPx).coerceAtLeast(safeTopPx)
                val placeAbove = desiredAboveY >= safeTopPx || (anchorBotY + gapPx) > maxBelowY
                val outY = if (placeAbove) {
                    desiredAboveY.coerceAtLeast(safeTopPx)
                } else {
                    (anchorBotY + gapPx).coerceAtMost(maxBelowY)
                }
                val maxX = (windowSize.width - popupContentSize.width - sideMarginPx).coerceAtLeast(sideMarginPx)
                val outX = (ax - popupContentSize.width / 2).coerceIn(sideMarginPx, maxX)
                placementMeta.placedAbove = placeAbove
                placementMeta.caretLocalX = (tapSnapshot.x - outX.toFloat())
                    .coerceIn(caretGuardPx, (popupContentSize.width.toFloat() - caretGuardPx).coerceAtLeast(caretGuardPx))
                return IntOffset(outX, outY)
            }
        }
    }

    Popup(
        popupPositionProvider = posProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        val cardBg = palette.card.copy(alpha = 0.96f)
        val borderCol = palette.cyan.copy(alpha = 0.42f)
        val caretW = with(density) { 12.dp.toPx() }
        val caretH = with(density) { 7.dp.toPx() }
        val strokeW = with(density) { 1.dp.toPx() }

        Box(
            modifier = Modifier
                .widthIn(min = 210.dp, max = 310.dp)
                .drawBehind {
                    val cx = placementMeta.caretLocalX
                    if (cx > 0f) {
                        val halfW = caretW * 0.5f
                        val padY = caretH
                        if (placementMeta.placedAbove) {
                            val baseY = size.height - padY
                            val tipY = size.height
                            val tri = Path().apply {
                                moveTo(cx - halfW, baseY - strokeW)
                                lineTo(cx, tipY)
                                lineTo(cx + halfW, baseY - strokeW)
                                close()
                            }
                            drawPath(tri, cardBg)
                            drawLine(borderCol, Offset(cx - halfW, baseY), Offset(cx, tipY), strokeWidth = strokeW)
                            drawLine(borderCol, Offset(cx, tipY), Offset(cx + halfW, baseY), strokeWidth = strokeW)
                        } else {
                            val baseY = padY
                            val tipY = 0f
                            val tri = Path().apply {
                                moveTo(cx - halfW, baseY + strokeW)
                                lineTo(cx, tipY)
                                lineTo(cx + halfW, baseY + strokeW)
                                close()
                            }
                            drawPath(tri, cardBg)
                            drawLine(borderCol, Offset(cx - halfW, baseY), Offset(cx, tipY), strokeWidth = strokeW)
                            drawLine(borderCol, Offset(cx, tipY), Offset(cx + halfW, baseY), strokeWidth = strokeW)
                        }
                    }
                }
                .padding(vertical = 7.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(cardBg)
                    .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                    .drawBehind {
                        drawRect(
                            color = palette.cyan.copy(alpha = 0.85f),
                            size = Size(3.dp.toPx(), size.height)
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            ) {
                Column(
                    modifier = Modifier.padding(start = 13.dp, end = 11.dp, top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tip.titulo,
                            color = palette.textMain,
                            fontSize = 11.8.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "✕",
                            color = palette.textMuted.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable { onDismiss() }
                                .padding(start = 8.dp, top = 1.dp, bottom = 1.dp)
                        )
                    }
                    Text(
                        text = tip.desc,
                        color = palette.textSec,
                        fontSize = 10.8.sp,
                        lineHeight = 14.5.sp
                    )
                    if (tip.rango.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.blue.copy(alpha = 0.10f))
                                .border(1.dp, palette.blue.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = tip.rango,
                                color = palette.cyan,
                                fontSize = 9.8.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 13.sp
                            )
                        }
                    }
                    if (tip.accion.isNotEmpty()) {
                        Text(
                            text = tip.accion,
                            color = palette.green,
                            fontSize = 9.8.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Desfile infinito bidireccional (~1 letra/seg) usando índices virtuales centrados para permitir
 * retroceso y avance táctil continuo sin topes y con espaciado idéntico entre todos los elementos.
 */
@Composable
fun AutoScrollInfiniteMarqueeRow(
    itemCount: Int,
    modifier: Modifier = Modifier,
    speedDpPerSec: Float = 8.0f,
    itemSpacing: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    resetKey: Any = Unit,
    itemContent: @Composable (index: Int) -> Unit
) {
    if (itemCount <= 0) return

    val anchorIndex = remember(itemCount) { 500_000 * itemCount }
    val totalVirtualCount = remember(itemCount) { 1_000_000 * itemCount }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = anchorIndex)
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    val density = LocalDensity.current

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var fitsCompletely by remember(itemCount, resetKey, viewportWidthPx) { mutableStateOf(false) }
    var pointerDown by remember { mutableStateOf(false) }

    val pointerDownState = rememberUpdatedState(pointerDown)
    val isDraggedState = rememberUpdatedState(isDragged)
    val fitsState = rememberUpdatedState(fitsCompletely)

    LaunchedEffect(listState.layoutInfo, itemCount, viewportWidthPx, resetKey) {
        if (fitsCompletely || viewportWidthPx <= 0) return@LaunchedEffect
        val info = listState.layoutInfo
        if (info.viewportEndOffset > 0 && info.visibleItemsInfo.isNotEmpty()) {
            val firstVis = info.visibleItemsInfo.first()
            val lastCycleVis = info.visibleItemsInfo.firstOrNull { it.index == anchorIndex + itemCount - 1 }
            if (firstVis.index == anchorIndex && firstVis.offset >= info.viewportStartOffset &&
                lastCycleVis != null && (lastCycleVis.offset + lastCycleVis.size) <= info.viewportEndOffset - 4
            ) {
                fitsCompletely = true
            }
        }
    }

    LaunchedEffect(speedDpPerSec, resetKey, itemCount) {
        listState.scrollToItem(anchorIndex, 0)
        delay(1600L)
        val speedPxPerSec = with(density) { speedDpPerSec.dp.toPx() }
        var lastFrameNs = 0L
        var carryPx = 0f
        while (isActive) {
            if (fitsState.value) {
                lastFrameNs = 0L
                delay(200L)
                continue
            }
            if (pointerDownState.value || isDraggedState.value || listState.isScrollInProgress) {
                lastFrameNs = 0L
                carryPx = 0f
                delay(120L)
                if (!pointerDownState.value && !isDraggedState.value && !listState.isScrollInProgress) {
                    delay(880L)
                }
                continue
            }
            var stepDelta = 0f
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val dtSec = (frameNs - lastFrameNs).coerceIn(0L, 100_000_000L) / 1_000_000_000f
                    carryPx += speedPxPerSec * dtSec
                    if (carryPx >= 1f) {
                        stepDelta = carryPx
                        carryPx = 0f
                    }
                }
                lastFrameNs = frameNs
            }
            if (stepDelta >= 1f && !pointerDownState.value && !isDraggedState.value && !listState.isScrollInProgress) {
                try {
                    listState.dispatchRawDelta(stepDelta)
                } catch (_: Throwable) {
                    lastFrameNs = 0L
                }
            }
        }
    }

    if (fitsCompletely) {
        Row(
            modifier = modifier
                .onSizeChanged { viewportWidthPx = it.width }
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(itemSpacing)
        ) {
            for (idx in 0 until itemCount) {
                itemContent(idx)
            }
        }
    } else {
        val edgeFadeActive by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex != anchorIndex || listState.firstVisibleItemScrollOffset > 6
            }
        }
        LazyRow(
            state = listState,
            modifier = modifier
                .onSizeChanged { viewportWidthPx = it.width }
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to if (edgeFadeActive) Color.Transparent else Color.Black,
                                0.04f to Color.Black,
                                0.94f to Color.Black,
                                1.0f to Color.Transparent
                            )
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            pointerDown = event.changes.any { it.pressed }
                        }
                    }
                },
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(count = totalVirtualCount) { virtualIdx ->
                val realIdx = ((virtualIdx % itemCount) + itemCount) % itemCount
                itemContent(realIdx)
            }
        }
    }
}

/* Flechas indicadoras 3→2→1 en ola: */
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
                        0.0f to Color.Transparent,
                        0.30f to fadeBg.copy(alpha = 0.94f),
                        0.42f to fadeBg,
                        1.0f to fadeBg
                    )
                )
                .clickable {
                    scope.launch {
                        val target = (scrollState.value + 240).coerceAtMost(scrollState.maxValue)
                        scrollState.animateScrollTo(target)
                    }
                }
                .padding(start = 18.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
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
                        style = TextStyle(fontFeatureSettings = "tnum")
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
                AutoSizeSingleLineText(
                    text = item.label,
                    color = palette.textMain,
                    maxFontSize = 11.sp,
                    minFontSize = 8.2.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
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
    onGoToMineros: () -> Unit,
    onFilterMineros: ((String) -> Unit)? = null
) {
    val r = dash.resumen
    val allMiners = dash.mineros
    val onlineList = remember(allMiners) { allMiners.filter { it.online }.sortedByDescending { it.hashrate } }
    val warnList = remember(onlineList) { onlineList.filter { isMinerThermalWarning(it) } }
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
                    text = tr("TELEMETRÍA DE FLOTA EN VIVO"),
                    color = palette.cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = tr("Salud térmica y carga por ASIC"),
                    color = palette.textMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            StatusPillBadge(
                text = "${r.online}/${r.total} ${tr("ACTIVOS")}",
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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AutoSizeSingleLineText(
                    text = "${tr("Óptimos")}: $optimalCount",
                    color = palette.green,
                    maxFontSize = 10.5.sp,
                    minFontSize = 7.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(0.95f)
                        .then(
                            if (onFilterMineros != null) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onFilterMineros("online") }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                            } else Modifier
                        )
                )
                AutoSizeSingleLineText(
                    text = "${tr("Alerta térmica")}: $warnCount",
                    color = if (warnCount > 0) palette.amber else palette.textMuted,
                    maxFontSize = 10.5.sp,
                    minFontSize = 7.8.sp,
                    fontWeight = if (warnCount > 0) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1.2f)
                        .then(
                            if (onFilterMineros != null) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onFilterMineros("alerta") }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                            } else Modifier
                        )
                )
                AutoSizeSingleLineText(
                    text = "${tr("Sin conexión")}: $offlineCount",
                    color = if (offlineCount > 0) palette.red else palette.textMuted,
                    maxFontSize = 10.5.sp,
                    minFontSize = 7.8.sp,
                    fontWeight = if (offlineCount > 0) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1.05f)
                        .then(
                            if (onFilterMineros != null) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onFilterMineros("offline") }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                            } else Modifier
                        )
                )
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
                    val tempCol = thermalTempColor(m.tempMax, isHydroMinerModel(m.modelo, m.algoritmo), palette, online = m.online)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMiner(m) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutoSizeSingleLineText(
                            text = m.nombre.ifBlank { m.ip },
                            color = palette.textMain,
                            maxFontSize = 11.5.sp,
                            minFontSize = 7.8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(74.dp)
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
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = "${m.tempMax}°C",
                            color = tempCol,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
                if (onlineList.size > 4) {
                    Text(
                        text = trf("+ %1\$d mineros activos más ›", onlineList.size - 4),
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
                Triple(tr("POTENCIA"), "${String.format(Locale.US, "%.2f", r.consumoKw)} kW", palette.purple),
                Triple(tr("EFICIENCIA"), if (effJTh > 0.0) "${String.format(Locale.US, "%.1f", effJTh)} J/TH" else "-- J/TH", palette.cyan),
                Triple(tr("TEMP MED/MÁX"), "${avgTempOnline}°/${maxTempOnline}°C", if (maxTempOnline >= 80) palette.red else palette.green)
            ).forEachIndexed { idx, (k, v, c) ->
                if (idx > 0) {
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.borderSubtle))
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoSizeSingleLineText(
                        text = k,
                        color = palette.textMuted,
                        maxFontSize = 9.sp,
                        minFontSize = 7.2.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    AutoSizeSingleLineText(
                        text = v,
                        color = c,
                        maxFontSize = 12.sp,
                        minFontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun MgPullToRefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    topOffsetDp: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val thresholdPx = remember(density) { with(density) { 68.dp.toPx() } }
    var pullPx by remember { mutableFloatStateOf(0f) }
    var crossed by remember { mutableStateOf(false) }

    val animPull by animateFloatAsState(
        targetValue = if (refreshing && pullPx < thresholdPx * 0.65f) thresholdPx * 0.65f else pullPx,
        animationSpec = tween(durationMillis = if (pullPx == 0f) 220 else 40),
        label = "pullOffset"
    )

    val connection = remember(refreshing, thresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pullPx > 0f && available.y < 0f) {
                    val consume = available.y.coerceAtLeast(-pullPx)
                    pullPx = (pullPx + consume).coerceAtLeast(0f)
                    if (pullPx < thresholdPx) crossed = false
                    return Offset(0f, consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.Drag && !refreshing && available.y > 0f && consumed.y == 0f) {
                    val delta = available.y * 0.45f
                    pullPx = (pullPx + delta).coerceAtMost(thresholdPx * 1.45f)
                    if (pullPx >= thresholdPx && !crossed) {
                        crossed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (pullPx < thresholdPx) {
                        crossed = false
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullPx >= thresholdPx && !refreshing) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRefresh()
                }
                pullPx = 0f
                crossed = false
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(refreshing) {
        if (!refreshing) {
            pullPx = 0f
            crossed = false
        }
    }

    Box(modifier = modifier.nestedScroll(connection)) {
        content()

        val showPill = refreshing || pullPx > 8f
        if (showPill) {
            val ready = pullPx >= thresholdPx
            val baseTopPx = with(density) { topOffsetDp.roundToPx() }
            val yOff = baseTopPx + (if (refreshing && animPull <= 0f) 10 else ((animPull * 0.55f).roundToInt().coerceIn(6, 52)))
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, yOff) }
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.topBar.copy(alpha = 0.96f))
                    .border(
                        1.dp,
                        if (ready || refreshing) palette.cyan else palette.border,
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 13.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(color = palette.cyan, modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                    } else {
                        MgVectorIcon(icon = MgIconType.REFRESH, tint = if (ready) palette.green else palette.cyan, size = 13.dp)
                    }
                    Text(
                        text = when {
                            refreshing -> tr("Actualizando...")
                            ready -> tr("Suelta para actualizar")
                            else -> tr("Desliza para actualizar")
                        },
                        color = if (ready) palette.green else palette.textMain,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

fun isHydroMinerModel(modelo: String, algo: String = "", fans: String = ""): Boolean {
    val coolTxt = "$modelo $algo $fans".lowercase()
    return listOf("hyd", "hydro", "water", "inmers", "immers", "m33", "m53", "m63").any { it in coolTxt }
}

fun effectiveCorteTemp(rawCorte: Int, isHydro: Boolean, corteActivo: Boolean): Int =
    if (isHydro && !corteActivo && rawCorte >= 80) 70 else rawCorte

fun isMinerThermalWarning(m: MineroItem): Boolean {
    val warn = if (isHydroMinerModel(m.modelo, m.algoritmo, m.fans)) 68 else 72
    return m.online && (m.tempMax >= warn || m.wdCuarentena)
}

fun isMinerThermalCritical(m: MineroItem): Boolean {
    val crit = if (isHydroMinerModel(m.modelo, m.algoritmo, m.fans)) 74 else 85
    return m.online && (m.tempMax >= crit || m.wdCuarentena)
}

fun thermalTempColor(temp: Int, isHydro: Boolean, palette: MgPalette, online: Boolean = true): Color {
    if (!online) return palette.textMuted
    val crit = if (isHydro) 74 else 85
    val warn = if (isHydro) 68 else 72
    return when {
        temp >= crit -> palette.red
        temp >= warn -> palette.amber
        else -> palette.green
    }
}

fun thermalStatusLabel(temp: Int, isHydro: Boolean): String {
    val crit = if (isHydro) 74 else 85
    val warn = if (isHydro) 68 else 72
    return when {
        temp >= crit -> mTr("Nivel Crítico")
        temp >= warn -> mTr("Advertencia")
        else -> mTr("Sala Normal")
    }
}

@Composable
fun MgShimmerDashboardSkeleton(palette: MgPalette) {
    val inf = rememberInfiniteTransition(label = "shimmer")
    val shift by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerShift"
    )
    val base = palette.wellDeep
    val hi = palette.border.copy(alpha = 0.55f)
    val brush = Brush.linearGradient(
        colors = listOf(base, hi, base),
        start = Offset(shift * 600f - 250f, 0f),
        end = Offset(shift * 600f + 250f, 220f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(brush)
        )
        repeat(3) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(86.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(86.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(brush)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(brush)
        )
    }
}

@Composable
fun OnboardingChecklistCard(
    palette: MgPalette,
    agentRunning: Boolean,
    hasMiners: Boolean,
    onGoToCuenta: () -> Unit,
    onOpenScanner: () -> Unit,
    onGoToAlertas: () -> Unit
) {
    val completed = (if (agentRunning) 1 else 0) + (if (hasMiners) 1 else 0)
    SectionCard(palette = palette, borderColor = palette.blue.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("PUESTA EN MARCHA"), color = palette.cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text(tr("Conecta tu granja en 3 pasos"), color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            StatusPillBadge(text = "$completed / 3", color = if (completed >= 2) palette.green else palette.cyan, showDot = false)
        }

        val steps = listOf(
            Triple(agentRunning, tr("1. Activar Agente LAN"), if (agentRunning) tr("Activo en segundo plano") else tr("Enciende el puente local 24/7")) to onGoToCuenta,
            Triple(hasMiners, tr("2. Detectar ASICs"), tr("Escanea tu Wi-Fi y agrega equipos en 1 toque")) to onOpenScanner,
            Triple(false, tr("3. Activar Alertas Telegram"), tr("Watchdog térmico y caídas 24/7")) to onGoToAlertas
        )
        steps.forEach { (meta, action) ->
            val (done, title, desc) = meta
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .border(1.dp, if (done) palette.green.copy(alpha = 0.40f) else palette.borderSubtle, RoundedCornerShape(10.dp))
                    .clickable { action() }
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (done) palette.green.copy(alpha = 0.18f) else palette.blue.copy(alpha = 0.14f))
                        .border(1.dp, if (done) palette.green else palette.blue.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        MgVectorIcon(icon = MgIconType.CHECK, tint = palette.green, size = 12.dp)
                    } else {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.cyan))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text(desc, color = palette.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = if (done) palette.green else palette.cyan, size = 15.dp)
            }
        }
    }
}

@Composable
fun QuickJumpSearchModal(
    palette: MgPalette,
    dash: AppDashboardData,
    onDismiss: () -> Unit,
    onSelectMiner: (MineroItem) -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onOpenScanner: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()

    val minersMatch = remember(dash.mineros, q) {
        dash.mineros.filter { m ->
            q.isEmpty() ||
                m.nombre.lowercase().contains(q) ||
                m.ip.lowercase().contains(q) ||
                m.modelo.lowercase().contains(q) ||
                m.worker1.lowercase().contains(q)
        }.take(16)
    }
    val farmsMatch = remember(dash.granjas, q) {
        dash.granjas.filter { g ->
            q.isEmpty() || g.nombre.lowercase().contains(q) || g.ciudad.lowercase().contains(q)
        }.take(6)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.80f),
            shape = RoundedCornerShape(16.dp),
            color = palette.card,
            border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MgVectorIcon(icon = MgIconType.SEARCH, tint = palette.cyan, size = 16.dp)
                        Text(tr("Salto Rápido"), color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("✕", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                ProInputField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = tr("Buscar ASIC, IP, modelo, worker o granja..."),
                    palette = palette
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (minersMatch.isNotEmpty()) {
                        item {
                            Text(tr("EQUIPOS ASIC"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        items(minersMatch, key = { "qj_${it.agentId}_${it.ip}" }) { m ->
                            val dotC = when {
                                !m.online -> palette.red
                                m.esSleep -> palette.amber
                                else -> palette.green
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectMiner(m)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotC))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.nombre, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${m.ip} · ${m.modelo}", color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text(
                                    text = if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad} · ${m.tempMax}°C" else tr("Sin conexión"),
                                    color = if (m.online) palette.cyan else palette.red,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    if (farmsMatch.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(tr("GRANJAS"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        items(farmsMatch, key = { "qjf_${it.farmId}" }) { g ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectTab(AppTab.GRANJAS)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(g.nombre, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(g.ciudad.ifEmpty { tr("Sin ubicación GPS") }, color = palette.textMuted, fontSize = 10.5.sp)
                                }
                                Text("${g.online}/${g.total} ${tr("en línea")}", color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(tr("ACCIONES"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill(tr("Escanear Red"), false, palette, palette.cyan) { onDismiss(); onOpenScanner() }
                            FilterPill(tr("Alertas"), false, palette, palette.amber) { onDismiss(); onSelectTab(AppTab.ALERTAS) }
                            FilterPill(tr("Cuenta"), false, palette, palette.blue) { onDismiss(); onSelectTab(AppTab.CUENTA) }
                        }
                    }
                }
            }
        }
    }
}

data class QuickGridShortcutItem(
    val id: String,
    val label: String,
    val icon: MgIconType,
    val tint: Color? = null,
    val onClick: () -> Unit
)

@Composable
fun ViaBtcQuickGridCard(
    items: List<QuickGridShortcutItem>,
    palette: MgPalette,
    isLightTheme: Boolean,
    columns: Int = 4
) {
    val rows = remember(items, columns) { items.chunked(columns.coerceAtLeast(1)) }
    val defaultIcoTint = if (isLightTheme) palette.textMain else palette.textMain
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Top
            ) {
                rowItems.forEach { item ->
                    var labelSizeSp by remember(item.label) { mutableStateOf(10.5f) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { item.onClick() }
                            .padding(horizontal = 3.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MgVectorIcon(
                            icon = item.icon,
                            tint = item.tint ?: defaultIcoTint,
                            size = 24.dp,
                            strokeWidth = 1.75f
                        )
                        Text(
                            text = item.label,
                            color = palette.textSec,
                            fontSize = labelSizeSp.sp,
                            lineHeight = (labelSizeSp + 2f).sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { res ->
                                if (res.hasVisualOverflow && labelSizeSp > 7.8f) {
                                    labelSizeSp = (labelSizeSp - 0.6f).coerceAtLeast(7.8f)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Barra vertical siempre visible para listas compactas desplazables.
 * Indica visualmente que hay más contenido y permite tocar o arrastrar para desplazarse.
 */
@Composable
fun CompactVerticalScrollbarRail(
    scrollState: ScrollState,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    minThumbHeight: Dp = 32.dp
) {
    val maxScroll = scrollState.maxValue
    if (maxScroll <= 0) return

    val scope = rememberCoroutineScope()
    val minThumbPx = with(LocalDensity.current) { minThumbHeight.toPx() }
    var trackHeightPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    val active = isDragging || scrollState.isScrollInProgress
    val thumbAlpha by animateFloatAsState(
        targetValue = if (active) 0.96f else 0.72f,
        animationSpec = tween(durationMillis = 160),
        label = "scrollbarThumbAlpha"
    )
    val thumbWidthDp by animateFloatAsState(
        targetValue = if (active) 4.6f else 3.6f,
        animationSpec = tween(durationMillis = 160),
        label = "scrollbarThumbWidth"
    )

    fun jumpToY(yPx: Float) {
        val vp = trackHeightPx.toFloat()
        if (vp <= 1f || maxScroll <= 0) return
        val total = vp + maxScroll.toFloat()
        val thumbH = ((vp / total) * vp).coerceIn(minThumbPx, vp * 0.85f)
        val travel = (vp - thumbH).coerceAtLeast(1f)
        val norm = ((yPx - thumbH * 0.5f) / travel).coerceIn(0f, 1f)
        scope.launch {
            scrollState.scrollTo((norm * maxScroll).roundToInt())
        }
    }

    Box(
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
            .onSizeChanged { trackHeightPx = it.height }
            .pointerInput(scrollState, maxScroll, trackHeightPx) {
                detectTapGestures { offset ->
                    jumpToY(offset.y)
                }
            }
            .pointerInput(scrollState, maxScroll, trackHeightPx) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        jumpToY(change.position.y)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val vp = size.height
            if (vp <= 1f || maxScroll <= 0) return@Canvas
            val total = vp + maxScroll.toFloat()
            val minThumbPx = minThumbHeight.toPx()
            val thumbH = ((vp / total) * vp).coerceIn(minThumbPx, vp * 0.85f)
            val travel = (vp - thumbH).coerceAtLeast(0f)
            val progress = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
            val thumbTop = travel * progress

            val trackW = 3.2.dp.toPx()
            val trackX = (size.width - trackW) * 0.5f
            drawRoundRect(
                color = palette.borderSubtle.copy(alpha = 0.72f),
                topLeft = Offset(trackX, 0f),
                size = Size(trackW, vp),
                cornerRadius = CornerRadius(trackW, trackW)
            )

            val thumbW = thumbWidthDp.dp.toPx()
            val thumbX = (size.width - thumbW) * 0.5f
            drawRoundRect(
                color = palette.cyan.copy(alpha = thumbAlpha),
                topLeft = Offset(thumbX, thumbTop),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW, thumbW)
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CarbonChassis
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CarbonWeaveDark
import com.example.ui.theme.CarbonWeaveLight
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PbrCeramicBottom
import com.example.ui.theme.PbrCeramicTop
import com.example.ui.theme.PbrGoldMid
import com.example.ui.theme.PbrGoldShadow
import com.example.ui.theme.PbrGoldSpecular
import com.example.ui.theme.PbrObsidianDeep
import com.example.ui.theme.PbrObsidianMid
import com.example.ui.theme.PbrObsidianTop
import com.example.ui.theme.PbrRubyDeep
import com.example.ui.theme.PbrRubyMid
import com.example.ui.theme.PbrRubyTop
import com.example.ui.theme.PbrSpecularLine
import com.example.ui.theme.PewterText
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.VuAmberBacklight
import com.example.ui.theme.VuAmberGlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fondo procedural PBR de fibra de carbono tejida 2x2 twill con iluminación horológica cenital.
 */
fun Modifier.carbonFiberWeave(cellSizeDp: Dp = 8.dp): Modifier = this.drawBehind {
    drawRect(PbrObsidianDeep)
    val cell = cellSizeDp.toPx().coerceAtLeast(6f)
    val cols = (size.width / cell).toInt() + 2
    val rows = (size.height / cell).toInt() + 2
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val diag = (r + c) % 4
            val isLight = diag == 0 || diag == 1
            val x = c * cell
            val y = r * cell
            drawRect(
                color = if (isLight) CarbonWeaveLight.copy(alpha = 0.55f) else CarbonWeaveDark.copy(alpha = 0.85f),
                topLeft = Offset(x, y),
                size = Size(cell - 0.8f, cell - 0.8f)
            )
            if (isLight) {
                drawLine(
                    color = Color(0x0EFFF6DC),
                    start = Offset(x, y + 1f),
                    end = Offset(x + cell - 1f, y + 1f),
                    strokeWidth = 0.8f
                )
            }
        }
    }
    // Luz de estudio superior en oro cálido + viñeta obsidiana profunda
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x22E0B446), Color(0x0838D9C0), Color(0xCC040508)),
            center = Offset(size.width * 0.5f, size.height * 0.12f),
            radius = size.maxDimension * 0.92f
        )
    )
}

/**
 * Módulo de ingeniería PBR en obsidiana cepillada con guilloché horológico concéntrico,
 * bisel especular superior de 1px, medallón numérico/ícono maquinado y soporte colapsable.
 */
@Composable
fun OrnateGoldModuleCard(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeActive: Boolean = false,
    stepNumber: String? = null,
    icon: ImageVector? = null,
    collapsible: Boolean = false,
    expanded: Boolean = true,
    onToggleExpand: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val goldBorderBrush = Brush.linearGradient(
        colors = if (badgeActive) {
            listOf(PbrGoldSpecular, PbrGoldMid, CyanTelemetry.copy(alpha = 0.72f), PbrGoldMid, PbrGoldShadow)
        } else {
            listOf(PbrSpecularLine, PbrGoldMid.copy(alpha = 0.72f), PbrGoldShadow.copy(alpha = 0.55f), PbrGoldMid.copy(alpha = 0.52f))
        }
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(PbrObsidianTop, PbrObsidianMid, PbrObsidianDeep)
                )
            )
            .border(1.1.dp, goldBorderBrush, cardShape)
            .drawBehind {
                // Brillo especular PBR en borde superior (efecto cristal zafiro + metal fresado)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x20FFF4C8), Color(0x06FFF4C8), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.22f
                    )
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, PbrSpecularLine, PbrGoldSpecular.copy(alpha = 0.65f), PbrSpecularLine, Color.Transparent)
                    ),
                    start = Offset(24.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
                // Guilloché concéntrico relojero sutil en la esquina superior derecha
                val gx = size.width * 0.94f
                val gy = 18.dp.toPx()
                for (ring in 1..4) {
                    val r = ring * 26.dp.toPx()
                    drawCircle(
                        color = Gold24k.copy(alpha = (0.09f - ring * 0.016f).coerceAtLeast(0.02f)),
                        radius = r,
                        center = Offset(gx, gy),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                }
                if (badgeActive) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Gold24k.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.82f, 24.dp.toPx()),
                            radius = size.width * 0.52f
                        )
                    )
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val headerMod = if (collapsible && onToggleExpand != null) {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(vertical = 4.dp)
            } else {
                Modifier.fillMaxWidth()
            }

            Row(
                modifier = headerMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stepNumber != null || icon != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF232938), PbrObsidianDeep)
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.linearGradient(listOf(PbrGoldSpecular, PbrGoldShadow)),
                                    RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (icon != null) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = PbrGoldSpecular,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else if (stepNumber != null) {
                                Text(
                                    text = stepNumber,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = PbrGoldSpecular
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp
                            ),
                            color = PbrGoldSpecular,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.8.sp),
                                color = PewterText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!badgeText.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    if (badgeActive) {
                                        Brush.horizontalGradient(listOf(Color(0xFF132D24), Color(0xFF0A1A15)))
                                    } else {
                                        Brush.horizontalGradient(listOf(Color(0xFF181D27), PbrObsidianDeep))
                                    }
                                )
                                .border(
                                    0.9.dp,
                                    if (badgeActive) LedEmerald.copy(alpha = 0.85f) else PbrGoldShadow,
                                    RoundedCornerShape(99.dp)
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.5.dp)
                                    .clip(CircleShape)
                                    .background(if (badgeActive) LedEmerald else PbrGoldMid)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = if (badgeActive) PbrGoldSpecular else PewterText,
                                maxLines = 1
                            )
                        }
                    }
                    if (collapsible) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF151923))
                                .border(0.8.dp, PbrGoldShadow, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (expanded) "Contraer sección" else "Expandir sección",
                                tint = GoldChampagne,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !collapsible || expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        PbrGoldMid.copy(alpha = 0.65f),
                                        PbrSpecularLine,
                                        PbrGoldMid.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

/**
 * Barra Hidráulica Táctil PBR (reemplaza las perillas incómodas en celular).
 * - Arrastre horizontal nativo que nunca pelea con el scroll vertical de la pantalla.
 * - Toque directo en cualquier punto de la pista para saltar al valor exacto.
 * - Doble toque para restablecer al valor calibrado por defecto.
 * - Objetivo táctil mínimo 48.dp, pista CNC empotrada, micro-regla dorada, barra metálica
 *   iluminada y cabezal esférico PBR con brillo especular.
 */
@Composable
fun PbrHydraulicSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueFormatter: (Float) -> String,
    onValueChange: (Float) -> Unit,
    testTagName: String,
    onValueChangeFinished: () -> Unit = {},
    hint: String? = null,
    accentColor: Color = Gold24k,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val defaultNorm = ((defaultValue - valueRange.start) / span).coerceIn(0f, 1f)
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagName)
            .semantics { contentDescription = "$label ${valueFormatter(value)}" }
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = IvoryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF0B0E15))
                    .border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = valueFormatter(value),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (accentColor == Gold24k) PbrGoldSpecular else accentColor,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(valueRange, defaultValue) {
                    detectTapGestures(
                        onTap = { offset ->
                            val pad = 16.dp.toPx()
                            val usable = (trackWidthPx - pad * 2f).coerceAtLeast(1f)
                            val n = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            latestOnChange(valueRange.start + n * span)
                            latestOnFinished()
                        },
                        onDoubleTap = {
                            latestOnChange(defaultValue)
                            latestOnFinished()
                        }
                    )
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragEnd = { latestOnFinished() },
                        onDragCancel = { latestOnFinished() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pad = 16.dp.toPx()
                            val usable = (trackWidthPx - pad * 2f).coerceAtLeast(1f)
                            val deltaNorm = dragAmount / usable
                            val next = (latestValue + deltaNorm * span).coerceIn(valueRange.start, valueRange.endInclusive)
                            latestOnChange(next)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 16.dp.toPx()
                val cy = size.height * 0.48f
                val trackLeft = pad
                val trackRight = size.width - pad
                val trackW = (trackRight - trackLeft).coerceAtLeast(1f)
                val trackH = 9.dp.toPx()
                val thumbX = trackLeft + trackW * norm

                // Regla micrométrica inferior
                for (i in 0..16) {
                    val tx = trackLeft + trackW * (i / 16f)
                    val major = i % 4 == 0
                    val tickTop = cy + trackH * 0.72f
                    val tickLen = if (major) 6.dp.toPx() else 3.2.dp.toPx()
                    drawLine(
                        color = if (tx <= thumbX) accentColor.copy(alpha = 0.85f) else PbrGoldShadow.copy(alpha = 0.45f),
                        start = Offset(tx, tickTop),
                        end = Offset(tx, tickTop + tickLen),
                        strokeWidth = if (major) 1.3.dp.toPx() else 0.8.dp.toPx()
                    )
                }

                // Canaleta CNC empotrada en obsidiana profunda
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF040508), Color(0xFF121722), Color(0xFF1D2331))
                    ),
                    topLeft = Offset(trackLeft, cy - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )
                drawRoundRect(
                    color = PbrGoldShadow.copy(alpha = 0.5f),
                    topLeft = Offset(trackLeft, cy - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f),
                    style = Stroke(width = 0.9.dp.toPx())
                )

                // Marca sutil del punto neutro / default
                val defX = trackLeft + trackW * defaultNorm
                drawLine(
                    color = IvoryText.copy(alpha = 0.45f),
                    start = Offset(defX, cy - trackH * 0.85f),
                    end = Offset(defX, cy - trackH * 0.35f),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Barra fluida metálica iluminada (PBR oro / cian / esmeralda)
                val fillW = (thumbX - trackLeft).coerceAtLeast(0f)
                if (fillW > 1f) {
                    val fillColors = when (accentColor) {
                        CyanTelemetry -> listOf(Color(0xFF106A68), CyanTelemetry, Color(0xFFA8FFF3))
                        LedEmerald -> listOf(Color(0xFF125A34), LedEmerald, Color(0xFFA4F8C7))
                        else -> listOf(PbrGoldShadow, PbrGoldMid, PbrGoldSpecular)
                    }
                    // Halo óptico suave bajo la barra
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.24f),
                        topLeft = Offset(trackLeft, cy - trackH * 0.85f),
                        size = Size(fillW, trackH * 1.7f),
                        cornerRadius = CornerRadius(trackH)
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = fillColors,
                            startX = trackLeft,
                            endX = trackLeft + fillW
                        ),
                        topLeft = Offset(trackLeft + 1f, cy - trackH * 0.38f),
                        size = Size((fillW - 1f).coerceAtLeast(1f), trackH * 0.76f),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                    // Reflejo especular superior de 1px sobre el fluido metálico
                    drawLine(
                        color = Color(0xAAFFFFFF),
                        start = Offset(trackLeft + 4f, cy - trackH * 0.22f),
                        end = Offset((thumbX - 4f).coerceAtLeast(trackLeft + 4f), cy - trackH * 0.22f),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Cabezal esférico PBR con halo luminoso y reflejo especular
                val thumbR = 11.5.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.38f), Color.Transparent),
                        center = Offset(thumbX, cy),
                        radius = thumbR * 1.85f
                    ),
                    radius = thumbR * 1.85f,
                    center = Offset(thumbX, cy)
                )
                // Sombra de contacto
                drawCircle(
                    color = Color(0xAA000000),
                    radius = thumbR,
                    center = Offset(thumbX, cy + 2.dp.toPx())
                )
                // Cuerpo metálico esférico torneado
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PbrGoldSpecular, PbrGoldMid, Color(0xFF42300E)),
                        center = Offset(thumbX - thumbR * 0.32f, cy - thumbR * 0.35f),
                        radius = thumbR * 1.45f
                    ),
                    radius = thumbR,
                    center = Offset(thumbX, cy)
                )
                // Núcleo interior de obsidiana pulida + punto especular
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF2C3344), PbrObsidianDeep),
                        center = Offset(thumbX - thumbR * 0.15f, cy - thumbR * 0.15f),
                        radius = thumbR * 0.62f
                    ),
                    radius = thumbR * 0.52f,
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = Color(0xDDFFFDF5),
                    radius = 2.2.dp.toPx(),
                    center = Offset(thumbX - thumbR * 0.35f, cy - thumbR * 0.35f)
                )
            }
        }

        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = SlateMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 0.dp, bottom = 2.dp)
            )
        }
    }
}

/**
 * Compatibilidad para llamadas heredadas: delega automáticamente a la barra hidráulica PBR.
 */
@Composable
fun StudioRotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueFormatter: (Float) -> String,
    onValueChange: (Float) -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    PbrHydraulicSlider(
        label = label,
        value = value,
        valueRange = valueRange,
        defaultValue = defaultValue,
        valueFormatter = valueFormatter,
        onValueChange = onValueChange,
        testTagName = testTagName,
        modifier = modifier
    )
}

/**
 * Vúmetro Analógico Iluminado en Ámbar y Oro PBR con aguja amortiguada físicamente.
 */
@Composable
fun AnalogVuMeter(
    rmsDb: Float,
    peakDb: Float,
    label: String = "VU · dBFS",
    modifier: Modifier = Modifier
) {
    val normVu = ((rmsDb + 45f) / 48f).coerceIn(0f, 1f)
    val animatedNeedle by animateFloatAsState(
        targetValue = normVu,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "vu_needle"
    )
    val isClipping = peakDb > -1.0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF2B200D), VuAmberBacklight, Color(0xFF140E05)))
            )
            .border(
                1.3.dp,
                Brush.linearGradient(listOf(PbrGoldSpecular, PbrGoldMid, PbrGoldShadow)),
                RoundedCornerShape(14.dp)
            )
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = GoldChampagne
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "PEAK",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (isClipping) LedCrimson else PewterText
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isClipping) LedCrimson else Color(0xFF3A1B1B))
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .semantics { contentDescription = "Vúmetro analógico mostrando ${rmsDb.toInt()} decibelios" }
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 1.12f
            val radius = minOf(size.width * 0.44f, size.height * 0.94f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VuAmberGlow.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(cx, size.height * 0.45f),
                    radius = radius * 1.3f
                ),
                radius = radius * 1.3f,
                center = Offset(cx, size.height * 0.45f)
            )

            drawArc(
                color = Gold24k.copy(alpha = 0.82f),
                startAngle = 215f,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = LedCrimson,
                startAngle = 297f,
                sweepAngle = 28f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )

            for (i in 0..12) {
                val deg = 215f + (110f * i / 12f)
                val rad = deg * PI / 180.0
                val isMajor = i % 3 == 0
                val rIn = radius - (if (isMajor) 10.dp.toPx() else 6.dp.toPx())
                val rOut = radius + 2.dp.toPx()
                val tickColor = if (i >= 10) LedCrimson else GoldChampagne
                drawLine(
                    color = tickColor,
                    start = Offset(cx + (rIn * cos(rad)).toFloat(), cy + (rIn * sin(rad)).toFloat()),
                    end = Offset(cx + (rOut * cos(rad)).toFloat(), cy + (rOut * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx()
                )
            }

            val needleDeg = 215f + animatedNeedle * 110f
            val needleRad = needleDeg * PI / 180.0
            val tipX = cx + ((radius - 3.dp.toPx()) * cos(needleRad)).toFloat()
            val tipY = cy + ((radius - 3.dp.toPx()) * sin(needleRad)).toFloat()
            drawLine(
                color = Color(0x88000000),
                start = Offset(cx + 2f, cy + 2f),
                end = Offset(tipX + 2f, tipY + 2f),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = PbrGoldSpecular,
                start = Offset(cx, cy),
                end = Offset(tipX, tipY),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = Gold24k, radius = 6.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = CarbonVoid, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
        }
        Text(
            text = "RMS ${String.format("%.1f", rmsDb)} dB  ·  PK ${String.format("%.1f", peakDb)} dB",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = VuAmberGlow
        )
    }
}

/**
 * Fader Vertical de Canal Analógico (mantenido para compatibilidad si algún módulo lo requiere).
 */
@Composable
fun StudioPrecisionFader(
    label: String,
    freqTag: String,
    valueDb: Float,
    range: ClosedFloatingPointRange<Float> = -12f..12f,
    onValueChange: (Float) -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    val norm = ((valueDb - range.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .testTag(testTagName)
            .semantics { contentDescription = "Fader $label ${String.format("%+.1f", valueDb)} dB" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GoldChampagne)
        Text(text = freqTag, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(148.dp)
                .pointerInput(range, valueDb) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaNorm = -dragAmount / size.height.toFloat()
                        val next = (valueDb + deltaNorm * span).coerceIn(range.start, range.endInclusive)
                        onValueChange(next)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onValueChange(0f) })
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val trackTop = 12.dp.toPx()
                val trackBottom = size.height - 12.dp.toPx()
                val trackH = trackBottom - trackTop

                for (i in 0..8) {
                    val y = trackTop + trackH * (i / 8f)
                    val isCenter = i == 4
                    val tickW = if (isCenter) 10.dp.toPx() else 6.dp.toPx()
                    val color = if (isCenter) GoldHighlight else GoldDeepBronze
                    drawLine(color, Offset(cx - 12.dp.toPx() - tickW, y), Offset(cx - 10.dp.toPx(), y), 1.2.dp.toPx())
                    drawLine(color, Offset(cx + 10.dp.toPx(), y), Offset(cx + 12.dp.toPx() + tickW, y), 1.2.dp.toPx())
                }

                drawRoundRect(
                    color = CarbonVoid,
                    topLeft = Offset(cx - 4.dp.toPx(), trackTop),
                    size = Size(8.dp.toPx(), trackH),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )

                val zeroY = trackTop + trackH * 0.5f
                val capY = trackBottom - trackH * norm
                val topFill = minOf(zeroY, capY)
                val botFill = maxOf(zeroY, capY)
                drawRoundRect(
                    color = Gold24k,
                    topLeft = Offset(cx - 2.5.dp.toPx(), topFill),
                    size = Size(5.dp.toPx(), (botFill - topFill).coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )

                val capW = 30.dp.toPx()
                val capH = 18.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(GoldHighlight, Gold24k, GoldDeepBronze, GoldBurnished)
                    ),
                    topLeft = Offset(cx - capW / 2f, capY - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
                drawLine(
                    color = CarbonVoid,
                    start = Offset(cx - capW * 0.42f, capY),
                    end = Offset(cx + capW * 0.42f, capY),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = String.format("%+.1f dB", valueDb),
            style = MaterialTheme.typography.labelSmall,
            color = IvoryText
        )
    }
}

/**
 * Osciloscopio de fósforo dorado + Analizador de Espectro FFT de 32 bandas en tiempo real.
 */
@Composable
fun WaveformAndSpectrumScope(
    waveform: List<Float>,
    spectrumBands: List<Float>,
    detectedF0Hz: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A0D14), PbrObsidianDeep))
            )
            .border(1.dp, PbrGoldShadow.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            .padding(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OSCILOSCOPIO & FFT 32-BANDAS",
                style = MaterialTheme.typography.labelSmall,
                color = GoldChampagne
            )
            Text(
                text = if (detectedF0Hz > 50f) "F0: ${String.format("%.1f", detectedF0Hz)} Hz" else "F0: --- Hz",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = CyanTelemetry
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(98.dp)
                .semantics { contentDescription = "Osciloscopio de forma de onda y espectro de frecuencias FFT" }
        ) {
            val gridColor = GoldDeepBronze.copy(alpha = 0.30f)
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
            }
            for (i in 1..7) {
                val x = size.width * i / 8f
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
            }

            if (spectrumBands.isNotEmpty()) {
                val barW = size.width / spectrumBands.size
                for (i in spectrumBands.indices) {
                    val h = (spectrumBands[i].coerceIn(0f, 1f)) * size.height * 0.92f
                    val x = i * barW
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(CyanTelemetry.copy(alpha = 0.72f), Gold24k.copy(alpha = 0.36f), Color.Transparent),
                            startY = size.height - h,
                            endY = size.height
                        ),
                        topLeft = Offset(x + 1.5f, size.height - h),
                        size = Size((barW - 3f).coerceAtLeast(1.5f), h)
                    )
                }
            }

            if (waveform.isNotEmpty()) {
                val midY = size.height * 0.5f
                val stepX = size.width / waveform.size.coerceAtLeast(1)
                for (i in waveform.indices) {
                    val amp = waveform[i].coerceIn(0f, 1f) * size.height * 0.44f
                    val x = i * stepX + stepX * 0.5f
                    drawLine(
                        color = PbrGoldSpecular,
                        start = Offset(x, midY - amp),
                        end = Offset(x, midY + amp),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Botón primario PBR en Oro 24k líquido cepillado con borde especular superior y texto tinta obsidiana.
 */
@Composable
fun GoldPrimaryButton(
    text: String,
    onClick: () -> Unit,
    testTagName: String,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(13.dp)
    val bgBrush = when {
        !enabled -> Brush.verticalGradient(listOf(CarbonSurfaceElevated, Color(0xFF131720)))
        isDanger -> Brush.verticalGradient(listOf(PbrRubyTop, PbrRubyMid, PbrRubyDeep))
        else -> Brush.verticalGradient(listOf(PbrGoldSpecular, PbrGoldMid, GoldBurnished))
    }
    val borderBrush = when {
        !enabled -> Brush.linearGradient(listOf(Color(0xFF2B3140), Color(0xFF1A1E28)))
        isDanger -> Brush.linearGradient(listOf(Color(0xFFFF8F9B), PbrRubyTop, PbrGoldShadow))
        else -> Brush.linearGradient(listOf(Color(0xFFFFFBEA), PbrGoldMid, PbrGoldShadow))
    }
    val fg = when {
        !enabled -> PewterText.copy(alpha = 0.65f)
        isDanger -> IvoryText
        else -> Color(0xFF140F05)
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = fg,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = PewterText.copy(alpha = 0.65f)
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(bgBrush)
            .border(1.1.dp, borderBrush, shape)
            .testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.25.sp),
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Botón PBR Rubí Obsidiana con bisel dorado para acciones de grabación, canto y lectura inmediata.
 */
@Composable
fun RubyActionButton(
    text: String,
    onClick: () -> Unit,
    testTagName: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    GoldPrimaryButton(
        text = text,
        onClick = onClick,
        testTagName = testTagName,
        enabled = enabled,
        isDanger = true,
        modifier = modifier
    )
}

/**
 * Botón secundario PBR en Titanio Obsidiana anodizado con hilo especular dorado.
 */
@Composable
fun CarbonOutlinedButton(
    text: String,
    onClick: () -> Unit,
    testTagName: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(13.dp)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (enabled) {
                Brush.linearGradient(listOf(PbrSpecularLine, PbrGoldMid, PbrGoldShadow))
            } else {
                Brush.linearGradient(listOf(GoldDeepBronze.copy(alpha = 0.45f), Color(0xFF1F232C)))
            }
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = PbrGoldSpecular,
            disabledContentColor = PewterText.copy(alpha = 0.6f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1B202C), CarbonChassis, PbrObsidianDeep))
            )
            .testTag(testTagName)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Píldora PBR en esmalte cerámico claro o cristal obsidiana para badges HUD de alta precisión.
 */
@Composable
fun CeramicEnamelPill(
    text: String,
    isLightCeramic: Boolean = false,
    accent: Color = PbrGoldSpecular,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (isLightCeramic) {
                    Brush.verticalGradient(listOf(PbrCeramicTop, PbrCeramicBottom))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF171C27), PbrObsidianDeep))
                }
            )
            .border(
                0.9.dp,
                if (isLightCeramic) PbrGoldMid else accent.copy(alpha = 0.6f),
                shape
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (isLightCeramic) Color(0xFF18140C) else accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TelemetryChip(
    label: String,
    value: String,
    accent: Color = GoldChampagne,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(listOf(PbrObsidianTop, PbrObsidianDeep))
            )
            .border(
                0.9.dp,
                Brush.linearGradient(listOf(PbrSpecularLine, PbrGoldShadow)),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = PewterText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

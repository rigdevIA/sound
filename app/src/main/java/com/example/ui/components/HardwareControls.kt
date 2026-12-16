package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.ui.theme.CarbonPanel
import com.example.ui.theme.CarbonSurfaceElevated
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CarbonWeaveDark
import com.example.ui.theme.CarbonWeaveLight
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.GlassCarbonBottom
import com.example.ui.theme.GlassCarbonMid
import com.example.ui.theme.GlassCarbonTop
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.ui.theme.VuAmberBacklight
import com.example.ui.theme.VuAmberGlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fondo procedural real de fibra de carbono tejida 2x2 twill.
 */
fun Modifier.carbonFiberWeave(cellSizeDp: Dp = 8.dp): Modifier = this.drawBehind {
    drawRect(CarbonVoid)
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
                color = if (isLight) CarbonWeaveLight else CarbonWeaveDark,
                topLeft = Offset(x, y),
                size = Size(cell - 0.8f, cell - 0.8f)
            )
            if (isLight) {
                drawLine(
                    color = Color(0x16FFFFFF),
                    start = Offset(x, y + 1f),
                    end = Offset(x + cell - 1f, y + 1f),
                    strokeWidth = 1f
                )
            }
        }
    }
    // Viñeta radial de consola de estudio
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x18D4AF37), Color(0x00000000), Color(0x99050608)),
            center = Offset(size.width * 0.5f, size.height * 0.18f),
            radius = size.maxDimension * 0.9f
        )
    )
}

/**
 * Módulo de rack de ingeniería en fibra de carbono con biselado de oro 24k,
 * remaches maquinados en latón y ornamentos filigrana Art Deco en las 4 esquinas.
 */
@Composable
fun OrnateGoldModuleCard(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeActive: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val goldBorderBrush = Brush.linearGradient(
        colors = if (badgeActive) {
            listOf(Gold24k, GoldHighlight, CyanTelemetry.copy(alpha = 0.65f), GoldChampagne, Gold24k)
        } else {
            listOf(GoldBurnished, GoldChampagne.copy(alpha = 0.85f), Gold24k, GoldDeepBronze, GoldChampagne)
        }
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(GlassCarbonTop, GlassCarbonMid, GlassCarbonBottom)
                )
            )
            .border(1.3.dp, goldBorderBrush, RoundedCornerShape(16.dp))
            .drawBehind {
                // Brillo especular superior sutil (acabado vidrio ahumado premium)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x18FFEBA8), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.24f
                    )
                )
                if (badgeActive) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Gold24k.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.08f),
                            radius = size.width * 0.55f
                        )
                    )
                }
                // Filigrana geométrica moderna + remaches dorados en las 4 esquinas
                val inset = 8.dp.toPx()
                val arm = 16.dp.toPx()
                val stroke = Stroke(width = 1.2.dp.toPx())
                val corners = listOf(
                    Triple(Offset(inset, inset), 1f, 1f),
                    Triple(Offset(size.width - inset, inset), -1f, 1f),
                    Triple(Offset(inset, size.height - inset), 1f, -1f),
                    Triple(Offset(size.width - inset, size.height - inset), -1f, -1f)
                )
                for ((pt, dx, dy) in corners) {
                    val path = Path().apply {
                        moveTo(pt.x, pt.y + dy * arm)
                        lineTo(pt.x, pt.y)
                        lineTo(pt.x + dx * arm, pt.y)
                    }
                    drawPath(path, color = Gold24k.copy(alpha = 0.65f), style = stroke)
                    drawCircle(
                        color = GoldDeepBronze,
                        radius = 2.8.dp.toPx(),
                        center = Offset(pt.x + dx * 4.5.dp.toPx(), pt.y + dy * 4.5.dp.toPx())
                    )
                    drawCircle(
                        color = GoldHighlight,
                        radius = 1.3.dp.toPx(),
                        center = Offset(pt.x + dx * 4.5.dp.toPx(), pt.y + dy * 4.5.dp.toPx())
                    )
                }
            }
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                        color = GoldHighlight,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = PewterText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!badgeText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (badgeActive) Color(0xFF14241C) else CarbonVoid)
                            .border(1.dp, if (badgeActive) LedEmerald.copy(alpha = 0.8f) else GoldDeepBronze, RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (badgeActive) LedEmerald else GoldBurnished)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (badgeActive) GoldHighlight else PewterText
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Gold24k.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

/**
 * Vúmetro Analógico Iluminado en Ámbar y Oro con aguja amortiguada físicamente.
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
            .clip(RoundedCornerShape(10.dp))
            .background(VuAmberBacklight)
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(GoldDeepBronze, GoldChampagne, GoldBurnished)),
                RoundedCornerShape(10.dp)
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

            // Brillo cálido de lámpara incandescente
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VuAmberGlow.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx, size.height * 0.5f),
                    radius = radius * 1.25f
                ),
                radius = radius * 1.25f,
                center = Offset(cx, size.height * 0.5f)
            )

            // Arco principal en oro y zona roja > 0 VU
            drawArc(
                color = Gold24k.copy(alpha = 0.78f),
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

            // Marcas calibradas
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

            // Aguja física dorada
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
                color = GoldHighlight,
                start = Offset(cx, cy),
                end = Offset(tipX, tipY),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Pivote metálico
            drawCircle(color = Gold24k, radius = 6.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = CarbonVoid, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
        }
        Text(
            text = "RMS ${String.format("%.1f", rmsDb)} dB  ·  PK ${String.format("%.1f", peakDb)} dB",
            style = MaterialTheme.typography.labelSmall,
            color = VuAmberGlow
        )
    }
}

/**
 * Potenciómetro Rotativo Analógico Maquinado (Arrastre vertical de precisión + doble toque reset).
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
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .testTag(testTagName)
            .semantics { contentDescription = "$label ${valueFormatter(value)}" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GoldChampagne,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(66.dp)
                .pointerInput(valueRange, value) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaNorm = -dragAmount / 240f
                        val next = (value + deltaNorm * span).coerceIn(valueRange.start, valueRange.endInclusive)
                        onValueChange(next)
                    }
                }
                .pointerInput(defaultValue) {
                    detectTapGestures(
                        onDoubleTap = { onValueChange(defaultValue) }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension * 0.46f
                val bodyR = size.minDimension * 0.34f

                // Pista circular de fondo (270 grados)
                drawArc(
                    color = CarbonVoid,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Arco iluminado dorado
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(GoldBurnished, Gold24k, GoldHighlight, Gold24k)
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * norm,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Marcas de calibración alrededor del dial
                for (t in 0..10) {
                    val deg = 135f + 270f * (t / 10f)
                    val rad = deg * PI / 180.0
                    val r0 = outerR + 3.dp.toPx()
                    val r1 = outerR + 5.5.dp.toPx()
                    drawLine(
                        color = if (t / 10f <= norm) GoldHighlight else GoldDeepBronze,
                        start = Offset(center.x + (r0 * cos(rad)).toFloat(), center.y + (r0 * sin(rad)).toFloat()),
                        end = Offset(center.x + (r1 * cos(rad)).toFloat(), center.y + (r1 * sin(rad)).toFloat()),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                // Cuerpo moleteado metálico del potenciómetro
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF353A44), Color(0xFF14181F), Color(0xFF07080B)),
                        center = Offset(center.x - bodyR * 0.25f, center.y - bodyR * 0.25f),
                        radius = bodyR * 1.35f
                    ),
                    radius = bodyR,
                    center = center
                )
                drawCircle(
                    color = Gold24k.copy(alpha = 0.85f),
                    radius = bodyR,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Línea indicadora grabada en oro 24k
                val angleDeg = 135f + 270f * norm
                val angleRad = angleDeg * PI / 180.0
                drawLine(
                    color = GoldHighlight,
                    start = Offset(
                        center.x + (bodyR * 0.22f * cos(angleRad)).toFloat(),
                        center.y + (bodyR * 0.22f * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (bodyR * 0.88f * cos(angleRad)).toFloat(),
                        center.y + (bodyR * 0.88f * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = valueFormatter(value),
            style = MaterialTheme.typography.labelMedium,
            color = IvoryText,
            maxLines = 1
        )
    }
}

/**
 * Fader Vertical de Canal Analógico (para EQ Paramétrico 4 Bandas).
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

                // Marcas dB laterales
                for (i in 0..8) {
                    val y = trackTop + trackH * (i / 8f)
                    val isCenter = i == 4
                    val tickW = if (isCenter) 10.dp.toPx() else 6.dp.toPx()
                    val color = if (isCenter) GoldHighlight else GoldDeepBronze
                    drawLine(color, Offset(cx - 12.dp.toPx() - tickW, y), Offset(cx - 10.dp.toPx(), y), 1.2.dp.toPx())
                    drawLine(color, Offset(cx + 10.dp.toPx(), y), Offset(cx + 12.dp.toPx() + tickW, y), 1.2.dp.toPx())
                }

                // Ranura empotrada en carbono
                drawRoundRect(
                    color = CarbonVoid,
                    topLeft = Offset(cx - 4.dp.toPx(), trackTop),
                    size = Size(8.dp.toPx(), trackH),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )

                // Indicador dorado desde 0 dB al valor actual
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

                // Cabezal metálico maquinado del fader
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
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(1.dp, GoldBurnished, RoundedCornerShape(10.dp))
            .padding(10.dp)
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
                style = MaterialTheme.typography.labelSmall,
                color = VuAmberGlow
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .semantics { contentDescription = "Osciloscopio de forma de onda y espectro de frecuencias FFT" }
        ) {
            // Rejilla calibrada
            val gridColor = GoldDeepBronze.copy(alpha = 0.35f)
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
            }
            for (i in 1..7) {
                val x = size.width * i / 8f
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
            }

            // Espectro FFT 32 bandas de fondo
            if (spectrumBands.isNotEmpty()) {
                val barW = size.width / spectrumBands.size
                for (i in spectrumBands.indices) {
                    val h = (spectrumBands[i].coerceIn(0f, 1f)) * size.height * 0.92f
                    val x = i * barW
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(GoldHighlight.copy(alpha = 0.65f), Gold24k.copy(alpha = 0.35f), GoldDeepBronze.copy(alpha = 0.12f)),
                            startY = size.height - h,
                            endY = size.height
                        ),
                        topLeft = Offset(x + 1.5f, size.height - h),
                        size = Size((barW - 3f).coerceAtLeast(1.5f), h)
                    )
                }
            }

            // Envolvente de forma de onda en oro brillante centrada
            if (waveform.isNotEmpty()) {
                val midY = size.height * 0.5f
                val stepX = size.width / waveform.size.coerceAtLeast(1)
                for (i in waveform.indices) {
                    val amp = waveform[i].coerceIn(0f, 1f) * size.height * 0.44f
                    val x = i * stepX + stepX * 0.5f
                    drawLine(
                        color = GoldHighlight,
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

@Composable
fun GoldPrimaryButton(
    text: String,
    onClick: () -> Unit,
    testTagName: String,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !enabled -> CarbonSurfaceElevated
        isDanger -> LedCrimson
        else -> Gold24k
    }
    val fg = when {
        !enabled -> PewterText
        isDanger -> IvoryText
        else -> CarbonVoid
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = CarbonSurfaceElevated,
            disabledContentColor = PewterText
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier
            .height(48.dp)
            .testTag(testTagName)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CarbonOutlinedButton(
    text: String,
    onClick: () -> Unit,
    testTagName: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) Gold24k else GoldDeepBronze),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CarbonChassis,
            contentColor = GoldChampagne,
            disabledContentColor = PewterText
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
            .height(48.dp)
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

@Composable
fun TelemetryChip(
    label: String,
    value: String,
    accent: Color = GoldChampagne,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF121620), CarbonVoid))
            )
            .border(0.9.dp, GoldDeepBronze.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = PewterText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

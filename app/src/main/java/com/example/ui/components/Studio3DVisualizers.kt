package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AudioTelemetry
import com.example.model.ReverbSpace
import com.example.model.VoiceDspSettings
import com.example.ui.theme.CarbonChassis
import com.example.ui.theme.CarbonVoid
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
import com.example.ui.theme.NeonCyanGlow
import com.example.ui.theme.PewterText
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.SapphireGlow
import com.example.ui.theme.VuAmberGlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

private const val EQ_MIN_HZ = 40f
private const val EQ_MAX_HZ = 16000f

private fun freqToNormX(hz: Float): Float {
    val clamped = hz.coerceIn(EQ_MIN_HZ, EQ_MAX_HZ)
    return (ln(clamped / EQ_MIN_HZ) / ln(EQ_MAX_HZ / EQ_MIN_HZ)).coerceIn(0f, 1f)
}

private fun normXToFreq(normX: Float): Float {
    return EQ_MIN_HZ * (EQ_MAX_HZ / EQ_MIN_HZ).pow(normX.coerceIn(0f, 1f))
}

/**
 * Evalúa la respuesta real en dB del filtro EQ 4 bandas + HPF 80Hz en la frecuencia [hz].
 */
private fun evaluateEqCurveDb(hz: Float, dsp: VoiceDspSettings): Float {
    if (dsp.bypass) return 0f
    // HPF 80 Hz de-plosive roll-off
    val hpfStrength = (dsp.hpfDePlosivePct / 100f).coerceIn(0f, 1f)
    val hpfDb = if (hz < 120f && hpfStrength > 0.01f) {
        val ratio = (80f / hz.coerceAtLeast(25f))
        (-12f * hpfStrength * (ratio.pow(2f) - 0.45f).coerceAtLeast(0f)).coerceIn(-12f, 0f)
    } else 0f

    // Low shelf 110 Hz
    val lowWeight = 1f / (1f + (hz / 135f).pow(2.2f))
    // Low-Mid bell 450 Hz
    val lmOct = ln(hz / 450f) / ln(2f)
    val lowMidWeight = exp((-lmOct * lmOct) / 0.65f)
    // High-Mid bell 2600 Hz
    val hmOct = ln(hz / 2600f) / ln(2f)
    val highMidWeight = exp((-hmOct * hmOct) / 0.72f)
    // High shelf 8000 Hz
    val highWeight = 1f / (1f + (6400f / hz.coerceAtLeast(40f)).pow(2.2f))

    return (hpfDb +
        dsp.eqLowDb * lowWeight +
        dsp.eqLowMidDb * lowMidWeight +
        dsp.eqHighMidDb * highMidWeight +
        dsp.eqHighDb * highWeight).coerceIn(-13f, 13f)
}

/**
 * Ecualizador 3D Interactivo con Malla de Ondas Sonoras en Perspectiva Real:
 * - Proyecta las 14 capas históricas del espectro FFT 32-bandas en profundidad Z (3D waterfall).
 * - Ondas armónicas vivas reactivas a F0, RMS y Formantes F1–F4 de la voz.
 * - Curva paramétrica RBJ superpuesta con 4 nodos dorados arrastrables directamente en el lienzo.
 */
@Composable
fun Interactive3DEqualizerCanvas(
    dsp: VoiceDspSettings,
    telemetry: AudioTelemetry,
    isLiveActive: Boolean,
    onUpdateEqBand: (bandIndex: Int, newDb: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "eq3d_wave")
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "eq3d_phase"
    )
    var draggingBand by remember { mutableIntStateOf(-1) }
    val bandFreqs = listOf(110f, 450f, 2600f, 8000f)
    val bandGains = listOf(dsp.eqLowDb, dsp.eqLowMidDb, dsp.eqHighMidDb, dsp.eqHighDb)
    val bandNames = listOf("110Hz", "450Hz", "2.6k", "8.0k")

    val rmsEnergy = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0.05f, 1f)
    val history = remember(telemetry.spectrumHistory, telemetry.spectrumBands) {
        val base = if (telemetry.spectrumHistory.isNotEmpty()) {
            telemetry.spectrumHistory.takeLast(14)
        } else {
            List(10) { telemetry.spectrumBands.ifEmpty { List(32) { 0f } } }
        }
        base
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A0F1A), CarbonVoid, Color(0xFF06070B)))
            )
            .border(
                1.2.dp,
                Brush.linearGradient(listOf(Gold24k, CyanTelemetry.copy(alpha = 0.7f), GoldHighlight)),
                RoundedCornerShape(14.dp)
            )
            .padding(10.dp)
    ) {
        // Cabecera clara del EQ 3D con lecturas vivas
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ECUALIZADOR 3D REACTIVO · ONDAS DE VOZ",
                    style = MaterialTheme.typography.labelLarge,
                    color = GoldHighlight
                )
                Text(
                    text = "Arrastra los 4 nodos dorados para esculpir la curva en tiempo real",
                    style = MaterialTheme.typography.labelSmall,
                    color = PewterText
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (telemetry.detectedF0Hz > 40f) "F0 ${telemetry.detectedF0Hz.toInt()} Hz (${telemetry.pitchNoteLabel})" else "F0 --- Hz",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = NeonCyanGlow
                )
                Text(
                    text = "RMS ${String.format("%.1f", telemetry.rmsDb)} dB",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = GoldChampagne
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(238.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CarbonVoid)
                .border(0.8.dp, GoldDeepBronze.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .testTag("interactive_3d_eq_canvas")
                .semantics { contentDescription = "Ecualizador 3D interactivo con ondas sonoras reactivas a la voz" }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bandGains) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                var bestIdx = -1
                                var bestDist = Float.MAX_VALUE
                                bandFreqs.forEachIndexed { idx, freq ->
                                    val nx = freqToNormX(freq) * w
                                    val ny = h * (0.5f - (bandGains[idx] / 26f))
                                    val d = kotlin.math.hypot(startOffset.x - nx, startOffset.y - ny)
                                    if (d < bestDist && d < 95f) {
                                        bestDist = d
                                        bestIdx = idx
                                    }
                                }
                                draggingBand = bestIdx
                            },
                            onDragEnd = { draggingBand = -1 },
                            onDragCancel = { draggingBand = -1 }
                        ) { change, _ ->
                            if (draggingBand in 0..3) {
                                change.consume()
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val normY = (change.position.y / h).coerceIn(0.05f, 0.95f)
                                val newDb = ((0.5f - normY) * 26f).coerceIn(-12f, 12f)
                                onUpdateEqBand(draggingBand, newDb)
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val horizonY = h * 0.22f
                val floorBottomY = h * 0.90f
                val centerX = w * 0.5f

                // 1. Resplandor atmosférico 3D reactivo a la energía vocal
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SapphireGlow.copy(alpha = 0.14f + rmsEnergy * 0.18f),
                            SapphireDeep.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(centerX, h * 0.42f),
                        radius = w * 0.72f
                    )
                )

                // 2. Piso de rejilla 3D en perspectiva (converge hacia el horizonte)
                val gridColor = GoldDeepBronze.copy(alpha = 0.34f)
                val perspectiveRows = 7
                for (r in 0..perspectiveRows) {
                    val t = r.toFloat() / perspectiveRows
                    val eased = t * t
                    val y = horizonY + (floorBottomY - horizonY) * eased
                    val halfSpan = w * (0.30f + 0.20f * eased)
                    drawLine(
                        color = gridColor.copy(alpha = 0.15f + eased * 0.32f),
                        start = Offset(centerX - halfSpan, y),
                        end = Offset(centerX + halfSpan, y),
                        strokeWidth = 1f
                    )
                }
                val guideFreqs = listOf(80f, 110f, 450f, 1000f, 2600f, 8000f, 14000f)
                for (gf in guideFreqs) {
                    val nx = freqToNormX(gf)
                    val topX = centerX + (nx - 0.5f) * w * 0.60f
                    val botX = nx * w
                    drawLine(
                        color = gridColor.copy(alpha = 0.28f),
                        start = Offset(topX, horizonY),
                        end = Offset(botX, floorBottomY),
                        strokeWidth = 1f
                    )
                }

                // 3. Pilares luminosos de Formantes F1..F4 reales de la voz
                telemetry.formantsLiveHz.take(4).forEachIndexed { idx, fHz ->
                    if (fHz > 100f) {
                        val nx = freqToNormX(fHz)
                        val fx = nx * w
                        val col = if (idx < 2) NeonCyanGlow else GoldChampagne
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, col.copy(alpha = 0.10f + rmsEnergy * 0.14f), Color.Transparent)
                            ),
                            topLeft = Offset(fx - 10.dp.toPx(), horizonY),
                            size = Size(20.dp.toPx(), floorBottomY - horizonY)
                        )
                    }
                }

                // 4. Capas 3D de Ondas Sonoras (Waterfall en perspectiva Z desde el fondo hacia el frente)
                val layers = history.size.coerceAtLeast(1)
                for (layerIdx in 0 until layers) {
                    val depthNorm = layerIdx.toFloat() / max(1, layers - 1) // 0 = fondo lejano, 1 = frente vivo
                    val zEase = depthNorm.pow(1.45f)
                    val baseY = horizonY + (floorBottomY - horizonY) * (0.12f + 0.84f * zEase)
                    val xScale = 0.62f + 0.38f * zEase
                    val maxWaveH = h * (0.16f + 0.34f * zEase)
                    val bands = history[layerIdx]
                    val nPts = bands.size.coerceAtLeast(8)

                    val wavePath = Path()
                    val fillPath = Path()
                    var prevX = 0f
                    var prevY = baseY

                    for (b in 0 until nPts) {
                        val u = b.toFloat() / (nPts - 1)
                        val px = centerX + (u - 0.5f) * w * xScale
                        val mag = bands.getOrElse(b) { 0f }.coerceIn(0f, 1f)
                        val eqBoost = 1f + (evaluateEqCurveDb(normXToFreq(u), dsp) / 28f)
                        val harmonicRipple = sin(u * 14f + wavePhase + depthNorm * 3.5f) *
                            (0.015f + if (isLiveActive) rmsEnergy * 0.055f else 0.01f)
                        val amp = ((mag * eqBoost).coerceIn(0f, 1.25f) + abs(harmonicRipple)) * maxWaveH
                        val py = (baseY - amp).coerceAtLeast(h * 0.05f)

                        if (b == 0) {
                            wavePath.moveTo(px, py)
                            fillPath.moveTo(px, baseY)
                            fillPath.lineTo(px, py)
                        } else {
                            val midX = (prevX + px) * 0.5f
                            wavePath.quadraticTo(prevX, prevY, midX, (prevY + py) * 0.5f)
                            fillPath.quadraticTo(prevX, prevY, midX, (prevY + py) * 0.5f)
                        }
                        prevX = px
                        prevY = py
                    }
                    wavePath.lineTo(prevX, prevY)
                    fillPath.lineTo(prevX, prevY)
                    fillPath.lineTo(prevX, baseY)
                    fillPath.close()

                    val ribbonColor = when {
                        depthNorm > 0.85f -> GoldHighlight
                        depthNorm > 0.55f -> NeonCyanGlow
                        else -> SapphireGlow
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ribbonColor.copy(alpha = 0.08f + zEase * 0.22f),
                                Color.Transparent
                            ),
                            startY = baseY - maxWaveH,
                            endY = baseY
                        )
                    )
                    drawPath(
                        path = wavePath,
                        color = ribbonColor.copy(alpha = 0.22f + zEase * 0.72f),
                        style = Stroke(
                            width = (1.0f + zEase * 1.6f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }

                // 5. Línea de referencia 0 dB
                val zeroY = h * 0.50f
                drawLine(
                    color = IvoryText.copy(alpha = 0.22f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )

                // 6. Curva Matemática Real de Respuesta de Frecuencia EQ 4-Bandas + HPF
                val eqPath = Path()
                val eqFill = Path()
                val curveSamples = 84
                for (s in 0..curveSamples) {
                    val nx = s.toFloat() / curveSamples
                    val hz = normXToFreq(nx)
                    val db = evaluateEqCurveDb(hz, dsp)
                    val cx = nx * w
                    val cy = (h * (0.5f - db / 26f)).coerceIn(8f, h - 8f)
                    if (s == 0) {
                        eqPath.moveTo(cx, cy)
                        eqFill.moveTo(cx, zeroY)
                        eqFill.lineTo(cx, cy)
                    } else {
                        eqPath.lineTo(cx, cy)
                        eqFill.lineTo(cx, cy)
                    }
                }
                eqFill.lineTo(w, zeroY)
                eqFill.close()

                drawPath(
                    path = eqFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(Gold24k.copy(alpha = 0.24f), Color.Transparent),
                        startY = h * 0.1f,
                        endY = h * 0.9f
                    )
                )
                drawPath(
                    path = eqPath,
                    color = GoldHighlight,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // 7. 4 Nodos Dorados Interactivos Arrastrables
                bandFreqs.forEachIndexed { idx, freq ->
                    val nx = freqToNormX(freq) * w
                    val ny = (h * (0.5f - bandGains[idx] / 26f)).coerceIn(14f, h - 14f)
                    val isDragging = draggingBand == idx
                    val r = if (isDragging) 11.dp.toPx() else 8.dp.toPx()
                    drawCircle(
                        color = GoldHighlight.copy(alpha = if (isDragging) 0.40f else 0.22f),
                        radius = r * 1.9f,
                        center = Offset(nx, ny)
                    )
                    drawCircle(
                        color = CarbonVoid,
                        radius = r,
                        center = Offset(nx, ny)
                    )
                    drawCircle(
                        color = if (isDragging) NeonCyanGlow else GoldHighlight,
                        radius = r,
                        center = Offset(nx, ny),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                    drawCircle(
                        color = if (isDragging) NeonCyanGlow else Gold24k,
                        radius = 3.2.dp.toPx(),
                        center = Offset(nx, ny)
                    )
                }
            }

            // Etiqueta +12dB / 0dB / -12dB en borde izquierdo
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp, top = 8.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("+12", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily), color = PewterText)
                Spacer(modifier = Modifier.height(68.dp))
                Text("0dB", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily), color = GoldChampagne)
                Spacer(modifier = Modifier.height(68.dp))
                Text("-12", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily), color = PewterText)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        // Tira de lecturas numéricas claras de las 4 bandas
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            bandNames.forEachIndexed { idx, name ->
                val v = bandGains[idx]
                Text(
                    text = "$name: ${String.format("%+.1f", v)} dB",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (abs(v) > 0.2f) GoldHighlight else PewterText
                )
            }
        }
    }
}

/**
 * Gráfica en Tiempo Real de Desplazamiento de Pitch WSOLA y Formantes Vocales F1–F4.
 */
@Composable
fun PitchFormantShiftGraphCanvas(
    dsp: VoiceDspSettings,
    telemetry: AudioTelemetry,
    modifier: Modifier = Modifier
) {
    val formants = telemetry.formantsLiveHz.ifEmpty { listOf(580f, 1520f, 2580f, 3620f) }
    val formantRatio = 2.0.pow(dsp.formantShiftSemitones / 12.0).toFloat()
    val pitchRatio = 2.0.pow(dsp.pitchShiftSemitones / 12.0).toFloat()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(0.9.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ENVOLVENTE DE FORMANTES (ORIGINAL vs EDITADA)", style = MaterialTheme.typography.labelMedium, color = GoldChampagne)
            Text(
                text = "Pitch ×${String.format("%.2f", pitchRatio)} · Form ×${String.format("%.2f", formantRatio)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = NeonCyanGlow
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .semantics { contentDescription = "Gráfica en tiempo real de desplazamiento de formantes vocales" }
        ) {
            val w = size.width
            val h = size.height
            val maxF = 5000f

            // Rejilla vertical kHz
            for (k in 1..4) {
                val x = w * (k * 1000f / maxF)
                drawLine(GoldDeepBronze.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, h), 1f)
            }

            fun evalEnvelope(freq: Float, shift: Float): Float {
                var sum = 0.08f
                formants.take(4).forEachIndexed { idx, f ->
                    val center = (f * shift).coerceIn(180f, 4800f)
                    val bw = 160f + idx * 95f
                    val d = (freq - center) / bw
                    sum += exp(-d * d) * (0.95f - idx * 0.14f)
                }
                return sum.coerceIn(0f, 1.35f)
            }

            val origPath = Path()
            val shiftPath = Path()
            val steps = 72
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val freq = 100f + u * (maxF - 100f)
                val x = u * w
                val yOrig = h * (0.92f - (evalEnvelope(freq, 1f) / 1.4f) * 0.82f)
                val yShift = h * (0.92f - (evalEnvelope(freq, formantRatio) / 1.4f) * 0.82f)
                if (i == 0) {
                    origPath.moveTo(x, yOrig)
                    shiftPath.moveTo(x, yShift)
                } else {
                    origPath.lineTo(x, yOrig)
                    shiftPath.lineTo(x, yShift)
                }
            }
            drawPath(
                path = origPath,
                color = CyanTelemetry.copy(alpha = 0.7f),
                style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            )
            drawPath(
                path = shiftPath,
                color = GoldHighlight,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("— — Original (Cyan)", style = MaterialTheme.typography.labelSmall, color = CyanTelemetry)
            Text("━━ Editada (Oro 24k)", style = MaterialTheme.typography.labelSmall, color = GoldHighlight)
            Text("Gate: ${dsp.noiseGateDb.toInt()} dB", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = VuAmberGlow)
        }
    }
}

/**
 * Gráfica en Tiempo Real de Curva de Transferencia Dinámica:
 * Noise Gate + Compresión FET/Opto + Techo True-Peak + Punto Luminoso en Vivo (RMS actual).
 */
@Composable
fun DynamicsTransferGraphCanvas(
    dsp: VoiceDspSettings,
    telemetry: AudioTelemetry,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(0.9.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("CURVA DE DINÁMICA EN VIVO (GATE · FET/OPTO · LIMITADOR)", style = MaterialTheme.typography.labelMedium, color = GoldChampagne)
            Text(
                text = "GR -${String.format("%.1f", telemetry.gainReductionDb)} dB",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = VuAmberGlow
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .semantics { contentDescription = "Gráfica de transferencia dinámica con compresión y limitador en tiempo real" }
        ) {
            val w = size.width
            val h = size.height
            fun dbToX(db: Float): Float = ((db + 60f) / 60f).coerceIn(0f, 1f) * w
            fun dbToY(db: Float): Float = (1f - ((db + 60f) / 60f).coerceIn(0f, 1f)) * h

            // Rejilla cada 15 dB
            for (d in listOf(-45f, -30f, -15f)) {
                val x = dbToX(d)
                val y = dbToY(d)
                drawLine(GoldDeepBronze.copy(alpha = 0.30f), Offset(x, 0f), Offset(x, h), 1f)
                drawLine(GoldDeepBronze.copy(alpha = 0.30f), Offset(0f, y), Offset(w, y), 1f)
            }

            // Diagonal 1:1 (sin compresión)
            drawLine(
                color = PewterText.copy(alpha = 0.35f),
                start = Offset(0f, h),
                end = Offset(w, 0f),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )

            // Zona Noise Gate (rojo suave)
            val gateX = dbToX(dsp.noiseGateDb.coerceIn(-60f, -15f))
            drawRect(
                color = LedCrimson.copy(alpha = 0.14f),
                topLeft = Offset(0f, 0f),
                size = Size(gateX, h)
            )

            // Línea de techo True-Peak (esmeralda)
            val tpY = dbToY(dsp.truePeakCeilingDb)
            drawLine(
                color = LedEmerald.copy(alpha = 0.78f),
                start = Offset(0f, tpY),
                end = Offset(w, tpY),
                strokeWidth = 1.4.dp.toPx()
            )

            // Curva real de transferencia Input dB -> Output dB
            val ratioEff = (dsp.compRatio * (0.65f + dsp.fetOptoAmountPct / 120f)).coerceIn(1.2f, 10f)
            val thresh = dsp.compThresholdDb.coerceIn(-45f, -4f)
            fun transferDb(inDb: Float): Float {
                val gated = if (inDb < dsp.noiseGateDb) inDb - 18f else inDb
                val compressed = if (gated > thresh) {
                    thresh + (gated - thresh) / ratioEff
                } else gated
                return (compressed + dsp.compMakeupDb * 0.45f).coerceAtMost(dsp.truePeakCeilingDb).coerceAtLeast(-60f)
            }

            val path = Path()
            for (i in 0..60) {
                val inDb = -60f + i.toFloat()
                val outDb = transferDb(inDb)
                val x = dbToX(inDb)
                val y = dbToY(outDb)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = GoldHighlight, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))

            // Punto luminoso en tiempo real siguiendo el nivel RMS actual de la voz
            val liveIn = telemetry.rmsDb.coerceIn(-60f, 0f)
            val liveOut = transferDb(liveIn)
            val lx = dbToX(liveIn)
            val ly = dbToY(liveOut)
            drawCircle(color = NeonCyanGlow.copy(alpha = 0.30f), radius = 12.dp.toPx(), center = Offset(lx, ly))
            drawCircle(color = NeonCyanGlow, radius = 5.dp.toPx(), center = Offset(lx, ly))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Entrada -60..0 dB", style = MaterialTheme.typography.labelSmall, color = PewterText)
            Text("Umbral ${dsp.compThresholdDb.toInt()} dB · ${String.format("%.1f", dsp.compRatio)}:1", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = GoldChampagne)
            Text("Techo ${String.format("%.1f", dsp.truePeakCeilingDb)} dBTP", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = LedEmerald)
        }
    }
}

/**
 * Gráficas lado a lado en Tiempo Real para Saturación Valvular (Waveshaper tanh)
 * y Respuesta al Impulso Acústica (Reverb Schroeder/Convolución).
 */
@Composable
fun TubeAndReverbLiveGraphs(
    dsp: VoiceDspSettings,
    telemetry: AudioTelemetry,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Izquierda: Curva Valvular tanh
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(CarbonVoid)
                .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Text(
                text = "VÁLVULA (${(dsp.tubeWarmth * 100).toInt()}%)",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = VuAmberGlow
            )
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                val w = size.width
                val h = size.height
                drawLine(GoldDeepBronze.copy(alpha = 0.35f), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
                drawLine(GoldDeepBronze.copy(alpha = 0.35f), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)
                // Referencia lineal
                drawLine(
                    color = PewterText.copy(alpha = 0.32f),
                    start = Offset(4f, h - 4f),
                    end = Offset(w - 4f, 4f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                )
                val drive = 1f + dsp.tubeWarmth * 3.8f
                val norm = tanh(drive).coerceAtLeast(0.01f)
                val p = Path()
                for (i in 0..48) {
                    val xNorm = -1f + 2f * (i / 48f)
                    val yVal = tanh(xNorm * drive) / norm
                    val px = (xNorm * 0.5f + 0.5f) * (w - 8f) + 4f
                    val py = (0.5f - yVal * 0.45f) * h
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                drawPath(p, color = VuAmberGlow, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        // Derecha: Respuesta al Impulso del Espacio Acústico (IR)
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(CarbonVoid)
                .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Text(
                text = "IR · ${dsp.reverbSpace.label.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = NeonCyanGlow,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                val w = size.width
                val h = size.height
                val spaceScale = when (dsp.reverbSpace) {
                    ReverbSpace.SECO -> 0.25f
                    ReverbSpace.ESTUDIO -> 0.52f
                    ReverbSpace.PLACA -> 0.74f
                    ReverbSpace.CATEDRAL -> 1.0f
                }
                val tau = (0.18f + dsp.reverbDecay * 0.72f) * spaceScale
                val wetAmp = (0.22f + dsp.reverbMix * 0.95f).coerceIn(0.12f, 1f)
                val energy = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0.25f, 1f)

                // Impulso directo + reflexiones tempranas + cola exponencial
                val bars = 26
                val bw = w / bars
                for (i in 0 until bars) {
                    val t = i.toFloat() / (bars - 1)
                    val env = if (i == 0) 0.92f else (exp(-t * (4.2f / tau.coerceAtLeast(0.12f))) * wetAmp * (0.75f + 0.25f * abs(cos(i * 1.9f))))
                    val bh = (env * h * 0.90f * (0.75f + 0.25f * energy)).coerceIn(2f, h * 0.92f)
                    val col = if (i == 0) GoldHighlight else NeonCyanGlow.copy(alpha = (0.35f + env * 0.65f).coerceIn(0.2f, 0.95f))
                    drawRect(
                        color = col,
                        topLeft = Offset(i * bw + 1f, h - bh),
                        size = Size((bw - 2.5f).coerceAtLeast(1.5f), bh)
                    )
                }
            }
        }
    }
}

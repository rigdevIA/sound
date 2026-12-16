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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AudioTelemetry
import com.example.model.BiomechDna
import com.example.model.CurveLane
import com.example.model.KeyDetectionResult
import com.example.model.MelodyNote
import com.example.model.NoteDuration
import com.example.model.StaffClef
import com.example.model.StaffVoice
import com.example.ui.theme.CarbonChassis
import com.example.ui.theme.CarbonPanel
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.SapphireGlow
import com.example.ui.theme.VuAmberGlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cápsula Acústica Holográfica 3D (Oro 24k + Núcleo Zafiro reactivo a RMS/F0/Espectro) + HUD en vivo.
 */
@Composable
fun HolographicCapsule3D(
    telemetry: AudioTelemetry,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "capsule3d")
    val orbitAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(7200, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )
    val energy = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0.08f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(SapphireDeep.copy(alpha = 0.55f), CarbonChassis, CarbonVoid)
                )
            )
            .border(1.dp, GoldDeepBronze, RoundedCornerShape(12.dp))
            .semantics { contentDescription = "Cápsula acústica holográfica 3D y telemetría de voz" }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.50f
            val baseR = min(size.width, size.height) * 0.30f

            // Rejilla holográfica sutil
            for (i in 1..4) {
                val r = baseR * (0.65f + i * 0.32f)
                drawOval(
                    color = Gold24k.copy(alpha = 0.14f),
                    topLeft = Offset(cx - r * 1.45f, cy - r * 0.42f),
                    size = Size(r * 2.9f, r * 0.84f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Anillos 3D orbitales dorados y zafiro modulados por espectro real
            val spec = telemetry.spectrumBands
            val ringPts = 48
            val ringPathGold = Path()
            val ringPathSapphire = Path()
            for (i in 0..ringPts) {
                val theta = (i.toFloat() / ringPts) * 2f * PI.toFloat() + orbitAngle
                val bandVal = if (spec.isNotEmpty()) spec[i % spec.size] else 0f
                val radMod = baseR * (1.12f + bandVal * 0.38f + if (isActive) energy * 0.16f else 0f)
                val gx = cx + cos(theta) * radMod * 1.38f
                val gy = cy + sin(theta) * radMod * 0.46f
                if (i == 0) ringPathGold.moveTo(gx, gy) else ringPathGold.lineTo(gx, gy)

                val theta2 = -theta * 0.85f
                val sx = cx + cos(theta2) * radMod * 0.65f
                val sy = cy + sin(theta2) * radMod * 1.18f
                if (i == 0) ringPathSapphire.moveTo(sx, sy) else ringPathSapphire.lineTo(sx, sy)
            }
            drawPath(ringPathSapphire, color = SapphireGlow.copy(alpha = 0.55f), style = Stroke(width = 1.6.dp.toPx()))
            drawPath(ringPathGold, color = GoldChampagne.copy(alpha = 0.80f), style = Stroke(width = 1.8.dp.toPx()))

            // Cuerpo de cápsula condensador de estudio (oro cepillado + rejilla)
            val capW = baseR * 0.92f
            val capH = baseR * 1.56f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(GoldDeepBronze, Gold24k, GoldHighlight, Gold24k, GoldDeepBronze)
                ),
                topLeft = Offset(cx - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(capW / 2f, capW / 2f)
            )
            // Núcleo interior zafiro luminoso (pulsa con energía real)
            val coreR = capW * (0.30f + energy * 0.16f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CyanTelemetry, SapphireGlow, SapphireDeep.copy(alpha = 0.2f)),
                    center = Offset(cx, cy - capH * 0.12f),
                    radius = coreR * 1.6f
                ),
                radius = coreR,
                center = Offset(cx, cy - capH * 0.12f)
            )
            // Malla acústica horizontal de la cápsula
            for (k in -4..4) {
                val yLine = cy + k * (capH * 0.085f)
                drawLine(
                    color = CarbonVoid.copy(alpha = 0.52f),
                    start = Offset(cx - capW * 0.44f, yLine),
                    end = Offset(cx + capW * 0.44f, yLine),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
            // Bisel metálico central
            drawLine(
                color = GoldHighlight,
                start = Offset(cx - capW * 0.52f, cy + capH * 0.12f),
                end = Offset(cx + capW * 0.52f, cy + capH * 0.12f),
                strokeWidth = 2.5.dp.toPx()
            )
        }

        // HUD Telemetría de 4 esquinas
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text("F0 LIVE", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
            Text(
                text = if (telemetry.detectedF0Hz > 0f) "${telemetry.detectedF0Hz.toInt()} Hz (${telemetry.pitchNoteLabel})" else "-- Hz",
                style = MaterialTheme.typography.labelMedium,
                color = GoldHighlight
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text("GLOTIS Rd", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
            Text(
                text = String.format("%.2f", telemetry.rdLive),
                style = MaterialTheme.typography.labelMedium,
                color = CyanTelemetry
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text("LUFS INT", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
            Text(
                text = if (telemetry.lufsIntegrated > -69f) String.format("%.1f LUFS", telemetry.lufsIntegrated) else "-- LUFS",
                style = MaterialTheme.typography.labelMedium,
                color = GoldChampagne
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text("TRUE PEAK", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
            val tpColor = if (telemetry.truePeakDbtp > -0.8f) LedCrimson else LedEmerald
            Text(
                text = if (telemetry.truePeakDbtp > -69f) String.format("%.1f dBTP", telemetry.truePeakDbtp) else "-- dBTP",
                style = MaterialTheme.typography.labelMedium,
                color = tpColor
            )
        }
    }
}

/**
 * Monitor Anatómico Sagital del Tracto Vocal en Vivo:
 * Visualiza resonancia de pecho, longitud de tracto (13.5-19.5 cm), vibración glotal (Rd),
 * máscara nasal, aura Squillo 3 kHz y apertura bucal F1/F2.
 */
@Composable
fun VocalAnatomyMonitor(
    dna: BiomechDna,
    telemetry: AudioTelemetry,
    modifier: Modifier = Modifier
) {
    val energy = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0.15f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(0.9.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .semantics { contentDescription = "Monitor anatómico del tracto vocal y resonadores físicos" }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.34f
            val tractNorm = ((dna.tractLengthCm - 13.5f) / 6.0f).coerceIn(0f, 1f)
            val larynxY = h * (0.64f + tractNorm * 0.14f)

            // 1. Resonador de Pecho (baja frecuencia)
            val chestAlpha = (dna.chestPct / 100f * 0.65f * energy).coerceIn(0.08f, 0.72f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VuAmberGlow.copy(alpha = chestAlpha), Color.Transparent),
                    center = Offset(cx, h * 0.88f),
                    radius = h * 0.34f
                ),
                radius = h * 0.34f,
                center = Offset(cx, h * 0.88f)
            )

            // 2. Resonador de Cabeza / Cráneo
            val headAlpha = (dna.headPct / 100f * 0.65f * energy).coerceIn(0.08f, 0.70f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SapphireGlow.copy(alpha = headAlpha), Color.Transparent),
                    center = Offset(cx - w * 0.03f, h * 0.24f),
                    radius = h * 0.30f
                ),
                radius = h * 0.30f,
                center = Offset(cx - w * 0.03f, h * 0.24f)
            )

            // 3. Máscara Nasal + Squillo 3 kHz
            val maskAlpha = ((dna.maskPct + dna.squilloPct) / 200f * 0.72f * energy).coerceIn(0.10f, 0.80f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GoldHighlight.copy(alpha = maskAlpha), Color.Transparent),
                    center = Offset(cx + w * 0.12f, h * 0.38f),
                    radius = h * 0.24f
                ),
                radius = h * 0.24f,
                center = Offset(cx + w * 0.12f, h * 0.38f)
            )

            // Silueta sagital limpia (perfil cabeza + faringe + boca)
            val profilePath = Path().apply {
                moveTo(cx - w * 0.11f, h * 0.94f)
                lineTo(cx - w * 0.12f, h * 0.35f)
                cubicTo(cx - w * 0.12f, h * 0.08f, cx + w * 0.14f, h * 0.08f, cx + w * 0.15f, h * 0.32f)
                lineTo(cx + w * 0.20f, h * 0.42f) // Nariz
                lineTo(cx + w * 0.15f, h * 0.47f)
                lineTo(cx + w * 0.17f, h * 0.56f) // Labio sup
                lineTo(cx + w * 0.16f, h * 0.67f) // Mentón
                lineTo(cx + w * 0.07f, h * 0.72f)
                lineTo(cx + w * 0.07f, h * 0.94f)
            }
            drawPath(profilePath, color = Gold24k.copy(alpha = 0.82f), style = Stroke(width = 1.6.dp.toPx()))

            // Conducto faringe -> cavidad oral
            val tractPath = Path().apply {
                moveTo(cx - w * 0.02f, larynxY)
                lineTo(cx - w * 0.02f, h * 0.46f)
                cubicTo(cx + w * 0.02f, h * 0.42f, cx + w * 0.10f, h * 0.46f, cx + w * 0.16f, h * 0.55f)
            }
            drawPath(tractPath, color = CyanTelemetry.copy(alpha = 0.85f), style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round))

            // Pliegues vocales (glotis) coloreados por registro M1 (oro) ↔ M2 (zafiro)
            val isM2 = dna.registerPct > 55f
            val glotColor = if (isM2) SapphireGlow else GoldHighlight
            drawLine(
                color = glotColor,
                start = Offset(cx - w * 0.055f, larynxY),
                end = Offset(cx + w * 0.015f, larynxY),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Columna derecha de lectura biomecánica en vivo
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalAlignment = Alignment.End
        ) {
            val regLbl = if (dna.registerPct < 45f) "M1 PECHO" else if (dna.registerPct < 70f) "MIXTO" else "M2 CABEZA"
            Text("REGISTRO: $regLbl", style = MaterialTheme.typography.labelSmall, color = GoldHighlight)
            Text("TRACTO: ${String.format("%.1f", dna.tractLengthCm)} cm", style = MaterialTheme.typography.labelSmall, color = CyanTelemetry)
            Text("PECHO ${dna.chestPct.toInt()}% · MÁSC ${dna.maskPct.toInt()}%", style = MaterialTheme.typography.labelSmall, color = IvoryText)
            Text("SQUILLO 3k: ${dna.squilloPct.toInt()}% · Ps ${dna.supportPs.toInt()}", style = MaterialTheme.typography.labelSmall, color = GoldChampagne)
            val f1 = telemetry.formantsLiveHz.getOrElse(0) { 580f }.toInt()
            val f2 = telemetry.formantsLiveHz.getOrElse(1) { 1520f }.toInt()
            Text("F1 ${f1}Hz · F2 ${f2}Hz", style = MaterialTheme.typography.labelSmall, color = PewterText)
        }
    }
}

/**
 * Espectrograma 0–5.5 kHz en tiempo real con guías de formantes F1..F4.
 */
@Composable
fun SpectrogramCanvas(
    columns: List<List<Float>>,
    formantsHz: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CarbonVoid)
            .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
            .semantics { contentDescription = "Espectrograma vocal 0 a 5.5 kHz con formantes F1 a F4" }
    ) {
        if (columns.isEmpty()) {
            drawLine(
                color = GoldDeepBronze.copy(alpha = 0.4f),
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 1.dp.toPx()
            )
            return@Canvas
        }
        val colW = size.width / columns.size.coerceAtLeast(1)
        columns.forEachIndexed { cIdx, bins ->
            val binH = size.height / bins.size.coerceAtLeast(1)
            bins.forEachIndexed { bIdx, mag ->
                val v = mag.coerceIn(0f, 1f)
                if (v > 0.04f) {
                    val color = when {
                        v > 0.72f -> GoldHighlight
                        v > 0.42f -> VuAmberGlow.copy(alpha = 0.85f)
                        else -> SapphireGlow.copy(alpha = (v * 1.4f).coerceIn(0.12f, 0.75f))
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(cIdx * colW, size.height - (bIdx + 1) * binH),
                        size = Size(colW + 0.6f, binH + 0.6f)
                    )
                }
            }
        }
        // Guías horizontales de Formantes F1..F4 sobre 0..5500 Hz
        val maxF = 5500f
        formantsHz.take(4).forEachIndexed { idx, fHz ->
            val y = size.height * (1f - (fHz / maxF).coerceIn(0.05f, 0.96f))
            val c = if (idx < 2) CyanTelemetry else GoldChampagne
            drawLine(
                color = c.copy(alpha = 0.75f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.2.dp.toPx()
            )
        }
    }
}

/**
 * Detector de Tonalidad Krumhansl-Schmuckler (12 Chroma Bins) + Afinador de Cents (±50¢).
 */
@Composable
fun KeyTunerPanel(
    keyDetection: KeyDetectionResult,
    noteLabel: String,
    cents: Float,
    modifier: Modifier = Modifier
) {
    val chromaNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("TONALIDAD DETECTADA", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
                Text(
                    text = "${keyDetection.label} (${keyDetection.confidencePct}%)",
                    style = MaterialTheme.typography.labelLarge,
                    color = GoldHighlight
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("AFINADOR CENTS", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
                val inTune = abs(cents) <= 12f && noteLabel != "--"
                Text(
                    text = "$noteLabel  ${if (noteLabel == "--") "" else String.format("%+.0f¢", cents)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (inTune) LedEmerald else VuAmberGlow
                )
            }
        }

        // Barra de afinación -50¢ .. 0 .. +50¢
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val midX = size.width * 0.5f
            drawRoundRect(
                color = CarbonPanel,
                size = size,
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawLine(
                color = LedEmerald.copy(alpha = 0.85f),
                start = Offset(midX, 0f),
                end = Offset(midX, size.height),
                strokeWidth = 2.dp.toPx()
            )
            val norm = (cents / 50f).coerceIn(-1f, 1f)
            val indicatorX = midX + norm * (size.width * 0.45f)
            drawCircle(
                color = if (abs(cents) <= 12f) LedEmerald else GoldHighlight,
                radius = 5.dp.toPx(),
                center = Offset(indicatorX, size.height * 0.5f)
            )
        }

        // 12 barras Chroma (C .. B)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            for (i in 0 until 12) {
                val energy = keyDetection.chroma12.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                val isRoot = i == keyDetection.rootIndex && keyDetection.confidencePct > 0
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((3f + energy * 23f).dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(if (isRoot) GoldHighlight else SapphireGlow.copy(alpha = 0.75f))
                        )
                    }
                    Text(
                        text = chromaNames[i],
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = if (isRoot) GoldHighlight else PewterText
                    )
                }
            }
        }
    }
}

/**
 * Editor Melodyne Nota-a-Nota Interactivo:
 * Arrastra verticalmente cada bloque de sílaba para cambiar su nota MIDI o editar la curva activa
 * (Pitch Fino ±100c, Dinámica Ps, Registro Rd, Tracto Vocal).
 */
@Composable
fun MelodyneEditorCanvas(
    notes: List<MelodyNote>,
    activeLane: CurveLane,
    onUpdateNote: (index: Int, (MelodyNote) -> MelodyNote) -> Unit,
    modifier: Modifier = Modifier
) {
    val minMidi = 48
    val maxMidi = 76
    val span = (maxMidi - minMidi).toFloat()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(206.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(1.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .testTag("melodyne_editor_canvas")
            .semantics { contentDescription = "Editor Melodyne interactivo de notas y curvas vocales" }
    ) {
        if (notes.isEmpty()) {
            Text(
                text = "Añade notas o importa MIDI/MusicXML para esculpir en Melodyne",
                style = MaterialTheme.typography.bodySmall,
                color = PewterText,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }

        Canvas(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(notes.size, activeLane) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val colW = size.width.toFloat() / notes.size.coerceAtLeast(1)
                        val idx = (change.position.x / colW).toInt().coerceIn(0, notes.lastIndex)
                        val dyNorm = -dragAmount.y / (size.height.toFloat().coerceAtLeast(1f))
                        when (activeLane) {
                            CurveLane.PITCH -> {
                                // Arrastrar cambia MIDI o fine cents según desplazamiento vertical
                                val targetMidi = (maxMidi - ((change.position.y / size.height) * span)).roundToInt().coerceIn(minMidi, maxMidi)
                                onUpdateNote(idx) { it.copy(midi = targetMidi) }
                            }
                            CurveLane.PS -> {
                                onUpdateNote(idx) { it.copy(psGain = (it.psGain + dyNorm * 1.4f).coerceIn(0.35f, 1.55f)) }
                            }
                            CurveLane.RD -> {
                                onUpdateNote(idx) {
                                    val baseRd = if (it.rdOverride > 0.2f) it.rdOverride else 0.92f
                                    it.copy(rdOverride = (baseRd + dyNorm * 1.5f).coerceIn(0.45f, 1.95f))
                                }
                            }
                            CurveLane.TRACTO -> {
                                onUpdateNote(idx) { it.copy(tractShift = (it.tractShift + dyNorm * 8f).coerceIn(-6f, 6f)) }
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            // Líneas guía de octavas (C3, C4, C5)
            listOf(48, 60, 72).forEach { m ->
                val y = h * (1f - (m - minMidi) / span)
                drawLine(
                    color = GoldDeepBronze.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val colW = w / notes.size.coerceAtLeast(1)
            val curvePath = Path()
            notes.forEachIndexed { i, n ->
                val x0 = i * colW + 3f
                val bw = (colW - 6f).coerceAtLeast(8f)
                val yMidi = h * (1f - ((n.midi - minMidi).coerceIn(0, maxMidi - minMidi) / span))
                val blobH = (16f + n.psGain * 8f).coerceIn(14f, 30f)

                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(GoldHighlight, Gold24k, GoldBurnished)),
                    topLeft = Offset(x0, (yMidi - blobH / 2f).coerceIn(4f, h - blobH - 4f)),
                    size = Size(bw, blobH),
                    cornerRadius = CornerRadius(8f, 8f)
                )

                // Curva superpuesta del carril seleccionado
                val laneNorm = when (activeLane) {
                    CurveLane.PITCH -> ((n.midi - minMidi) / span).coerceIn(0.05f, 0.95f)
                    CurveLane.PS -> ((n.psGain - 0.35f) / 1.2f).coerceIn(0.05f, 0.95f)
                    CurveLane.RD -> (((if (n.rdOverride > 0.2f) n.rdOverride else 0.92f) - 0.45f) / 1.5f).coerceIn(0.05f, 0.95f)
                    CurveLane.TRACTO -> ((n.tractShift + 6f) / 12f).coerceIn(0.05f, 0.95f)
                }
                val cx = x0 + bw * 0.5f
                val cy = h * (1f - laneNorm)
                if (i == 0) curvePath.moveTo(cx, cy) else curvePath.lineTo(cx, cy)
                drawCircle(color = CyanTelemetry, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }
            drawPath(curvePath, color = CyanTelemetry.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
        }

        // Etiqueta flotante del carril activo
        Text(
            text = "ARRASTRA BLOQUES · CARRIL: ${activeLane.label}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = CyanTelemetry,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        )
    }
}

/**
 * Compositor de Pentagrama Real Interactivo (Clave de Sol / Fa, compases, figuras reales,
 * puntillos, silencios, alteraciones ♯/♭, ligaduras y letra por nota).
 * Tocar sobre cualquier línea o espacio inserta la nota diatónica exacta en esa altura.
 */
@Composable
fun StaffComposerCanvas(
    voice: StaffVoice,
    timeNum: Int,
    timeDen: Int,
    onTapPlaceNote: (step: Char, octave: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // 11 posiciones diatónicas de arriba hacia abajo (líneas y espacios del pentagrama)
    val solSlots = listOf(
        'G' to 5, 'F' to 5, 'E' to 5, 'D' to 5, 'C' to 5, 'B' to 4, 'A' to 4, 'G' to 4, 'F' to 4, 'E' to 4, 'D' to 4, 'C' to 4
    )
    val faSlots = listOf(
        'B' to 3, 'A' to 3, 'G' to 3, 'F' to 3, 'E' to 3, 'D' to 3, 'C' to 3, 'B' to 2, 'A' to 2, 'G' to 2, 'F' to 2, 'E' to 2
    )
    val slots = if (voice.clef == StaffClef.FA) faSlots else solSlots
    val beatsPerMeasure = timeNum.toFloat() * (4f / timeDen.coerceAtLeast(1))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(1.dp, Gold24k.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "PENTAGRAMA · ${voice.name} · CLAVE DE ${voice.clef.label.uppercase()} · $timeNum/$timeDen",
                style = MaterialTheme.typography.labelSmall,
                color = GoldChampagne
            )
            Text(
                text = "${voice.notes.size} notas · Toca para añadir",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = CyanTelemetry
            )
        }
        Spacer(modifier = Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(162.dp)
                .testTag("staff_composer_canvas")
                .semantics { contentDescription = "Pentagrama musical interactivo para componer notas" }
                .pointerInput(voice.clef) {
                    detectTapGestures { offset ->
                        val topMargin = size.height * 0.14f
                        val usableH = size.height * 0.68f
                        val stepH = usableH / (slots.size - 1)
                        val idx = ((offset.y - topMargin) / stepH).roundToInt().coerceIn(0, slots.lastIndex)
                        val (step, oct) = slots[idx]
                        onTapPlaceNote(step, oct)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val topMargin = h * 0.14f
            val usableH = h * 0.68f
            val stepH = usableH / (slots.size - 1)

            // 5 líneas del pentagrama (índices 1, 3, 5, 7, 9)
            val lineIndices = listOf(1, 3, 5, 7, 9)
            for (li in lineIndices) {
                val y = topMargin + li * stepH
                drawLine(
                    color = GoldChampagne.copy(alpha = 0.52f),
                    start = Offset(8f, y),
                    end = Offset(w - 8f, y),
                    strokeWidth = 1.1.dp.toPx()
                )
            }

            // Símbolo geométrico de Clave (Sol o Fa)
            val clefX = 26f
            val midStaffY = topMargin + 5 * stepH
            if (voice.clef == StaffClef.SOL) {
                drawCircle(
                    color = GoldHighlight,
                    radius = stepH * 1.4f,
                    center = Offset(clefX, topMargin + 7 * stepH),
                    style = Stroke(width = 2.2.dp.toPx())
                )
                drawLine(
                    color = GoldHighlight,
                    start = Offset(clefX, topMargin + 0.5f * stepH),
                    end = Offset(clefX, topMargin + 9.8f * stepH),
                    strokeWidth = 2.dp.toPx()
                )
            } else {
                drawCircle(
                    color = GoldHighlight,
                    radius = stepH * 1.2f,
                    center = Offset(clefX, topMargin + 3 * stepH),
                    style = Stroke(width = 2.2.dp.toPx())
                )
                drawCircle(color = GoldHighlight, radius = 3.dp.toPx(), center = Offset(clefX + 14f, topMargin + 2 * stepH))
                drawCircle(color = GoldHighlight, radius = 3.dp.toPx(), center = Offset(clefX + 14f, topMargin + 4 * stepH))
            }

            // Dibujar notas y líneas divisorias de compás
            val startX = 56f
            val availW = (w - startX - 16f).coerceAtLeast(80f)
            val visibleNotes = voice.notes.takeLast(14)
            val noteSpacing = availW / max(8, visibleNotes.size)
            var beatAcc = 0f

            visibleNotes.forEachIndexed { i, n ->
                val x = startX + i * noteSpacing + noteSpacing * 0.45f
                if (beatAcc >= beatsPerMeasure - 0.01f) {
                    val barX = x - noteSpacing * 0.48f
                    drawLine(
                        color = Gold24k.copy(alpha = 0.8f),
                        start = Offset(barX, topMargin + stepH),
                        end = Offset(barX, topMargin + 9 * stepH),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    beatAcc = 0f
                }

                if (n.isRest) {
                    // Símbolo de silencio en línea central
                    drawRect(
                        color = SapphireGlow,
                        topLeft = Offset(x - 6f, midStaffY - 4f),
                        size = Size(12f, 8f)
                    )
                } else {
                    val slotIdx = slots.indexOfFirst { it.first == n.step.uppercaseChar() && it.second == n.octave }
                        .takeIf { it >= 0 } ?: 5
                    val ny = topMargin + slotIdx * stepH
                    val headRx = 7.5f
                    val headRy = 5.2f

                    // Línea adicional si está fuera de las 5 líneas (C4 en Sol / E2 en Fa)
                    if (slotIdx >= 11 || slotIdx <= 0) {
                        drawLine(
                            color = GoldChampagne.copy(alpha = 0.7f),
                            start = Offset(x - 12f, ny),
                            end = Offset(x + 12f, ny),
                            strokeWidth = 1.1.dp.toPx()
                        )
                    }

                    // Alteración ♯ / ♭
                    if (n.alter != 0) {
                        val accColor = if (n.alter > 0) CyanTelemetry else VuAmberGlow
                        drawCircle(color = accColor, radius = 3.2.dp.toPx(), center = Offset(x - 14f, ny))
                    }

                    // Cabeza de nota (hueca en redonda/blanca, sólida en negra/corchea/semicorchea)
                    val isHollow = n.duration == NoteDuration.REDONDA || n.duration == NoteDuration.BLANCA
                    if (isHollow) {
                        drawOval(
                            color = GoldHighlight,
                            topLeft = Offset(x - headRx, ny - headRy),
                            size = Size(headRx * 2f, headRy * 2f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    } else {
                        drawOval(
                            color = GoldHighlight,
                            topLeft = Offset(x - headRx, ny - headRy),
                            size = Size(headRx * 2f, headRy * 2f)
                        )
                    }

                    // Plica (stem) y corchetes
                    if (n.duration != NoteDuration.REDONDA) {
                        val stemUp = slotIdx >= 5
                        val stemX = if (stemUp) x + headRx - 1f else x - headRx + 1f
                        val stemEndY = if (stemUp) ny - stepH * 3.1f else ny + stepH * 3.1f
                        drawLine(
                            color = GoldHighlight,
                            start = Offset(stemX, ny),
                            end = Offset(stemX, stemEndY),
                            strokeWidth = 1.7.dp.toPx()
                        )
                        if (n.duration == NoteDuration.CORCHEA || n.duration == NoteDuration.SEMICORCHEA) {
                            drawLine(
                                color = GoldChampagne,
                                start = Offset(stemX, stemEndY),
                                end = Offset(stemX + 8f, stemEndY + (if (stemUp) 7f else -7f)),
                                strokeWidth = 1.8.dp.toPx()
                            )
                        }
                        if (n.duration == NoteDuration.SEMICORCHEA) {
                            drawLine(
                                color = GoldChampagne,
                                start = Offset(stemX, stemEndY + (if (stemUp) 6f else -6f)),
                                end = Offset(stemX + 8f, stemEndY + (if (stemUp) 13f else -13f)),
                                strokeWidth = 1.8.dp.toPx()
                            )
                        }
                    }

                    // Puntillo
                    if (n.dotted) {
                        drawCircle(color = GoldHighlight, radius = 2.4.dp.toPx(), center = Offset(x + headRx + 6f, ny))
                    }

                    // Arco de ligadura (tie)
                    if (n.tieNext && i + 1 < visibleNotes.size) {
                        val nextX = startX + (i + 1) * noteSpacing + noteSpacing * 0.45f
                        val tiePath = Path().apply {
                            moveTo(x + 4f, ny + 8f)
                            quadraticTo((x + nextX) * 0.5f, ny + 18f, nextX - 4f, ny + 8f)
                        }
                        drawPath(tiePath, color = CyanTelemetry, style = Stroke(width = 1.6.dp.toPx()))
                    }
                }
                beatAcc += n.effectiveBeats()
            }
        }

        // Tira de letra silábica sincronizada debajo del pentagrama
        if (voice.notes.isNotEmpty()) {
            val shown = voice.notes.takeLast(14)
            Text(
                text = "LETRA: " + shown.joinToString(" · ") { n ->
                    if (n.isRest) "[sil]" else "${n.step}${if (n.alter > 0) "♯" else if (n.alter < 0) "♭" else ""}${n.octave}(${n.lyric.ifBlank { "ah" }})"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = IvoryText
            )
        }
    }
}

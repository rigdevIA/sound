package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cápsula Acústica PBR en Cristal de Zafiro y Aro de Oro Sólido 24k (fiel a Rigadiel Voice Lab v9).
 * Reacciona en tiempo real a RMS, F0, espectro de 32 bandas y estado de grabación/audición en vivo.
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
        animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )
    val energy = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0.08f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(198.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF142133), Color(0xFF0A0E16), Color(0xFF05070B))
                )
            )
            .border(
                1.2.dp,
                Brush.linearGradient(
                    listOf(Color(0x66FFF4C8), Gold24k.copy(alpha = 0.72f), GoldDeepBronze, CyanTelemetry.copy(alpha = 0.45f))
                ),
                RoundedCornerShape(24.dp)
            )
            .semantics { contentDescription = "Cápsula acústica PBR en cristal de zafiro y oro 24k con telemetría de voz en tiempo real" }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.50f
            val domeRx = min(size.width * 0.36f, size.height * 0.66f)
            val domeRy = size.height * 0.36f

            // Reflejo difuso en el suelo de obsidiana (cáustica dorada + cian)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) CyanTelemetry.copy(alpha = 0.24f + energy * 0.16f) else Gold24k.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, size.height * 0.90f),
                    radius = domeRx * 1.18f
                ),
                topLeft = Offset(cx - domeRx * 1.15f, size.height * 0.76f),
                size = Size(domeRx * 2.3f, size.height * 0.24f)
            )

            // 1. Aro exterior de Oro 24k cepillado (PBR conic bevel)
            val outerRx = domeRx * 1.07f
            val outerRy = domeRy * 1.10f
            drawOval(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        GoldDeepBronze,
                        Gold24k,
                        Color(0xFFFFF4C8),
                        GoldChampagne,
                        GoldBurnished,
                        Gold24k,
                        Color(0xFFFFF2BE),
                        GoldDeepBronze
                    ),
                    center = Offset(cx, cy)
                ),
                topLeft = Offset(cx - outerRx, cy - outerRy),
                size = Size(outerRx * 2f, outerRy * 2f)
            )

            // 2. Chaflán interior mecanizado en obsidiana (aro interno)
            val innerRx = domeRx * 0.98f
            val innerRy = domeRy * 0.99f
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF04060A), Color(0xFF121824), Color(0xFF05070C)),
                    startY = cy - innerRy,
                    endY = cy + innerRy
                ),
                topLeft = Offset(cx - innerRx, cy - innerRy),
                size = Size(innerRx * 2f, innerRy * 2f)
            )

            // 3. Domo de Cristal de Zafiro óptico con profundidad interior
            val glassRx = domeRx * 0.93f
            val glassRy = domeRy * 0.92f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) Color(0xFF103445) else Color(0xFF0D2036),
                        Color(0xFF07111E),
                        Color(0xFF03060B)
                    ),
                    center = Offset(cx, cy - glassRy * 0.12f),
                    radius = glassRx * 1.15f
                ),
                topLeft = Offset(cx - glassRx, cy - glassRy),
                size = Size(glassRx * 2f, glassRy * 2f)
            )

            // Núcleo de plasma acústico interior reactivo a RMS
            val plasmaR = min(glassRx, glassRy) * (0.48f + energy * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) NeonCyanGlow.copy(alpha = 0.55f + energy * 0.30f) else GoldChampagne.copy(alpha = 0.34f),
                        if (isActive) SapphireGlow.copy(alpha = 0.28f) else Gold24k.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = plasmaR * 1.6f
                ),
                radius = plasmaR * 1.6f,
                center = Offset(cx, cy)
            )

            // Ondas sonoras 3D dobles (Oro + Cian) moduladas por el espectro FFT real
            val spec = telemetry.spectrumBands
            val pts = 64
            val waveGold = Path()
            val waveCyan = Path()
            for (i in 0..pts) {
                val frac = i.toFloat() / pts
                val x = cx - glassRx * 0.84f + frac * glassRx * 1.68f
                val env = sin(frac * PI).toFloat()
                val band = if (spec.isNotEmpty()) spec[(i * spec.size / (pts + 1)).coerceIn(0, spec.lastIndex)] else 0f
                val amp = glassRy * (0.14f + energy * 0.36f + band * 0.42f) * env
                val yG = cy + sin(frac * 14f + orbitAngle * 2f) * amp
                val yC = cy + cos(frac * 10f - orbitAngle * 2.4f) * amp * 0.78f
                if (i == 0) {
                    waveGold.moveTo(x, yG)
                    waveCyan.moveTo(x, yC)
                } else {
                    waveGold.lineTo(x, yG)
                    waveCyan.lineTo(x, yC)
                }
            }
            drawPath(waveCyan, color = NeonCyanGlow.copy(alpha = 0.78f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            drawPath(waveGold, color = Color(0xFFFFF2BE), style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round))

            // Anillo orbital fino ecuatorial
            val orbPath = Path()
            for (i in 0..48) {
                val theta = (i.toFloat() / 48f) * 2f * PI.toFloat() + orbitAngle
                val b = if (spec.isNotEmpty()) spec[i % spec.size] else 0f
                val ox = cx + cos(theta) * glassRx * (0.68f + b * 0.18f)
                val oy = cy + sin(theta) * glassRy * (0.36f + b * 0.16f)
                if (i == 0) orbPath.moveTo(ox, oy) else orbPath.lineTo(ox, oy)
            }
            drawPath(orbPath, color = Gold24k.copy(alpha = 0.55f), style = Stroke(width = 1.2.dp.toPx()))

            // 4. Cáustica óptica inferior dentro del zafiro
            drawArc(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, CyanTelemetry.copy(alpha = 0.65f), GoldHighlight.copy(alpha = 0.75f), Color.Transparent)
                ),
                startAngle = 25f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(cx - glassRx * 0.92f, cy - glassRy * 0.90f),
                size = Size(glassRx * 1.84f, glassRy * 1.80f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // 5. Reflejo especular curvo superior del domo de cristal de zafiro
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x55FFFFFF), Color(0x18FFFFFF), Color.Transparent),
                    startY = cy - glassRy * 0.88f,
                    endY = cy - glassRy * 0.05f
                ),
                topLeft = Offset(cx - glassRx * 0.74f, cy - glassRy * 0.86f),
                size = Size(glassRx * 1.48f, glassRy * 0.72f)
            )
            drawArc(
                color = Color(0x99FFFDF6),
                startAngle = 205f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(cx - glassRx * 0.94f, cy - glassRy * 0.92f),
                size = Size(glassRx * 1.88f, glassRy * 1.84f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // HUD Telemetría en 4 esquinas con estilo esmalte/obsidiana
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text("F0 VIVO", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
            Text(
                text = if (telemetry.detectedF0Hz > 0f) "${telemetry.detectedF0Hz.toInt()} Hz · ${telemetry.pitchNoteLabel}" else "-- Hz",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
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
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                color = NeonCyanGlow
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
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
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
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = tpColor
            )
        }
    }
}


/**
 * Monitor Anatómico 3D de Alta Definición Reactivo en Tiempo Real:
 * Combina la escultura sagital 3D en cristal obsidiana y filigrana oro 24k con capas
 * biomecánicas vivas: vibración glotal (F0/Rd), partículas de flujo subglotal (Ps),
 * halos de resonancia (Pecho, Cabeza, Máscara, Squillo 3kHz) y frentes de onda acústica
 * proyectados desde los labios en sincronía exacta con el sonido real.
 */
@Composable
fun VocalAnatomyMonitor(
    dna: BiomechDna,
    telemetry: AudioTelemetry,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "anatomy3d_live")
    val animPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "airflow_phase"
    )
    val glottisPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Restart),
        label = "glottis_vib"
    )

    val energy = ((telemetry.rmsDb + 58f) / 52f).coerceIn(0.10f, 1.0f)
    val isSounding = telemetry.rmsDb > -48f || telemetry.detectedF0Hz > 50f
    val f0Norm = ((telemetry.detectedF0Hz - 80f) / 480f).coerceIn(0f, 1f)
    val regLbl = when {
        dna.registerPct < 42f -> "M1 PECHO"
        dna.registerPct < 68f -> "VOZ MIXTA"
        else -> "M2 CABEZA"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CarbonVoid)
            .border(
                1.2.dp,
                Brush.linearGradient(listOf(Gold24k, NeonCyanGlow.copy(alpha = 0.65f), GoldHighlight)),
                RoundedCornerShape(14.dp)
            )
    ) {
        // Escenario 3D 4:3 de precisión anatómica
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .background(CarbonVoid)
                .semantics { contentDescription = "Anatomía vocal 3D reactiva en tiempo real al sonido de la voz" }
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_vocal_anatomy_3d_1797462451853),
                contentDescription = "Corte anatómico sagital 3D en cristal obsidiana y oro del tracto vocal",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Viñeta de integración periférica suave
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, CarbonVoid.copy(alpha = 0.72f))
                        )
                    )
            )

            // Capa Canvas Reactiva en Tiempo Real (60 FPS)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val tractNorm = ((dna.tractLengthCm - 13.5f) / 6.0f).coerceIn(0f, 1f)

                val chestPt = Offset(w * 0.49f, h * 0.84f)
                val larynxPt = Offset(w * 0.54f, h * (0.54f + (tractNorm - 0.5f) * 0.07f))
                val pharynxPt = Offset(w * 0.53f, h * 0.42f)
                val maskPt = Offset(w * 0.60f, h * 0.37f)
                val lipsPt = Offset(w * 0.68f, h * 0.47f)
                val headPt = Offset(w * 0.48f, h * 0.22f)

                val pulse = 0.85f + 0.15f * sin(animPhase * 2f * PI.toFloat())
                val liveBoost = if (isSounding) 0.55f + energy * 0.65f else 0.32f * pulse

                // 1. Resonador de Pecho (Ámbar cálido)
                val chestA = (dna.chestPct / 100f * 0.68f * liveBoost).coerceIn(0.06f, 0.78f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(VuAmberGlow.copy(alpha = chestA), Gold24k.copy(alpha = chestA * 0.4f), Color.Transparent),
                        center = chestPt,
                        radius = h * (0.19f + energy * 0.08f)
                    ),
                    radius = h * (0.19f + energy * 0.08f),
                    center = chestPt,
                    blendMode = BlendMode.Screen
                )

                // 2. Resonador Craneal / Cabeza (Zafiro bioluminiscente)
                val headA = (dna.headPct / 100f * 0.70f * liveBoost).coerceIn(0.06f, 0.80f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(SapphireGlow.copy(alpha = headA), NeonCyanGlow.copy(alpha = headA * 0.35f), Color.Transparent),
                        center = headPt,
                        radius = h * (0.18f + energy * 0.07f + f0Norm * 0.05f)
                    ),
                    radius = h * (0.18f + energy * 0.07f + f0Norm * 0.05f),
                    center = headPt,
                    blendMode = BlendMode.Screen
                )

                // 3. Máscara Nasal & Brillo Squillo 3 kHz (Oro radiante)
                val maskA = ((dna.maskPct * 0.55f + dna.squilloPct * 0.45f) / 100f * 0.78f * liveBoost).coerceIn(0.08f, 0.85f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(GoldHighlight.copy(alpha = maskA), Gold24k.copy(alpha = maskA * 0.4f), Color.Transparent),
                        center = maskPt,
                        radius = h * (0.13f + energy * 0.06f)
                    ),
                    radius = h * (0.13f + energy * 0.06f),
                    center = maskPt,
                    blendMode = BlendMode.Screen
                )

                // 4. Partículas bioluminiscentes de flujo aéreo subglotal (Tráquea -> Laringe -> Faringe -> Boca/Nariz)
                val particleCount = 10
                val psSpeed = 0.65f + (dna.supportPs / 100f) * 0.9f
                for (i in 0 until particleCount) {
                    val t = ((animPhase * psSpeed + i.toFloat() / particleCount) % 1f)
                    val pt = when {
                        t < 0.38f -> {
                            val u = t / 0.38f
                            Offset(
                                chestPt.x + (larynxPt.x - chestPt.x) * u,
                                chestPt.y + (larynxPt.y - chestPt.y) * u
                            )
                        }
                        t < 0.68f -> {
                            val u = (t - 0.38f) / 0.30f
                            Offset(
                                larynxPt.x + (pharynxPt.x - larynxPt.x) * u,
                                larynxPt.y + (pharynxPt.y - larynxPt.y) * u
                            )
                        }
                        else -> {
                            val u = (t - 0.68f) / 0.32f
                            val dest = if (i % 3 == 0) maskPt else lipsPt
                            Offset(
                                pharynxPt.x + (dest.x - pharynxPt.x) * u,
                                pharynxPt.y + (dest.y - pharynxPt.y) * u
                            )
                        }
                    }
                    val pAlpha = (sin(t * PI).toFloat() * (0.35f + energy * 0.65f)).coerceIn(0.10f, 0.95f)
                    drawCircle(
                        color = NeonCyanGlow.copy(alpha = pAlpha),
                        radius = (2.2f + energy * 2.2f).dp.toPx(),
                        center = pt,
                        blendMode = BlendMode.Screen
                    )
                }

                // 5. Vibración glotal en vivo (pliegues vocales en la laringe)
                val isM2 = dna.registerPct > 55f
                val glotColor = if (isM2) NeonCyanGlow else GoldHighlight
                val vibAmp = (1.5f + energy * 5.5f * (1.3f - (dna.rd - 0.45f) * 0.35f)).coerceIn(1.5f, 8.5f).dp.toPx()
                val glotPath = Path()
                val glotW = w * 0.075f
                for (k in 0..16) {
                    val u = k / 16f
                    val gx = larynxPt.x - glotW * 0.5f + u * glotW
                    val gy = larynxPt.y + sin(u * PI * 2.0 + glottisPhase * (1.5 + f0Norm * 2.5)).toFloat() * vibAmp * sin(u * PI).toFloat()
                    if (k == 0) glotPath.moveTo(gx, gy) else glotPath.lineTo(gx, gy)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glotColor.copy(alpha = 0.45f * liveBoost), Color.Transparent),
                        center = larynxPt,
                        radius = h * 0.09f
                    ),
                    radius = h * 0.09f,
                    center = larynxPt,
                    blendMode = BlendMode.Screen
                )
                drawPath(
                    path = glotPath,
                    color = glotColor,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // 6. Ondas acústicas concéntricas proyectadas desde los labios en tiempo real
                val waveRings = 4
                val specPeak = telemetry.spectrumBands.maxOrNull() ?: 0f
                val waveEnergy = max(energy, specPeak).coerceIn(0.12f, 1.0f)
                for (rIdx in 0 until waveRings) {
                    val prog = ((animPhase + rIdx.toFloat() / waveRings) % 1f)
                    val radius = (12.dp.toPx() + prog * (w * 0.28f))
                    val alpha = ((1f - prog) * (if (isSounding) 0.85f * waveEnergy else 0.25f)).coerceIn(0.03f, 0.88f)
                    val arcCol = if (rIdx % 2 == 0) GoldHighlight else NeonCyanGlow
                    drawArc(
                        color = arcCol.copy(alpha = alpha),
                        startAngle = -38f,
                        sweepAngle = 76f,
                        useCenter = false,
                        topLeft = Offset(lipsPt.x - radius, lipsPt.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = (2.4f - prog * 1.3f).dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Etiqueta flotante superior izquierda (Registro y Estado Vivo)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CarbonVoid.copy(alpha = 0.78f))
                    .border(0.8.dp, if (isSounding) NeonCyanGlow else GoldDeepBronze, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSounding) "● ACTIVO · $regLbl" else "○ $regLbl",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (isSounding) NeonCyanGlow else GoldHighlight
                )
            }

            // Etiqueta flotante superior derecha (F0 en vivo)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CarbonVoid.copy(alpha = 0.78f))
                    .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (telemetry.detectedF0Hz > 40f) {
                        "${telemetry.detectedF0Hz.toInt()} Hz · ${telemetry.pitchNoteLabel}"
                    } else {
                        "Tracto ${String.format("%.1f", dna.tractLengthCm)} cm"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = GoldHighlight
                )
            }
        }

        // Tira inferior de telemetría biomecánica clara y legible (sin encimar el arte)
        val f1 = telemetry.formantsLiveHz.getOrElse(0) { 580f }.toInt()
        val f2 = telemetry.formantsLiveHz.getOrElse(1) { 1520f }.toInt()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonChassis)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TelemetryChip(
                label = "PECHO / CABEZA",
                value = "${dna.chestPct.toInt()}% · ${dna.headPct.toInt()}%",
                accent = VuAmberGlow,
                modifier = Modifier.weight(1f)
            )
            TelemetryChip(
                label = "MÁSC / SQUILLO",
                value = "${dna.maskPct.toInt()}% · ${dna.squilloPct.toInt()}%",
                accent = GoldHighlight,
                modifier = Modifier.weight(1f)
            )
            TelemetryChip(
                label = "FORMANTES F1/F2",
                value = "${f1} · ${f2}Hz",
                accent = NeonCyanGlow,
                modifier = Modifier.weight(1f)
            )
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

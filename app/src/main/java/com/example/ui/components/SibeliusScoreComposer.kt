package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.NoteDuration
import com.example.model.ScoreArticulation
import com.example.model.ScoreDynamic
import com.example.model.StaffClef
import com.example.model.StaffNote
import com.example.model.StaffScore
import com.example.ui.theme.CarbonChassis
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.NeonCyanGlow
import com.example.ui.theme.ParchmentGoldAccent
import com.example.ui.theme.ParchmentInk
import com.example.ui.theme.ParchmentPaper
import com.example.ui.theme.ParchmentPaperEdge
import com.example.ui.theme.ParchmentSubtle
import com.example.ui.theme.PewterText
import com.example.ui.theme.SapphireGlow
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private data class EngravedNotePos(
    val voiceId: Int,
    val note: StaffNote,
    val x: Float,
    val y: Float,
    val startBeat: Float
)

private val DIATONIC_ORDER = listOf('C', 'D', 'E', 'F', 'G', 'A', 'B')

/**
 * Índice diatónico absoluto (C0 = 0, D0 = 1, ..., C4 = 28, E4 = 30, F5 = 38).
 */
private fun diatonicIndex(step: Char, octave: Int): Int {
    val idx = DIATONIC_ORDER.indexOf(step.uppercaseChar()).coerceAtLeast(0)
    return octave * 7 + idx
}

private fun diatonicToStepOctave(diatonic: Int): Pair<Char, Int> {
    val clamped = diatonic.coerceIn(14, 44) // C2..E6
    val oct = clamped / 7
    val step = DIATONIC_ORDER[clamped.mod(7)]
    return step to oct
}

/**
 * Diatonic index de la línea superior (5ª línea) de cada clave:
 * - Sol: F5 = 5*7 + 3 = 38 (líneas: E4=30, G4=32, B4=34, D5=36, F5=38)
 * - Fa:  A3 = 3*7 + 5 = 26 (líneas: G2=18, B2=20, D3=22, F3=24, A3=26)
 */
private fun topLineDiatonic(clef: StaffClef): Int = if (clef == StaffClef.FA) 26 else 38

fun keySignatureLabel(fifths: Int): String = when (fifths) {
    -7 -> "Dob M (7♭)"
    -6 -> "Solb M (6♭)"
    -5 -> "Reb M (5♭)"
    -4 -> "Lab M (4♭)"
    -3 -> "Mib M (3♭)"
    -2 -> "Sib M (2♭)"
    -1 -> "Fa M (1♭)"
    0 -> "Do M / La m"
    1 -> "Sol M (1♯)"
    2 -> "Re M (2♯)"
    3 -> "La M (3♯)"
    4 -> "Mi M (4♯)"
    5 -> "Si M (5♯)"
    6 -> "Fa♯ M (6♯)"
    7 -> "Do♯ M (7♯)"
    else -> "Do M"
}

/**
 * Grabador y Compositor de Partituras Multi-Pentagrama estilo Sibelius / MuseScore:
 * - Modo Partitura Marfil (Concierto) y Modo Obsidiana (Estudio).
 * - Sistema completo multi-voz con llave orquestal, barras de compás sincronizadas y doble barra final.
 * - Armaduras reales (-7..+7), claves de Sol/Fa caligráficas, compás, plicas con corchetes agrupados (auto-beaming),
 *   líneas adicionales múltiples, dinámicas (pp..ff), articulaciones, ligaduras y letra silábica bajo cada nota.
 * - Toca cualquier nota para seleccionarla y editarla; toca espacio vacío para escribir una nota exacta.
 * - Cursor de reproducción en tiempo real sincronizado con el audio estéreo.
 */
@Composable
fun SibeliusScoreComposer(
    score: StaffScore,
    activeVoiceId: Int,
    selectedNoteId: Long?,
    isPlaying: Boolean,
    playbackProgress: Float,
    onSelectVoiceAndNote: (voiceId: Int, noteId: Long?) -> Unit,
    onTapPlaceNoteOnVoice: (voiceId: Int, step: Char, octave: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var parchmentMode by remember { mutableStateOf(true) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }

    val paperBg = if (parchmentMode) ParchmentPaper else CarbonVoid
    val paperEdge = if (parchmentMode) ParchmentPaperEdge else Color(0xFF10141D)
    val inkColor = if (parchmentMode) ParchmentInk else IvoryText
    val staffLineColor = if (parchmentMode) Color(0xFF2D2B26) else GoldChampagne.copy(alpha = 0.62f)
    val subtleColor = if (parchmentMode) ParchmentSubtle else PewterText
    val accentColor = if (parchmentMode) Color(0xFF0A66C2) else NeonCyanGlow
    val activeVoiceBand = if (parchmentMode) Color(0x160A66C2) else Color(0x18D4AF37)
    val playheadColor = if (parchmentMode) Color(0xFFD92D20) else NeonCyanGlow

    val beatsPerMeasure = (score.timeNum.toFloat() * (4f / score.timeDen.coerceAtLeast(1))).coerceAtLeast(1f)
    val maxBeats = max(
        beatsPerMeasure * 3f,
        score.voices.maxOfOrNull { v -> v.notes.sumOf { it.effectiveBeats().toDouble() }.toFloat() } ?: (beatsPerMeasure * 2f)
    )
    val totalMeasures = max(3, ceil((maxBeats + 0.5f) / beatsPerMeasure).toInt())

    val leftHeaderDp = 128f * zoomScale
    val beatWidthDp = 54f * zoomScale
    val contentWidthDp = (leftHeaderDp + totalMeasures * beatsPerMeasure * beatWidthDp + 64f).coerceAtLeast(360f)
    val staffBlockHeightDp = 136f * zoomScale
    val topHeaderHeightDp = 52f
    val totalHeightDp = (topHeaderHeightDp + score.voices.size * staffBlockHeightDp + 24f).coerceAtLeast(210f)

    // Precalcular hitboxes de notas para interacción precisa de toque sin provocar recomposición en draw
    val lastHitBoxes = remember { mutableListOf<EngravedNotePos>() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CarbonChassis)
            .border(1.2.dp, Gold24k.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
            .padding(8.dp)
    ) {
        // Barra superior del Lienzo Sibelius: Hoja Marfil/Oscura + Zoom + Estado
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = parchmentMode,
                onClick = { parchmentMode = true },
                label = { Text("Hoja Marfil", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CarbonVoid,
                    selectedContainerColor = ParchmentPaper,
                    labelColor = GoldChampagne,
                    selectedLabelColor = ParchmentInk
                ),
                modifier = Modifier.testTag("score_theme_parchment")
            )
            FilterChip(
                selected = !parchmentMode,
                onClick = { parchmentMode = false },
                label = { Text("Modo Noche", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CarbonVoid,
                    selectedContainerColor = Gold24k,
                    labelColor = GoldChampagne,
                    selectedLabelColor = CarbonVoid
                ),
                modifier = Modifier.testTag("score_theme_dark")
            )
            listOf(0.85f to "85%", 1.0f to "100%", 1.25f to "125%").forEach { (z, lbl) ->
                FilterChip(
                    selected = abs(zoomScale - z) < 0.05f,
                    onClick = { zoomScale = z },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CarbonVoid,
                        selectedContainerColor = CyanTelemetry,
                        labelColor = PewterText,
                        selectedLabelColor = CarbonVoid
                    )
                )
            }
            Text(
                text = "Desliza ↔ · Toca nota para editar o espacio vacío para añadir",
                style = MaterialTheme.typography.labelSmall,
                color = PewterText,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Lienzo de Partitura con Scroll Horizontal Ilimitado
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(paperBg, paperEdge)))
                .border(1.dp, if (parchmentMode) ParchmentGoldAccent else GoldDeepBronze, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
        ) {
            Canvas(
                modifier = Modifier
                    .width(contentWidthDp.dp)
                    .height(totalHeightDp.dp)
                    .testTag("sibelius_score_canvas")
                    .semantics { contentDescription = "Partitura multi-pentagrama estilo Sibelius interactiva" }
                    .pointerInput(score, activeVoiceId, zoomScale) {
                        detectTapGestures { tap ->
                            // 1. Verificar si el usuario tocó una nota existente (para seleccionarla)
                            val hit = lastHitBoxes.minByOrNull { hypot(tap.x - it.x, tap.y - it.y) }
                            if (hit != null && hypot(tap.x - hit.x, tap.y - hit.y) <= 26.dp.toPx()) {
                                onSelectVoiceAndNote(hit.voiceId, hit.note.id)
                                return@detectTapGestures
                            }

                            // 2. Si tocó espacio libre en algún pentagrama, insertar nota diatónica exacta ahí
                            val topHeaderPx = topHeaderHeightDp.dp.toPx()
                            val blockH = staffBlockHeightDp.dp.toPx()
                            val voiceIdx = ((tap.y - topHeaderPx) / blockH).toInt().coerceIn(0, score.voices.lastIndex)
                            val targetVoice = score.voices[voiceIdx]
                            val staffTopY = topHeaderPx + voiceIdx * blockH + blockH * 0.28f
                            val halfSpace = (9.5f * zoomScale).dp.toPx() * 0.5f
                            val stepsFromTopLine = ((tap.y - staffTopY) / halfSpace).roundToInt().coerceIn(-5, 13)
                            val targetDiatonic = topLineDiatonic(targetVoice.clef) - stepsFromTopLine
                            val (step, octave) = diatonicToStepOctave(targetDiatonic)
                            onTapPlaceNoteOnVoice(targetVoice.id, step, octave)
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val topHeaderPx = topHeaderHeightDp.dp.toPx()
                val blockH = staffBlockHeightDp.dp.toPx()
                val lineSpace = (9.5f * zoomScale).dp.toPx()
                val halfSpace = lineSpace * 0.5f
                val leftHeaderPx = leftHeaderDp.dp.toPx()
                val beatPx = beatWidthDp.dp.toPx()
                val systemEndX = leftHeaderPx + totalMeasures * beatsPerMeasure * beatPx

                val titlePaint = Paint().apply {
                    isAntiAlias = true
                    color = inkColor.toArgb()
                    textSize = 15.sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                }
                val metaPaint = Paint().apply {
                    isAntiAlias = true
                    color = subtleColor.toArgb()
                    textSize = 11.sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                }
                val voicePaint = Paint().apply {
                    isAntiAlias = true
                    color = inkColor.toArgb()
                    textSize = 10.5.sp.toPx()
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val timeSigPaint = Paint().apply {
                    isAntiAlias = true
                    color = inkColor.toArgb()
                    textSize = (17f * zoomScale).sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val symbolPaint = Paint().apply {
                    isAntiAlias = true
                    color = inkColor.toArgb()
                    textSize = (14f * zoomScale).sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val dynamicPaint = Paint().apply {
                    isAntiAlias = true
                    color = if (parchmentMode) Color(0xFF8C1D18).toArgb() else GoldHighlight.toArgb()
                    textSize = (12.5f * zoomScale).sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                    textAlign = Paint.Align.CENTER
                }
                val lyricPaint = Paint().apply {
                    isAntiAlias = true
                    color = inkColor.toArgb()
                    textSize = (11.5f * zoomScale).sp.toPx()
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    textAlign = Paint.Align.CENTER
                }
                val measureNumPaint = Paint().apply {
                    isAntiAlias = true
                    color = subtleColor.toArgb()
                    textSize = 10.sp.toPx()
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                }

                // Cabecera editorial de la partitura (Título + Tempo + Armadura)
                drawContext.canvas.nativeCanvas.drawText(score.title, 18.dp.toPx(), 23.dp.toPx(), titlePaint)
                drawContext.canvas.nativeCanvas.drawText(
                    "♩ = ${score.bpm}  ·  ${keySignatureLabel(score.keySignatureFifths)}  ·  ${score.timeNum}/${score.timeDen}",
                    18.dp.toPx(),
                    40.dp.toPx(),
                    metaPaint
                )

                // Sistema orquestal: Llave lateral izquierda + barra de inicio conectando todos los pentagramas
                val firstStaffTop = topHeaderPx + blockH * 0.28f
                val lastStaffBot = topHeaderPx + (score.voices.size - 1) * blockH + blockH * 0.28f + 4f * lineSpace
                val systemLeftX = 16.dp.toPx()

                if (score.voices.size > 1) {
                    drawLine(
                        color = inkColor,
                        start = Offset(systemLeftX - 5.dp.toPx(), firstStaffTop - 4.dp.toPx()),
                        end = Offset(systemLeftX - 5.dp.toPx(), lastStaffBot + 4.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = inkColor,
                        start = Offset(systemLeftX - 5.dp.toPx(), firstStaffTop - 4.dp.toPx()),
                        end = Offset(systemLeftX + 4.dp.toPx(), firstStaffTop - 8.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = inkColor,
                        start = Offset(systemLeftX - 5.dp.toPx(), lastStaffBot + 4.dp.toPx()),
                        end = Offset(systemLeftX + 4.dp.toPx(), lastStaffBot + 8.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                drawLine(
                    color = inkColor,
                    start = Offset(systemLeftX, firstStaffTop),
                    end = Offset(systemLeftX, lastStaffBot),
                    strokeWidth = 1.6.dp.toPx()
                )

                // Barras de compás verticales continuas y números de compás
                for (m in 0..totalMeasures) {
                    val mx = leftHeaderPx + m * beatsPerMeasure * beatPx
                    if (m < totalMeasures) {
                        drawContext.canvas.nativeCanvas.drawText(
                            "${m + 1}",
                            mx + 4.dp.toPx(),
                            firstStaffTop - 10.dp.toPx(),
                            measureNumPaint
                        )
                    }
                    if (m > 0 && m < totalMeasures) {
                        drawLine(
                            color = staffLineColor.copy(alpha = 0.85f),
                            start = Offset(mx, firstStaffTop),
                            end = Offset(mx, lastStaffBot),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                }
                // Doble barra final de concierto
                drawLine(inkColor, Offset(systemEndX - 5.dp.toPx(), firstStaffTop), Offset(systemEndX - 5.dp.toPx(), lastStaffBot), 1.3.dp.toPx())
                drawLine(inkColor, Offset(systemEndX, firstStaffTop), Offset(systemEndX, lastStaffBot), 3.4.dp.toPx())

                val computedHits = mutableListOf<EngravedNotePos>()

                // Dibujar cada voz / pentagrama del sistema
                score.voices.forEachIndexed { vIdx, voice ->
                    val blockTop = topHeaderPx + vIdx * blockH
                    val staffTop = blockTop + blockH * 0.28f
                    val staffBot = staffTop + 4f * lineSpace
                    val isVoiceActive = voice.id == activeVoiceId

                    if (isVoiceActive) {
                        drawRect(
                            color = activeVoiceBand,
                            topLeft = Offset(systemLeftX, blockTop + 4.dp.toPx()),
                            size = Size(systemEndX - systemLeftX, blockH - 8.dp.toPx())
                        )
                    }

                    // Nombre de la voz encima del inicio del pentagrama
                    val voiceTag = if (isVoiceActive) "▶ ${voice.name}" else voice.name
                    voicePaint.color = if (isVoiceActive) accentColor.toArgb() else inkColor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        voiceTag,
                        systemLeftX + 6.dp.toPx(),
                        staffTop - 8.dp.toPx(),
                        voicePaint
                    )

                    // 5 líneas del pentagrama
                    for (line in 0..4) {
                        val ly = staffTop + line * lineSpace
                        drawLine(
                            color = staffLineColor,
                            start = Offset(systemLeftX, ly),
                            end = Offset(systemEndX, ly),
                            strokeWidth = 1.05.dp.toPx()
                        )
                    }

                    // Clave caligráfica (Sol o Fa)
                    val clefX = systemLeftX + 20.dp.toPx()
                    if (voice.clef == StaffClef.SOL) {
                        val gLineY = staffTop + 3f * lineSpace
                        val treblePath = Path().apply {
                            moveTo(clefX - 2f, staffBot + 9.dp.toPx())
                            cubicTo(
                                clefX + 6.dp.toPx(), staffBot + 10.dp.toPx(),
                                clefX + 6.dp.toPx(), staffTop - 10.dp.toPx(),
                                clefX + 1.dp.toPx(), staffTop - 10.dp.toPx()
                            )
                            cubicTo(
                                clefX - 7.dp.toPx(), staffTop - 6.dp.toPx(),
                                clefX - 9.dp.toPx(), staffTop + 2.2f * lineSpace,
                                clefX + 2.dp.toPx(), gLineY + 5.dp.toPx()
                            )
                            cubicTo(
                                clefX + 11.dp.toPx(), gLineY + 5.dp.toPx(),
                                clefX + 10.dp.toPx(), gLineY - 7.dp.toPx(),
                                clefX + 1.dp.toPx(), gLineY - 6.dp.toPx()
                            )
                            cubicTo(
                                clefX - 6.dp.toPx(), gLineY - 5.dp.toPx(),
                                clefX - 5.dp.toPx(), gLineY + 2.dp.toPx(),
                                clefX + 1.dp.toPx(), gLineY + 2.dp.toPx()
                            )
                        }
                        drawPath(treblePath, color = inkColor, style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round))
                    } else {
                        val fLineY = staffTop + 1f * lineSpace
                        val bassPath = Path().apply {
                            moveTo(clefX - 5.dp.toPx(), fLineY)
                            cubicTo(
                                clefX - 5.dp.toPx(), staffTop - 3.dp.toPx(),
                                clefX + 10.dp.toPx(), staffTop - 2.dp.toPx(),
                                clefX + 9.dp.toPx(), staffTop + 1.4f * lineSpace
                            )
                            cubicTo(
                                clefX + 8.dp.toPx(), staffTop + 2.9f * lineSpace,
                                clefX - 1.dp.toPx(), staffTop + 3.6f * lineSpace,
                                clefX - 8.dp.toPx(), staffBot
                            )
                        }
                        drawPath(bassPath, color = inkColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                        drawCircle(inkColor, radius = 3.dp.toPx(), center = Offset(clefX - 4.dp.toPx(), fLineY))
                        drawCircle(inkColor, radius = 2.2.dp.toPx(), center = Offset(clefX + 13.dp.toPx(), staffTop + 0.5f * lineSpace))
                        drawCircle(inkColor, radius = 2.2.dp.toPx(), center = Offset(clefX + 13.dp.toPx(), staffTop + 1.5f * lineSpace))
                    }

                    // Armadura de clave (Sostenidos / Bemoles reales en sus líneas/espacios exactos)
                    val keyStartX = clefX + 24.dp.toPx()
                    val fifths = score.keySignatureFifths
                    val sharpStepsTreble = listOf(0, 3, -1, 2, 5, 1, 4) // F5 C5 G5 D5 A4 E5 B4
                    val flatStepsTreble = listOf(4, 1, 5, 2, 6, 3, 7) // B4 E5 A4 D5 G4 C5 F4
                    val clefOffset = if (voice.clef == StaffClef.FA) 2 else 0
                    val accCount = abs(fifths).coerceAtMost(7)
                    val accGlyph = if (fifths > 0) "♯" else "♭"
                    symbolPaint.color = inkColor.toArgb()
                    for (k in 0 until accCount) {
                        val stepSlot = (if (fifths > 0) sharpStepsTreble[k] else flatStepsTreble[k]) + clefOffset
                        val ax = keyStartX + k * 7.5.dp.toPx()
                        val ay = staffTop + stepSlot * halfSpace + 5.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(accGlyph, ax, ay, symbolPaint)
                    }

                    // Cifra de Compás
                    val timeX = keyStartX + max(18f, accCount * 8f + 14f).dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("${score.timeNum}", timeX, staffTop + 1.75f * lineSpace, timeSigPaint)
                    drawContext.canvas.nativeCanvas.drawText("${score.timeDen}", timeX, staffTop + 3.75f * lineSpace, timeSigPaint)

                    // Calcular posiciones de todas las notas de la voz
                    data class DrawnNote(
                        val note: StaffNote,
                        val x: Float,
                        val y: Float,
                        val stemUp: Boolean,
                        val stemX: Float,
                        val stemEndY: Float,
                        val beatStart: Float,
                        val measureIdx: Int
                    )

                    val drawn = mutableListOf<DrawnNote>()
                    var beatCursor = 0f
                    val headRx = (6.2f * zoomScale).dp.toPx()
                    val headRy = (4.4f * zoomScale).dp.toPx()

                    for (n in voice.notes) {
                        val nx = leftHeaderPx + (beatCursor + 0.35f) * beatPx
                        val measureIdx = (beatCursor / beatsPerMeasure).toInt()
                        val stepsFromTop = topLineDiatonic(voice.clef) - diatonicIndex(n.step, n.octave)
                        val ny = if (n.isRest) staffTop + 2f * lineSpace else staffTop + stepsFromTop * halfSpace
                        val stemUp = stepsFromTop >= 4
                        val stemX = if (stemUp) nx + headRx * 0.88f else nx - headRx * 0.88f
                        val stemLen = lineSpace * 3.2f
                        val stemEndY = if (stemUp) ny - stemLen else ny + stemLen

                        drawn.add(DrawnNote(n, nx, ny, stemUp, stemX, stemEndY, beatCursor, measureIdx))
                        computedHits.add(EngravedNotePos(voice.id, n, nx, ny, beatCursor))
                        beatCursor += n.effectiveBeats()
                    }

                    // Agrupamiento automático de corcheas / semicorcheas (Auto-Beaming dentro del mismo compás)
                    val beamedIndices = mutableSetOf<Int>()
                    var i = 0
                    while (i < drawn.size) {
                        val cur = drawn[i]
                        val isBeamable = !cur.note.isRest &&
                            (cur.note.duration == NoteDuration.CORCHEA || cur.note.duration == NoteDuration.SEMICORCHEA)
                        if (isBeamable && i + 1 < drawn.size) {
                            val group = mutableListOf(i)
                            var j = i + 1
                            while (j < drawn.size && group.size < 4) {
                                val cand = drawn[j]
                                val ok = !cand.note.isRest &&
                                    cand.measureIdx == cur.measureIdx &&
                                    (cand.note.duration == NoteDuration.CORCHEA || cand.note.duration == NoteDuration.SEMICORCHEA)
                                if (ok) {
                                    group.add(j)
                                    j++
                                } else break
                            }
                            if (group.size >= 2) {
                                val first = drawn[group.first()]
                                val last = drawn[group.last()]
                                val groupStemUp = group.map { drawn[it].y }.average() >= (staffTop + 2f * lineSpace)
                                val beamY1 = if (groupStemUp) minOf(first.y, last.y) - lineSpace * 3.1f else maxOf(first.y, last.y) + lineSpace * 3.1f
                                val beamY2 = beamY1 + ((last.y - first.y) * 0.25f).coerceIn(-lineSpace, lineSpace)
                                val sx1 = if (groupStemUp) first.x + headRx * 0.88f else first.x - headRx * 0.88f
                                val sx2 = if (groupStemUp) last.x + headRx * 0.88f else last.x - headRx * 0.88f

                                for (gIdx in group) {
                                    beamedIndices.add(gIdx)
                                    val gn = drawn[gIdx]
                                    val gsx = if (groupStemUp) gn.x + headRx * 0.88f else gn.x - headRx * 0.88f
                                    val frac = if (abs(sx2 - sx1) > 1f) (gsx - sx1) / (sx2 - sx1) else 0f
                                    val targetBeamY = beamY1 + (beamY2 - beamY1) * frac
                                    val noteCol = if (gn.note.id == selectedNoteId) accentColor else inkColor
                                    drawLine(noteCol, Offset(gsx, gn.y), Offset(gsx, targetBeamY), 1.6.dp.toPx())
                                }
                                // Barra principal de corchea
                                drawLine(inkColor, Offset(sx1, beamY1), Offset(sx2, beamY2), 4.2.dp.toPx(), cap = StrokeCap.Butt)
                                // Doble barra si incluye semicorcheas
                                if (group.any { drawn[it].note.duration == NoteDuration.SEMICORCHEA }) {
                                    val off = if (groupStemUp) 5.5.dp.toPx() else -5.5.dp.toPx()
                                    drawLine(inkColor, Offset(sx1, beamY1 + off), Offset(sx2, beamY2 + off), 3.2.dp.toPx())
                                }
                                i = j
                                continue
                            }
                        }
                        i++
                    }

                    // Renderizar cada nota, líneas adicionales, alteraciones, dinámicas, articulaciones y letras
                    var lastDyn: ScoreDynamic? = null
                    drawn.forEachIndexed { idx, dn ->
                        val n = dn.note
                        val isSelected = n.id == selectedNoteId && voice.id == activeVoiceId
                        val noteColor = if (isSelected) accentColor else inkColor

                        if (isSelected) {
                            drawCircle(
                                color = accentColor.copy(alpha = 0.20f),
                                radius = headRx * 2.4f,
                                center = Offset(dn.x, dn.y)
                            )
                        }

                        if (n.isRest) {
                            when (n.duration) {
                                NoteDuration.REDONDA -> drawRect(noteColor, Offset(dn.x - 7.dp.toPx(), staffTop + lineSpace), Size(14.dp.toPx(), 4.5.dp.toPx()))
                                NoteDuration.BLANCA -> drawRect(noteColor, Offset(dn.x - 7.dp.toPx(), staffTop + 2f * lineSpace - 4.5.dp.toPx()), Size(14.dp.toPx(), 4.5.dp.toPx()))
                                else -> {
                                    val restGlyph = when (n.duration) {
                                        NoteDuration.NEGRA -> "𝄽"
                                        NoteDuration.CORCHEA -> "𝄾"
                                        else -> "𝄿"
                                    }
                                    symbolPaint.color = noteColor.toArgb()
                                    drawContext.canvas.nativeCanvas.drawText(restGlyph, dn.x, staffTop + 2.7f * lineSpace, symbolPaint)
                                }
                            }
                        } else {
                            // Líneas adicionales múltiples (arriba o abajo del pentagrama)
                            val stepsFromTop = topLineDiatonic(voice.clef) - diatonicIndex(n.step, n.octave)
                            if (stepsFromTop <= -2) {
                                var s = -2
                                while (s >= stepsFromTop) {
                                    val ly = staffTop + s * halfSpace
                                    drawLine(staffLineColor, Offset(dn.x - headRx * 1.65f, ly), Offset(dn.x + headRx * 1.65f, ly), 1.2.dp.toPx())
                                    s -= 2
                                }
                            } else if (stepsFromTop >= 10) {
                                var s = 10
                                while (s <= stepsFromTop) {
                                    val ly = staffTop + s * halfSpace
                                    drawLine(staffLineColor, Offset(dn.x - headRx * 1.65f, ly), Offset(dn.x + headRx * 1.65f, ly), 1.2.dp.toPx())
                                    s += 2
                                }
                            }

                            // Alteración accidental (♯ / ♭)
                            if (n.alter != 0) {
                                symbolPaint.color = noteColor.toArgb()
                                val sym = if (n.alter > 0) "♯" else "♭"
                                drawContext.canvas.nativeCanvas.drawText(sym, dn.x - headRx * 2.1f, dn.y + 4.5.dp.toPx(), symbolPaint)
                            }

                            // Cabeza de nota elíptica inclinada -18° (grabado clásico Sibelius)
                            val isHollow = n.duration == NoteDuration.REDONDA || n.duration == NoteDuration.BLANCA
                            rotate(degrees = -18f, pivot = Offset(dn.x, dn.y)) {
                                if (isHollow) {
                                    drawOval(
                                        color = paperBg,
                                        topLeft = Offset(dn.x - headRx, dn.y - headRy),
                                        size = Size(headRx * 2f, headRy * 2f)
                                    )
                                    drawOval(
                                        color = noteColor,
                                        topLeft = Offset(dn.x - headRx, dn.y - headRy),
                                        size = Size(headRx * 2f, headRy * 2f),
                                        style = Stroke(width = 2.0.dp.toPx())
                                    )
                                } else {
                                    drawOval(
                                        color = noteColor,
                                        topLeft = Offset(dn.x - headRx, dn.y - headRy),
                                        size = Size(headRx * 2f, headRy * 2f)
                                    )
                                }
                            }

                            // Plica y corchete individual (si no fue agrupada por auto-beaming)
                            if (n.duration != NoteDuration.REDONDA && idx !in beamedIndices) {
                                drawLine(noteColor, Offset(dn.x + (if (dn.stemUp) headRx * 0.88f else -headRx * 0.88f), dn.y), Offset(dn.stemX, dn.stemEndY), 1.6.dp.toPx())
                                if (n.duration == NoteDuration.CORCHEA || n.duration == NoteDuration.SEMICORCHEA) {
                                    val flagDir = if (dn.stemUp) 1f else -1f
                                    val flagPath = Path().apply {
                                        moveTo(dn.stemX, dn.stemEndY)
                                        quadraticTo(dn.stemX + 10.dp.toPx(), dn.stemEndY + flagDir * 6.dp.toPx(), dn.stemX + 6.dp.toPx(), dn.stemEndY + flagDir * 15.dp.toPx())
                                    }
                                    drawPath(flagPath, color = noteColor, style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
                                }
                                if (n.duration == NoteDuration.SEMICORCHEA) {
                                    val flagDir = if (dn.stemUp) 1f else -1f
                                    val off = flagDir * 6.dp.toPx()
                                    val flagPath2 = Path().apply {
                                        moveTo(dn.stemX, dn.stemEndY + off)
                                        quadraticTo(dn.stemX + 10.dp.toPx(), dn.stemEndY + off + flagDir * 6.dp.toPx(), dn.stemX + 6.dp.toPx(), dn.stemEndY + off + flagDir * 14.dp.toPx())
                                    }
                                    drawPath(flagPath2, color = noteColor, style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round))
                                }
                            }

                            // Puntillo de prolongación
                            if (n.dotted) {
                                drawCircle(noteColor, radius = 2.2.dp.toPx(), center = Offset(dn.x + headRx + 5.dp.toPx(), dn.y))
                            }

                            // Articulación grabada (Staccato, Acento, Tenuto, Calderón)
                            if (n.articulation != ScoreArticulation.NONE) {
                                val artY = if (dn.stemUp) dn.y + headRy + 12.dp.toPx() else dn.y - headRy - 8.dp.toPx()
                                symbolPaint.color = noteColor.toArgb()
                                drawContext.canvas.nativeCanvas.drawText(n.articulation.symbol, dn.x, artY, symbolPaint)
                            }

                            // Dinámica musical (pp, p, mp, mf, f, ff) cuando cambia
                            if (n.dynamic != lastDyn) {
                                drawContext.canvas.nativeCanvas.drawText(
                                    n.dynamic.symbol,
                                    dn.x,
                                    staffBot + 17.dp.toPx(),
                                    dynamicPaint
                                )
                                lastDyn = n.dynamic
                            }

                            // Ligadura de prolongación (Tie)
                            if (n.tieNext && idx + 1 < drawn.size) {
                                val nextN = drawn[idx + 1]
                                val tieDir = if (dn.stemUp) 1f else -1f
                                val tieY = dn.y + tieDir * (headRy + 3.dp.toPx())
                                val tiePath = Path().apply {
                                    moveTo(dn.x + 4.dp.toPx(), tieY)
                                    quadraticTo((dn.x + nextN.x) * 0.5f, tieY + tieDir * 12.dp.toPx(), nextN.x - 4.dp.toPx(), tieY)
                                }
                                drawPath(tiePath, color = noteColor, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                            }

                            // Letra silábica alineada exactamente debajo de cada cabeza de nota
                            if (n.lyric.isNotBlank()) {
                                lyricPaint.color = if (isSelected) accentColor.toArgb() else inkColor.toArgb()
                                drawContext.canvas.nativeCanvas.drawText(
                                    n.lyric,
                                    dn.x,
                                    staffBot + 31.dp.toPx(),
                                    lyricPaint
                                )
                            }
                        }
                    }
                }

                // Cursor vertical de reproducción en tiempo real sobre todo el sistema multi-voz
                if (isPlaying && playbackProgress > 0f) {
                    val activeSpanBeats = score.voices.maxOfOrNull { v ->
                        v.notes.sumOf { it.effectiveBeats().toDouble() }.toFloat()
                    }?.coerceAtLeast(1f) ?: 1f
                    val playX = leftHeaderPx + (playbackProgress.coerceIn(0f, 1f) * activeSpanBeats) * beatPx
                    drawLine(
                        color = playheadColor.copy(alpha = 0.25f),
                        start = Offset(playX, firstStaffTop - 12.dp.toPx()),
                        end = Offset(playX, lastStaffBot + 18.dp.toPx()),
                        strokeWidth = 9.dp.toPx()
                    )
                    drawLine(
                        color = playheadColor,
                        start = Offset(playX, firstStaffTop - 12.dp.toPx()),
                        end = Offset(playX, lastStaffBot + 18.dp.toPx()),
                        strokeWidth = 2.2.dp.toPx()
                    )
                }

                lastHitBoxes.clear()
                lastHitBoxes.addAll(computedHits)
            }
        }
    }
}

/**
 * Teclado Piano Compacto de 1 Octava para Entrada Directa de Notas en la Partitura Sibelius
 * (tocar una tecla inserta la nota exacta con su alteración y la audiciona con tu voz).
 */
@Composable
fun ScorePianoInputBar(
    octave: Int,
    onOctaveChange: (Int) -> Unit,
    onPressMidiKey: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val whiteNotes = listOf(0 to "Do", 2 to "Re", 4 to "Mi", 5 to "Fa", 7 to "Sol", 9 to "La", 11 to "Si")
    val blackNotes = listOf(1 to "Do♯", 3 to "Re♯", 6 to "Fa♯", 8 to "Sol♯", 10 to "La♯")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonVoid)
            .border(0.9.dp, GoldDeepBronze, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TECLADO DE ENTRADA RÁPIDA (OCTAVA $octave)",
                style = MaterialTheme.typography.labelMedium,
                color = GoldChampagne
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(3, 4, 5).forEach { oct ->
                    FilterChip(
                        selected = octave == oct,
                        onClick = { onOctaveChange(oct) },
                        label = { Text("C$oct", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonChassis,
                            selectedContainerColor = Gold24k,
                            labelColor = PewterText,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // Fila de teclas negras (sostenidos)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            blackNotes.forEach { (semi, label) ->
                val midi = (octave + 1) * 12 + semi
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF171B24))
                        .border(1.dp, GoldDeepBronze, RoundedCornerShape(6.dp))
                        .clickable { onPressMidiKey(midi) }
                        .testTag("score_piano_black_$semi"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = GoldChampagne)
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        // Fila de teclas blancas (diatónicas)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            whiteNotes.forEach { (semi, label) ->
                val midi = (octave + 1) * 12 + semi
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ParchmentPaper)
                        .border(1.dp, Gold24k, RoundedCornerShape(6.dp))
                        .clickable { onPressMidiKey(midi) }
                        .testTag("score_piano_white_$semi"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ParchmentInk)
                }
            }
        }
    }
}

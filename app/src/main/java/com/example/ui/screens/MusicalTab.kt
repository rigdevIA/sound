package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CurveLane
import com.example.model.MelodyNote
import com.example.model.NoteDuration
import com.example.model.ScoreArticulation
import com.example.model.ScoreDynamic
import com.example.model.StaffClef
import com.example.model.StaffNote
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MelodyneEditorCanvas
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.ScorePianoInputBar
import com.example.ui.components.SibeliusScoreComposer
import com.example.ui.components.PbrHydraulicSlider
import com.example.ui.components.keySignatureLabel
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.NeonCyanGlow
import com.example.ui.theme.PewterText
import com.example.viewmodel.StudioUiState

@Composable
fun MusicalTab(
    state: StudioUiState,
    onImportScore: () -> Unit,
    onExportMusicXml: () -> Unit,
    onSelectStaffVoice: (Int) -> Unit,
    onSelectStaffNote: (voiceId: Int, noteId: Long?) -> Unit,
    onUpdateSelectedNote: ((StaffNote) -> StaffNote) -> Unit,
    onShiftSelectedNoteStep: (Int) -> Unit,
    onDeleteSelectedNote: () -> Unit,
    onSetScoreKeySignature: (Int) -> Unit,
    onSetDynamicAndArticulation: (ScoreDynamic, ScoreArticulation) -> Unit,
    onApplyScoreTemplate: (String) -> Unit,
    onInputPianoMidiNote: (Int) -> Unit,
    onAddStaffVoice: () -> Unit,
    onRemoveStaffVoice: (Int) -> Unit,
    onSetStaffClef: (Int, StaffClef) -> Unit,
    onAssignEnsembleToVoice: (Int, String?) -> Unit,
    onUpdateStaffMeta: (title: String?, bpm: Int?, timeNum: Int?, timeDen: Int?) -> Unit,
    onSetPalette: (NoteDuration, Boolean, Boolean, Int, Boolean, String) -> Unit,
    onTapPlaceStaffNoteOnVoice: (voiceId: Int, step: Char, octave: Int) -> Unit,
    onUndoStaffNote: () -> Unit,
    onClearStaffVoice: () -> Unit,
    onSingStaffScore: () -> Unit,
    onSelectCurveLane: (CurveLane) -> Unit,
    onUpdateMelodyneNote: (Int, (MelodyNote) -> MelodyNote) -> Unit,
    onSingMelodyne: () -> Unit,
    onUpdatePartner: (int2: Int, int3: Int, leadVol: Float, v2Vol: Float, v2Pan: Float, v3Vol: Float, v3Pan: Float) -> Unit,
    onHarmonizePartner: () -> Unit,
    onStopPlayback: () -> Unit
) {
    val score = state.staffScore
    val activeVoice = score.voices.firstOrNull { it.id == state.selectedStaffVoiceId } ?: score.voices.first()
    val selectedNote = activeVoice.notes.firstOrNull { it.id == state.selectedStaffNoteId }
    var pianoOctave by remember { mutableIntStateOf(4) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Módulo 1: ESTUDIO DE PARTITURAS MULTI-PENTAGRAMA (ESTILO SIBELIUS)
        OrnateGoldModuleCard(
            title = "Estudio de Partituras · Edición Multi-Pentagrama",
            subtitle = "Sistema coral completo · Armaduras · Dinámicas · Articulaciones · Teclado y MusicXML",
            badgeText = "${score.voices.size} VOCES · ${score.bpm} BPM",
            badgeActive = true
        ) {
            // Plantillas profesionales + Importar/Exportar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarbonOutlinedButton(
                    text = "IMPORTAR MIDI / MXL",
                    onClick = onImportScore,
                    testTagName = "import_score_button",
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1.1f)
                )
                CarbonOutlinedButton(
                    text = "EXPORTAR MUSICXML",
                    onClick = onExportMusicXml,
                    testTagName = "export_musicxml_button",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Plantillas rápidas (SATB / Dúo / Solista) + Compás + Tempo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("satb" to "Coro SATB", "duo" to "Dúo Vocal", "solo" to "Solista").forEach { (id, lbl) ->
                    FilterChip(
                        selected = false,
                        onClick = { onApplyScoreTemplate(id) },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = NeonCyanGlow),
                        modifier = Modifier.testTag("score_template_$id")
                    )
                }
                listOf(2 to 4, 3 to 4, 4 to 4, 6 to 8).forEach { (num, den) ->
                    FilterChip(
                        selected = score.timeNum == num && score.timeDen == den,
                        onClick = { onUpdateStaffMeta(null, null, num, den) },
                        label = { Text("$num/$den", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
                listOf(72, 88, 108, 128).forEach { bpmOpt ->
                    FilterChip(
                        selected = score.bpm == bpmOpt,
                        onClick = { onUpdateStaffMeta(null, bpmOpt, null, null) },
                        label = { Text("$bpmOpt BPM", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = CyanTelemetry,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Selector de Armadura de Clave (-4♭ .. +4♯)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Armadura:", style = MaterialTheme.typography.labelSmall, color = PewterText)
                listOf(-3, -2, -1, 0, 1, 2, 3, 4).forEach { fifths ->
                    FilterChip(
                        selected = score.keySignatureFifths == fifths,
                        onClick = { onSetScoreKeySignature(fifths) },
                        label = { Text(keySignatureLabel(fifths), style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // LIENZO MULTI-PENTAGRAMA ESTILO SIBELIUS (Marfil / Noche + Zoom + Scroll + Playhead)
            SibeliusScoreComposer(
                score = score,
                activeVoiceId = activeVoice.id,
                selectedNoteId = state.selectedStaffNoteId,
                isPlaying = state.isPlaying,
                playbackProgress = state.playbackProgress,
                onSelectVoiceAndNote = onSelectStaffNote,
                onTapPlaceNoteOnVoice = onTapPlaceStaffNoteOnVoice
            )

            // Inspector de Nota Seleccionada (aparece al tocar cualquier nota en la partitura)
            if (selectedNote != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CarbonVoid)
                        .border(1.dp, NeonCyanGlow.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val noteName = if (selectedNote.isRest) "Silencio (${selectedNote.duration.label})" else {
                            "${selectedNote.step}${if (selectedNote.alter > 0) "♯" else if (selectedNote.alter < 0) "♭" else ""}${selectedNote.octave} · ${selectedNote.duration.label}"
                        }
                        Text(
                            text = "NOTA SELECCIONADA: $noteName",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonCyanGlow
                        )
                        FilterChip(
                            selected = false,
                            onClick = onDeleteSelectedNote,
                            label = { Text("Eliminar", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = LedCrimson),
                            modifier = Modifier.testTag("delete_selected_note_chip")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { onShiftSelectedNoteStep(1) },
                            label = { Text("↑ Subir", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = GoldHighlight),
                            modifier = Modifier.testTag("shift_note_up")
                        )
                        FilterChip(
                            selected = false,
                            onClick = { onShiftSelectedNoteStep(-1) },
                            label = { Text("↓ Bajar", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = GoldHighlight),
                            modifier = Modifier.testTag("shift_note_down")
                        )
                        listOf(1 to "♯", 0 to "♮", -1 to "♭").forEach { (alt, sym) ->
                            FilterChip(
                                selected = selectedNote.alter == alt,
                                onClick = { onUpdateSelectedNote { it.copy(alter = alt) } },
                                label = { Text(sym, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CarbonVoid,
                                    selectedContainerColor = Gold24k,
                                    labelColor = CyanTelemetry,
                                    selectedLabelColor = CarbonVoid
                                )
                            )
                        }
                        FilterChip(
                            selected = selectedNote.dotted,
                            onClick = { onUpdateSelectedNote { it.copy(dotted = !it.dotted) } },
                            label = { Text("Puntillo", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                        )
                        FilterChip(
                            selected = selectedNote.tieNext,
                            onClick = { onUpdateSelectedNote { it.copy(tieNext = !it.tieNext) } },
                            label = { Text("Ligadura", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                        )
                    }

                    // Editar sílaba de la nota seleccionada en vivo
                    if (!selectedNote.isRest) {
                        OutlinedTextField(
                            value = selectedNote.lyric,
                            onValueChange = { ly -> onUpdateSelectedNote { it.copy(lyric = ly.take(10)) } },
                            label = { Text("Sílaba de esta nota", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyanGlow,
                                unfocusedBorderColor = GoldDeepBronze,
                                focusedTextColor = IvoryText,
                                unfocusedTextColor = IvoryText
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Selector de Voces del Sistema + Clave + Asignación a Red del Coro
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                score.voices.forEach { v ->
                    FilterChip(
                        selected = v.id == activeVoice.id,
                        onClick = { onSelectStaffVoice(v.id) },
                        label = { Text("${v.name} (${v.notes.size})", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        ),
                        modifier = Modifier.testTag("staff_voice_${v.id}")
                    )
                }
                if (score.voices.size < 6) {
                    FilterChip(
                        selected = false,
                        onClick = onAddStaffVoice,
                        label = { Text("+ Voz", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = CyanTelemetry),
                        modifier = Modifier.testTag("add_staff_voice_button")
                    )
                }
                if (score.voices.size > 1) {
                    FilterChip(
                        selected = false,
                        onClick = { onRemoveStaffVoice(activeVoice.id) },
                        label = { Text("✕ Voz", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = LedCrimson)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StaffClef.entries.forEach { c ->
                    FilterChip(
                        selected = activeVoice.clef == c,
                        onClick = { onSetStaffClef(activeVoice.id, c) },
                        label = { Text("Clave ${c.label}", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
                FilterChip(
                    selected = activeVoice.assignedEnsembleId == null,
                    onClick = { onAssignEnsembleToVoice(activeVoice.id, null) },
                    label = { Text("Mi Voz Principal", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CarbonVoid,
                        selectedContainerColor = Gold24k,
                        labelColor = IvoryText,
                        selectedLabelColor = CarbonVoid
                    )
                )
                state.ensemble.forEach { slot ->
                    FilterChip(
                        selected = activeVoice.assignedEnsembleId == slot.id,
                        onClick = { onAssignEnsembleToVoice(activeVoice.id, slot.id) },
                        label = { Text("Red: ${slot.displayName.take(12)}", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = CyanTelemetry,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Keypad estilo Sibelius: Figuras + Dinámicas + Articulaciones
            Text("Keypad de Escritura (Figuras · Dinámicas · Articulaciones):", style = MaterialTheme.typography.labelMedium, color = GoldChampagne)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NoteDuration.entries.forEach { dur ->
                    FilterChip(
                        selected = state.selectedNoteDuration == dur,
                        onClick = {
                            onSetPalette(dur, state.selectedNoteDotted, state.selectedNoteRest, state.selectedNoteAlter, state.selectedNoteTie, state.selectedNoteLyric)
                            if (selectedNote != null) onUpdateSelectedNote { it.copy(duration = dur) }
                        },
                        label = { Text(dur.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.selectedNoteDotted,
                    onClick = {
                        onSetPalette(state.selectedNoteDuration, !state.selectedNoteDotted, state.selectedNoteRest, state.selectedNoteAlter, state.selectedNoteTie, state.selectedNoteLyric)
                    },
                    label = { Text("Puntillo ·", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                )
                FilterChip(
                    selected = state.selectedNoteRest,
                    onClick = {
                        onSetPalette(state.selectedNoteDuration, state.selectedNoteDotted, !state.selectedNoteRest, state.selectedNoteAlter, state.selectedNoteTie, state.selectedNoteLyric)
                    },
                    label = { Text("Silencio", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                )
                FilterChip(
                    selected = state.selectedNoteAlter == 1,
                    onClick = {
                        val next = if (state.selectedNoteAlter == 1) 0 else 1
                        onSetPalette(state.selectedNoteDuration, state.selectedNoteDotted, state.selectedNoteRest, next, state.selectedNoteTie, state.selectedNoteLyric)
                    },
                    label = { Text("♯ Sost.", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = CyanTelemetry, selectedLabelColor = CarbonVoid)
                )
                FilterChip(
                    selected = state.selectedNoteAlter == -1,
                    onClick = {
                        val next = if (state.selectedNoteAlter == -1) 0 else -1
                        onSetPalette(state.selectedNoteDuration, state.selectedNoteDotted, state.selectedNoteRest, next, state.selectedNoteTie, state.selectedNoteLyric)
                    },
                    label = { Text("♭ Bemol", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = CyanTelemetry, selectedLabelColor = CarbonVoid)
                )
                FilterChip(
                    selected = state.selectedNoteTie,
                    onClick = {
                        onSetPalette(state.selectedNoteDuration, state.selectedNoteDotted, state.selectedNoteRest, state.selectedNoteAlter, !state.selectedNoteTie, state.selectedNoteLyric)
                    },
                    label = { Text("Ligadura", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                )
            }

            // Fila de Dinámicas (pp..ff) y Articulaciones
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScoreDynamic.entries.forEach { dyn ->
                    FilterChip(
                        selected = state.selectedNoteDynamic == dyn,
                        onClick = { onSetDynamicAndArticulation(dyn, state.selectedNoteArticulation) },
                        label = { Text(dyn.symbol, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = GoldHighlight,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
                ScoreArticulation.entries.forEach { art ->
                    FilterChip(
                        selected = state.selectedNoteArticulation == art,
                        onClick = { onSetDynamicAndArticulation(state.selectedNoteDynamic, art) },
                        label = { Text("${art.symbol} ${art.label}".trim(), style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = CyanTelemetry,
                            labelColor = PewterText,
                            selectedLabelColor = CarbonVoid
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.selectedNoteLyric,
                    onValueChange = { ly ->
                        onSetPalette(state.selectedNoteDuration, state.selectedNoteDotted, state.selectedNoteRest, state.selectedNoteAlter, state.selectedNoteTie, ly.take(10))
                    },
                    label = { Text("Sílaba de la próxima nota", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Gold24k,
                        unfocusedBorderColor = GoldDeepBronze,
                        focusedTextColor = IvoryText,
                        unfocusedTextColor = IvoryText
                    ),
                    modifier = Modifier.weight(1f)
                )
                CarbonOutlinedButton(
                    text = "DESHACER",
                    onClick = onUndoStaffNote,
                    testTagName = "staff_undo_button",
                    enabled = activeVoice.notes.isNotEmpty(),
                    modifier = Modifier.width(106.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Teclado Piano Directo para Escribir Notas al Instante
            ScorePianoInputBar(
                octave = pianoOctave,
                onOctaveChange = { pianoOctave = it },
                onPressMidiKey = onInputPianoMidiNote
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = if (state.isBusy) "RENDERIZANDO..." else "CANTAR PARTITURA ESTÉREO",
                    onClick = onSingStaffScore,
                    testTagName = "sing_staff_score_button",
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1.4f)
                )
                CarbonOutlinedButton(
                    text = if (state.isPlaying) "PARAR" else "LIMPIAR",
                    onClick = { if (state.isPlaying) onStopPlayback() else onClearStaffVoice() },
                    testTagName = "staff_clear_or_stop_button",
                    modifier = Modifier.weight(0.7f)
                )
            }
        }

        // Módulo 2: EDITOR MELODYNE NOTA-A-NOTA Y CURVAS (PITCH / Ps / Rd / TRACTO)
        OrnateGoldModuleCard(
            title = "Editor Melodyne · Afinación y Curvas Vocales",
            subtitle = "Arrastra verticalmente cada sílaba para esculpir afinación, dinámica Ps, registro Rd y tracto",
            badgeText = "${state.singingNotes.size} SÍLABAS",
            badgeActive = state.singingNotes.isNotEmpty()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CurveLane.entries.forEach { lane ->
                    FilterChip(
                        selected = state.selectedCurveLane == lane,
                        onClick = { onSelectCurveLane(lane) },
                        label = { Text(lane.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        ),
                        modifier = Modifier.testTag("melodyne_lane_${lane.name.lowercase()}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            MelodyneEditorCanvas(
                notes = state.singingNotes,
                activeLane = state.selectedCurveLane,
                onUpdateNote = onUpdateMelodyneNote
            )
            Spacer(modifier = Modifier.height(10.dp))
            GoldPrimaryButton(
                text = "ESCUCHAR MELODYNE CON MI VOZ",
                onClick = onSingMelodyne,
                testTagName = "sing_melodyne_button",
                enabled = !state.isBusy && state.singingNotes.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Módulo 3: PARTNER DE CANTO (ARMONIZADOR ESTÉREO SOBRE TU GRABACIÓN REAL)
        OrnateGoldModuleCard(
            title = "Partner de Canto · Armonizador Estéreo",
            subtitle = "Genera 2ª y 3ª voz diatónica (${state.telemetry.keyDetection.label}) sobre tu grabación real",
            badgeText = if (state.hasAudio) "LISTO" else "GRABA VOZ",
            badgeActive = state.hasAudio
        ) {
            Text("Intervalos 2ª Voz (Izq) y 3ª Voz (Der):", style = MaterialTheme.typography.labelMedium, color = GoldChampagne)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(2 to "+3ª", 4 to "+5ª", 7 to "+8ª").forEach { (deg, lbl) ->
                    FilterChip(
                        selected = state.partnerInterval2 == deg,
                        onClick = { onUpdatePartner(deg, state.partnerInterval3, state.partnerLeadVol, state.partnerV2Vol, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                        label = { Text("2ª: $lbl", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = GoldChampagne, selectedLabelColor = CarbonVoid)
                    )
                }
                listOf(-2 to "-3ª", -4 to "-5ª", -7 to "-8ª").forEach { (deg, lbl) ->
                    FilterChip(
                        selected = state.partnerInterval3 == deg,
                        onClick = { onUpdatePartner(state.partnerInterval2, deg, state.partnerLeadVol, state.partnerV2Vol, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                        label = { Text("3ª: $lbl", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, selectedContainerColor = Gold24k, labelColor = CyanTelemetry, selectedLabelColor = CarbonVoid)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PbrHydraulicSlider(
                    label = "Volumen Voz Principal (Lead)",
                    value = state.partnerLeadVol,
                    valueRange = 0f..1.3f,
                    defaultValue = 0.95f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, v, state.partnerV2Vol, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                    testTagName = "knob_partner_lead"
                )
                PbrHydraulicSlider(
                    label = "Volumen 2ª Voz Armónica",
                    value = state.partnerV2Vol,
                    valueRange = 0f..1.2f,
                    defaultValue = 0.58f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, state.partnerLeadVol, v, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                    accentColor = CyanTelemetry,
                    testTagName = "knob_partner_v2"
                )
                PbrHydraulicSlider(
                    label = "Volumen 3ª Voz Armónica",
                    value = state.partnerV3Vol,
                    valueRange = 0f..1.2f,
                    defaultValue = 0.48f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, state.partnerLeadVol, state.partnerV2Vol, state.partnerV2Pan, v, state.partnerV3Pan) },
                    accentColor = CyanTelemetry,
                    testTagName = "knob_partner_v3"
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            GoldPrimaryButton(
                text = "ARMONIZAR MI VOZ EN ESTÉREO (LEAD + 2ª + 3ª)",
                onClick = onHarmonizePartner,
                testTagName = "harmonize_partner_button",
                enabled = state.hasAudio && !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
            if (!state.hasAudio) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Graba o sube tu voz en la pestaña VOZ para generar armonías estéreo sobre tu grabación real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PewterText
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}


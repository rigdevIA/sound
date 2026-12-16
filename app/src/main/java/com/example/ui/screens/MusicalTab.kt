package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CurveLane
import com.example.model.MelodyNote
import com.example.model.NoteDuration
import com.example.model.StaffClef
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MelodyneEditorCanvas
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.StaffComposerCanvas
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.PewterText
import com.example.viewmodel.StudioUiState

@Composable
fun MusicalTab(
    state: StudioUiState,
    onImportScore: () -> Unit,
    onExportMusicXml: () -> Unit,
    onSelectStaffVoice: (Int) -> Unit,
    onAddStaffVoice: () -> Unit,
    onRemoveStaffVoice: (Int) -> Unit,
    onSetStaffClef: (Int, StaffClef) -> Unit,
    onAssignEnsembleToVoice: (Int, String?) -> Unit,
    onUpdateStaffMeta: (title: String?, bpm: Int?, timeNum: Int?, timeDen: Int?) -> Unit,
    onSetPalette: (NoteDuration, Boolean, Boolean, Int, Boolean, String) -> Unit,
    onTapPlaceStaffNote: (Char, Int) -> Unit,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Módulo 1: COMPOSITOR DE PENTAGRAMA REAL MULTI-VOZ + IMPORTADOR MIDI/MusicXML/MXL
        OrnateGoldModuleCard(
            title = "COMPOSITOR DE PENTAGRAMA REAL",
            subtitle = "MULTI-VOZ · ASIGNA CADA VOZ A UNA RED DEL CORO · MIDI / MUSICXML / MXL",
            badgeText = "${score.voices.size} VOCES · ${score.bpm} BPM",
            badgeActive = true
        ) {
            // Importar / Exportar partituras reales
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

            Spacer(modifier = Modifier.height(10.dp))

            // Compás y BPM
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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

            Spacer(modifier = Modifier.height(8.dp))

            // Selector de Voces del Pentagrama + Añadir/Eliminar voz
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
                        label = { Text("+ VOZ", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            labelColor = CyanTelemetry
                        ),
                        modifier = Modifier.testTag("add_staff_voice_button")
                    )
                }
                if (score.voices.size > 1) {
                    FilterChip(
                        selected = false,
                        onClick = { onRemoveStaffVoice(activeVoice.id) },
                        label = { Text("✕ VOZ", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            labelColor = LedCrimson
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Clave de la voz activa + Asignación a Modelo del Coro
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
                    label = { Text("Voz Principal", style = MaterialTheme.typography.labelSmall) },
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

            // Paleta de Figuras Musicales (Redonda..Semicorchea, Puntillo, Silencio, ♯/♭, Ligadura)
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

            // Lienzo Interactivo del Pentagrama Real
            StaffComposerCanvas(
                voice = activeVoice,
                timeNum = score.timeNum,
                timeDen = score.timeDen,
                onTapPlaceNote = onTapPlaceStaffNote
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
            title = "EDITOR MELODYNE · NOTA A NOTA",
            subtitle = "ARRASTRA VERTICALMENTE CADA SÍLABA PARA AFINAR O ESCULPIR CURVAS",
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
            title = "PARTNER DE CANTO · ARMONIZADOR ESTÉREO",
            subtitle = "CREA 2ª Y 3ª VOZ DIATÓNICA (${state.telemetry.keyDetection.label}) SOBRE TU GRABACIÓN REAL",
            badgeText = if (state.hasAudio) "LISTO" else "GRABA VOZ",
            badgeActive = state.hasAudio
        ) {
            Text("2ª VOZ (IZQ) / 3ª VOZ (DER):", style = MaterialTheme.typography.labelSmall, color = GoldChampagne)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "LEAD VOL",
                    value = state.partnerLeadVol,
                    valueRange = 0f..1.3f,
                    defaultValue = 0.95f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, v, state.partnerV2Vol, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                    testTagName = "knob_partner_lead",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "2ª VOL",
                    value = state.partnerV2Vol,
                    valueRange = 0f..1.2f,
                    defaultValue = 0.58f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, state.partnerLeadVol, v, state.partnerV2Pan, state.partnerV3Vol, state.partnerV3Pan) },
                    testTagName = "knob_partner_v2",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "3ª VOL",
                    value = state.partnerV3Vol,
                    valueRange = 0f..1.2f,
                    defaultValue = 0.48f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdatePartner(state.partnerInterval2, state.partnerInterval3, state.partnerLeadVol, state.partnerV2Vol, state.partnerV2Pan, v, state.partnerV3Pan) },
                    testTagName = "knob_partner_v3",
                    modifier = Modifier.weight(1f)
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

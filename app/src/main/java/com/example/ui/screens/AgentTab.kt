package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.VoiceAgentSynthesizer
import com.example.model.AgentWorkMode
import com.example.model.DubLanguage
import com.example.model.SingingPreset
import com.example.model.SpeechEngineMode
import com.example.ui.components.AnalogVuMeter
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.theme.CarbonPanel
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.viewmodel.StudioUiState

@Composable
fun AgentTab(
    state: StudioUiState,
    onSelectWorkMode: (AgentWorkMode) -> Unit,
    onSetUseEnsemble: (Boolean) -> Unit,
    onSelectPreset: (SingingPreset) -> Unit,
    onLyricsChange: (String) -> Unit,
    onBpmChange: (Int) -> Unit,
    onVibratoChange: (Float) -> Unit,
    onTransposeChange: (Int) -> Unit,
    onPianoVowelChange: (Char) -> Unit,
    onPianoKeyClick: (midi: Int, append: Boolean) -> Unit,
    onClearMelody: () -> Unit,
    onSingClick: () -> Unit,
    onImportDocument: () -> Unit,
    onInsertTag: (String) -> Unit,
    onSpeechEngineChange: (SpeechEngineMode) -> Unit,
    onSpeechTextChange: (String) -> Unit,
    onSpeakingRateChange: (Float) -> Unit,
    onSpeakClick: () -> Unit,
    // Pilar 2: Audiolibro Multipersonaje
    onMultiSpeakerScriptChange: (String) -> Unit,
    onRenderAudiobookClick: () -> Unit,
    // Pilar 3: Doblaje Multilingüe
    onSelectDubLanguage: (DubLanguage) -> Unit,
    onDubTextChange: (String) -> Unit,
    onSetDubSyncDuration: (Boolean) -> Unit,
    onRenderDubClick: () -> Unit,
    onStopPlayback: () -> Unit,
    onExportAgentWav: () -> Unit
) {
    val profile = state.trainedProfile
    val canSynthesize = profile != null || state.hasAudio
    var appendPianoToMelody by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Cabecera + Selector de los 4 Modos de Producción Vocal Soberana
        OrnateGoldModuleCard(
            title = "AGENTE VOCAL SOBERANO · 4 MODOS DE ESTUDIO",
            subtitle = when {
                profile != null -> "VOZ: ${profile.profileName} · F0 ${profile.meanF0Hz.toInt()} Hz · ${profile.voicedGrains.size} granos + ${profile.diphoneBank.breathGrains.size} resp. · ${state.ensemble.size} en coro"
                state.hasAudio -> "TU VOZ EDITADA ESTÁ LISTA (AUTO-CALIBRACIÓN AL SINTETIZAR)"
                else -> "GRABA/SUBE TU VOZ O CARGA UN .GGUF/.TFLITE/.RIGVOZ"
            },
            badgeText = if (canSynthesize) "VOZ ACTIVA" else "SIN VOZ",
            badgeActive = canSynthesize
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentWorkMode.entries.forEach { mode ->
                    val sel = state.agentWorkMode == mode
                    FilterChip(
                        selected = sel,
                        onClick = { onSelectWorkMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        ),
                        modifier = Modifier.testTag("agent_mode_${mode.name.lowercase()}")
                    )
                }
            }

            if (state.isPlaying) {
                Spacer(modifier = Modifier.height(10.dp))
                AnalogVuMeter(
                    rmsDb = state.telemetry.rmsDb,
                    peakDb = state.telemetry.peakDb,
                    label = state.playbackSourceLabel.ifBlank { "SALIDA AGENTE" }
                )
            }
        }

        when (state.agentWorkMode) {
            AgentWorkMode.SINGING -> {
                // --- MODO 1: CANTO SOLO O CORO MULTI-MODELO ---
                OrnateGoldModuleCard(
                    title = "SINTETIZADOR DE CANTO PSOLA + LF/HNM",
                    subtitle = "PREDOMINA TU VOZ EDITADA · SOPORTA CORO ESTÉREO MULTI-MODELO"
                ) {
                    if (state.ensemble.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MODO CORO MULTI-MODELO (${state.ensemble.size} REDES)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (state.useEnsembleForSinging) CyanTelemetry else PewterText
                                )
                                Text(
                                    text = "Cada modelo del coro canta su voz personalizada en estéreo 48 kHz",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PewterText
                                )
                            }
                            Switch(
                                checked = state.useEnsembleForSinging,
                                onCheckedChange = onSetUseEnsemble,
                                modifier = Modifier.testTag("toggle_ensemble_singing"),
                                colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = CyanTelemetry)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceAgentSynthesizer.SINGING_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = state.selectedPresetId == preset.id,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CarbonVoid,
                                    selectedContainerColor = Gold24k,
                                    labelColor = GoldChampagne,
                                    selectedLabelColor = CarbonVoid
                                ),
                                modifier = Modifier.testTag("sing_preset_${preset.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = state.singingLyrics,
                        onValueChange = onLyricsChange,
                        label = { Text("Letra separada por sílabas o palabras", style = MaterialTheme.typography.labelSmall) },
                        minLines = 2,
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold24k,
                            unfocusedBorderColor = GoldDeepBronze,
                            focusedTextColor = IvoryText,
                            unfocusedTextColor = IvoryText,
                            focusedLabelColor = GoldChampagne,
                            unfocusedLabelColor = PewterText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("singing_lyrics_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        StudioRotaryKnob(
                            label = "TEMPO",
                            value = state.singingBpm.toFloat(),
                            valueRange = 54f..170f,
                            defaultValue = 88f,
                            valueFormatter = { "${it.toInt()} BPM" },
                            onValueChange = { onBpmChange(it.toInt()) },
                            testTagName = "knob_sing_bpm",
                            modifier = Modifier.weight(1f)
                        )
                        StudioRotaryKnob(
                            label = "VIBRATO",
                            value = state.singingVibratoBoost,
                            valueRange = 0f..2.2f,
                            defaultValue = 1.1f,
                            valueFormatter = { "${(it * 100).toInt()}%" },
                            onValueChange = onVibratoChange,
                            testTagName = "knob_sing_vibrato",
                            modifier = Modifier.weight(1f)
                        )
                        StudioRotaryKnob(
                            label = "TONO",
                            value = state.singingTranspose.toFloat(),
                            valueRange = -12f..12f,
                            defaultValue = 0f,
                            valueFormatter = { String.format("%+d st", it.toInt()) },
                            onValueChange = { onTransposeChange(it.toInt()) },
                            testTagName = "knob_sing_transpose",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SECUENCIA (${state.singingNotes.size} NOTAS): ${state.singingNotes.take(14).joinToString(" ") { it.noteName }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldChampagne,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.singingNotes.isNotEmpty()) {
                            CarbonOutlinedButton(
                                text = "LIMPIAR",
                                onClick = onClearMelody,
                                testTagName = "clear_melody_button",
                                modifier = Modifier.width(92.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldPrimaryButton(
                            text = when {
                                state.isBusy -> "RENDERIZANDO..."
                                state.useEnsembleForSinging && state.ensemble.size >= 2 -> "CANTAR CON CORO (${state.ensemble.size})"
                                else -> "CANTAR CON MI VOZ"
                            },
                            onClick = onSingClick,
                            testTagName = "sing_now_button",
                            enabled = canSynthesize && !state.isBusy,
                            modifier = Modifier.weight(1.3f)
                        )
                        if (state.isPlaying) {
                            CarbonOutlinedButton(
                                text = "PARAR",
                                onClick = onStopPlayback,
                                testTagName = "agent_stop_button",
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }
                }

                // Teclado Vocal de Oro y Ébano (A/E/I/O/U/M)
                OrnateGoldModuleCard(
                    title = "TECLADO VOCAL DE ESTUDIO (C3 - C5)",
                    subtitle = "TOCA CADA TECLA PARA CANTAR CON TUS GRANOS REALES Y FORMANTES"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf('a', 'e', 'i', 'o', 'u', 'm').forEach { v ->
                            FilterChip(
                                selected = state.pianoVowel == v,
                                onClick = { onPianoVowelChange(v) },
                                label = { Text(v.uppercaseChar().toString(), style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CarbonVoid,
                                    selectedContainerColor = Gold24k,
                                    labelColor = GoldChampagne,
                                    selectedLabelColor = CarbonVoid
                                ),
                                modifier = Modifier.testTag("piano_vowel_$v")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Añadir teclas tocadas a la melodía / Melodyne", style = MaterialTheme.typography.labelSmall, color = PewterText)
                        Switch(
                            checked = appendPianoToMelody,
                            onCheckedChange = { appendPianoToMelody = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = Gold24k)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    val pianoMidiNotes = listOf(
                        48 to "C3", 50 to "D3", 52 to "E3", 53 to "F3", 55 to "G3", 57 to "A3", 59 to "B3",
                        60 to "C4", 62 to "D4", 64 to "E4", 65 to "F4", 67 to "G4", 69 to "A4", 71 to "B4", 72 to "C5"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        pianoMidiNotes.forEach { (midi, name) ->
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(86.dp)
                                    .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 2.dp, topEnd = 2.dp))
                                    .background(CarbonPanel)
                                    .border(1.dp, Gold24k, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 2.dp, topEnd = 2.dp))
                                    .clickable { onPianoKeyClick(midi, appendPianoToMelody) }
                                    .testTag("piano_key_$name")
                                    .semantics { contentDescription = "Tecla musical $name" },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldHighlight,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            AgentWorkMode.SPEECH_DOC -> {
                // --- MODO 2: LECTURA DE DOCUMENTOS (.TXT/.DOCX/.PDF) CON DIFONOS + RESPIRACIONES REALES ---
                OrnateGoldModuleCard(
                    title = "LECTOR DE DOCUMENTOS & VOZ DIFÓNICA",
                    subtitle = "SUBE .TXT / .DOCX / .PDF · TUS RESPIRACIONES, FRICATIVAS Y TIMBRE PREDOMINAN"
                ) {
                    CarbonOutlinedButton(
                        text = "SUBIR DOCUMENTO (.TXT / .DOCX / .PDF)",
                        onClick = onImportDocument,
                        testTagName = "import_document_button",
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.documentName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("✓ DOCUMENTO: ${state.documentName}", style = MaterialTheme.typography.labelSmall, color = LedEmerald)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    SpeechEngineSelector(state.speechEngineMode, onSpeechEngineChange)

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "[respira suave]",
                            "[respira profunda]",
                            "[suspiro]",
                            "[enfasis +2st]",
                            "[registro M2]",
                            "[vibrato]"
                        ).forEach { tag ->
                            FilterChip(
                                selected = false,
                                onClick = { onInsertTag(tag) },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(containerColor = CarbonVoid, labelColor = CyanTelemetry)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.speechText,
                        onValueChange = onSpeechTextChange,
                        label = { Text("Texto o documento que leerá tu voz editada", style = MaterialTheme.typography.labelSmall) },
                        minLines = 3,
                        maxLines = 7,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold24k,
                            unfocusedBorderColor = GoldDeepBronze,
                            focusedTextColor = IvoryText,
                            unfocusedTextColor = IvoryText,
                            focusedLabelColor = GoldChampagne,
                            unfocusedLabelColor = PewterText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("speech_text_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StudioRotaryKnob(
                            label = "VELOCIDAD",
                            value = state.speakingRate,
                            valueRange = 0.65f..1.55f,
                            defaultValue = 1.0f,
                            valueFormatter = { "${String.format("%.2f", it)}x" },
                            onValueChange = onSpeakingRateChange,
                            testTagName = "knob_speech_rate"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoldPrimaryButton(
                                text = if (state.isBusy) "SINTETIZANDO..." else "LEER CON MI VOZ",
                                onClick = onSpeakClick,
                                testTagName = "speak_now_button",
                                enabled = canSynthesize && !state.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (state.isPlaying) {
                                CarbonOutlinedButton(
                                    text = "PARAR REPRODUCCIÓN",
                                    onClick = onStopPlayback,
                                    testTagName = "stop_speech_button",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            AgentWorkMode.MULTISPEAKER -> {
                // --- MODO 3 (PILAR 2): ESTUDIO DE AUDIOLIBROS & PODCASTS MULTIPERSONAJE (-14 LUFS) ---
                val parsedPreview = remember(state.multiSpeakerScript, state.ensemble) {
                    VoiceAgentSynthesizer.parseMultiSpeakerScript(state.multiSpeakerScript, state.ensemble)
                }
                val speakers = remember(parsedPreview) { parsedPreview.map { it.speakerName }.distinct() }

                OrnateGoldModuleCard(
                    title = "ESTUDIO DE AUDIOLIBROS & GUIONES MULTIPERSONAJE",
                    subtitle = "CADA PERSONAJE USA SU PROPIO MODELO (.GGUF/.TFLITE/.RIGVOZ) · MASTER ESTÉREO -14 LUFS",
                    badgeText = "${speakers.size} PERSONAJES",
                    badgeActive = speakers.isNotEmpty()
                ) {
                    CarbonOutlinedButton(
                        text = "IMPORTAR GUION / NOVELA (.TXT / .DOCX / .PDF)",
                        onClick = onImportDocument,
                        testTagName = "import_script_button",
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SpeechEngineSelector(state.speechEngineMode, onSpeechEngineChange)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Reparto automático detectado
                    if (speakers.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            speakers.forEachIndexed { idx, sp ->
                                val assigned = state.ensemble.getOrNull(idx % state.ensemble.size.coerceAtLeast(1))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CarbonVoid)
                                        .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "$sp -> ${assigned?.displayName ?: "Voz Lead"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = CyanTelemetry
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    OutlinedTextField(
                        value = state.multiSpeakerScript,
                        onValueChange = onMultiSpeakerScriptChange,
                        label = { Text("Guion formato PERSONAJE: [emoción] diálogo", style = MaterialTheme.typography.labelSmall) },
                        minLines = 5,
                        maxLines = 10,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold24k,
                            unfocusedBorderColor = GoldDeepBronze,
                            focusedTextColor = IvoryText,
                            unfocusedTextColor = IvoryText,
                            focusedLabelColor = GoldChampagne,
                            unfocusedLabelColor = PewterText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multispeaker_script_input")
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Soporta etiquetas por línea: [susurro], [epico], [enfasis +2st], [respira suave]. Añade más redes en la pestaña REDES para dar voz única a cada personaje.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PewterText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldPrimaryButton(
                            text = if (state.isBusy) "MASTERIZANDO..." else "RENDERIZAR AUDIOLIBRO (-14 LUFS)",
                            onClick = onRenderAudiobookClick,
                            testTagName = "render_audiobook_button",
                            enabled = canSynthesize && !state.isBusy,
                            modifier = Modifier.weight(1.3f)
                        )
                        if (state.isPlaying) {
                            CarbonOutlinedButton(
                                text = "PARAR",
                                onClick = onStopPlayback,
                                testTagName = "stop_audiobook_button",
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }
                }
            }

            AgentWorkMode.DUBBING -> {
                // --- MODO 4 (PILAR 3): DOBLAJE MULTILINGÜE CONSERVANDO TU VOZ EDITADA (7 IDIOMAS) ---
                OrnateGoldModuleCard(
                    title = "DOBLAJE MULTILINGÜE CON TU VOZ EDITADA",
                    subtitle = "7 IDIOMAS · PRESERVA TU F0, TRACTO VOCAL, TIMBRE STFT Y DURACIÓN ORIGINAL",
                    badgeText = state.dubLanguage.displayName.uppercase(),
                    badgeActive = true
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DubLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = state.dubLanguage == lang,
                                onClick = { onSelectDubLanguage(lang) },
                                label = { Text("${lang.displayName} (${lang.code.uppercase()})", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CarbonVoid,
                                    selectedContainerColor = Gold24k,
                                    labelColor = GoldChampagne,
                                    selectedLabelColor = CarbonVoid
                                ),
                                modifier = Modifier.testTag("dub_lang_${lang.code}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    SpeechEngineSelector(state.speechEngineMode, onSpeechEngineChange)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sincronizar duración con grabación original (${String.format("%.1f", state.telemetry.durationSec)}s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = IvoryText
                            )
                            Text(
                                text = "Ajuste temporal automático para doblaje labial exacto sin alterar tu tono",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = PewterText
                            )
                        }
                        Switch(
                            checked = state.dubSyncDuration,
                            onCheckedChange = onSetDubSyncDuration,
                            modifier = Modifier.testTag("toggle_dub_sync"),
                            colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = CyanTelemetry)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.dubText,
                        onValueChange = onDubTextChange,
                        label = { Text("Texto en ${state.dubLanguage.displayName} para doblar con tu voz", style = MaterialTheme.typography.labelSmall) },
                        minLines = 3,
                        maxLines = 6,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold24k,
                            unfocusedBorderColor = GoldDeepBronze,
                            focusedTextColor = IvoryText,
                            unfocusedTextColor = IvoryText,
                            focusedLabelColor = GoldChampagne,
                            unfocusedLabelColor = PewterText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dub_text_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldPrimaryButton(
                            text = if (state.isBusy) "DOBLANDO..." else "DOBLAR EN ${state.dubLanguage.displayName.uppercase()}",
                            onClick = onRenderDubClick,
                            testTagName = "render_dub_button",
                            enabled = canSynthesize && !state.isBusy,
                            modifier = Modifier.weight(1.3f)
                        )
                        if (state.isPlaying) {
                            CarbonOutlinedButton(
                                text = "PARAR",
                                onClick = onStopPlayback,
                                testTagName = "stop_dub_button",
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }
                }
            }
        }

        // Exportación de audio generado por el Agente / Coro / Audiolibro / Doblaje
        if (state.hasAgentAudio) {
            OrnateGoldModuleCard(
                title = "SALIDA MASTERIZADA DEL ESTUDIO",
                subtitle = state.agentLastEngineLabel,
                badgeText = if (state.agentAudioIsStereo) "48K ESTÉREO" else "48K MONO",
                badgeActive = true
            ) {
                CarbonOutlinedButton(
                    text = if (state.agentAudioIsStereo) "EXPORTAR MASTER ESTÉREO (.WAV 48K)" else "EXPORTAR AUDIO (.WAV 48K)",
                    onClick = onExportAgentWav,
                    testTagName = "export_agent_wav_button",
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.autoWatermarkEnabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "✓ Auto-Firma Psicoacústica Anti-Deepfake activa al exportar WAV.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LedEmerald
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SpeechEngineSelector(
    mode: SpeechEngineMode,
    onChange: (SpeechEngineMode) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = mode == SpeechEngineMode.HYBRID_TTS_VOCODER,
            onClick = { onChange(SpeechEngineMode.HYBRID_TTS_VOCODER) },
            label = { Text("VOCODER STFT + TU VOZ", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = CarbonVoid,
                selectedContainerColor = Gold24k,
                labelColor = GoldChampagne,
                selectedLabelColor = CarbonVoid
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("speech_mode_hybrid")
        )
        FilterChip(
            selected = mode == SpeechEngineMode.USER_DOMINANT_SOVEREIGN,
            onClick = { onChange(SpeechEngineMode.USER_DOMINANT_SOVEREIGN) },
            label = { Text("SOBERANO DIFÓNICO", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = CarbonVoid,
                selectedContainerColor = Gold24k,
                labelColor = GoldChampagne,
                selectedLabelColor = CarbonVoid
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("speech_mode_sovereign")
        )
    }
}

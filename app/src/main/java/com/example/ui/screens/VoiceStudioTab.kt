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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BiomechDna
import com.example.model.LiveRackConfig
import com.example.model.ReverbSpace
import com.example.model.SpeechEngineMode
import com.example.model.VoiceDspSettings
import com.example.ui.components.AnalogVuMeter
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.CeramicEnamelPill
import com.example.ui.components.DynamicsTransferGraphCanvas
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.HolographicCapsule3D
import com.example.ui.components.Interactive3DEqualizerCanvas
import com.example.ui.components.KeyTunerPanel
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.PbrHydraulicSlider
import com.example.ui.components.PitchFormantShiftGraphCanvas
import com.example.ui.components.RubyActionButton
import com.example.ui.components.SpectrogramCanvas
import com.example.ui.components.TelemetryChip
import com.example.ui.components.TubeAndReverbLiveGraphs
import com.example.ui.components.VocalAnatomyMonitor
import com.example.ui.components.WaveformAndSpectrumScope
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PbrGoldMid
import com.example.ui.theme.PbrGoldShadow
import com.example.ui.theme.PbrGoldSpecular
import com.example.ui.theme.PbrObsidianDeep
import com.example.ui.theme.PbrObsidianTop
import com.example.ui.theme.PewterText
import com.example.ui.theme.VuAmberGlow
import com.example.viewmodel.StudioUiState

/**
 * Módulo 1 Unificado (VOZ):
 * Combina en un solo bloque coherente y lujoso PBR:
 * - Cápsula Acústica Zafiro + Oro 24k + Grabación/Subida + Audición en Tiempo Real (<12 ms)
 * - Lector de Documentos (.TXT/.DOCX/.PDF/.RTF/.HTML/.MD) + Realismo Difónico + Entrenar Agente
 * - Anatomía Vocal 3D Reactiva & Resonadores Biomecánicos con barras hidráulicas táctiles
 * - Ecualizador 3D, Pitch/Formantes, Compresor/De-Esser, Válvula/Reverb con gráficas en vivo
 * - Rack Micrófono en Vivo (Full-Duplex) + Exportación WAV/HTML/APK
 */
@Composable
fun VoiceStudioTab(
    state: StudioUiState,
    onToggleRecord: () -> Unit,
    onImportAudio: () -> Unit,
    onPlayRaw: () -> Unit,
    onPlayEditedLive: () -> Unit,
    onStopPlayback: () -> Unit,
    onToggleLiveLoop: (Boolean) -> Unit,
    onUpdateDsp: ((VoiceDspSettings) -> VoiceDspSettings) -> Unit,
    onApplyDspPreset: (String, VoiceDspSettings) -> Unit,
    onUpdateBiomech: ((BiomechDna) -> BiomechDna) -> Unit,
    onImportDocument: () -> Unit,
    onSpeechTextChange: (String) -> Unit,
    onInsertExpressiveTag: (String) -> Unit,
    onSpeechEngineModeChange: (SpeechEngineMode) -> Unit,
    onSpeakingRateChange: (Float) -> Unit,
    onSpeakWithEditedVoice: () -> Unit,
    onQuickSingText: () -> Unit,
    onTrainWithEditedVoice: () -> Unit,
    onToggleLiveRack: () -> Unit,
    onUpdateLiveRackConfig: ((LiveRackConfig) -> LiveRackConfig) -> Unit,
    onExportWav: () -> Unit,
    onExportStandaloneHtml: () -> Unit,
    onShareApk: () -> Unit
) {
    var openReaderPanel by remember { mutableStateOf(true) }
    var openAnatomyPanel by remember { mutableStateOf(true) }
    var openLiveDspPanel by remember { mutableStateOf(true) }
    var openRackExportPanel by remember { mutableStateOf(false) }

    val dsp = state.dspSettings
    val dna = state.biomechDna
    val isLiveActive = state.isRecording || state.isPlaying || state.liveRackTelemetry.isRunning

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // =====================================================================
        // HERO: CÁPSULA PBR ZAFIRO + ORO 24K + CAPTURA & AUDICIÓN EN VIVO (<12 ms)
        // =====================================================================
        OrnateGoldModuleCard(
            title = "Estudio de Voz Soberana · Tiempo Real",
            subtitle = state.audioSourceName,
            badgeText = when {
                state.isRecording -> "GRABANDO"
                state.isLiveAuditionPlaying -> "EN VIVO <12ms"
                state.hasAudio -> "LISTA 48kHz"
                else -> "ESPERA"
            },
            badgeActive = isLiveActive || state.hasAudio,
            icon = Icons.Default.Mic
        ) {
            HolographicCapsule3D(
                telemetry = state.telemetry,
                isActive = isLiveActive
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Tira compacta de telemetría broadcast
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = "DURACIÓN",
                    value = if (state.hasAudio) "${String.format("%.2f", state.telemetry.durationSec)} s" else "0.00 s",
                    accent = PbrGoldSpecular,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "TONALIDAD",
                    value = if (state.telemetry.keyDetection.confidencePct > 0) state.telemetry.keyDetection.label else "Auto",
                    accent = CyanTelemetry,
                    modifier = Modifier.weight(1.3f)
                )
                TelemetryChip(
                    label = "MOTOR",
                    value = if (state.isLiveAuditionPlaying) "LIVE DSP" else if (state.trainedProfile != null) "ENTRENADO" else "48 kHz",
                    accent = if (state.isLiveAuditionPlaying || state.trainedProfile != null) LedEmerald else GoldChampagne,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Fila 1: Captura o Subida de Voz
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.isRecording) {
                    RubyActionButton(
                        text = "■ DETENER GRABACIÓN",
                        onClick = onToggleRecord,
                        testTagName = "stop_record_button",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    RubyActionButton(
                        text = "● GRABAR VOZ",
                        onClick = onToggleRecord,
                        testTagName = "start_record_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                CarbonOutlinedButton(
                    text = "📁 SUBIR AUDIO",
                    onClick = onImportAudio,
                    testTagName = "import_audio_button",
                    enabled = !state.isRecording && !state.isBusy,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Fila 2: Escucha EN VIVO con edición instantánea + Parar / Original
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = if (state.isLiveAuditionPlaying) "● EDITANDO EN VIVO..." else "▶ OÍR EN VIVO",
                    onClick = onPlayEditedLive,
                    testTagName = "play_edited_live_button",
                    enabled = state.hasAudio && !state.isRecording,
                    modifier = Modifier.weight(1.35f)
                )
                CarbonOutlinedButton(
                    text = "ORIGINAL",
                    onClick = onPlayRaw,
                    testTagName = "play_raw_button",
                    enabled = state.hasAudio && !state.isRecording,
                    modifier = Modifier.weight(0.85f)
                )
                CarbonOutlinedButton(
                    text = "■ PARAR",
                    onClick = onStopPlayback,
                    testTagName = "stop_playback_button",
                    enabled = state.isPlaying,
                    modifier = Modifier.weight(0.80f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Chips rápidos de control de sesión + Expandir / Contraer paneles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PbrToggleChip(
                    label = if (state.liveLoopAudition) "LOOP EN VIVO: ON" else "LOOP EN VIVO: OFF",
                    selected = state.liveLoopAudition,
                    onClick = { onToggleLiveLoop(!state.liveLoopAudition) },
                    testTagName = "toggle_live_loop_chip"
                )
                PbrToggleChip(
                    label = if (dsp.bypass) "BYPASS: ACTIVO" else "DSP: ACTIVO",
                    selected = !dsp.bypass,
                    onClick = { onUpdateDsp { it.copy(bypass = !it.bypass) } },
                    testTagName = "toggle_dsp_bypass_chip"
                )
                PbrToggleChip(
                    label = "EXPANDIR TODO",
                    selected = openReaderPanel && openAnatomyPanel && openLiveDspPanel && openRackExportPanel,
                    onClick = {
                        openReaderPanel = true
                        openAnatomyPanel = true
                        openLiveDspPanel = true
                        openRackExportPanel = true
                    },
                    testTagName = "expand_all_panels_chip"
                )
                PbrToggleChip(
                    label = "CONTRAER",
                    selected = !openReaderPanel && !openAnatomyPanel && !openLiveDspPanel && !openRackExportPanel,
                    onClick = {
                        openReaderPanel = false
                        openAnatomyPanel = false
                        openLiveDspPanel = false
                        openRackExportPanel = false
                    },
                    testTagName = "collapse_all_panels_chip"
                )
            }

            if (state.isPlaying) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.playbackProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = if (state.isLiveAuditionPlaying) CyanTelemetry else Gold24k,
                    trackColor = CarbonVoid
                )
            }

            if (state.hasAudio) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Pulsa ▶ OÍR EN VIVO y desliza cualquier barra de abajo: escucharás el cambio al instante (<12 ms).",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = CyanTelemetry
                )
            }
        }

        // =====================================================================
        // PANEL 1: LECTOR DE DOCUMENTOS / TEXTO + REALISMO DIFÓNICO + ENTRENAR
        // =====================================================================
        OrnateGoldModuleCard(
            title = "Leer Texto o Documentos con Tu Voz Editada",
            subtitle = if (state.documentName.isNotBlank()) {
                "Documento: ${state.documentName}"
            } else {
                "Sube .TXT, .DOCX, .PDF, .RTF, .HTML o escribe cualquier texto"
            },
            badgeText = state.trainedProfile?.let {
                "${it.diphoneBank.diphoneCount} DIF · ${it.diphoneBank.naturalnessScorePct.toInt()}%"
            } ?: "DIFONEMAS",
            badgeActive = state.trainedProfile != null,
            stepNumber = "01",
            icon = Icons.Default.Description,
            collapsible = true,
            expanded = openReaderPanel,
            onToggleExpand = { openReaderPanel = !openReaderPanel }
        ) {
            // Botón destacado de subida de cualquier documento + Selector de motor difónico
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = "📄 SUBIR DOC / PDF / TXT",
                    onClick = onImportDocument,
                    testTagName = "voice_studio_upload_doc_button",
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1.25f)
                )
                CarbonOutlinedButton(
                    text = if (state.speechEngineMode == SpeechEngineMode.USER_DOMINANT_SOVEREIGN) "DIFONEMA 100%" else "HÍBRIDO STFT",
                    onClick = {
                        val next = if (state.speechEngineMode == SpeechEngineMode.USER_DOMINANT_SOVEREIGN) {
                            SpeechEngineMode.HYBRID_TTS_VOCODER
                        } else {
                            SpeechEngineMode.USER_DOMINANT_SOVEREIGN
                        }
                        onSpeechEngineModeChange(next)
                    },
                    testTagName = "voice_studio_engine_toggle",
                    modifier = Modifier.weight(0.95f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Etiquetas expresivas de realismo vocal
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "[respira suave]" to "+ Respira",
                    "[suspiro]" to "+ Suspiro",
                    "[enfasis +2st]" to "+ Énfasis",
                    "[registro M2]" to "+ Voz Cabeza",
                    "[vibrato]" to "+ Vibrato"
                ).forEach { (tag, label) ->
                    PbrToggleChip(
                        label = label,
                        selected = false,
                        onClick = { onInsertExpressiveTag(tag) },
                        testTagName = "tag_chip_$label"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.speechText,
                onValueChange = onSpeechTextChange,
                label = { Text("Texto o contenido del documento a leer / cantar") },
                minLines = 3,
                maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Gold24k,
                    unfocusedBorderColor = PbrGoldShadow,
                    focusedTextColor = IvoryText,
                    unfocusedTextColor = IvoryText,
                    focusedLabelColor = GoldHighlight,
                    unfocusedLabelColor = PewterText,
                    focusedContainerColor = PbrObsidianDeep,
                    unfocusedContainerColor = PbrObsidianDeep
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_studio_speech_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            PbrHydraulicSlider(
                label = "Velocidad de Lectura Difónica",
                value = state.speakingRate,
                valueRange = 0.65f..1.60f,
                defaultValue = 1.0f,
                valueFormatter = { "${String.format("%.2f", it)}×" },
                onValueChange = onSpeakingRateChange,
                hint = "Coarticulación real F1–F4 + granos PSOLA de tu voz editada",
                accentColor = CyanTelemetry,
                testTagName = "slider_speaking_rate"
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RubyActionButton(
                    text = "▶ LEER CON MI VOZ",
                    onClick = onSpeakWithEditedVoice,
                    testTagName = "voice_studio_speak_button",
                    enabled = !state.isBusy && (state.hasAudio || state.trainedProfile != null),
                    modifier = Modifier.weight(1.2f)
                )
                CarbonOutlinedButton(
                    text = "♪ CANTAR FRASE",
                    onClick = onQuickSingText,
                    testTagName = "voice_studio_quick_sing_button",
                    enabled = !state.isBusy && (state.hasAudio || state.trainedProfile != null),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Botón directo de entrenamiento con la voz EDITADA REAL (DSP + Resonadores incluidos)
            GoldPrimaryButton(
                text = if (state.trainingProgress.isTraining) {
                    "ENTRENANDO ÉPOCA ${state.trainingProgress.currentEpoch}/${state.trainingProgress.totalEpochs}..."
                } else {
                    "🧬 ENTRENAR AGENTE CON ESTA VOZ EDITADA"
                },
                onClick = onTrainWithEditedVoice,
                testTagName = "voice_studio_train_agent_button",
                enabled = state.hasAudio && !state.trainingProgress.isTraining && !state.isRecording,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.trainingProgress.isTraining) {
                Spacer(modifier = Modifier.height(8.dp))
                val frac = state.trainingProgress.currentEpoch.toFloat() / state.trainingProgress.totalEpochs.coerceAtLeast(1)
                LinearProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = Gold24k,
                    trackColor = CarbonVoid
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.trainingProgress.stageLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = GoldHighlight
                )
            } else if (state.trainedProfile != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CeramicEnamelPill(
                        text = "F0 ${state.trainedProfile.meanF0Hz.toInt()} Hz",
                        isLightCeramic = true
                    )
                    CeramicEnamelPill(
                        text = "${state.trainedProfile.voicedGrains.size} GRANOS REALES",
                        accent = CyanTelemetry
                    )
                    CeramicEnamelPill(
                        text = "${String.format("%.1f", state.trainedProfile.spectralFidelityPct)}% FIDELIDAD",
                        accent = LedEmerald
                    )
                }
            }
        }

        // =====================================================================
        // PANEL 2: ANATOMÍA VOCAL 3D REACTIVA & RESONADORES (BARRAS PBR EN VIVO)
        // =====================================================================
        OrnateGoldModuleCard(
            title = "Anatomía Vocal 3D & Resonadores en Vivo",
            subtitle = "Esculpe el tracto vocal y escucha el cambio inmediato",
            badgeText = "Rd ${String.format("%.2f", dna.rd)}",
            badgeActive = isLiveActive,
            stepNumber = "02",
            icon = Icons.Default.GraphicEq,
            collapsible = true,
            expanded = openAnatomyPanel,
            onToggleExpand = { openAnatomyPanel = !openAnatomyPanel }
        ) {
            VocalAnatomyMonitor(
                dna = dna,
                telemetry = state.telemetry
            )

            Spacer(modifier = Modifier.height(12.dp))

            PbrHydraulicSlider(
                label = "Tono Base F0 Objetivo",
                value = dna.f0Hz,
                valueRange = 75f..420f,
                defaultValue = 148f,
                valueFormatter = { "${it.toInt()} Hz" },
                onValueChange = { v -> onUpdateBiomech { it.copy(f0Hz = v) } },
                hint = "Frecuencia fundamental glotal del perfil entrenado",
                testTagName = "slider_dna_f0"
            )
            PbrHydraulicSlider(
                label = "Resonador de Pecho (185 Hz)",
                value = dna.chestPct,
                valueRange = 0f..100f,
                defaultValue = 62f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(chestPct = v) } },
                hint = "Cuerpo grave y calidez torácica en tiempo real",
                testTagName = "slider_dna_chest"
            )
            PbrHydraulicSlider(
                label = "Resonador de Máscara (1.35 kHz)",
                value = dna.maskPct,
                valueRange = 0f..100f,
                defaultValue = 52f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(maskPct = v) } },
                hint = "Proyección frontal e inteligibilidad de consonantes",
                accentColor = CyanTelemetry,
                testTagName = "slider_dna_mask"
            )
            PbrHydraulicSlider(
                label = "Squillo / Formante del Cantante (3.0 kHz)",
                value = dna.squilloPct,
                valueRange = 0f..100f,
                defaultValue = 54f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(squilloPct = v) } },
                hint = "Brillo operístico que atraviesa cualquier mezcla",
                testTagName = "slider_dna_squillo"
            )
            PbrHydraulicSlider(
                label = "Resonador de Cabeza & Aire (4.4 kHz)",
                value = dna.headPct,
                valueRange = 0f..100f,
                defaultValue = 58f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(headPct = v) } },
                hint = "Armónicos superiores cristalinos y dulzura en agudos",
                accentColor = CyanTelemetry,
                testTagName = "slider_dna_head"
            )
            PbrHydraulicSlider(
                label = "Longitud de Tracto Vocal",
                value = dna.tractLengthCm,
                valueRange = 13.5f..19.5f,
                defaultValue = 17.0f,
                valueFormatter = { "${String.format("%.1f", it)} cm" },
                onValueChange = { v -> onUpdateBiomech { it.copy(tractLengthCm = v) } },
                hint = "Corto = timbre juvenil/brillante · Largo = timbre profundo/grave",
                testTagName = "slider_dna_tract"
            )
            PbrHydraulicSlider(
                label = "Glotis Rd (Firme ↔ Aireado)",
                value = dna.rd,
                valueRange = 0.45f..2.20f,
                defaultValue = 0.92f,
                valueFormatter = { String.format("%.2f", it) },
                onValueChange = { v -> onUpdateBiomech { it.copy(rd = v) } },
                hint = "0.60 firme/potente · 1.00 natural · 1.80 susurrado/íntimo",
                accentColor = LedEmerald,
                testTagName = "slider_dna_rd"
            )
            PbrHydraulicSlider(
                label = "Apoyo Diafragmático (Ps)",
                value = dna.supportPs,
                valueRange = 20f..100f,
                defaultValue = 74f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(supportPs = v) } },
                hint = "Presión subglotal y firmeza del ataque vocal",
                testTagName = "slider_dna_ps"
            )
            PbrHydraulicSlider(
                label = "Vibrato Natural",
                value = dna.vibratoPct,
                valueRange = 0f..100f,
                defaultValue = 42f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateBiomech { it.copy(vibratoPct = v) } },
                hint = "Amplitud de vibrato fisiológico al cantar",
                accentColor = CyanTelemetry,
                testTagName = "slider_dna_vibrato"
            )
        }

        // =====================================================================
        // PANEL 3: ECUALIZADOR 3D, TONO/FORMANTES & MASTERING EN TIEMPO REAL
        // =====================================================================
        OrnateGoldModuleCard(
            title = "Ecualizador 3D & Mastering en Tiempo Real",
            subtitle = "Todas las curvas y barras procesan tu voz al instante",
            badgeText = if (dsp.bypass) "BYPASS" else "${state.lastDspMs} ms",
            badgeActive = !dsp.bypass && state.hasAudio,
            stepNumber = "03",
            icon = Icons.Default.Equalizer,
            collapsible = true,
            expanded = openLiveDspPanel,
            onToggleExpand = { openLiveDspPanel = !openLiveDspPanel }
        ) {
            // Presets instantáneos PBR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PbrToggleChip(
                    label = "PLANO",
                    selected = false,
                    onClick = { onApplyDspPreset("Plano Neutro", VoiceDspSettings()) },
                    testTagName = "preset_flat"
                )
                PbrToggleChip(
                    label = "RADIO ORO",
                    selected = false,
                    onClick = {
                        onApplyDspPreset(
                            "Radio Oro Broadcast",
                            dsp.copy(eqLowDb = 2.5f, eqLowMidDb = -1.5f, eqHighMidDb = 3.2f, eqHighDb = 2.0f, fetOptoAmountPct = 65f, tubeWarmth = 0.28f, reverbMix = 0.08f, compMakeupDb = 3.5f)
                        )
                    },
                    testTagName = "preset_radio"
                )
                PbrToggleChip(
                    label = "ÓPERA 3D",
                    selected = false,
                    onClick = {
                        onApplyDspPreset(
                            "Canto Ópera Catedral",
                            dsp.copy(eqLowDb = 1.5f, eqHighMidDb = 4.0f, eqHighDb = 3.0f, tubeWarmth = 0.22f, reverbSpace = ReverbSpace.CATEDRAL, reverbMix = 0.34f, reverbDecay = 0.78f)
                        )
                    },
                    testTagName = "preset_opera"
                )
                PbrToggleChip(
                    label = "BARÍTONO",
                    selected = false,
                    onClick = {
                        onApplyDspPreset(
                            "Barítono Profundo",
                            dsp.copy(pitchShiftSemitones = -2.0f, formantShiftSemitones = -2.2f, eqLowDb = 4.0f, eqHighMidDb = 1.8f, tubeWarmth = 0.35f)
                        )
                    },
                    testTagName = "preset_baritone"
                )
                PbrToggleChip(
                    label = "SOPRANO CRISTAL",
                    selected = false,
                    onClick = {
                        onApplyDspPreset(
                            "Soprano Cristal",
                            dsp.copy(pitchShiftSemitones = 2.5f, formantShiftSemitones = 2.0f, eqLowDb = -2.0f, eqHighMidDb = 3.5f, eqHighDb = 4.2f, reverbSpace = ReverbSpace.PLACA, reverbMix = 0.24f)
                        )
                    },
                    testTagName = "preset_soprano"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3A. Canvas 3D Interactivo del Ecualizador con ondas reactivas al sonido
            Interactive3DEqualizerCanvas(
                dsp = dsp,
                telemetry = state.telemetry,
                isLiveActive = isLiveActive,
                onUpdateEqBand = { bandIdx, newDb ->
                    onUpdateDsp {
                        when (bandIdx) {
                            0 -> it.copy(eqLowDb = newDb)
                            1 -> it.copy(eqLowMidDb = newDb)
                            2 -> it.copy(eqHighMidDb = newDb)
                            else -> it.copy(eqHighDb = newDb)
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            PbrHydraulicSlider(
                label = "EQ Graves (115 Hz)",
                value = dsp.eqLowDb,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(eqLowDb = v) } },
                testTagName = "slider_eq_low"
            )
            PbrHydraulicSlider(
                label = "EQ Medios-Graves (450 Hz)",
                value = dsp.eqLowMidDb,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(eqLowMidDb = v) } },
                testTagName = "slider_eq_lowmid"
            )
            PbrHydraulicSlider(
                label = "EQ Presencia (2.8 kHz)",
                value = dsp.eqHighMidDb,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(eqHighMidDb = v) } },
                accentColor = CyanTelemetry,
                testTagName = "slider_eq_highmid"
            )
            PbrHydraulicSlider(
                label = "EQ Aire & Brillo (8.2 kHz)",
                value = dsp.eqHighDb,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(eqHighDb = v) } },
                accentColor = CyanTelemetry,
                testTagName = "slider_eq_high"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3B. Gráfica en Tiempo Real de Tono (Pitch) y Formantes + Barras PBR
            PitchFormantShiftGraphCanvas(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(8.dp))

            PbrHydraulicSlider(
                label = "Cambio de Tono (Pitch en Vivo)",
                value = dsp.pitchShiftSemitones,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f st", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(pitchShiftSemitones = v) } },
                hint = "Sube o baja la afinación real sin acelerar la voz",
                accentColor = CyanTelemetry,
                testTagName = "slider_pitch_shift"
            )
            PbrHydraulicSlider(
                label = "Esculpido de Formantes (Timbre)",
                value = dsp.formantShiftSemitones,
                valueRange = -12f..12f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f st", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(formantShiftSemitones = v) } },
                hint = "Transforma el carácter vocal (grave cinematográfico ↔ ligero cristalino)",
                testTagName = "slider_formant_shift"
            )
            PbrHydraulicSlider(
                label = "Preamplificador de Entrada",
                value = dsp.preampGainDb,
                valueRange = -12f..18f,
                defaultValue = 0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(preampGainDb = v) } },
                testTagName = "slider_preamp"
            )
            PbrHydraulicSlider(
                label = "Compuerta de Ruido (Noise Gate)",
                value = dsp.noiseGateDb,
                valueRange = -80f..-18f,
                defaultValue = -58f,
                valueFormatter = { "${it.toInt()} dB" },
                onValueChange = { v -> onUpdateDsp { it.copy(noiseGateDb = v) } },
                testTagName = "slider_noise_gate"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3C. Gráfica de Dinámica (Compresor FET + Opto + De-Esser + True-Peak)
            DynamicsTransferGraphCanvas(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(8.dp))

            PbrHydraulicSlider(
                label = "HPF 80 Hz & De-Plosive",
                value = dsp.hpfDePlosivePct,
                valueRange = 0f..100f,
                defaultValue = 55f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(hpfDePlosivePct = v) } },
                hint = "Elimina golpes de aire en consonantes P/B y retumbe grave",
                testTagName = "slider_hpf_deplosive"
            )
            PbrHydraulicSlider(
                label = "Compresor Dual FET + Óptico LA-2A",
                value = dsp.fetOptoAmountPct,
                valueRange = 0f..100f,
                defaultValue = 48f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(fetOptoAmountPct = v) } },
                accentColor = LedEmerald,
                testTagName = "slider_fet_opto"
            )
            PbrHydraulicSlider(
                label = "De-Esser Split-Band (5.5–8.5 kHz)",
                value = dsp.deEsserPct,
                valueRange = 0f..100f,
                defaultValue = 42f,
                valueFormatter = { "${it.toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(deEsserPct = v) } },
                hint = "Suaviza sibilancias 'S' agresivas automáticamente",
                testTagName = "slider_deesser"
            )
            PbrHydraulicSlider(
                label = "Ganancia de Salida (Makeup)",
                value = dsp.compMakeupDb,
                valueRange = -6f..14f,
                defaultValue = 2.0f,
                valueFormatter = { String.format("%+.1f dB", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(compMakeupDb = v) } },
                testTagName = "slider_makeup"
            )
            PbrHydraulicSlider(
                label = "Techo Limitador True-Peak 4×",
                value = dsp.truePeakCeilingDb,
                valueRange = -4.0f..-0.1f,
                defaultValue = -1.0f,
                valueFormatter = { String.format("%.1f dBTP", it) },
                onValueChange = { v -> onUpdateDsp { it.copy(truePeakCeilingDb = v) } },
                accentColor = LedEmerald,
                testTagName = "slider_true_peak"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3D. Gráficas de Saturación Valvular y Espacio Acústico (Reverb IR)
            TubeAndReverbLiveGraphs(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReverbSpace.entries.forEach { space ->
                    PbrToggleChip(
                        label = space.label.uppercase(),
                        selected = dsp.reverbSpace == space,
                        onClick = { onUpdateDsp { it.copy(reverbSpace = space) } },
                        testTagName = "reverb_space_${space.name.lowercase()}"
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            PbrHydraulicSlider(
                label = "Calidez Valvular Armónica (Tube tanh)",
                value = dsp.tubeWarmth,
                valueRange = 0f..1f,
                defaultValue = 0.16f,
                valueFormatter = { "${(it * 100).toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(tubeWarmth = v) } },
                testTagName = "slider_tube_warmth"
            )
            PbrHydraulicSlider(
                label = "Mezcla de Reverberación Espacial",
                value = dsp.reverbMix,
                valueRange = 0f..0.75f,
                defaultValue = 0.14f,
                valueFormatter = { "${(it * 100).toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(reverbMix = v) } },
                accentColor = CyanTelemetry,
                testTagName = "slider_reverb_mix"
            )
            PbrHydraulicSlider(
                label = "Cola de Decaimiento (RT60 Decay)",
                value = dsp.reverbDecay,
                valueRange = 0.10f..0.95f,
                defaultValue = 0.52f,
                valueFormatter = { "${(it * 100).toInt()}%" },
                onValueChange = { v -> onUpdateDsp { it.copy(reverbDecay = v) } },
                accentColor = CyanTelemetry,
                testTagName = "slider_reverb_decay"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3E. Instrumentación en Tiempo Real: VU Analógico, Afinador, Osciloscopio y Espectrograma F1–F4
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnalogVuMeter(
                    rmsDb = state.telemetry.rmsDb,
                    peakDb = state.telemetry.peakDb,
                    label = "VU MASTER",
                    modifier = Modifier.weight(1f)
                )
                KeyTunerPanel(
                    keyDetection = state.telemetry.keyDetection,
                    noteLabel = state.telemetry.pitchNoteLabel,
                    cents = state.telemetry.pitchCents,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            WaveformAndSpectrumScope(
                waveform = state.telemetry.waveformPreview,
                spectrumBands = state.telemetry.spectrumBands,
                detectedF0Hz = state.telemetry.detectedF0Hz
            )
            Spacer(modifier = Modifier.height(10.dp))
            SpectrogramCanvas(
                columns = state.telemetry.spectrogramCols,
                formantsHz = state.telemetry.formantsLiveHz
            )
        }

        // =====================================================================
        // PANEL 4: RACK MICRÓFONO EN VIVO (FULL-DUPLEX) & EXPORTAR WAV / HTML / APK
        // =====================================================================
        OrnateGoldModuleCard(
            title = "Rack Micrófono en Vivo & Exportar",
            subtitle = "Auto-Tune / Armonizador por micrófono y descarga WAV · HTML · APK",
            badgeText = if (state.liveRackTelemetry.isRunning) "${state.liveRackTelemetry.latencyMs.toInt()} ms" else "OPCIONAL",
            badgeActive = state.liveRackTelemetry.isRunning,
            stepNumber = "04",
            icon = Icons.Default.Tune,
            collapsible = true,
            expanded = openRackExportPanel,
            onToggleExpand = { openRackExportPanel = !openRackExportPanel }
        ) {
            val rackCfg = state.liveRackConfig
            val rackTel = state.liveRackTelemetry

            Text(
                text = "Usa audífonos al activar el Rack Full-Duplex para evitar acople del altavoz.",
                style = MaterialTheme.typography.bodySmall,
                color = PewterText
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = if (rackTel.isRunning) "■ APAGAR RACK VIVO" else "⚡ ENCENDER RACK VIVO",
                    onClick = onToggleLiveRack,
                    isDanger = rackTel.isRunning,
                    testTagName = "toggle_live_rack_button",
                    modifier = Modifier.weight(1.2f)
                )
                PbrToggleChip(
                    label = if (rackCfg.autoTuneToKey) "AUTO-TUNE: ON" else "AUTO-TUNE: OFF",
                    selected = rackCfg.autoTuneToKey,
                    onClick = { onUpdateLiveRackConfig { it.copy(autoTuneToKey = !it.autoTuneToKey) } },
                    testTagName = "rack_autotune_chip",
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            PbrToggleChip(
                label = if (rackCfg.harmonyEnabled) "ARMONIZADOR EN VIVO: ON" else "ARMONIZADOR EN VIVO: OFF",
                selected = rackCfg.harmonyEnabled,
                onClick = { onUpdateLiveRackConfig { it.copy(harmonyEnabled = !it.harmonyEnabled) } },
                testTagName = "rack_harmony_chip"
            )

            Spacer(modifier = Modifier.height(6.dp))
            PbrHydraulicSlider(
                label = "Intervalo Armonizador en Vivo",
                value = rackCfg.harmonyIntervalSt.toFloat(),
                valueRange = -12f..12f,
                defaultValue = 4f,
                valueFormatter = { "${if (it >= 0) "+" else ""}${it.toInt()} st" },
                onValueChange = { v -> onUpdateLiveRackConfig { it.copy(harmonyIntervalSt = v.toInt()) } },
                testTagName = "slider_rack_interval"
            )
            PbrHydraulicSlider(
                label = "Mezcla de Armonía",
                value = rackCfg.harmonyMix,
                valueRange = 0f..1f,
                defaultValue = 0.42f,
                valueFormatter = { "${(it * 100).toInt()}%" },
                onValueChange = { v -> onUpdateLiveRackConfig { it.copy(harmonyMix = v) } },
                accentColor = CyanTelemetry,
                testTagName = "slider_rack_harmony_mix"
            )
            PbrHydraulicSlider(
                label = "Volumen de Monitor",
                value = rackCfg.monitorGain,
                valueRange = 0.1f..1.5f,
                defaultValue = 0.85f,
                valueFormatter = { "${(it * 100).toInt()}%" },
                onValueChange = { v -> onUpdateLiveRackConfig { it.copy(monitorGain = v) } },
                testTagName = "slider_rack_monitor_gain"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = "💾 EXPORTAR WAV 48k",
                    onClick = onExportWav,
                    testTagName = "export_edited_wav_button",
                    enabled = state.hasAudio,
                    modifier = Modifier.weight(1f)
                )
                CarbonOutlinedButton(
                    text = "🌐 GUARDAR HTML",
                    onClick = onExportStandaloneHtml,
                    testTagName = "export_standalone_html_button",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            CarbonOutlinedButton(
                text = "📦 COMPARTIR / DESCARGAR APK INSTALADO",
                onClick = onShareApk,
                testTagName = "share_apk_button",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PbrToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(PbrGoldSpecular, PbrGoldMid))
                } else {
                    Brush.verticalGradient(listOf(PbrObsidianTop, PbrObsidianDeep))
                }
            )
            .border(
                1.dp,
                if (selected) PbrGoldSpecular else PbrGoldShadow,
                shape
            )
            .clickable(onClick = onClick)
            .testTag(testTagName)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (selected) CarbonVoid else GoldChampagne,
            maxLines = 1
        )
    }
}

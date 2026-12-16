package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BiomechDna
import com.example.model.LiveRackConfig
import com.example.ui.components.AnalogVuMeter
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.HolographicCapsule3D
import com.example.ui.components.KeyTunerPanel
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.TelemetryChip
import com.example.ui.components.VocalAnatomyMonitor
import com.example.ui.components.WaveformAndSpectrumScope
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.viewmodel.StudioUiState

@Composable
fun CaptureTab(
    state: StudioUiState,
    onToggleRecord: () -> Unit,
    onImportAudio: () -> Unit,
    onPlayRaw: () -> Unit,
    onPlayEdited: () -> Unit,
    onStopPlayback: () -> Unit,
    onToggleLiveRack: () -> Unit,
    onUpdateLiveRack: ((LiveRackConfig) -> LiveRackConfig) -> Unit,
    onUpdateBiomech: ((BiomechDna) -> BiomechDna) -> Unit,
    onExportWav: () -> Unit,
    onExportStandaloneHtml: () -> Unit,
    onExportRealApk: () -> Unit
) {
    val dna = state.biomechDna
    val rack = state.liveRackConfig
    val rackTel = state.liveRackTelemetry

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Placa Hero en Fibra de Carbono y Filigrana Oro 24k
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    1.5.dp,
                    Brush.linearGradient(listOf(Gold24k, GoldHighlight, Gold24k)),
                    RoundedCornerShape(14.dp)
                )
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_chassis_1797448942109),
                contentDescription = "Placa frontal en fibra de carbono y oro de AurumVox Studio",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x8807080B), Color(0xCC07080B))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "AURUMVOX STUDIO V50.3",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 20.sp),
                    color = GoldHighlight
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "FIBRA DE CARBONO & ORO · LF + PSOLA + CORO MULTI-MODELO · 48 KHZ",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldChampagne
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "FUENTE ACTIVA: ${state.audioSourceName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = IvoryText,
                    maxLines = 1
                )
            }
        }

        // Módulo 1: Cápsula Holográfica 3D + Vúmetro Analógico + Osciloscopio + Afinador Chroma
        val isSignalLive = state.isRecording || state.isPlaying || rackTel.isRunning
        OrnateGoldModuleCard(
            title = "Cápsula 3D & Telemetría Acústica en Vivo",
            subtitle = "Señal PCM 48 kHz real · Detector de tonalidad Krumhansl-Schmuckler",
            badgeText = when {
                state.isRecording -> "REC LIVE"
                rackTel.isRunning -> "RACK LIVE"
                state.isPlaying -> "PLAY LIVE"
                else -> "48 KHZ"
            },
            badgeActive = isSignalLive
        ) {
            HolographicCapsule3D(
                telemetry = state.telemetry,
                isActive = isSignalLive
            )
            Spacer(modifier = Modifier.height(10.dp))
            AnalogVuMeter(
                rmsDb = state.telemetry.rmsDb,
                peakDb = state.telemetry.peakDb,
                label = if (state.isRecording) "MIC IN · VU ANALÓGICO" else "MASTER BUS · VU ANALÓGICO"
            )
            Spacer(modifier = Modifier.height(10.dp))
            WaveformAndSpectrumScope(
                waveform = state.telemetry.waveformPreview,
                spectrumBands = state.telemetry.spectrumBands,
                detectedF0Hz = state.telemetry.detectedF0Hz
            )
            Spacer(modifier = Modifier.height(10.dp))
            KeyTunerPanel(
                keyDetection = state.telemetry.keyDetection,
                noteLabel = state.telemetry.pitchNoteLabel,
                cents = state.telemetry.pitchCents
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = "DURACIÓN",
                    value = "${String.format("%.2f", state.telemetry.durationSec)} s",
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "MUESTRAS",
                    value = "${state.telemetry.sampleCount}",
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "REGLA #37",
                    value = if (state.telemetry.nanSanitizedCount == 0) "0 NaN OK" else "${state.telemetry.nanSanitizedCount} SAN.",
                    accent = LedEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Módulo 2: Ingesta de Voz (Micrófono en Vivo 48 kHz + Subida de Archivo Audio)
        OrnateGoldModuleCard(
            title = "1 · CAPTURA E INGESTA VOCAL",
            subtitle = "TU VOZ GRABADA/EDITADA PREDOMINA AL HABLAR, LEER Y CANTAR",
            badgeText = if (state.hasAudio) "LISTO" else "VACÍO",
            badgeActive = state.hasAudio
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoldPrimaryButton(
                    text = if (state.isRecording) "DETENER GRABACIÓN" else "GRABAR EN VIVO",
                    onClick = onToggleRecord,
                    testTagName = "record_live_button",
                    isDanger = state.isRecording,
                    modifier = Modifier.weight(1f)
                )
                CarbonOutlinedButton(
                    text = "SUBIR AUDIO",
                    onClick = onImportAudio,
                    testTagName = "import_audio_button",
                    enabled = !state.isRecording && !state.isBusy,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarbonOutlinedButton(
                    text = "ORIGINAL",
                    onClick = onPlayRaw,
                    testTagName = "play_raw_button",
                    enabled = state.hasAudio && !state.isRecording,
                    modifier = Modifier.weight(1f)
                )
                GoldPrimaryButton(
                    text = "VOZ EDITADA",
                    onClick = onPlayEdited,
                    testTagName = "play_edited_button",
                    enabled = state.hasAudio && !state.isRecording,
                    modifier = Modifier.weight(1f)
                )
                if (state.isPlaying) {
                    CarbonOutlinedButton(
                        text = "PARAR",
                        onClick = onStopPlayback,
                        testTagName = "stop_playback_button",
                        modifier = Modifier.width(86.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CarbonOutlinedButton(
                    text = "EXPORTAR WAV 48K",
                    onClick = onExportWav,
                    testTagName = "export_wav_button",
                    enabled = state.hasAudio,
                    modifier = Modifier.weight(1f)
                )
                CarbonOutlinedButton(
                    text = "EXPORTAR HTML",
                    onClick = onExportStandaloneHtml,
                    testTagName = "export_html_button",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            GoldPrimaryButton(
                text = "DESCARGAR APK REAL (v${com.example.BuildConfig.VERSION_NAME})",
                onClick = onExportRealApk,
                testTagName = "export_real_apk_button",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "DESCARGAR APK REAL exporta bit a bit el paquete Android (.apk) instalado con verificación SHA-256. EXPORTAR HTML guarda la versión web autónoma 100% offline.",
                style = MaterialTheme.typography.bodySmall,
                color = PewterText
            )
        }

        // Módulo 2B: RACK VOCAL DE HARDWARE EN VIVO (BAJA LATENCIA FULL-DUPLEX 48 KHZ)
        OrnateGoldModuleCard(
            title = "RACK VOCAL EN VIVO · BAJA LATENCIA",
            subtitle = "PROCESADOR DE HARDWARE EN TIEMPO REAL · AUTO-TUNE + ARMONIZADOR ESTÉREO (USA AUDÍFONOS)",
            badgeText = if (rackTel.isRunning) "${String.format("%.1f", rackTel.latencyMs)} ms" else "EN ESPERA",
            badgeActive = rackTel.isRunning
        ) {
            GoldPrimaryButton(
                text = if (rackTel.isRunning) "DETENER MONITOR EN VIVO" else "ACTIVAR RACK VOCAL EN VIVO (FULL-DUPLEX)",
                onClick = onToggleLiveRack,
                testTagName = "toggle_live_rack_button",
                isDanger = rackTel.isRunning,
                enabled = !state.isRecording,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = "LATENCIA",
                    value = if (rackTel.isRunning) "${String.format("%.1f", rackTel.latencyMs)} ms" else "--",
                    accent = CyanTelemetry,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "NOTA VIVO",
                    value = rackTel.correctedNoteLabel,
                    accent = GoldHighlight,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "CUADROS",
                    value = "${rackTel.framesProcessed}",
                    accent = LedEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-Tune en vivo a la escala (${state.telemetry.keyDetection.label})",
                    style = MaterialTheme.typography.labelSmall,
                    color = IvoryText,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = rack.autoTuneToKey,
                    onCheckedChange = { v -> onUpdateLiveRack { it.copy(autoTuneToKey = v) } },
                    modifier = Modifier.testTag("live_rack_autotune_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = Gold24k)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Armonizador Estéreo en Vivo (2ª Voz Instantánea)",
                    style = MaterialTheme.typography.labelSmall,
                    color = IvoryText,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = rack.harmonyEnabled,
                    onCheckedChange = { v -> onUpdateLiveRack { it.copy(harmonyEnabled = v) } },
                    modifier = Modifier.testTag("live_rack_harmony_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = CyanTelemetry)
                )
            }
            if (rack.harmonyEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        3 to "+3ª m",
                        4 to "+3ª M",
                        7 to "+5ª J",
                        -5 to "-4ª J",
                        12 to "+8ª",
                        -12 to "-8ª"
                    ).forEach { (st, lbl) ->
                        FilterChip(
                            selected = rack.harmonyIntervalSt == st,
                            onClick = { onUpdateLiveRack { it.copy(harmonyIntervalSt = st) } },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CarbonVoid,
                                selectedContainerColor = CyanTelemetry,
                                labelColor = GoldChampagne,
                                selectedLabelColor = CarbonVoid
                            )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "MONITOR",
                    value = rack.monitorGain,
                    valueRange = 0.2f..1.3f,
                    defaultValue = 0.85f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdateLiveRack { it.copy(monitorGain = v) } },
                    testTagName = "knob_live_monitor",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "MIX ARMONÍA",
                    value = rack.harmonyMix,
                    valueRange = 0f..0.85f,
                    defaultValue = 0.42f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdateLiveRack { it.copy(harmonyMix = v) } },
                    testTagName = "knob_live_harmony_mix",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Módulo 3: Monitor Anatómico 3D de Alta Definición + Resonadores Físicos (LF Glotal & Tracto)
        OrnateGoldModuleCard(
            title = "Anatomía Vocal 3D Reactiva & Resonadores",
            subtitle = "Reacciona al sonido en vivo · Moldea Pecho, Máscara, Cabeza, Squillo 3 kHz y Registro",
            badgeText = if (isSignalLive) "LIVE · Rd ${String.format("%.2f", dna.rd)}" else "Rd ${String.format("%.2f", dna.rd)}",
            badgeActive = isSignalLive
        ) {
            VocalAnatomyMonitor(dna = dna, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "PECHO",
                    value = dna.chestPct,
                    valueRange = 0f..100f,
                    defaultValue = 62f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(chestPct = v) } },
                    testTagName = "knob_dna_chest",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "MÁSCARA",
                    value = dna.maskPct,
                    valueRange = 0f..100f,
                    defaultValue = 52f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(maskPct = v) } },
                    testTagName = "knob_dna_mask",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "CABEZA",
                    value = dna.headPct,
                    valueRange = 0f..100f,
                    defaultValue = 58f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(headPct = v) } },
                    testTagName = "knob_dna_head",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "SQUILLO 3K",
                    value = dna.squilloPct,
                    valueRange = 0f..100f,
                    defaultValue = 54f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(squilloPct = v) } },
                    testTagName = "knob_dna_squillo",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "TRACTO",
                    value = dna.tractLengthCm,
                    valueRange = 13.5f..19.5f,
                    defaultValue = 17.0f,
                    valueFormatter = { "${String.format("%.1f", it)} cm" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(tractLengthCm = v) } },
                    testTagName = "knob_dna_tract",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "M1 ↔ M2",
                    value = dna.registerPct,
                    valueRange = 0f..100f,
                    defaultValue = 32f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v ->
                        val autoRd = (0.62f + (v / 100f) * 1.15f).coerceIn(0.45f, 1.95f)
                        onUpdateBiomech { it.copy(registerPct = v, rd = autoRd) }
                    },
                    testTagName = "knob_dna_register",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "APOYO Ps",
                    value = dna.supportPs,
                    valueRange = 20f..100f,
                    defaultValue = 74f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateBiomech { it.copy(supportPs = v) } },
                    testTagName = "knob_dna_ps",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "GLOTIS Rd",
                    value = dna.rd,
                    valueRange = 0.45f..1.95f,
                    defaultValue = 0.92f,
                    valueFormatter = { String.format("%.2f", it) },
                    onValueChange = { v -> onUpdateBiomech { it.copy(rd = v) } },
                    testTagName = "knob_dna_rd",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

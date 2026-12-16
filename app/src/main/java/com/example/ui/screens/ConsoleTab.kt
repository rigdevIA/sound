package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ReverbSpace
import com.example.model.VoiceDspSettings
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.DynamicsTransferGraphCanvas
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.Interactive3DEqualizerCanvas
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.PitchFormantShiftGraphCanvas
import com.example.ui.components.SpectrogramCanvas
import com.example.ui.components.StudioPrecisionFader
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.TelemetryChip
import com.example.ui.components.TubeAndReverbLiveGraphs
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.ui.theme.VuAmberGlow
import com.example.viewmodel.StudioUiState

@Composable
fun ConsoleTab(
    state: StudioUiState,
    onUpdateDsp: ((VoiceDspSettings) -> VoiceDspSettings) -> Unit,
    onApplyPreset: (String, VoiceDspSettings) -> Unit,
    onPlayEdited: () -> Unit,
    onPlayRaw: () -> Unit,
    onStopPlayback: () -> Unit
) {
    val dsp = state.dspSettings
    val isLiveAudio = state.isPlaying || state.isRecording || state.liveRackTelemetry.isRunning

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Módulo 1: Consola + Medidores Broadcast BS.1770-4 + Presets + A/B
        OrnateGoldModuleCard(
            title = "Consola Maestra · Channel Strip 6 Etapas",
            subtitle = "Gate · HPF · EQ 3D · FET+Opto · De-Esser · Espacio · True-Peak -1 dBTP",
            badgeText = if (dsp.bypass) "BYPASS" else "${state.lastDspMs} ms",
            badgeActive = !dsp.bypass && (state.hasAudio || isLiveAudio)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (dsp.bypass) "Procesamiento DSP en Bypass" else "Cadena DSP Soberana Activa",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dsp.bypass) PewterText else GoldHighlight
                )
                Switch(
                    checked = !dsp.bypass,
                    onCheckedChange = { active -> onUpdateDsp { it.copy(bypass = !active) } },
                    modifier = Modifier.testTag("dsp_bypass_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CarbonVoid,
                        checkedTrackColor = Gold24k,
                        uncheckedThumbColor = PewterText,
                        uncheckedTrackColor = CarbonVoid
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = "LUFS INT",
                    value = if (state.telemetry.lufsIntegrated > -69f) String.format("%.1f", state.telemetry.lufsIntegrated) else "--",
                    accent = GoldHighlight,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "TRUE PEAK",
                    value = if (state.telemetry.truePeakDbtp > -69f) String.format("%.1f dBTP", state.telemetry.truePeakDbtp) else "--",
                    accent = if (state.telemetry.truePeakDbtp > -0.8f) LedCrimson else LedEmerald,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "RANGO DIN.",
                    value = String.format("%.1f dB", state.telemetry.dynamicRangeDb),
                    accent = CyanTelemetry,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val presets = listOf(
                "Plano" to VoiceDspSettings(),
                "Radio Oro" to VoiceDspSettings(
                    preampGainDb = 2.5f, eqLowDb = 3.5f, eqLowMidDb = -2.0f, eqHighMidDb = 2.8f,
                    eqHighDb = 3.2f, compThresholdDb = -22f, compRatio = 4.5f, compMakeupDb = 4.0f,
                    fetOptoAmountPct = 68f, deEsserPct = 55f, tubeWarmth = 0.36f,
                    reverbMix = 0.08f, reverbSpace = ReverbSpace.SECO
                ),
                "Canto Ópera" to VoiceDspSettings(
                    preampGainDb = 1.5f, eqLowDb = 1.5f, eqHighMidDb = 3.5f, eqHighDb = 4.0f,
                    compThresholdDb = -20f, compRatio = 3.2f, compMakeupDb = 3.0f,
                    fetOptoAmountPct = 52f, deEsserPct = 42f, tubeWarmth = 0.25f,
                    reverbMix = 0.34f, reverbDecay = 0.78f, reverbSpace = ReverbSpace.CATEDRAL
                ),
                "Barítono" to VoiceDspSettings(
                    pitchShiftSemitones = -3.0f, formantShiftSemitones = -2.5f,
                    eqLowDb = 4.0f, eqHighMidDb = 1.5f, tubeWarmth = 0.42f,
                    reverbMix = 0.16f, reverbSpace = ReverbSpace.ESTUDIO
                ),
                "Soprano Cristal" to VoiceDspSettings(
                    pitchShiftSemitones = 3.5f, formantShiftSemitones = 2.2f,
                    eqLowDb = -1.5f, eqHighMidDb = 2.5f, eqHighDb = 4.5f,
                    reverbMix = 0.26f, reverbSpace = ReverbSpace.PLACA
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (name, cfg) ->
                    FilterChip(
                        selected = false,
                        onClick = { onApplyPreset(name, cfg) },
                        label = { Text(text = name, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            labelColor = GoldChampagne
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = GoldDeepBronze
                        ),
                        modifier = Modifier.testTag("preset_${name.lowercase().replace(" ", "_")}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = if (state.isPlaying) "PARAR AUDIO" else "ESCUCHAR EDITADA",
                    onClick = { if (state.isPlaying) onStopPlayback() else onPlayEdited() },
                    testTagName = "console_audition_button",
                    enabled = state.hasAudio,
                    modifier = Modifier.weight(1.3f)
                )
                CarbonOutlinedButton(
                    text = "A/B RAW",
                    onClick = onPlayRaw,
                    testTagName = "console_ab_raw_button",
                    enabled = state.hasAudio,
                    modifier = Modifier.weight(0.7f)
                )
            }
        }

        // Módulo 2: ECUALIZADOR 3D INTERACTIVO + FADERS DE PRECISIÓN
        OrnateGoldModuleCard(
            title = "Ecualizador 3D & Ondas de Frecuencia en Vivo",
            subtitle = "Malla 3D reactiva a F0, formantes y espectro real · Arrastra nodos o faders",
            badgeText = if (isLiveAudio) "LIVE 3D" else "4 BANDAS",
            badgeActive = isLiveAudio
        ) {
            Interactive3DEqualizerCanvas(
                dsp = dsp,
                telemetry = state.telemetry,
                isLiveActive = isLiveAudio,
                onUpdateEqBand = { bandIdx, newDb ->
                    onUpdateDsp { cur ->
                        when (bandIdx) {
                            0 -> cur.copy(eqLowDb = newDb)
                            1 -> cur.copy(eqLowMidDb = newDb)
                            2 -> cur.copy(eqHighMidDb = newDb)
                            else -> cur.copy(eqHighDb = newDb)
                        }
                    }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioPrecisionFader(
                    label = "CUERPO",
                    freqTag = "110 Hz",
                    valueDb = dsp.eqLowDb,
                    onValueChange = { v -> onUpdateDsp { it.copy(eqLowDb = v) } },
                    testTagName = "fader_eq_low",
                    modifier = Modifier.weight(1f)
                )
                StudioPrecisionFader(
                    label = "MED-B",
                    freqTag = "450 Hz",
                    valueDb = dsp.eqLowMidDb,
                    onValueChange = { v -> onUpdateDsp { it.copy(eqLowMidDb = v) } },
                    testTagName = "fader_eq_lowmid",
                    modifier = Modifier.weight(1f)
                )
                StudioPrecisionFader(
                    label = "PRESENCIA",
                    freqTag = "2.6 kHz",
                    valueDb = dsp.eqHighMidDb,
                    onValueChange = { v -> onUpdateDsp { it.copy(eqHighMidDb = v) } },
                    testTagName = "fader_eq_highmid",
                    modifier = Modifier.weight(1f)
                )
                StudioPrecisionFader(
                    label = "AIRE",
                    freqTag = "8.0 kHz",
                    valueDb = dsp.eqHighDb,
                    onValueChange = { v -> onUpdateDsp { it.copy(eqHighDb = v) } },
                    testTagName = "fader_eq_high",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Módulo 3: Preamp + Gate + Pitch WSOLA + Formantes con Gráfica en Tiempo Real
        OrnateGoldModuleCard(
            title = "Afinación WSOLA · Formantes · Preamp & Gate",
            subtitle = "Gráfica en vivo de desplazamiento espectral sin alterar la duración"
        ) {
            PitchFormantShiftGraphCanvas(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "PREAMP",
                    value = dsp.preampGainDb,
                    valueRange = -18f..18f,
                    defaultValue = 0f,
                    valueFormatter = { String.format("%+.1f dB", it) },
                    onValueChange = { v -> onUpdateDsp { it.copy(preampGainDb = v) } },
                    testTagName = "knob_preamp",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "GATE",
                    value = dsp.noiseGateDb,
                    valueRange = -80f..-18f,
                    defaultValue = -58f,
                    valueFormatter = { "${it.toInt()} dB" },
                    onValueChange = { v -> onUpdateDsp { it.copy(noiseGateDb = v) } },
                    testTagName = "knob_gate",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "PITCH",
                    value = dsp.pitchShiftSemitones,
                    valueRange = -12f..12f,
                    defaultValue = 0f,
                    valueFormatter = { String.format("%+.1f st", it) },
                    onValueChange = { v -> onUpdateDsp { it.copy(pitchShiftSemitones = v) } },
                    testTagName = "knob_pitch",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "FORMANT",
                    value = dsp.formantShiftSemitones,
                    valueRange = -8f..8f,
                    defaultValue = 0f,
                    valueFormatter = { String.format("%+.1f st", it) },
                    onValueChange = { v -> onUpdateDsp { it.copy(formantShiftSemitones = v) } },
                    testTagName = "knob_formant",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Módulo 4: Dinámica, Válvula & Espacios Acústicos con Gráficas en Vivo
        OrnateGoldModuleCard(
            title = "Mastering Dinámico · Válvula · Espacios Acústicos",
            subtitle = "Curva de transferencia en tiempo real + Saturación tanh + Respuesta al Impulso (IR)",
            badgeText = "GR -${String.format("%.1f", state.telemetry.gainReductionDb)} dB",
            badgeActive = state.telemetry.gainReductionDb > 0.5f
        ) {
            DynamicsTransferGraphCanvas(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(10.dp))

            val grFraction = (state.telemetry.gainReductionDb / 18f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(CarbonVoid)
                    .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(5.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(grFraction)
                        .height(10.dp)
                        .background(VuAmberGlow)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "HPF 80HZ",
                    value = dsp.hpfDePlosivePct,
                    valueRange = 0f..100f,
                    defaultValue = 55f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(hpfDePlosivePct = v) } },
                    testTagName = "knob_hpf_deplosive",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "FET+OPTO",
                    value = dsp.fetOptoAmountPct,
                    valueRange = 0f..100f,
                    defaultValue = 48f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(fetOptoAmountPct = v) } },
                    testTagName = "knob_fet_opto",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "DE-ESSER",
                    value = dsp.deEsserPct,
                    valueRange = 0f..100f,
                    defaultValue = 42f,
                    valueFormatter = { "${it.toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(deEsserPct = v) } },
                    testTagName = "knob_deesser",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "TECHO TP",
                    value = dsp.truePeakCeilingDb,
                    valueRange = -3.0f..-0.2f,
                    defaultValue = -1.0f,
                    valueFormatter = { String.format("%.1f", it) },
                    onValueChange = { v -> onUpdateDsp { it.copy(truePeakCeilingDb = v) } },
                    testTagName = "knob_tp_ceiling",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            TubeAndReverbLiveGraphs(dsp = dsp, telemetry = state.telemetry)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StudioRotaryKnob(
                    label = "VÁLVULA",
                    value = dsp.tubeWarmth,
                    valueRange = 0f..1f,
                    defaultValue = 0.16f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(tubeWarmth = v) } },
                    testTagName = "knob_tube_warmth",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "REVERB",
                    value = dsp.reverbMix,
                    valueRange = 0f..0.85f,
                    defaultValue = 0.14f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(reverbMix = v) } },
                    testTagName = "knob_reverb_mix",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "DECAY",
                    value = dsp.reverbDecay,
                    valueRange = 0.2f..0.92f,
                    defaultValue = 0.52f,
                    valueFormatter = { "${(it * 100).toInt()}%" },
                    onValueChange = { v -> onUpdateDsp { it.copy(reverbDecay = v) } },
                    testTagName = "knob_reverb_decay",
                    modifier = Modifier.weight(1f)
                )
                StudioRotaryKnob(
                    label = "MAKEUP",
                    value = dsp.compMakeupDb,
                    valueRange = 0f..18f,
                    defaultValue = 2f,
                    valueFormatter = { "+${String.format("%.1f", it)}" },
                    onValueChange = { v -> onUpdateDsp { it.copy(compMakeupDb = v) } },
                    testTagName = "knob_comp_makeup",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Espacio Acústico (Convolución / Schroeder):",
                style = MaterialTheme.typography.labelMedium,
                color = GoldChampagne
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReverbSpace.entries.forEach { sp ->
                    FilterChip(
                        selected = dsp.reverbSpace == sp,
                        onClick = { onUpdateDsp { it.copy(reverbSpace = sp) } },
                        label = { Text(sp.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        ),
                        modifier = Modifier.testTag("reverb_space_${sp.name.lowercase()}")
                    )
                }
            }
        }

        // Módulo 5: Espectrograma F1..F4 en Tiempo Real (0 - 5.5 kHz)
        OrnateGoldModuleCard(
            title = "Espectrograma Vocal (0 – 5.5 kHz · F1–F4)",
            subtitle = "Mapa térmico de armónicos y guías de formantes vocales"
        ) {
            SpectrogramCanvas(
                columns = state.telemetry.spectrogramCols,
                formantsHz = state.telemetry.formantsLiveHz
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}


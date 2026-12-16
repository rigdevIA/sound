package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EnsembleVoiceSlot
import com.example.model.ModelFormat
import com.example.ui.components.CarbonOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.OrnateGoldModuleCard
import com.example.ui.components.TelemetryChip
import com.example.ui.theme.CarbonPanel
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LedCrimson
import com.example.ui.theme.LedEmerald
import com.example.ui.theme.PewterText
import com.example.ui.theme.VuAmberGlow
import com.example.viewmodel.StudioUiState

@Composable
fun ModelTab(
    state: StudioUiState,
    onImportModel: () -> Unit,
    onImportEnsembleModel: () -> Unit,
    onAddCurrentVoiceToEnsemble: () -> Unit,
    onUpdateEnsembleSlot: (String, (EnsembleVoiceSlot) -> EnsembleVoiceSlot) -> Unit,
    onRemoveEnsembleSlot: (String) -> Unit,
    onCreateBaseModel: (ModelFormat) -> Unit,
    onProfileNameChange: (String) -> Unit,
    onEpochsChange: (Int) -> Unit,
    onTrainModel: () -> Unit,
    onExportGguf: () -> Unit,
    onExportTflite: () -> Unit,
    onExportRigvoz04: () -> Unit,
    onSetAutoWatermark: (Boolean) -> Unit,
    onEmbedWatermark: () -> Unit,
    onVerifyActiveWatermark: () -> Unit,
    onVerifyExternalAudio: () -> Unit
) {
    val model = state.loadedModel
    val profile = state.trainedProfile
    val train = state.trainingProgress

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Módulo 3: Carga y Verificación Real de Modelos GGUF / TFLite / RIGVOZ04
        OrnateGoldModuleCard(
            title = "3 · REDES GGUF v3 / TFLITE / RIGVOZ04",
            subtitle = "INSPECCIÓN BINARIA REAL · GRANOS PSOLA EMBEBIDOS · HABLA Y CANTO",
            badgeText = model?.format?.name ?: "SIN MODELO",
            badgeActive = model != null
        ) {
            GoldPrimaryButton(
                text = "SUBIR MODELO (.GGUF / .TFLITE / .RIGVOZ)",
                onClick = onImportModel,
                testTagName = "import_model_button",
                enabled = !state.isBusy && !train.isTraining,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarbonOutlinedButton(
                    text = "BASE GGUF v3",
                    onClick = { onCreateBaseModel(ModelFormat.GGUF) },
                    testTagName = "create_base_gguf_button",
                    enabled = !train.isTraining,
                    modifier = Modifier.weight(1f)
                )
                CarbonOutlinedButton(
                    text = "BASE TFLITE",
                    onClick = { onCreateBaseModel(ModelFormat.TFLITE) },
                    testTagName = "create_base_tflite_button",
                    enabled = !train.isTraining,
                    modifier = Modifier.weight(1f)
                )
            }

            if (model != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryChip("FORMATO", "${model.format} v${model.version}", modifier = Modifier.weight(1f))
                    TelemetryChip("TAMAÑO", formatByteSize(model.fileSizeBytes), modifier = Modifier.weight(1f))
                    TelemetryChip("TENSORES", "${model.tensorCount}", accent = GoldHighlight, modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CarbonVoid)
                        .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("ARCHIVO: ${model.fileName}", style = MaterialTheme.typography.labelMedium, color = GoldChampagne)
                    Text("ARQUITECTURA: ${model.architecture}", style = MaterialTheme.typography.labelSmall, color = IvoryText)
                    Text("SHA-256: ${model.sha256.take(36)}...", style = MaterialTheme.typography.labelSmall, color = PewterText)
                    if (model.hasEmbeddedVoiceProfile) {
                        Text(
                            text = "✓ VOZ REAL EMBEBIDA (HABLA + CANTO + ADN BIOMECÁNICO)",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedEmerald
                        )
                    }
                    if (model.tensorPreview.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("TENSORES:", style = MaterialTheme.typography.labelSmall, color = Gold24k)
                        model.tensorPreview.take(6).forEach { t ->
                            Text("• $t", style = MaterialTheme.typography.labelSmall, color = PewterText)
                        }
                    }
                }
            }
        }

        // Módulo 4: Entrenamiento Real sobre la Voz Editada + Exportación GGUF / TFLite / RIGVOZ04
        OrnateGoldModuleCard(
            title = "4 · ENTRENAMIENTO CON TU VOZ EDITADA",
            subtitle = "F0 CONFIABLE · 16 GRANOS PSOLA (1024) · W[64x32] · VID[1024] · ADN",
            badgeText = if (profile != null) "${String.format("%.1f", profile.spectralFidelityPct)}%" else "PENDIENTE",
            badgeActive = profile != null
        ) {
            OutlinedTextField(
                value = state.modelProfileName,
                onValueChange = onProfileNameChange,
                label = { Text("Nombre del modelo / voz", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Gold24k,
                    unfocusedBorderColor = GoldDeepBronze,
                    focusedTextColor = IvoryText,
                    unfocusedTextColor = IvoryText,
                    focusedLabelColor = GoldChampagne,
                    unfocusedLabelColor = PewterText,
                    cursorColor = GoldHighlight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_name_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(12, 24, 48).forEach { ep ->
                    FilterChip(
                        selected = state.trainingEpochs == ep,
                        onClick = { onEpochsChange(ep) },
                        label = { Text("$ep ÉPOCAS", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonVoid,
                            selectedContainerColor = Gold24k,
                            labelColor = GoldChampagne,
                            selectedLabelColor = CarbonVoid
                        ),
                        modifier = Modifier.testTag("epochs_$ep")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            GoldPrimaryButton(
                text = if (train.isTraining) "ENTRENANDO ÉPOCA ${train.currentEpoch}/${train.totalEpochs}..." else "ENTRENAR CON VOZ EDITADA",
                onClick = onTrainModel,
                testTagName = "train_model_button",
                enabled = state.hasAudio && !train.isTraining && !state.isRecording,
                modifier = Modifier.fillMaxWidth()
            )

            if (train.isTraining) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (train.currentEpoch.toFloat() / train.totalEpochs.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = GoldHighlight,
                    trackColor = CarbonVoid
                )
            }

            val curve = if (train.lossCurve.isNotEmpty()) train.lossCurve else (profile?.lossHistory ?: emptyList())
            if (curve.size >= 2) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("CONVERGENCIA REAL MSE (ÉPOCA 1 -> ${curve.size})", style = MaterialTheme.typography.labelSmall, color = GoldChampagne)
                Spacer(modifier = Modifier.height(4.dp))
                LossCurveCanvas(lossHistory = curve)
            }

            if (profile != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryChip("F0 MEDIA", "${String.format("%.1f", profile.meanF0Hz)} Hz", modifier = Modifier.weight(1f))
                    TelemetryChip("GRANOS", "${profile.voicedGrains.size}×1024", accent = CyanTelemetry, modifier = Modifier.weight(1f))
                    TelemetryChip("FIDELIDAD", "${String.format("%.1f", profile.spectralFidelityPct)}%", accent = LedEmerald, modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryChip("RESPIRAC.", "${profile.diphoneBank.breathGrains.size} reales", accent = CyanTelemetry, modifier = Modifier.weight(1f))
                    TelemetryChip("FRIC/PLOS", "${profile.diphoneBank.fricativeGrains.size}/${profile.diphoneBank.plosiveGrains.size}", accent = GoldHighlight, modifier = Modifier.weight(1f))
                    TelemetryChip("NATURALIDAD", "${String.format("%.1f", profile.diphoneBank.naturalnessScorePct)}%", accent = LedEmerald, modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                HarmonicsBarChart(harmonics = profile.harmonicAmps)

                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldPrimaryButton(
                        text = ".GGUF v3",
                        onClick = onExportGguf,
                        testTagName = "export_gguf_button",
                        modifier = Modifier.weight(1f)
                    )
                    CarbonOutlinedButton(
                        text = ".TFLITE",
                        onClick = onExportTflite,
                        testTagName = "export_tflite_button",
                        modifier = Modifier.weight(1f)
                    )
                    CarbonOutlinedButton(
                        text = ".RIGVOZ04",
                        onClick = onExportRigvoz04,
                        testTagName = "export_rigvoz_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Módulo 5: MODO CORO / ENSAMBLE MULTI-MODELO (Múltiples pequeñas redes neuronales con voz propia)
        OrnateGoldModuleCard(
            title = "5 · CORO / ENSAMBLE MULTI-MODELO",
            subtitle = "CARGA VARIAS PEQUEÑAS REDES (.GGUF / .TFLITE / .RIGVOZ) · CADA UNA CON SU VOZ PROPIA",
            badgeText = "${state.ensemble.size} VOCES",
            badgeActive = state.ensemble.size >= 2
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = "+ SUBIR RED AL CORO",
                    onClick = onImportEnsembleModel,
                    testTagName = "import_ensemble_model_button",
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1.2f)
                )
                CarbonOutlinedButton(
                    text = "+ VOZ ACTUAL",
                    onClick = onAddCurrentVoiceToEnsemble,
                    testTagName = "add_current_to_ensemble_button",
                    enabled = profile != null,
                    modifier = Modifier.weight(0.9f)
                )
            }

            if (state.ensemble.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Sube 2 o más modelos pequeños entrenados (.gguf, .tflite o .rigvoz) o añade variaciones de tu voz editada para crear un coro estéreo polifónico con timbres independientes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PewterText
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                val intervalOptions = listOf(
                    0 to "Lead",
                    2 to "+3ª",
                    -2 to "-3ª",
                    4 to "+5ª",
                    -7 to "-8ª Bajo",
                    7 to "+8ª Alto"
                )
                state.ensemble.forEachIndexed { idx, slot ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CarbonVoid)
                            .border(0.9.dp, if (slot.solo) GoldHighlight else GoldDeepBronze, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${slot.displayName} [${slot.format.name}]",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = GoldHighlight
                                )
                                Text(
                                    text = "F0 ${slot.profile.meanF0Hz.toInt()} Hz · ${slot.profile.voicedGrains.size} granos · ${slot.roleLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = CyanTelemetry
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(
                                    selected = slot.muted,
                                    onClick = { onUpdateEnsembleSlot(slot.id) { it.copy(muted = !it.muted) } },
                                    label = { Text("M", style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CarbonPanel,
                                        selectedContainerColor = LedCrimson,
                                        labelColor = PewterText,
                                        selectedLabelColor = IvoryText
                                    ),
                                    modifier = Modifier.testTag("ens_mute_$idx")
                                )
                                FilterChip(
                                    selected = slot.solo,
                                    onClick = { onUpdateEnsembleSlot(slot.id) { it.copy(solo = !it.solo) } },
                                    label = { Text("S", style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CarbonPanel,
                                        selectedContainerColor = Gold24k,
                                        labelColor = GoldChampagne,
                                        selectedLabelColor = CarbonVoid
                                    ),
                                    modifier = Modifier.testTag("ens_solo_$idx")
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onRemoveEnsembleSlot(slot.id) },
                                    label = { Text("✕", style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CarbonPanel,
                                        labelColor = LedCrimson
                                    ),
                                    modifier = Modifier.testTag("ens_remove_$idx")
                                )
                            }
                        }

                        // Selector de intervalo diatónico de esta red en el coro
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            intervalOptions.forEach { (deg, lbl) ->
                                FilterChip(
                                    selected = slot.intervalDegrees == deg,
                                    onClick = { onUpdateEnsembleSlot(slot.id) { it.copy(intervalDegrees = deg, roleLabel = lbl) } },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CarbonPanel,
                                        selectedContainerColor = Gold24k,
                                        labelColor = GoldChampagne,
                                        selectedLabelColor = CarbonVoid
                                    )
                                )
                            }
                        }

                        // Controles de Volumen, Paneo Estéreo y Formante individual
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("VOL ${(slot.volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
                                Slider(
                                    value = slot.volume,
                                    onValueChange = { v -> onUpdateEnsembleSlot(slot.id) { it.copy(volume = v) } },
                                    valueRange = 0f..1.3f,
                                    colors = SliderDefaults.colors(thumbColor = GoldHighlight, activeTrackColor = Gold24k)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                val panLbl = when {
                                    slot.pan < -0.08f -> "L ${(-slot.pan * 100).toInt()}"
                                    slot.pan > 0.08f -> "R ${(slot.pan * 100).toInt()}"
                                    else -> "CENTRO"
                                }
                                Text("PAN $panLbl", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
                                Slider(
                                    value = slot.pan,
                                    onValueChange = { v -> onUpdateEnsembleSlot(slot.id) { it.copy(pan = v) } },
                                    valueRange = -1f..1f,
                                    colors = SliderDefaults.colors(thumbColor = CyanTelemetry, activeTrackColor = CyanTelemetry)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("FORM ${String.format("%+.1f", slot.formantOffsetSt)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PewterText)
                                Slider(
                                    value = slot.formantOffsetSt,
                                    onValueChange = { v -> onUpdateEnsembleSlot(slot.id) { it.copy(formantOffsetSt = v) } },
                                    valueRange = -5f..5f,
                                    colors = SliderDefaults.colors(thumbColor = VuAmberGlow, activeTrackColor = VuAmberGlow)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Módulo 6: ESCUDO DE IDENTIDAD VOCAL & FIRMA PSICOACÚSTICA INAUDIBLE (PILAR 5 · ANTI-DEEPFAKE)
        val wm = state.watermarkVerification
        OrnateGoldModuleCard(
            title = "6 · ESCUDO DE IDENTIDAD VOCAL (ANTI-DEEPFAKE)",
            subtitle = "MARCA PSICOACÚSTICA INAUDIBLE DSSS (16.4–19.4 KHZ) + CRC-16 + SHA-256 DEL MODELO",
            badgeText = if (wm.detected) "#${wm.signatureHex}" else if (state.autoWatermarkEnabled) "AUTO-FIRMA ON" else "OFF",
            badgeActive = wm.detected || state.autoWatermarkEnabled
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-firmar todos los WAV exportados",
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldHighlight
                    )
                    Text(
                        text = "Incrusta tu firma criptográfica inaudible ligada al SHA-256 de tu modelo.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PewterText
                    )
                }
                Switch(
                    checked = state.autoWatermarkEnabled,
                    onCheckedChange = onSetAutoWatermark,
                    modifier = Modifier.testTag("toggle_auto_watermark"),
                    colors = SwitchDefaults.colors(checkedThumbColor = CarbonVoid, checkedTrackColor = LedEmerald)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldPrimaryButton(
                    text = "FIRMAR AUDIO ACTIVO",
                    onClick = onEmbedWatermark,
                    testTagName = "embed_watermark_button",
                    enabled = (state.hasAudio || state.hasAgentAudio) && !state.isBusy,
                    modifier = Modifier.weight(1.1f)
                )
                CarbonOutlinedButton(
                    text = "VERIFICAR ACTIVO",
                    onClick = onVerifyActiveWatermark,
                    testTagName = "verify_active_watermark_button",
                    enabled = (state.hasAudio || state.hasAgentAudio) && !state.isBusy,
                    modifier = Modifier.weight(0.9f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            CarbonOutlinedButton(
                text = "AUDITAR ARCHIVO EXTERNO (.WAV / .MP3 / .M4A)",
                onClick = onVerifyExternalAudio,
                testTagName = "verify_external_audio_button",
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            )
            if (wm.checked) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CarbonVoid)
                        .border(1.dp, if (wm.detected) LedEmerald else LedCrimson, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = wm.summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (wm.detected) LedEmerald else LedCrimson
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TelemetryChip("FIRMA ID", wm.signatureHex.ifBlank { "NINGUNA" }, accent = GoldHighlight, modifier = Modifier.weight(1f))
                        TelemetryChip("CONFIANZA", "${String.format("%.1f", wm.confidencePct)}%", accent = if (wm.detected) LedEmerald else LedCrimson, modifier = Modifier.weight(1f))
                        TelemetryChip("SNR DSSS", "${String.format("%.1f", wm.snrDb)} dB", accent = CyanTelemetry, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun LossCurveCanvas(lossHistory: List<Float>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CarbonVoid)
            .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        val maxVal = (lossHistory.maxOrNull() ?: 1f).coerceAtLeast(1e-5f)
        val minVal = (lossHistory.minOrNull() ?: 0f).coerceAtLeast(0f)
        val range = (maxVal - minVal).coerceAtLeast(1e-5f)
        val path = Path()
        lossHistory.forEachIndexed { idx, v ->
            val x = size.width * idx / (lossHistory.size - 1).coerceAtLeast(1)
            val normY = ((v - minVal) / range).coerceIn(0f, 1f)
            val y = size.height * (1f - normY * 0.85f) - size.height * 0.06f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = VuAmberGlow, style = Stroke(width = 2.4.dp.toPx()))
    }
}

@Composable
private fun HarmonicsBarChart(harmonics: FloatArray) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CarbonVoid)
            .border(0.8.dp, GoldDeepBronze, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        if (harmonics.isEmpty()) return@Canvas
        val barW = size.width / harmonics.size
        for (i in harmonics.indices) {
            val h = harmonics[i].coerceIn(0f, 1f) * size.height
            drawRect(
                color = if (i < 8) GoldHighlight else Gold24k,
                topLeft = Offset(i * barW + 1f, size.height - h),
                size = Size((barW - 2f).coerceAtLeast(1f), h)
            )
        }
    }
}

private fun formatByteSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format("%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

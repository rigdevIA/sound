package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ModelFormat
import com.example.model.StudioTab
import com.example.ui.components.carbonFiberWeave
import com.example.ui.screens.AgentTab
import com.example.ui.screens.CaptureTab
import com.example.ui.screens.ConsoleTab
import com.example.ui.screens.ModelTab
import com.example.ui.screens.MusicalTab
import com.example.ui.theme.AurumVoxTheme
import com.example.ui.theme.CarbonChassis
import com.example.ui.theme.CarbonVoid
import com.example.ui.theme.Gold24k
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDeepBronze
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.PewterText
import com.example.viewmodel.AudioExportSource
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            AurumVoxTheme {
                AurumVoxAppRoot()
            }
        }
    }
}

@Composable
private fun AurumVoxAppRoot(viewModel: StudioViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingWavExportSource by remember { mutableStateOf(AudioExportSource.EDITED_VOICE) }
    var pendingMicForLiveRack by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingMicForLiveRack) {
                pendingMicForLiveRack = false
                viewModel.startLiveVoiceRack()
            } else {
                viewModel.startLiveRecording()
            }
        } else {
            pendingMicForLiveRack = false
            scope.launch {
                snackbarHostState.showSnackbar("Permiso de micrófono requerido para grabar o usar el Rack Vocal en Vivo a 48 kHz.")
            }
        }
    }

    val verifyExternalAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.verifyExternalAudioUri(it) } }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importAudioFromUri(it) } }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importModelFromUri(it) } }

    val importEnsembleModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importEnsembleModelFromUri(it) } }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importDocumentFromUri(it) } }

    val importScoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importScoreFromUri(it) } }

    val exportWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri -> uri?.let { viewModel.exportWavToUri(it, pendingWavExportSource) } }

    val exportGgufLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let { viewModel.exportTrainedModelToUri(it, ModelFormat.GGUF) } }

    val exportTfliteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let { viewModel.exportTrainedModelToUri(it, ModelFormat.TFLITE) } }

    val exportRigvozLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let { viewModel.exportTrainedModelToUri(it, ModelFormat.RIGVOZ04) } }

    val exportMusicXmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.recordare.musicxml+xml")
    ) { uri -> uri?.let { viewModel.exportMusicXmlToUri(it) } }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri -> uri?.let { viewModel.exportStandaloneHtmlToUri(it) } }

    val exportApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri -> uri?.let { viewModel.exportInstalledApkToUri(it) } }

    BackHandler(enabled = state.activeTab != StudioTab.CAPTURE) {
        viewModel.selectTab(StudioTab.CAPTURE)
    }

    val handleToggleRecord = {
        if (state.isRecording) {
            viewModel.stopLiveRecording()
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                viewModel.startLiveRecording()
            } else {
                pendingMicForLiveRack = false
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val handleToggleLiveRack = {
        if (state.liveRackTelemetry.isRunning) {
            viewModel.stopLiveVoiceRack()
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                viewModel.startLiveVoiceRack()
            } else {
                pendingMicForLiveRack = true
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .carbonFiberWeave()
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                StudioTelemetryBanner(
                    statusMessage = state.statusMessage,
                    modifier = Modifier.statusBarsPadding()
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = CarbonChassis,
                        contentColor = GoldChampagne,
                        windowInsets = WindowInsets.navigationBars,
                        modifier = Modifier.border(0.8.dp, GoldDeepBronze)
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.titleRes
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.titleRes,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CarbonVoid,
                                    selectedTextColor = GoldHighlight,
                                    indicatorColor = Gold24k,
                                    unselectedIconColor = PewterText,
                                    unselectedTextColor = PewterText
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CarbonChassis,
                        contentColor = GoldChampagne,
                        modifier = Modifier
                            .fillMaxHeight()
                            .border(0.8.dp, GoldDeepBronze)
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.titleRes
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.titleRes,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CarbonVoid,
                                    selectedTextColor = GoldHighlight,
                                    indicatorColor = Gold24k,
                                    unselectedIconColor = PewterText,
                                    unselectedTextColor = PewterText
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 880.dp)
                    ) {
                        when (state.activeTab) {
                            StudioTab.CAPTURE -> CaptureTab(
                                state = state,
                                onToggleRecord = handleToggleRecord,
                                onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                onPlayRaw = viewModel::playRawAudio,
                                onPlayEdited = viewModel::playEditedAudio,
                                onStopPlayback = viewModel::stopPlayback,
                                onToggleLiveRack = handleToggleLiveRack,
                                onUpdateLiveRack = viewModel::updateLiveRackConfig,
                                onUpdateBiomech = viewModel::updateBiomechDna,
                                onExportWav = {
                                    pendingWavExportSource = AudioExportSource.EDITED_VOICE
                                    exportWavLauncher.launch("aurumvox_voz_editada_48k.wav")
                                },
                                onExportStandaloneHtml = {
                                    exportHtmlLauncher.launch("aurumvox_studio_autonomo.html")
                                },
                                onExportRealApk = {
                                    exportApkLauncher.launch("aurumvox_studio_v${BuildConfig.VERSION_NAME}.apk")
                                }
                            )
                            StudioTab.CONSOLE -> ConsoleTab(
                                state = state,
                                onUpdateDsp = viewModel::updateDspSettings,
                                onApplyPreset = viewModel::applyDspPreset,
                                onPlayEdited = viewModel::playEditedAudio,
                                onPlayRaw = viewModel::playRawAudio,
                                onStopPlayback = viewModel::stopPlayback
                            )
                            StudioTab.MODEL -> ModelTab(
                                state = state,
                                onImportModel = { importModelLauncher.launch(arrayOf("*/*")) },
                                onImportEnsembleModel = { importEnsembleModelLauncher.launch(arrayOf("*/*")) },
                                onAddCurrentVoiceToEnsemble = viewModel::addCurrentVoiceToEnsemble,
                                onUpdateEnsembleSlot = viewModel::updateEnsembleSlot,
                                onRemoveEnsembleSlot = viewModel::removeEnsembleSlot,
                                onCreateBaseModel = viewModel::createBaseModel,
                                onProfileNameChange = viewModel::updateProfileName,
                                onEpochsChange = viewModel::updateTrainingEpochs,
                                onTrainModel = viewModel::trainModelWithEditedVoice,
                                onExportGguf = {
                                    val base = state.modelProfileName.ifBlank { "aurumvox_voice" }
                                    exportGgufLauncher.launch("${base}_v3.gguf")
                                },
                                onExportTflite = {
                                    val base = state.modelProfileName.ifBlank { "aurumvox_voice" }
                                    exportTfliteLauncher.launch("${base}_tfl3.tflite")
                                },
                                onExportRigvoz04 = {
                                    val base = state.modelProfileName.ifBlank { "aurumvox_voice" }
                                    exportRigvozLauncher.launch("${base}.rigvoz")
                                },
                                onSetAutoWatermark = viewModel::setAutoWatermark,
                                onEmbedWatermark = viewModel::embedWatermarkIntoActiveAudio,
                                onVerifyActiveWatermark = viewModel::verifyActiveAudioWatermark,
                                onVerifyExternalAudio = { verifyExternalAudioLauncher.launch(arrayOf("audio/*")) }
                            )
                            StudioTab.MUSICAL -> MusicalTab(
                                state = state,
                                onImportScore = { importScoreLauncher.launch(arrayOf("*/*")) },
                                onExportMusicXml = {
                                    val base = state.staffScore.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "partitura" }
                                    exportMusicXmlLauncher.launch("$base.musicxml")
                                },
                                onSelectStaffVoice = viewModel::selectStaffVoice,
                                onSelectStaffNote = viewModel::selectStaffNote,
                                onUpdateSelectedNote = viewModel::updateSelectedStaffNote,
                                onShiftSelectedNoteStep = viewModel::shiftSelectedNoteStep,
                                onDeleteSelectedNote = viewModel::deleteSelectedStaffNote,
                                onSetScoreKeySignature = viewModel::setScoreKeySignature,
                                onSetDynamicAndArticulation = viewModel::setStaffDynamicAndArticulation,
                                onApplyScoreTemplate = viewModel::applyScoreTemplate,
                                onInputPianoMidiNote = viewModel::inputStaffNoteFromPiano,
                                onAddStaffVoice = viewModel::addStaffVoice,
                                onRemoveStaffVoice = viewModel::removeStaffVoice,
                                onSetStaffClef = viewModel::setStaffVoiceClef,
                                onAssignEnsembleToVoice = viewModel::assignEnsembleToStaffVoice,
                                onUpdateStaffMeta = viewModel::updateStaffMeta,
                                onSetPalette = viewModel::setStaffPalette,
                                onTapPlaceStaffNoteOnVoice = { voiceId, step, oct ->
                                    viewModel.addStaffNote(step, oct, voiceId)
                                },
                                onUndoStaffNote = viewModel::removeLastStaffNote,
                                onClearStaffVoice = viewModel::clearStaffVoiceNotes,
                                onSingStaffScore = viewModel::singStaffScore,
                                onSelectCurveLane = viewModel::selectCurveLane,
                                onUpdateMelodyneNote = viewModel::updateMelodyneNote,
                                onSingMelodyne = viewModel::singWithTrainedVoice,
                                onUpdatePartner = viewModel::updatePartnerSettings,
                                onHarmonizePartner = viewModel::harmonizeRecordingPartner,
                                onStopPlayback = viewModel::stopPlayback
                            )
                            StudioTab.AGENT -> AgentTab(
                                state = state,
                                onSelectWorkMode = viewModel::setAgentWorkMode,
                                onSetUseEnsemble = viewModel::setUseEnsembleForSinging,
                                onSelectPreset = viewModel::selectSingingPreset,
                                onLyricsChange = viewModel::updateSingingLyrics,
                                onBpmChange = viewModel::updateSingingBpm,
                                onVibratoChange = viewModel::updateSingingVibrato,
                                onTransposeChange = viewModel::updateSingingTranspose,
                                onPianoVowelChange = viewModel::setPianoVowel,
                                onPianoKeyClick = viewModel::onPianoKeyPressed,
                                onClearMelody = viewModel::clearCustomMelody,
                                onSingClick = viewModel::singWithTrainedVoice,
                                onImportDocument = { importDocumentLauncher.launch(arrayOf("*/*")) },
                                onInsertTag = viewModel::insertExpressiveTag,
                                onSpeechEngineChange = viewModel::setSpeechEngineMode,
                                onSpeechTextChange = viewModel::updateSpeechText,
                                onSpeakingRateChange = viewModel::updateSpeakingRate,
                                onSpeakClick = viewModel::speakTextWithTrainedVoice,
                                onMultiSpeakerScriptChange = viewModel::updateMultiSpeakerScript,
                                onRenderAudiobookClick = viewModel::renderMultiSpeakerAudiobook,
                                onSelectDubLanguage = viewModel::selectDubLanguage,
                                onDubTextChange = viewModel::updateDubText,
                                onSetDubSyncDuration = viewModel::setDubSyncDuration,
                                onRenderDubClick = viewModel::renderMultilingualDub,
                                onStopPlayback = viewModel::stopPlayback,
                                onExportAgentWav = {
                                    pendingWavExportSource = AudioExportSource.AGENT_OUTPUT
                                    val suffix = if (state.agentAudioIsStereo) "estereo_48k" else "48k"
                                    exportWavLauncher.launch("aurumvox_agente_${suffix}.wav")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTelemetryBanner(statusMessage: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CarbonVoid.copy(alpha = 0.94f))
            .border(0.6.dp, GoldDeepBronze)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.labelSmall,
            color = GoldChampagne,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("studio_status_banner")
        )
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.CAPTURE -> if (selected) Icons.Filled.Mic else Icons.Outlined.Mic
    StudioTab.CONSOLE -> if (selected) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq
    StudioTab.MODEL -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    StudioTab.MUSICAL -> if (selected) Icons.Filled.MusicNote else Icons.Outlined.MusicNote
    StudioTab.AGENT -> if (selected) Icons.Filled.RecordVoiceOver else Icons.Outlined.RecordVoiceOver
}

package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AcousticWatermarkEngine
import com.example.audio.AudioIoEngine
import com.example.audio.HybridTtsVocoder
import com.example.audio.LiveVoiceParams
import com.example.audio.VoiceAgentSynthesizer
import com.example.audio.VoiceDspEngine
import com.example.ml.ModelBinaryEngine
import com.example.ml.VoiceProfileTrainer
import com.example.model.AgentWorkMode
import com.example.model.AudioTelemetry
import com.example.model.BiomechDna
import com.example.model.CurveLane
import com.example.model.DubLanguage
import com.example.model.EnsembleVoiceSlot
import com.example.model.LiveRackConfig
import com.example.model.LiveRackTelemetry
import com.example.model.LoadedModelInfo
import com.example.model.MelodyNote
import com.example.model.ModelFormat
import com.example.model.NoteDuration
import com.example.model.ScoreArticulation
import com.example.model.ScoreDynamic
import com.example.model.SingingPreset
import com.example.model.SpeechEngineMode
import com.example.model.StaffClef
import com.example.model.StaffNote
import com.example.model.StaffScore
import com.example.model.StaffVoice
import com.example.model.StudioTab
import com.example.model.TrainedVoiceProfile
import com.example.model.TrainingProgress
import com.example.model.VoiceDspSettings
import com.example.model.WatermarkVerificationResult
import com.example.music.ScoreAndDocEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class AudioExportSource {
    EDITED_VOICE,
    AGENT_OUTPUT
}

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.VOICE_STUDIO,
    val statusMessage: String = "AURUMVOX V50.3 · 48,000 HZ · EDICIÓN EN TIEMPO REAL",
    val isBusy: Boolean = false,
    val isRecording: Boolean = false,
    val isPlaying: Boolean = false,
    val isLiveAuditionPlaying: Boolean = false,
    val liveLoopAudition: Boolean = true,
    val isHdRendering: Boolean = false,
    val isHdSynced: Boolean = true,
    val sourceBaseF0Hz: Float = 148f,
    val playbackSourceLabel: String = "",
    val playbackProgress: Float = 0f,
    val audioSourceName: String = "Sin grabación cargada",
    val hasAudio: Boolean = false,
    val hasAgentAudio: Boolean = false,
    val agentAudioIsStereo: Boolean = false,
    val agentLastEngineLabel: String = "",
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val lastDspMs: Long = 0L,
    val dspSettings: VoiceDspSettings = VoiceDspSettings(),
    val biomechDna: BiomechDna = BiomechDna(),
    // Modelos individuales + Coro / Ensamble Multi-Modelo
    val loadedModel: LoadedModelInfo? = null,
    val trainedProfile: TrainedVoiceProfile? = null,
    val ensemble: List<EnsembleVoiceSlot> = emptyList(),
    val useEnsembleForSinging: Boolean = false,
    val trainingProgress: TrainingProgress = TrainingProgress(),
    val modelProfileName: String = "Voz_Soberana_Aurum",
    val trainingEpochs: Int = 24,
    // Estudio Musical (Melodyne + Compositor de Pentagrama Real + Partner de Canto)
    val selectedCurveLane: CurveLane = CurveLane.PITCH,
    val staffScore: StaffScore = StaffScore(),
    val selectedStaffVoiceId: Int = 1,
    val selectedStaffNoteId: Long? = null,
    val selectedNoteDuration: NoteDuration = NoteDuration.NEGRA,
    val selectedNoteDotted: Boolean = false,
    val selectedNoteRest: Boolean = false,
    val selectedNoteAlter: Int = 0,
    val selectedNoteTie: Boolean = false,
    val selectedNoteLyric: String = "ah",
    val selectedNoteDynamic: ScoreDynamic = ScoreDynamic.MF,
    val selectedNoteArticulation: ScoreArticulation = ScoreArticulation.NONE,
    val partnerInterval2: Int = 2, // +3ª diatónica
    val partnerInterval3: Int = -2, // -3ª diatónica
    val partnerLeadVol: Float = 0.95f,
    val partnerV2Vol: Float = 0.58f,
    val partnerV2Pan: Float = -0.45f,
    val partnerV3Vol: Float = 0.48f,
    val partnerV3Pan: Float = 0.45f,
    // Agente Vocal (Canto/Coro + Lectura de Documentos + Audiolibro Multipersonaje + Doblaje Multilingüe)
    val agentWorkMode: AgentWorkMode = AgentWorkMode.SINGING,
    val agentIsSingingMode: Boolean = true,
    val speechEngineMode: SpeechEngineMode = SpeechEngineMode.USER_DOMINANT_SOVEREIGN,
    val documentName: String = "",
    val speechText: String = "[respira suave] Bienvenido a AurumVox Studio. Mi voz real editada lidera esta lectura y puede cantar con precisión de cuarenta y ocho kilohercios.",
    val speakingRate: Float = 1.0f,
    val selectedPresetId: String = VoiceAgentSynthesizer.SINGING_PRESETS.first().id,
    val singingLyrics: String = VoiceAgentSynthesizer.SINGING_PRESETS.first().defaultLyrics,
    val singingBpm: Int = VoiceAgentSynthesizer.SINGING_PRESETS.first().bpm,
    val singingVibratoBoost: Float = 1.1f,
    val singingTranspose: Int = 0,
    val singingNotes: List<MelodyNote> = VoiceAgentSynthesizer.SINGING_PRESETS.first().notes,
    val pianoVowel: Char = 'a',
    // Pilar 2: Estudio Multipersonaje / Audiolibro (-14 LUFS)
    val multiSpeakerScript: String = "NARRADOR: [respira suave] En el estudio de fibra de carbono y oro, cada red cobra voz propia.\nVOZ_2: [enfasis +2st] Ahora varias voces dialogan en estéreo real sin depender de la nube.\nVOZ_3: [susurro] Y el master final queda certificado a menos catorce LUFS.",
    val multiSpeakerTargetLufs: Float = -14.0f,
    // Pilar 3: Doblaje Multilingüe Conservando Tu Voz Editada
    val dubLanguage: DubLanguage = DubLanguage.EN,
    val dubText: String = DubLanguage.EN.samplePhrase,
    val dubSyncDuration: Boolean = true,
    // Pilar 4: Rack Vocal de Hardware en Vivo (Baja Latencia)
    val liveRackConfig: LiveRackConfig = LiveRackConfig(),
    val liveRackTelemetry: LiveRackTelemetry = LiveRackTelemetry(),
    // Pilar 5: Escudo de Identidad Vocal y Firma Psicoacústica Inaudible (Anti-Deepfake)
    val autoWatermarkEnabled: Boolean = true,
    val lastWatermarkSignature: String = "",
    val watermarkVerification: WatermarkVerificationResult = WatermarkVerificationResult()
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val audioIo = AudioIoEngine()
    private val hybridVocoder = HybridTtsVocoder(application.applicationContext)

    @Volatile private var rawSamples: FloatArray = FloatArray(0)
    @Volatile private var editedSamples: FloatArray = FloatArray(0)
    @Volatile private var agentSamples: FloatArray = FloatArray(0)
    @Volatile private var agentLeft: FloatArray = FloatArray(0)
    @Volatile private var agentRight: FloatArray = FloatArray(0)
    @Volatile private var sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    @Volatile private var sourceBaseF0Hz: Float = 148f
    @Volatile private var liveVoiceParams: LiveVoiceParams = LiveVoiceParams()

    private var recordJob: Job? = null
    private var playJob: Job? = null
    private var dspJob: Job? = null
    private var liveRackJob: Job? = null
    private var nextStaffNoteId = 1000L

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    // =========================================================================
    // 1. CAPTURA Y EDICIÓN DE VOZ REAL (48 kHz FLOAT32)
    // =========================================================================

    private fun pushSpectrumHistory(prev: List<List<Float>>, frame: List<Float>): List<List<Float>> {
        if (frame.isEmpty()) return prev
        val next = prev.takeLast(13) + listOf(frame)
        return next
    }

    fun startLiveRecording() {
        if (_uiState.value.isRecording) return
        stopPlayback()
        _uiState.update {
            it.copy(
                isRecording = true,
                statusMessage = "GRABANDO EN VIVO · 48 kHz PCM REAL..."
            )
        }
        recordJob = viewModelScope.launch {
            try {
                val (samples, sr) = audioIo.recordLiveAudio { rmsDb, peakDb, f0Hz, spec, wave, dur ->
                    val (noteLabel, cents) = VoiceDspEngine.f0ToNoteAndCents(f0Hz)
                    _uiState.update { state ->
                        state.copy(
                            telemetry = state.telemetry.copy(
                                rmsDb = rmsDb,
                                peakDb = peakDb,
                                detectedF0Hz = f0Hz,
                                pitchNoteLabel = noteLabel,
                                pitchCents = cents,
                                spectrumBands = spec,
                                spectrumHistory = pushSpectrumHistory(state.telemetry.spectrumHistory, spec),
                                waveformPreview = wave,
                                durationSec = dur,
                                sampleRate = VoiceDspEngine.TARGET_SAMPLE_RATE
                            )
                        )
                    }
                }
                rawSamples = samples
                sampleRate = sr
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        hasAudio = samples.isNotEmpty(),
                        audioSourceName = "Grabación en Vivo (${String.format("%.2f", samples.size.toFloat() / sr)} s)",
                        statusMessage = if (samples.isNotEmpty()) {
                            "CAPTURA COMPLETA · ${samples.size} muestras PCM a $sr Hz"
                        } else {
                            "No se capturó audio. Intenta hablar más cerca del micrófono."
                        }
                    )
                }
                if (samples.isNotEmpty()) {
                    reprocessDspImmediate(invertBiomech = true)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRecording = false, statusMessage = "Error de micrófono: ${e.message}")
                }
            }
        }
    }

    fun stopLiveRecording() {
        audioIo.stopRecording()
    }

    fun importAudioFromUri(uri: Uri) {
        stopPlayback()
        val ctx = getApplication<Application>().applicationContext
        val name = queryDisplayName(uri) ?: "Audio_Importado"
        _uiState.update { it.copy(isBusy = true, statusMessage = "Decodificando $name a 48 kHz Float32...") }
        viewModelScope.launch {
            try {
                val (samples, sr) = audioIo.decodeAudioUri(ctx, uri)
                rawSamples = samples
                sampleRate = sr
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasAudio = samples.isNotEmpty(),
                        audioSourceName = "$name (${String.format("%.2f", samples.size.toFloat() / sr)} s)",
                        statusMessage = "AUDIO IMPORTADO · ${samples.size} muestras a $sr Hz"
                    )
                }
                reprocessDspImmediate(invertBiomech = true)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error al decodificar audio: ${e.message}")
                }
            }
        }
    }

    private fun syncLiveSnapshot(state: StudioUiState = _uiState.value) {
        liveVoiceParams = LiveVoiceParams(
            dsp = state.dspSettings,
            dna = state.biomechDna,
            loopEnabled = state.liveLoopAudition
        )
    }

    /**
     * Actualización instantánea (<1 µs) al deslizar barras DSP:
     * Solo muta el snapshot atómico lock-free y la UI ligera — CERO reprocesado offline durante el arrastre.
     * Si [commitImmediately] es true (ej. botones/chips de modo), programa el render HD de estudio.
     */
    fun updateDspSettings(
        commitImmediately: Boolean = false,
        transform: (VoiceDspSettings) -> VoiceDspSettings
    ) {
        var nextState: StudioUiState? = null
        _uiState.update { state ->
            val updated = state.copy(
                dspSettings = transform(state.dspSettings),
                isHdSynced = false
            )
            nextState = updated
            updated
        }
        nextState?.let { syncLiveSnapshot(it) }
        dspJob?.cancel()
        if (commitImmediately) {
            commitHdRender()
        }
    }

    /**
     * Actualización instantánea (<1 µs) al deslizar barras de Anatomía/Resonadores (F0, Pecho, Cabeza, Tracto, Rd):
     * Nunca bloquea la reproducción en vivo; el render HD se ejecuta al soltar la barra mediante [commitHdRender].
     */
    fun updateBiomechDna(
        commitImmediately: Boolean = false,
        transform: (BiomechDna) -> BiomechDna
    ) {
        var nextState: StudioUiState? = null
        _uiState.update { state ->
            val updatedDna = transform(state.biomechDna)
            val updated = state.copy(
                biomechDna = updatedDna,
                isHdSynced = false,
                trainedProfile = state.trainedProfile?.copy(biomechDna = updatedDna),
                telemetry = state.telemetry.copy(rdLive = updatedDna.rd)
            )
            nextState = updated
            updated
        }
        nextState?.let { syncLiveSnapshot(it) }
        dspJob?.cancel()
        if (commitImmediately) {
            commitHdRender()
        }
    }

    /**
     * Capa 2 del Motor Híbrido (Render HD al soltar):
     * Se dispara al levantar el dedo de cualquier barra o al aplicar un preset.
     * Corre en segundo plano con prioridad baja para no interferir jamás con la reproducción en vivo.
     */
    fun commitHdRender() {
        if (rawSamples.isEmpty()) return
        dspJob?.cancel()
        dspJob = viewModelScope.launch {
            delay(220)
            reprocessDspImmediate(invertBiomech = false)
        }
    }

    fun setLiveLoopAudition(enabled: Boolean) {
        var nextState: StudioUiState? = null
        _uiState.update { state ->
            val updated = state.copy(liveLoopAudition = enabled)
            nextState = updated
            updated
        }
        nextState?.let { syncLiveSnapshot(it) }
    }

    fun applyDspPreset(presetName: String, settings: VoiceDspSettings) {
        var nextState: StudioUiState? = null
        _uiState.update { state ->
            val updated = state.copy(
                dspSettings = settings,
                isHdSynced = false,
                statusMessage = "Preset de consola aplicado en vivo: $presetName"
            )
            nextState = updated
            updated
        }
        nextState?.let { syncLiveSnapshot(it) }
        commitHdRender()
    }

    private suspend fun reprocessDspImmediate(invertBiomech: Boolean = false) = withContext(Dispatchers.Default) {
        if (rawSamples.isEmpty()) return@withContext
        val previousPriority = Thread.currentThread().priority
        if (_uiState.value.isLiveAuditionPlaying) {
            try {
                Thread.currentThread().priority = Thread.MIN_PRIORITY + 1
            } catch (_: Throwable) { }
        }
        _uiState.update { it.copy(isHdRendering = true) }
        try {
            val settings = _uiState.value.dspSettings
            val dnaForChain = if (invertBiomech) null else _uiState.value.biomechDna
            val res = VoiceDspEngine.processChain(
                rawSamples = rawSamples,
                settings = settings,
                sampleRate = sampleRate,
                dna = dnaForChain,
                sourceBaseF0Hz = if (invertBiomech) 0f else sourceBaseF0Hz
            )
            editedSamples = res.samples

            val midStart = (res.samples.size / 2 - 1024).coerceAtLeast(0)
            val midEnd = (midStart + 2048).coerceAtMost(res.samples.size)
            val midSlice = if (midEnd > midStart) res.samples.copyOfRange(midStart, midEnd) else res.samples
            val f0 = VoiceDspEngine.detectPitchYin(midSlice, sampleRate)
            val (noteLabel, cents) = VoiceDspEngine.f0ToNoteAndCents(f0)
            val spec = VoiceDspEngine.computeSpectrumBands(midSlice, sampleRate, 32)
            val spectrogram = VoiceDspEngine.computeSpectrogramColumns(res.samples, sampleRate, 44, 24)
            val wave = VoiceDspEngine.buildWaveformPreview(res.samples, 96)
            val keyDet = VoiceDspEngine.detectMusicalKey(res.samples, sampleRate)
            val dna = if (invertBiomech) {
                val inverted = VoiceDspEngine.invertBiomechDnaFromAudio(res.samples, sampleRate)
                sourceBaseF0Hz = inverted.f0Hz.coerceIn(65f, 480f)
                inverted
            } else {
                _uiState.value.biomechDna
            }
            val lpc = VoiceDspEngine.computeLpcLevinsonDurbin(midSlice, 16)
            val formants = VoiceDspEngine.extractFormantsFromLpc(lpc, sampleRate)

            val historySeed = if (spectrogram.isNotEmpty()) {
                spectrogram.takeLast(14).map { col ->
                    List(32) { b ->
                        val idx = ((b.toFloat() / 31f) * (col.size - 1)).toInt().coerceIn(0, col.lastIndex)
                        col[idx]
                    }
                }
            } else {
                List(10) { spec }
            }

            var updatedForSync: StudioUiState? = null
            _uiState.update { state ->
                val keepLiveMeters = state.isLiveAuditionPlaying
                val nextTelemetry = if (keepLiveMeters) {
                    state.telemetry.copy(
                        lufsIntegrated = res.lufsIntegrated,
                        truePeakDbtp = res.truePeakDbtp,
                        dynamicRangeDb = res.dynamicRangeDb,
                        formantsLiveHz = formants.toList(),
                        spectrogramCols = spectrogram,
                        waveformPreview = wave,
                        keyDetection = keyDet,
                        durationSec = res.samples.size.toFloat() / sampleRate,
                        sampleRate = sampleRate,
                        sampleCount = res.samples.size,
                        nanSanitizedCount = res.nanSanitizedCount
                    )
                } else {
                    AudioTelemetry(
                        rmsDb = res.rmsDb,
                        peakDb = res.peakDb,
                        gainReductionDb = res.maxGainReductionDb,
                        lufsIntegrated = res.lufsIntegrated,
                        truePeakDbtp = res.truePeakDbtp,
                        dynamicRangeDb = res.dynamicRangeDb,
                        detectedF0Hz = f0,
                        pitchNoteLabel = noteLabel,
                        pitchCents = cents,
                        rdLive = dna.rd,
                        formantsLiveHz = formants.toList(),
                        spectrumBands = spec,
                        spectrumHistory = historySeed,
                        spectrogramCols = spectrogram,
                        waveformPreview = wave,
                        keyDetection = keyDet,
                        durationSec = res.samples.size.toFloat() / sampleRate,
                        sampleRate = sampleRate,
                        sampleCount = res.samples.size,
                        nanSanitizedCount = res.nanSanitizedCount
                    )
                }
                val next = state.copy(
                    isHdRendering = false,
                    isHdSynced = true,
                    sourceBaseF0Hz = sourceBaseF0Hz,
                    lastDspMs = res.processingTimeMs,
                    biomechDna = dna,
                    telemetry = nextTelemetry
                )
                updatedForSync = next
                next
            }
            updatedForSync?.let { syncLiveSnapshot(it) }
        } finally {
            _uiState.update { it.copy(isHdRendering = false) }
            try {
                Thread.currentThread().priority = previousPriority
            } catch (_: Throwable) { }
        }
    }

    // =========================================================================
    // 2. REPRODUCCIÓN MONO / ESTÉREO Y EXPORTACIÓN WAV 48 kHz
    // =========================================================================

    fun playRawAudio() {
        if (rawSamples.isEmpty()) return
        playBuffer(rawSamples, "ORIGINAL (SIN DSP)")
    }

    fun playEditedAudio() {
        val raw = rawSamples
        if (raw.isEmpty()) return
        stopPlayback()
        syncLiveSnapshot()
        playJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPlaying = true,
                    isLiveAuditionPlaying = true,
                    playbackSourceLabel = "MOTOR HÍBRIDO EN VIVO · PSOLA 48 kHz",
                    statusMessage = "EN VIVO SIN BLOQUEOS · Cambia tono, pecho, cabeza, resonancia, eco o synth al instante"
                )
            }
            audioIo.playRawWithLiveDsp(
                rawSamples = raw,
                sampleRate = sampleRate,
                sourceBaseF0Hz = sourceBaseF0Hz,
                getLiveParams = { liveVoiceParams },
                onLiveMeter = { rmsDb, peakDb, f0, spec, grDb, progress ->
                    val (nLbl, cts) = VoiceDspEngine.f0ToNoteAndCents(f0)
                    _uiState.update { state ->
                        state.copy(
                            playbackProgress = progress,
                            telemetry = state.telemetry.copy(
                                rmsDb = rmsDb,
                                peakDb = peakDb,
                                gainReductionDb = grDb,
                                detectedF0Hz = if (f0 > 0f) f0 else state.telemetry.detectedF0Hz,
                                pitchNoteLabel = if (f0 > 0f) nLbl else state.telemetry.pitchNoteLabel,
                                pitchCents = if (f0 > 0f) cts else state.telemetry.pitchCents,
                                spectrumBands = spec,
                                spectrumHistory = pushSpectrumHistory(state.telemetry.spectrumHistory, spec)
                            )
                        )
                    }
                },
                onComplete = {
                    _uiState.update { it.copy(isPlaying = false, isLiveAuditionPlaying = false, playbackProgress = 0f) }
                }
            )
        }
    }

    fun playAgentAudio() {
        if (agentLeft.isNotEmpty() && agentRight.isNotEmpty() && _uiState.value.agentAudioIsStereo) {
            playStereoBuffers(agentLeft, agentRight, "CORO / ESTÉREO 48 kHz")
        } else if (agentSamples.isNotEmpty()) {
            playBuffer(agentSamples, "AGENTE VOCAL SOBERANO")
        }
    }

    private fun playBuffer(buffer: FloatArray, label: String) {
        stopPlayback()
        playJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isPlaying = true, playbackSourceLabel = label, statusMessage = "REPRODUCIENDO: $label")
            }
            audioIo.playSamples(
                samples = buffer,
                sampleRate = sampleRate,
                onLiveMeter = { rmsDb, peakDb, f0, spec, progress ->
                    val (nLbl, cts) = VoiceDspEngine.f0ToNoteAndCents(f0)
                    _uiState.update { state ->
                        state.copy(
                            playbackProgress = progress,
                            telemetry = state.telemetry.copy(
                                rmsDb = rmsDb,
                                peakDb = peakDb,
                                detectedF0Hz = if (f0 > 0f) f0 else state.telemetry.detectedF0Hz,
                                pitchNoteLabel = if (f0 > 0f) nLbl else state.telemetry.pitchNoteLabel,
                                pitchCents = if (f0 > 0f) cts else state.telemetry.pitchCents,
                                spectrumBands = spec,
                                spectrumHistory = pushSpectrumHistory(state.telemetry.spectrumHistory, spec)
                            )
                        )
                    }
                },
                onComplete = {
                    _uiState.update { it.copy(isPlaying = false, playbackProgress = 0f) }
                }
            )
        }
    }

    private fun playStereoBuffers(left: FloatArray, right: FloatArray, label: String) {
        stopPlayback()
        playJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isPlaying = true, playbackSourceLabel = label, statusMessage = "REPRODUCIENDO ESTÉREO: $label")
            }
            audioIo.playStereoSamples(
                left = left,
                right = right,
                sampleRate = sampleRate,
                onLiveMeter = { rmsDb, peakDb, f0, spec, progress ->
                    val (nLbl, cts) = VoiceDspEngine.f0ToNoteAndCents(f0)
                    _uiState.update { state ->
                        state.copy(
                            playbackProgress = progress,
                            telemetry = state.telemetry.copy(
                                rmsDb = rmsDb,
                                peakDb = peakDb,
                                detectedF0Hz = if (f0 > 0f) f0 else state.telemetry.detectedF0Hz,
                                pitchNoteLabel = if (f0 > 0f) nLbl else state.telemetry.pitchNoteLabel,
                                pitchCents = if (f0 > 0f) cts else state.telemetry.pitchCents,
                                spectrumBands = spec,
                                spectrumHistory = pushSpectrumHistory(state.telemetry.spectrumHistory, spec)
                            )
                        )
                    }
                },
                onComplete = {
                    _uiState.update { it.copy(isPlaying = false, playbackProgress = 0f) }
                }
            )
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        audioIo.stopPlayback()
        _uiState.update { it.copy(isPlaying = false, isLiveAuditionPlaying = false, playbackProgress = 0f) }
    }

    fun exportWavToUri(uri: Uri, source: AudioExportSource) {
        val state = _uiState.value
        val isStereoOut = source == AudioExportSource.AGENT_OUTPUT &&
            state.agentAudioIsStereo &&
            agentLeft.isNotEmpty() && agentRight.isNotEmpty()
        val monoBuf = when (source) {
            AudioExportSource.EDITED_VOICE -> if (editedSamples.isNotEmpty()) editedSamples else rawSamples
            AudioExportSource.AGENT_OUTPUT -> agentSamples
        }
        if (!isStereoOut && monoBuf.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "No hay audio disponible para exportar.") }
            return
        }
        val ctx = getApplication<Application>().applicationContext
        val wmSha = state.trainedProfile?.sha256 ?: state.loadedModel?.sha256 ?: state.modelProfileName
        val applyWm = state.autoWatermarkEnabled && wmSha.isNotBlank()

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (source == AudioExportSource.EDITED_VOICE && !_uiState.value.isHdSynced && rawSamples.isNotEmpty()) {
                    reprocessDspImmediate(invertBiomech = false)
                }
                val finalMonoBuf = when (source) {
                    AudioExportSource.EDITED_VOICE -> if (editedSamples.isNotEmpty()) editedSamples else rawSamples
                    AudioExportSource.AGENT_OUTPUT -> agentSamples
                }
                var sigHex = ""
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    if (isStereoOut) {
                        val (lOut, s1) = if (applyWm) AcousticWatermarkEngine.embedWatermark(agentLeft, wmSha, sampleRate) else agentLeft to ""
                        val (rOut, _) = if (applyWm) AcousticWatermarkEngine.embedWatermark(agentRight, wmSha, sampleRate) else agentRight to ""
                        sigHex = s1
                        audioIo.writeStereoWavPcm16(lOut, rOut, out, sampleRate)
                    } else {
                        val (mOut, s1) = if (applyWm) AcousticWatermarkEngine.embedWatermark(finalMonoBuf, wmSha, sampleRate) else finalMonoBuf to ""
                        sigHex = s1
                        audioIo.writeWavPcm16(mOut, out, sampleRate)
                    }
                }
                val chLabel = if (isStereoOut) "ESTÉREO" else "MONO"
                val totalBytes = if (isStereoOut) agentLeft.size * 4 + 44 else finalMonoBuf.size * 2 + 44
                val wmLabel = if (applyWm && sigHex.isNotEmpty()) " · Firma Anti-Deepfake #$sigHex" else ""
                _uiState.update {
                    it.copy(
                        lastWatermarkSignature = if (sigHex.isNotEmpty()) sigHex else it.lastWatermarkSignature,
                        statusMessage = "WAV 48 kHz $chLabel PCM16 exportado ($totalBytes bytes$wmLabel)."
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Error al exportar WAV: ${e.message}") }
            }
        }
    }

    // =========================================================================
    // 3. MODELOS GGUF v3 / TFLITE / RIGVOZ04 + CORO MULTI-MODELO (ENSAMBLE)
    // =========================================================================

    fun importModelFromUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        val fileName = queryDisplayName(uri) ?: "modelo_importado"
        _uiState.update { it.copy(isBusy = true, statusMessage = "Inspeccionando binario $fileName...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use {
                    audioIo.readStreamLimited(it, maxBytes = 64 * 1024 * 1024)
                } ?: throw IllegalStateException("No se pudo leer el archivo del modelo.")

                val (info, restoredProfile) = ModelBinaryEngine.parseModelBytes(fileName, bytes)
                _uiState.update { state ->
                    val nextEnsemble = if (restoredProfile != null && state.ensemble.none { it.sourceFileName == fileName }) {
                        state.ensemble + buildEnsembleSlot(fileName, info.format, restoredProfile, state.ensemble.size)
                    } else state.ensemble

                    state.copy(
                        isBusy = false,
                        loadedModel = info,
                        trainedProfile = restoredProfile ?: state.trainedProfile,
                        biomechDna = restoredProfile?.biomechDna ?: state.biomechDna,
                        dspSettings = restoredProfile?.dspSnapshot ?: state.dspSettings,
                        ensemble = nextEnsemble,
                        statusMessage = if (restoredProfile != null) {
                            "${info.format} CARGADO + VOZ REAL LISTA PARA HABLAR Y CANTAR (F0=${restoredProfile.meanF0Hz.toInt()} Hz · ${restoredProfile.voicedGrains.size} granos)"
                        } else {
                            "${info.format} v${info.version} VERIFICADO · ${info.tensorCount} tensores · SHA256 ${info.sha256.take(12)}..."
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error al leer modelo: ${e.message}")
                }
            }
        }
    }

    fun importEnsembleModelFromUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        val fileName = queryDisplayName(uri) ?: "voz_coro"
        _uiState.update { it.copy(isBusy = true, statusMessage = "Añadiendo red neuronal $fileName al Ensamble...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use {
                    audioIo.readStreamLimited(it, maxBytes = 64 * 1024 * 1024)
                } ?: throw IllegalStateException("No se pudo leer el modelo del coro.")

                val (info, restoredProfile) = ModelBinaryEngine.parseModelBytes(fileName, bytes)
                val profile = restoredProfile
                    ?: throw IllegalArgumentException("El modelo $fileName no tiene perfil vocal entrenado todavía. Entrénalo con una voz primero.")

                _uiState.update { state ->
                    val slot = buildEnsembleSlot(fileName, info.format, profile, state.ensemble.size)
                    state.copy(
                        isBusy = false,
                        ensemble = state.ensemble + slot,
                        useEnsembleForSinging = true,
                        trainedProfile = state.trainedProfile ?: profile,
                        statusMessage = "CORO +1: ${slot.displayName} (${info.format} · F0 ${profile.meanF0Hz.toInt()} Hz · ${slot.roleLabel})"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error al añadir al coro: ${e.message}")
                }
            }
        }
    }

    fun addCurrentVoiceToEnsemble() {
        val state = _uiState.value
        val profile = state.trainedProfile
        if (profile == null) {
            _uiState.update { it.copy(statusMessage = "Primero entrena tu voz editada para añadirla al Coro Multi-Modelo.") }
            return
        }
        val customProf = profile.copy(
            profileName = "${state.modelProfileName.ifBlank { profile.profileName }}_${state.ensemble.size + 1}",
            biomechDna = state.biomechDna
        )
        val slot = buildEnsembleSlot(
            fileName = state.loadedModel?.fileName ?: "sesion_actual.gguf",
            format = state.loadedModel?.format ?: ModelFormat.GGUF,
            profile = customProf,
            index = state.ensemble.size
        )
        _uiState.update {
            it.copy(
                ensemble = it.ensemble + slot,
                useEnsembleForSinging = it.ensemble.size >= 1,
                statusMessage = "Voz '${slot.displayName}' añadida al Coro (${slot.roleLabel})."
            )
        }
    }

    fun updateEnsembleSlot(slotId: String, transform: (EnsembleVoiceSlot) -> EnsembleVoiceSlot) {
        _uiState.update { state ->
            state.copy(ensemble = state.ensemble.map { if (it.id == slotId) transform(it) else it })
        }
    }

    fun removeEnsembleSlot(slotId: String) {
        _uiState.update { state ->
            val updated = state.ensemble.filterNot { it.id == slotId }
            val updatedVoices = state.staffScore.voices.map { v ->
                if (v.assignedEnsembleId == slotId) v.copy(assignedEnsembleId = null) else v
            }
            state.copy(
                ensemble = updated,
                staffScore = state.staffScore.copy(voices = updatedVoices),
                statusMessage = "Integrante eliminado del Coro (${updated.size} activos)."
            )
        }
    }

    fun setUseEnsembleForSinging(enabled: Boolean) {
        _uiState.update { it.copy(useEnsembleForSinging = enabled) }
    }

    private fun buildEnsembleSlot(
        fileName: String,
        format: ModelFormat,
        profile: TrainedVoiceProfile,
        index: Int
    ): EnsembleVoiceSlot {
        val presets = listOf(
            Triple("Lead (Unísono)", 0, 0.0f),
            Triple("2ª Voz (+3ª)", 2, -0.52f),
            Triple("3ª Voz (-3ª)", -2, 0.52f),
            Triple("5ª Alta (+5ª)", 4, -0.78f),
            Triple("Bajo (-8ª)", -7, 0.75f),
            Triple("Soprano (+8ª)", 7, 0.25f)
        )
        val (role, deg, pan) = presets[index % presets.size]
        return EnsembleVoiceSlot(
            id = "ens_${UUID.randomUUID().toString().take(8)}",
            displayName = profile.profileName.ifBlank { fileName.substringBeforeLast('.') },
            sourceFileName = fileName,
            format = format,
            profile = profile,
            roleLabel = role,
            intervalDegrees = deg,
            volume = if (index == 0) 1.0f else 0.78f,
            pan = pan,
            formantOffsetSt = 0f
        )
    }

    fun createBaseModel(format: ModelFormat) {
        viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val name = state.modelProfileName.ifBlank { "AurumVox_Base" }
            val bytes = when (format) {
                ModelFormat.GGUF -> ModelBinaryEngine.buildGgufV3Bytes(name, voiceProfile = state.trainedProfile)
                ModelFormat.TFLITE -> ModelBinaryEngine.buildTfliteBytes(name, voiceProfile = state.trainedProfile)
                ModelFormat.RIGVOZ04 -> {
                    val prof = state.trainedProfile ?: throw IllegalStateException("Entrena una voz antes de crear RIGVOZ04.")
                    ModelBinaryEngine.buildRigvoz04Bytes(name, prof)
                }
            }
            val ext = when (format) {
                ModelFormat.GGUF -> "gguf"
                ModelFormat.TFLITE -> "tflite"
                ModelFormat.RIGVOZ04 -> "rigvoz"
            }
            val (info, _) = ModelBinaryEngine.parseModelBytes("$name.$ext", bytes)
            _uiState.update {
                it.copy(
                    loadedModel = info,
                    statusMessage = "Modelo $name.$ext creado (${bytes.size} bytes · SHA256 ${info.sha256.take(10)})"
                )
            }
        }
    }

    fun updateProfileName(name: String) {
        _uiState.update { it.copy(modelProfileName = name) }
    }

    fun updateTrainingEpochs(epochs: Int) {
        _uiState.update { it.copy(trainingEpochs = epochs.coerceIn(8, 64)) }
    }

    fun trainModelWithEditedVoice() {
        if (rawSamples.size < sampleRate / 4 && editedSamples.size < sampleRate / 4) {
            _uiState.update {
                it.copy(statusMessage = "Primero graba o sube una voz (mínimo 0.25 s) en la pestaña VOZ.")
            }
            return
        }
        val state = _uiState.value
        val profileName = state.modelProfileName.ifBlank { "Voz_Soberana_Aurum" }
        val baseModel = state.loadedModel

        viewModelScope.launch {
            try {
                // Garantizar que el entrenamiento capture el 100% de la voz EDITADA actual (DSP + Resonadores Biomecánicos)
                if (rawSamples.isNotEmpty()) {
                    _uiState.update { it.copy(statusMessage = "Consolidando tu voz editada (DSP + Resonadores) antes de entrenar...") }
                    reprocessDspImmediate(invertBiomech = false)
                }
                val sourceBuf = if (editedSamples.isNotEmpty()) editedSamples else rawSamples
                val latestState = _uiState.value
                val profile = VoiceProfileTrainer.trainFromEditedVoice(
                    profileName = profileName,
                    editedSamples = sourceBuf,
                    dspSettings = latestState.dspSettings,
                    dnaSeed = latestState.biomechDna,
                    sampleRate = sampleRate,
                    epochs = latestState.trainingEpochs,
                    onProgress = { prog ->
                        _uiState.update { it.copy(trainingProgress = prog, statusMessage = prog.stageLabel) }
                    }
                )

                val targetFormat = when (baseModel?.format) {
                    ModelFormat.TFLITE -> ModelFormat.TFLITE
                    else -> ModelFormat.GGUF
                }
                val trainedBytes = withContext(Dispatchers.Default) {
                    when (targetFormat) {
                        ModelFormat.GGUF -> ModelBinaryEngine.buildGgufV3Bytes(profileName, profile, baseModel)
                        ModelFormat.TFLITE -> ModelBinaryEngine.buildTfliteBytes(profileName, profile)
                        ModelFormat.RIGVOZ04 -> ModelBinaryEngine.buildRigvoz04Bytes(profileName, profile)
                    }
                }
                val ext = if (targetFormat == ModelFormat.TFLITE) "tflite" else "gguf"
                val (updatedInfo, _) = ModelBinaryEngine.parseModelBytes("${profileName}_trained.$ext", trainedBytes)

                _uiState.update { cur ->
                    val updatedEnsemble = if (cur.ensemble.isEmpty()) {
                        listOf(buildEnsembleSlot("${profileName}_trained.$ext", targetFormat, profile, 0))
                    } else {
                        cur.ensemble.mapIndexed { idx, slot ->
                            if (idx == 0 && slot.displayName == cur.trainedProfile?.profileName) slot.copy(profile = profile) else slot
                        }
                    }
                    cur.copy(
                        trainedProfile = profile,
                        biomechDna = profile.biomechDna,
                        loadedModel = updatedInfo,
                        ensemble = updatedEnsemble,
                        statusMessage = "MODELO ENTRENADO · F0 ${profile.meanF0Hz.toInt()} Hz · ${profile.voicedGrains.size} granos reales · Fidelidad ${String.format("%.1f", profile.spectralFidelityPct)}%"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        trainingProgress = it.trainingProgress.copy(isTraining = false),
                        statusMessage = "Error de entrenamiento: ${e.message}"
                    )
                }
            }
        }
    }

    fun exportTrainedModelToUri(uri: Uri, format: ModelFormat) {
        val state = _uiState.value
        val profile = state.trainedProfile?.copy(biomechDna = state.biomechDna)
        val baseModel = state.loadedModel
        if (profile == null && (baseModel == null || format == ModelFormat.RIGVOZ04)) {
            _uiState.update { it.copy(statusMessage = "Entrena primero el modelo con tu voz antes de exportar ${format.name}.") }
            return
        }
        val ctx = getApplication<Application>().applicationContext
        val name = state.modelProfileName.ifBlank { "AurumVox_Voice" }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = when (format) {
                    ModelFormat.GGUF -> ModelBinaryEngine.buildGgufV3Bytes(name, profile, baseModel)
                    ModelFormat.TFLITE -> ModelBinaryEngine.buildTfliteBytes(name, profile)
                    ModelFormat.RIGVOZ04 -> ModelBinaryEngine.buildRigvoz04Bytes(name, profile!!)
                }
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                val hash = ModelBinaryEngine.sha256Hex(bytes)
                _uiState.update {
                    it.copy(statusMessage = "${format.name} exportado (${bytes.size} bytes · SHA256 ${hash.take(12)}...)")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Error al exportar ${format.name}: ${e.message}") }
            }
        }
    }

    fun exportStandaloneHtmlToUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val htmlBytes = ctx.assets.open("aurumvox_studio_autonomo.html").use { it.readBytes() }
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(htmlBytes)
                    out.flush()
                }
                _uiState.update {
                    it.copy(statusMessage = "HTML autónomo exportado (${htmlBytes.size / 1024} KB · 100% autocontenido).")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Error al exportar HTML: ${e.message}") }
            }
        }
    }

    fun exportInstalledApkToUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val sourcePath = ctx.applicationInfo.sourceDir
                val apkFile = java.io.File(sourcePath)
                if (!apkFile.exists() || !apkFile.canRead()) {
                    _uiState.update { it.copy(statusMessage = "No se pudo leer el APK instalado en este dispositivo.") }
                    return@launch
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                var totalBytes = 0L
                val buf = ByteArray(65536)
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    apkFile.inputStream().use { inp ->
                        while (true) {
                            val read = inp.read(buf)
                            if (read <= 0) break
                            digest.update(buf, 0, read)
                            out.write(buf, 0, read)
                            totalBytes += read
                        }
                    }
                    out.flush()
                } ?: error("No se pudo abrir el destino para guardar el APK.")

                val shaHex = digest.digest().joinToString("") { "%02x".format(it) }.uppercase()
                val mb = totalBytes / (1024.0 * 1024.0)
                _uiState.update {
                    it.copy(
                        statusMessage = "APK REAL exportado (${String.format("%.2f", mb)} MB · v${com.example.BuildConfig.VERSION_NAME} · SHA256 ${shaHex.take(12)}...)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Error al exportar APK real: ${e.message}") }
            }
        }
    }

    // =========================================================================
    // 4. ESTUDIO MUSICAL: MELODYNE + COMPOSITOR DE PENTAGRAMA + MIDI/MXL + PARTNER
    // =========================================================================

    fun selectCurveLane(lane: CurveLane) {
        _uiState.update { it.copy(selectedCurveLane = lane) }
    }

    fun updateMelodyneNote(index: Int, transform: (MelodyNote) -> MelodyNote) {
        _uiState.update { state ->
            if (index !in state.singingNotes.indices) return@update state
            val mutable = state.singingNotes.toMutableList()
            val updated = transform(mutable[index])
            mutable[index] = updated.copy(noteName = VoiceAgentSynthesizer.midiToName(updated.midi))
            state.copy(singingNotes = mutable, selectedPresetId = "custom")
        }
    }

    fun selectStaffVoice(voiceId: Int) {
        _uiState.update { it.copy(selectedStaffVoiceId = voiceId, selectedStaffNoteId = null) }
    }

    fun selectStaffNote(voiceId: Int, noteId: Long?) {
        _uiState.update { cur ->
            val note = cur.staffScore.voices.firstOrNull { it.id == voiceId }?.notes?.firstOrNull { it.id == noteId }
            cur.copy(
                selectedStaffVoiceId = voiceId,
                selectedStaffNoteId = noteId,
                selectedNoteDuration = note?.duration ?: cur.selectedNoteDuration,
                selectedNoteDotted = note?.dotted ?: cur.selectedNoteDotted,
                selectedNoteAlter = note?.alter ?: cur.selectedNoteAlter,
                selectedNoteTie = note?.tieNext ?: cur.selectedNoteTie,
                selectedNoteDynamic = note?.dynamic ?: cur.selectedNoteDynamic,
                selectedNoteArticulation = note?.articulation ?: cur.selectedNoteArticulation,
                selectedNoteLyric = note?.lyric?.ifBlank { cur.selectedNoteLyric } ?: cur.selectedNoteLyric
            )
        }
    }

    fun updateSelectedStaffNote(transform: (StaffNote) -> StaffNote) {
        val state = _uiState.value
        val targetId = state.selectedStaffNoteId ?: return
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == cur.selectedStaffVoiceId) {
                    v.copy(notes = v.notes.map { n -> if (n.id == targetId) transform(n) else n })
                } else v
            }
            cur.copy(staffScore = cur.staffScore.copy(voices = updatedVoices))
        }
    }

    fun deleteSelectedStaffNote() {
        val targetId = _uiState.value.selectedStaffNoteId ?: return
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == cur.selectedStaffVoiceId) v.copy(notes = v.notes.filterNot { it.id == targetId }) else v
            }
            cur.copy(
                staffScore = cur.staffScore.copy(voices = updatedVoices),
                selectedStaffNoteId = null
            )
        }
    }

    fun shiftSelectedNoteStep(deltaStep: Int) {
        val stepsOrder = listOf('C', 'D', 'E', 'F', 'G', 'A', 'B')
        var auditioned: StaffNote? = null
        updateSelectedStaffNote { n ->
            if (n.isRest) n else {
                val curIdx = stepsOrder.indexOf(n.step.uppercaseChar()).coerceAtLeast(0)
                val linear = n.octave * 7 + curIdx + deltaStep
                val clamped = linear.coerceIn(2 * 7, 6 * 7 + 2)
                val newOct = clamped / 7
                val newStep = stepsOrder[clamped.mod(7)]
                val next = n.copy(step = newStep, octave = newOct)
                auditioned = next
                next
            }
        }
        auditioned?.let { auditionStaffNote(it) }
    }

    fun setScoreKeySignature(fifths: Int) {
        _uiState.update { cur ->
            cur.copy(staffScore = cur.staffScore.copy(keySignatureFifths = fifths.coerceIn(-7, 7)))
        }
    }

    fun setStaffDynamicAndArticulation(dynamic: ScoreDynamic, articulation: ScoreArticulation) {
        _uiState.update { cur ->
            val selId = cur.selectedStaffNoteId
            val voices = if (selId != null) {
                cur.staffScore.voices.map { v ->
                    if (v.id == cur.selectedStaffVoiceId) {
                        v.copy(notes = v.notes.map { n ->
                            if (n.id == selId) n.copy(dynamic = dynamic, articulation = articulation) else n
                        })
                    } else v
                }
            } else cur.staffScore.voices
            cur.copy(
                selectedNoteDynamic = dynamic,
                selectedNoteArticulation = articulation,
                staffScore = cur.staffScore.copy(voices = voices)
            )
        }
    }

    fun applyScoreTemplate(templateId: String) {
        val voices = when (templateId) {
            "satb" -> listOf(
                StaffVoice(1, "Soprano", StaffClef.SOL, _uiState.value.ensemble.getOrNull(0)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.NEGRA, lyric = "Luz", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'D', 0, 5, NoteDuration.NEGRA, lyric = "de"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 5, NoteDuration.BLANCA, lyric = "sol", dynamic = ScoreDynamic.F),
                    StaffNote(nextStaffNoteId++, 'F', 0, 5, NoteDuration.CORCHEA, lyric = "en"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 5, NoteDuration.CORCHEA, lyric = "la"),
                    StaffNote(nextStaffNoteId++, 'D', 0, 5, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.BLANCA, lyric = "hoy", articulation = ScoreArticulation.FERMATA)
                )),
                StaffVoice(2, "Contralto", StaffClef.SOL, _uiState.value.ensemble.getOrNull(1)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'G', 0, 4, NoteDuration.NEGRA, lyric = "Luz", dynamic = ScoreDynamic.MP),
                    StaffNote(nextStaffNoteId++, 'G', 0, 4, NoteDuration.NEGRA, lyric = "de"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.BLANCA, lyric = "sol", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'A', 0, 4, NoteDuration.NEGRA, lyric = "en"),
                    StaffNote(nextStaffNoteId++, 'B', 0, 4, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'G', 0, 4, NoteDuration.BLANCA, lyric = "hoy", articulation = ScoreArticulation.FERMATA)
                )),
                StaffVoice(3, "Tenor", StaffClef.FA, _uiState.value.ensemble.getOrNull(2)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'E', 0, 3, NoteDuration.BLANCA, lyric = "Luz", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'G', 0, 3, NoteDuration.BLANCA, lyric = "sol"),
                    StaffNote(nextStaffNoteId++, 'F', 0, 3, NoteDuration.NEGRA, lyric = "la"),
                    StaffNote(nextStaffNoteId++, 'G', 0, 3, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 3, NoteDuration.BLANCA, lyric = "hoy", articulation = ScoreArticulation.FERMATA)
                )),
                StaffVoice(4, "Bajo", StaffClef.FA, _uiState.value.ensemble.getOrNull(3)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'C', 0, 3, NoteDuration.BLANCA, lyric = "Luz", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'C', 0, 3, NoteDuration.BLANCA, lyric = "sol"),
                    StaffNote(nextStaffNoteId++, 'F', 0, 2, NoteDuration.NEGRA, lyric = "la"),
                    StaffNote(nextStaffNoteId++, 'G', 0, 2, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 2, NoteDuration.BLANCA, lyric = "hoy", articulation = ScoreArticulation.FERMATA)
                ))
            )
            "duo" -> listOf(
                StaffVoice(1, "Voz 1 (Melodía)", StaffClef.SOL, _uiState.value.ensemble.getOrNull(0)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'A', 0, 4, NoteDuration.NEGRA, lyric = "Can", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'B', 0, 4, NoteDuration.CORCHEA, lyric = "ta"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.CORCHEA, lyric = "con"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 5, NoteDuration.BLANCA, lyric = "mi", dynamic = ScoreDynamic.F),
                    StaffNote(nextStaffNoteId++, 'D', 0, 5, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.NEGRA, lyric = "de"),
                    StaffNote(nextStaffNoteId++, 'A', 0, 4, NoteDuration.BLANCA, lyric = "o", articulation = ScoreArticulation.TENUTO)
                )),
                StaffVoice(2, "Voz 2 (3ª Armónica)", StaffClef.SOL, _uiState.value.ensemble.getOrNull(1)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'E', 0, 4, NoteDuration.NEGRA, lyric = "Can", dynamic = ScoreDynamic.MP),
                    StaffNote(nextStaffNoteId++, 'G', 0, 4, NoteDuration.CORCHEA, lyric = "ta"),
                    StaffNote(nextStaffNoteId++, 'A', 0, 4, NoteDuration.CORCHEA, lyric = "con"),
                    StaffNote(nextStaffNoteId++, 'C', 0, 5, NoteDuration.BLANCA, lyric = "mi", dynamic = ScoreDynamic.MF),
                    StaffNote(nextStaffNoteId++, 'B', 0, 4, NoteDuration.NEGRA, lyric = "voz"),
                    StaffNote(nextStaffNoteId++, 'G', 1, 4, NoteDuration.NEGRA, lyric = "de"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 4, NoteDuration.BLANCA, lyric = "o", articulation = ScoreArticulation.TENUTO)
                ))
            )
            else -> listOf(
                StaffVoice(1, "Voz Principal", StaffClef.SOL, _uiState.value.ensemble.getOrNull(0)?.id, listOf(
                    StaffNote(nextStaffNoteId++, 'C', 0, 4, NoteDuration.NEGRA, lyric = "Do"),
                    StaffNote(nextStaffNoteId++, 'D', 0, 4, NoteDuration.NEGRA, lyric = "Re"),
                    StaffNote(nextStaffNoteId++, 'E', 0, 4, NoteDuration.NEGRA, lyric = "Mi"),
                    StaffNote(nextStaffNoteId++, 'G', 0, 4, NoteDuration.NEGRA, lyric = "Sol", articulation = ScoreArticulation.ACCENT)
                ))
            )
        }
        val title = when (templateId) {
            "satb" -> "Coral SATB · 4 Voces"
            "duo" -> "Dúo Vocal en Oro"
            else -> "Partitura Solista"
        }
        _uiState.update {
            it.copy(
                staffScore = it.staffScore.copy(title = title, voices = voices),
                selectedStaffVoiceId = voices.first().id,
                selectedStaffNoteId = null,
                statusMessage = "Plantilla '$title' cargada (${voices.size} pentagramas sincronizados)."
            )
        }
    }

    fun inputStaffNoteFromPiano(midi: Int) {
        val (step, alter, oct) = ScoreAndDocEngine.midiToStepAlterOctave(midi)
        val state = _uiState.value
        val newNote = StaffNote(
            id = nextStaffNoteId++,
            step = step,
            alter = alter,
            octave = oct.coerceIn(2, 6),
            duration = state.selectedNoteDuration,
            dotted = state.selectedNoteDotted,
            isRest = false,
            tieNext = state.selectedNoteTie,
            lyric = state.selectedNoteLyric.ifBlank { "ah" },
            dynamic = state.selectedNoteDynamic,
            articulation = state.selectedNoteArticulation
        )
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == cur.selectedStaffVoiceId) v.copy(notes = v.notes + newNote) else v
            }
            cur.copy(
                staffScore = cur.staffScore.copy(voices = updatedVoices),
                selectedStaffNoteId = newNote.id
            )
        }
        auditionStaffNote(newNote)
    }

    fun setStaffPalette(
        duration: NoteDuration = _uiState.value.selectedNoteDuration,
        dotted: Boolean = _uiState.value.selectedNoteDotted,
        isRest: Boolean = _uiState.value.selectedNoteRest,
        alter: Int = _uiState.value.selectedNoteAlter,
        tieNext: Boolean = _uiState.value.selectedNoteTie,
        lyric: String = _uiState.value.selectedNoteLyric
    ) {
        _uiState.update {
            it.copy(
                selectedNoteDuration = duration,
                selectedNoteDotted = dotted,
                selectedNoteRest = isRest,
                selectedNoteAlter = alter.coerceIn(-1, 1),
                selectedNoteTie = tieNext,
                selectedNoteLyric = lyric
            )
        }
    }

    fun updateStaffMeta(title: String? = null, bpm: Int? = null, timeNum: Int? = null, timeDen: Int? = null) {
        _uiState.update { state ->
            state.copy(
                staffScore = state.staffScore.copy(
                    title = title ?: state.staffScore.title,
                    bpm = (bpm ?: state.staffScore.bpm).coerceIn(40, 200),
                    timeNum = (timeNum ?: state.staffScore.timeNum).coerceIn(2, 12),
                    timeDen = (timeDen ?: state.staffScore.timeDen).coerceIn(2, 8)
                )
            )
        }
    }

    fun addStaffNote(step: Char, octave: Int, targetVoiceId: Int = _uiState.value.selectedStaffVoiceId) {
        val state = _uiState.value
        val newNote = StaffNote(
            id = nextStaffNoteId++,
            step = step,
            alter = if (state.selectedNoteRest) 0 else state.selectedNoteAlter,
            octave = octave.coerceIn(2, 6),
            duration = state.selectedNoteDuration,
            dotted = state.selectedNoteDotted,
            isRest = state.selectedNoteRest,
            tieNext = state.selectedNoteTie,
            lyric = if (state.selectedNoteRest) "" else state.selectedNoteLyric.ifBlank { "ah" },
            dynamic = state.selectedNoteDynamic,
            articulation = state.selectedNoteArticulation
        )
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == targetVoiceId) v.copy(notes = v.notes + newNote) else v
            }
            cur.copy(
                staffScore = cur.staffScore.copy(voices = updatedVoices),
                selectedStaffVoiceId = targetVoiceId,
                selectedStaffNoteId = newNote.id
            )
        }
        if (!newNote.isRest) auditionStaffNote(newNote)
    }

    private fun auditionStaffNote(note: StaffNote) {
        val activeVoice = _uiState.value.staffScore.voices.firstOrNull { it.id == _uiState.value.selectedStaffVoiceId }
        val assignedProfile = _uiState.value.ensemble.firstOrNull { it.id == activeVoice?.assignedEnsembleId }?.profile
            ?: _uiState.value.trainedProfile
        if (assignedProfile != null) {
            viewModelScope.launch(Dispatchers.Default) {
                val vChar = note.lyric.lowercase().firstOrNull { it in "aeiou" } ?: 'a'
                val pcm = VoiceAgentSynthesizer.synthesizeSingleNote(
                    midi = note.toMidi(),
                    vowel = vChar,
                    profile = assignedProfile,
                    dspSettings = _uiState.value.dspSettings,
                    durationSec = 0.42f
                )
                playBuffer(pcm, "PENTAGRAMA · ${note.step}${if (note.alter > 0) "♯" else if (note.alter < 0) "♭" else ""}${note.octave}")
            }
        }
    }

    fun removeLastStaffNote() {
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == cur.selectedStaffVoiceId && v.notes.isNotEmpty()) v.copy(notes = v.notes.dropLast(1)) else v
            }
            cur.copy(staffScore = cur.staffScore.copy(voices = updatedVoices), selectedStaffNoteId = null)
        }
    }

    fun clearStaffVoiceNotes() {
        _uiState.update { cur ->
            val updatedVoices = cur.staffScore.voices.map { v ->
                if (v.id == cur.selectedStaffVoiceId) v.copy(notes = emptyList()) else v
            }
            cur.copy(staffScore = cur.staffScore.copy(voices = updatedVoices), selectedStaffNoteId = null)
        }
    }

    fun addStaffVoice() {
        _uiState.update { cur ->
            if (cur.staffScore.voices.size >= 6) return@update cur
            val nextId = (cur.staffScore.voices.maxOfOrNull { it.id } ?: 0) + 1
            val defaultClef = if (nextId >= 4) StaffClef.FA else StaffClef.SOL
            val autoModelId = cur.ensemble.getOrNull(nextId - 1)?.id
            val newVoice = StaffVoice(
                id = nextId,
                name = "Voz $nextId",
                clef = defaultClef,
                assignedEnsembleId = autoModelId,
                notes = emptyList()
            )
            cur.copy(
                staffScore = cur.staffScore.copy(voices = cur.staffScore.voices + newVoice),
                selectedStaffVoiceId = nextId,
                statusMessage = "Nueva voz añadida al Pentagrama (Voz $nextId)."
            )
        }
    }

    fun removeStaffVoice(voiceId: Int) {
        _uiState.update { cur ->
            if (cur.staffScore.voices.size <= 1) return@update cur
            val rem = cur.staffScore.voices.filterNot { it.id == voiceId }
            cur.copy(
                staffScore = cur.staffScore.copy(voices = rem),
                selectedStaffVoiceId = rem.first().id
            )
        }
    }

    fun setStaffVoiceClef(voiceId: Int, clef: StaffClef) {
        _uiState.update { cur ->
            val updated = cur.staffScore.voices.map { if (it.id == voiceId) it.copy(clef = clef) else it }
            cur.copy(staffScore = cur.staffScore.copy(voices = updated))
        }
    }

    fun assignEnsembleToStaffVoice(voiceId: Int, ensembleId: String?) {
        _uiState.update { cur ->
            val updated = cur.staffScore.voices.map { if (it.id == voiceId) it.copy(assignedEnsembleId = ensembleId) else it }
            cur.copy(staffScore = cur.staffScore.copy(voices = updated))
        }
    }

    fun importScoreFromUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        val fileName = queryDisplayName(uri) ?: "partitura.musicxml"
        _uiState.update { it.copy(isBusy = true, statusMessage = "Parseando partitura $fileName...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use {
                    audioIo.readStreamLimited(it, maxBytes = 16 * 1024 * 1024)
                } ?: throw IllegalStateException("No se pudo leer la partitura.")

                val (score, melody) = ScoreAndDocEngine.parseScoreBytes(fileName, bytes)
                _uiState.update { cur ->
                    val assignedVoices = score.voices.mapIndexed { i, v ->
                        v.copy(assignedEnsembleId = cur.ensemble.getOrNull(i)?.id)
                    }
                    cur.copy(
                        isBusy = false,
                        staffScore = score.copy(voices = assignedVoices),
                        selectedStaffVoiceId = assignedVoices.firstOrNull()?.id ?: 1,
                        singingNotes = if (melody.isNotEmpty()) melody else cur.singingNotes,
                        singingBpm = score.bpm,
                        singingLyrics = melody.joinToString(" ") { it.syllable.ifBlank { "ah" } }.ifBlank { cur.singingLyrics },
                        selectedPresetId = "imported_score",
                        statusMessage = "PARTITURA CARGADA: ${score.title} · ${score.voices.size} voces · ${score.bpm} BPM (${score.timeNum}/${score.timeDen})"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error al importar partitura: ${e.message}")
                }
            }
        }
    }

    fun exportMusicXmlToUri(uri: Uri) {
        val score = _uiState.value.staffScore
        val ctx = getApplication<Application>().applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val xml = ScoreAndDocEngine.exportStaffScoreToMusicXml(score)
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(xml.toByteArray(StandardCharsets.UTF_8))
                    out.flush()
                }
                _uiState.update {
                    it.copy(statusMessage = "MusicXML 3.1 exportado (${score.voices.size} voces · ${xml.length} bytes).")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Error al exportar MusicXML: ${e.message}") }
            }
        }
    }

    fun singStaffScore() {
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val state = _uiState.value
            val totalNotes = state.staffScore.voices.sumOf { it.notes.size }
            if (totalNotes == 0) {
                _uiState.update { it.copy(statusMessage = "Añade notas en el Compositor de Pentagrama antes de cantar.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    isBusy = true,
                    statusMessage = "Renderizando Pentagrama Real (${state.staffScore.voices.size} voces · Estéreo 48 kHz)..."
                )
            }
            val (left, right) = withContext(Dispatchers.Default) {
                VoiceAgentSynthesizer.synthesizeEnsembleStereo(
                    ensemble = state.ensemble,
                    fallbackProfile = profile.copy(biomechDna = state.biomechDna),
                    dspSettings = state.dspSettings,
                    baseNotes = state.singingNotes,
                    lyrics = state.singingLyrics,
                    bpm = state.staffScore.bpm,
                    keyRoot = state.telemetry.keyDetection.rootIndex,
                    scaleId = state.telemetry.keyDetection.scaleId,
                    vibratoBoost = state.singingVibratoBoost,
                    transposeSemitones = state.singingTranspose,
                    staffScore = state.staffScore,
                    sampleRate = sampleRate
                )
            }
            val monoMix = FloatArray(left.size) { i -> 0.5f * (left[i] + right[i]) }
            agentLeft = left
            agentRight = right
            agentSamples = monoMix
            val wave = VoiceDspEngine.buildWaveformPreview(monoMix, 96)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasAgentAudio = monoMix.isNotEmpty(),
                    agentAudioIsStereo = true,
                    agentLastEngineLabel = "Pentagrama Real Estéreo · ${state.staffScore.voices.size} voces · ${state.staffScore.bpm} BPM",
                    telemetry = it.telemetry.copy(waveformPreview = wave),
                    statusMessage = "PARTITURA RENDERIZADA EN ESTÉREO · ${String.format("%.2f", monoMix.size.toFloat() / sampleRate)} s"
                )
            }
            if (left.isNotEmpty()) playStereoBuffers(left, right, "PENTAGRAMA CORAL ESTÉREO")
        }
    }

    fun updatePartnerSettings(
        int2: Int = _uiState.value.partnerInterval2,
        int3: Int = _uiState.value.partnerInterval3,
        leadVol: Float = _uiState.value.partnerLeadVol,
        v2Vol: Float = _uiState.value.partnerV2Vol,
        v2Pan: Float = _uiState.value.partnerV2Pan,
        v3Vol: Float = _uiState.value.partnerV3Vol,
        v3Pan: Float = _uiState.value.partnerV3Pan
    ) {
        _uiState.update {
            it.copy(
                partnerInterval2 = int2.coerceIn(-7, 7),
                partnerInterval3 = int3.coerceIn(-7, 7),
                partnerLeadVol = leadVol.coerceIn(0f, 1.3f),
                partnerV2Vol = v2Vol.coerceIn(0f, 1.2f),
                partnerV2Pan = v2Pan.coerceIn(-1f, 1f),
                partnerV3Vol = v3Vol.coerceIn(0f, 1.2f),
                partnerV3Pan = v3Pan.coerceIn(-1f, 1f)
            )
        }
    }

    fun harmonizeRecordingPartner() {
        val lead = if (editedSamples.isNotEmpty()) editedSamples else rawSamples
        if (lead.size < sampleRate / 4) {
            _uiState.update { it.copy(statusMessage = "Graba o sube tu voz primero en la pestaña VOZ para armonizarla.") }
            return
        }
        val state = _uiState.value
        _uiState.update { it.copy(isBusy = true, statusMessage = "Generando Partner Armónico Estéreo sobre tu voz real...") }
        viewModelScope.launch(Dispatchers.Default) {
            val (left, right) = VoiceAgentSynthesizer.harmonizeRecordedVoiceStereo(
                leadPcm = lead,
                keyRoot = state.telemetry.keyDetection.rootIndex,
                scaleId = state.telemetry.keyDetection.scaleId,
                interval2Degrees = state.partnerInterval2,
                interval3Degrees = state.partnerInterval3,
                leadVol = state.partnerLeadVol,
                v2Vol = state.partnerV2Vol,
                v2Pan = state.partnerV2Pan,
                v3Vol = state.partnerV3Vol,
                v3Pan = state.partnerV3Pan,
                sampleRate = sampleRate
            )
            val mono = FloatArray(left.size) { i -> 0.5f * (left[i] + right[i]) }
            agentLeft = left
            agentRight = right
            agentSamples = mono
            val wave = VoiceDspEngine.buildWaveformPreview(mono, 96)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasAgentAudio = mono.isNotEmpty(),
                    agentAudioIsStereo = true,
                    agentLastEngineLabel = "Partner de Canto Estéreo · ${state.telemetry.keyDetection.label}",
                    telemetry = it.telemetry.copy(waveformPreview = wave),
                    statusMessage = "ARMONIZACIÓN ESTÉREO LISTA · Lead + 2ª + 3ª voz sobre tu grabación real"
                )
            }
            playStereoBuffers(left, right, "PARTNER DE CANTO ESTÉREO")
        }
    }

    // =========================================================================
    // 5. AGENTE VOCAL: LECTURA DE DOCUMENTOS (.TXT/.DOCX/.PDF) + CANTO SOLO/CORO
    // =========================================================================

    fun importDocumentFromUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        val fileName = queryDisplayName(uri) ?: "documento.txt"
        _uiState.update { it.copy(isBusy = true, statusMessage = "Extrayendo texto de $fileName...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use {
                    audioIo.readStreamLimited(it, maxBytes = 24 * 1024 * 1024)
                } ?: throw IllegalStateException("No se pudo abrir el documento.")

                val (extracted, parserLabel) = ScoreAndDocEngine.extractDocumentText(fileName, bytes)
                _uiState.update { cur ->
                    when (cur.agentWorkMode) {
                        AgentWorkMode.MULTISPEAKER -> cur.copy(
                            isBusy = false,
                            documentName = "$fileName ($parserLabel · ${extracted.length} car.)",
                            multiSpeakerScript = extracted,
                            statusMessage = "GUION CARGADO ($parserLabel) · Listo para renderizar Audiolibro Multipersonaje (-14 LUFS)."
                        )
                        AgentWorkMode.DUBBING -> cur.copy(
                            isBusy = false,
                            documentName = "$fileName ($parserLabel · ${extracted.length} car.)",
                            dubText = extracted.take(1500),
                            statusMessage = "TEXTO DE DOBLAJE CARGADO ($parserLabel) · Elige idioma y pulsa Doblar."
                        )
                        else -> cur.copy(
                            isBusy = false,
                            documentName = "$fileName ($parserLabel · ${extracted.length} car.)",
                            speechText = extracted,
                            agentWorkMode = AgentWorkMode.SPEECH_DOC,
                            agentIsSingingMode = false,
                            statusMessage = "DOCUMENTO LISTO ($parserLabel) · Pulsa 'Leer con Mi Voz' para escucharlo con tu timbre."
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error al leer documento: ${e.message}")
                }
            }
        }
    }

    fun setAgentWorkMode(mode: AgentWorkMode) {
        _uiState.update { it.copy(agentWorkMode = mode, agentIsSingingMode = (mode == AgentWorkMode.SINGING)) }
    }

    fun setAgentSingingMode(singing: Boolean) {
        _uiState.update {
            it.copy(
                agentIsSingingMode = singing,
                agentWorkMode = if (singing) AgentWorkMode.SINGING else AgentWorkMode.SPEECH_DOC
            )
        }
    }

    fun setSpeechEngineMode(mode: SpeechEngineMode) {
        _uiState.update { it.copy(speechEngineMode = mode) }
    }

    fun updateSpeechText(text: String) {
        _uiState.update { it.copy(speechText = text) }
    }

    fun insertExpressiveTag(tag: String) {
        _uiState.update { cur ->
            val sep = if (cur.speechText.isEmpty() || cur.speechText.endsWith(" ")) "" else " "
            cur.copy(speechText = cur.speechText + sep + tag + " ")
        }
    }

    fun updateSpeakingRate(rate: Float) {
        _uiState.update { it.copy(speakingRate = rate.coerceIn(0.65f, 1.6f)) }
    }

    fun selectSingingPreset(preset: SingingPreset) {
        _uiState.update {
            it.copy(
                selectedPresetId = preset.id,
                singingLyrics = preset.defaultLyrics,
                singingBpm = preset.bpm,
                singingNotes = preset.notes
            )
        }
    }

    fun updateSingingLyrics(lyrics: String) {
        _uiState.update { it.copy(singingLyrics = lyrics) }
    }

    fun updateSingingBpm(bpm: Int) {
        _uiState.update { it.copy(singingBpm = bpm.coerceIn(50, 175)) }
    }

    fun updateSingingVibrato(boost: Float) {
        _uiState.update { it.copy(singingVibratoBoost = boost.coerceIn(0f, 2.2f)) }
    }

    fun updateSingingTranspose(semis: Int) {
        _uiState.update { it.copy(singingTranspose = semis.coerceIn(-12, 12)) }
    }

    fun setPianoVowel(vowel: Char) {
        _uiState.update { it.copy(pianoVowel = vowel) }
    }

    fun onPianoKeyPressed(midi: Int, appendToMelody: Boolean) {
        if (appendToMelody) {
            val note = MelodyNote(midi, 1.0f, VoiceAgentSynthesizer.midiToName(midi), _uiState.value.pianoVowel.toString())
            _uiState.update { it.copy(singingNotes = it.singingNotes + note, selectedPresetId = "custom") }
        }
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val noteSamples = withContext(Dispatchers.Default) {
                VoiceAgentSynthesizer.synthesizeSingleNote(
                    midi = midi,
                    vowel = _uiState.value.pianoVowel,
                    profile = profile.copy(biomechDna = _uiState.value.biomechDna),
                    dspSettings = _uiState.value.dspSettings
                )
            }
            playBuffer(noteSamples, "NOTA ${VoiceAgentSynthesizer.midiToName(midi)} (${_uiState.value.pianoVowel.uppercaseChar()})")
        }
    }

    fun clearCustomMelody() {
        _uiState.update { it.copy(singingNotes = emptyList(), selectedPresetId = "custom") }
    }

    /**
     * Garantiza que exista un perfil vocal real basado en la voz editada del usuario (o modelo cargado).
     * Si el usuario grabó/subió audio y aún no pulsó Entrenar, extrae automáticamente su perfil real
     * para que su voz editada siempre predomine al hablar, leer documentos o cantar.
     */
    private suspend fun ensureActiveVoiceProfile(): TrainedVoiceProfile? {
        val current = _uiState.value.trainedProfile
        if (current != null) return current
        val src = if (editedSamples.isNotEmpty()) editedSamples else rawSamples
        if (src.size >= sampleRate / 4) {
            _uiState.update { it.copy(isBusy = true, statusMessage = "Calibrando automáticamente tu voz editada (granos PSOLA + ADN)...") }
            val autoProfile = VoiceProfileTrainer.trainFromEditedVoice(
                profileName = _uiState.value.modelProfileName.ifBlank { "Mi_Voz_Editada" },
                editedSamples = src,
                dspSettings = _uiState.value.dspSettings,
                dnaSeed = _uiState.value.biomechDna,
                sampleRate = sampleRate,
                epochs = 16,
                onProgress = { _ -> }
            )
            _uiState.update { cur ->
                val nextEns = if (cur.ensemble.isEmpty()) {
                    listOf(buildEnsembleSlot("mi_voz_editada.gguf", ModelFormat.GGUF, autoProfile, 0))
                } else cur.ensemble
                cur.copy(trainedProfile = autoProfile, ensemble = nextEns, isBusy = false)
            }
            return autoProfile
        }
        _uiState.update {
            it.copy(statusMessage = "Graba o sube tu voz (pestaña VOZ) o carga un modelo .gguf/.tflite/.rigvoz (pestaña REDES).")
        }
        return null
    }

    fun singWithTrainedVoice() {
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val state = _uiState.value
            if (state.singingNotes.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "Selecciona una melodía o añade notas en el piano.") }
                return@launch
            }

            val useChoir = state.useEnsembleForSinging && state.ensemble.size >= 2
            _uiState.update {
                it.copy(
                    isBusy = true,
                    statusMessage = if (useChoir) {
                        "Renderizando CORO MULTI-MODELO Estéreo (${state.ensemble.size} redes neuronales)..."
                    } else {
                        "Sintetizando canto 48 kHz con predominio de tu voz real editada..."
                    }
                )
            }

            if (useChoir) {
                val (left, right) = withContext(Dispatchers.Default) {
                    VoiceAgentSynthesizer.synthesizeEnsembleStereo(
                        ensemble = state.ensemble,
                        fallbackProfile = profile.copy(biomechDna = state.biomechDna),
                        dspSettings = state.dspSettings,
                        baseNotes = state.singingNotes,
                        lyrics = state.singingLyrics,
                        bpm = state.singingBpm,
                        keyRoot = state.telemetry.keyDetection.rootIndex,
                        scaleId = state.telemetry.keyDetection.scaleId,
                        vibratoBoost = state.singingVibratoBoost,
                        transposeSemitones = state.singingTranspose,
                        staffScore = null,
                        sampleRate = sampleRate
                    )
                }
                val mono = FloatArray(left.size) { i -> 0.5f * (left[i] + right[i]) }
                agentLeft = left
                agentRight = right
                agentSamples = mono
                val wave = VoiceDspEngine.buildWaveformPreview(mono, 96)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasAgentAudio = mono.isNotEmpty(),
                        agentAudioIsStereo = true,
                        agentLastEngineLabel = "Coro Multi-Modelo Estéreo (${state.ensemble.size} voces · ${state.singingBpm} BPM)",
                        telemetry = it.telemetry.copy(waveformPreview = wave),
                        statusMessage = "CORO RENDERIZADO · ${String.format("%.2f", mono.size.toFloat() / sampleRate)} s Estéreo 48 kHz"
                    )
                }
                if (left.isNotEmpty()) playStereoBuffers(left, right, "CORO MULTI-MODELO ESTÉREO")
            } else {
                val samples = withContext(Dispatchers.Default) {
                    VoiceAgentSynthesizer.synthesizeSinging(
                        lyrics = state.singingLyrics,
                        notes = state.singingNotes,
                        bpm = state.singingBpm,
                        vibratoBoost = state.singingVibratoBoost,
                        transposeSemitones = state.singingTranspose,
                        profile = profile.copy(biomechDna = state.biomechDna),
                        dspSettings = state.dspSettings,
                        dnaOverride = state.biomechDna,
                        sampleRate = sampleRate
                    )
                }
                agentSamples = samples
                agentLeft = FloatArray(0)
                agentRight = FloatArray(0)
                val wave = VoiceDspEngine.buildWaveformPreview(samples, 96)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasAgentAudio = samples.isNotEmpty(),
                        agentAudioIsStereo = false,
                        agentLastEngineLabel = "Canto PSOLA + LF/HNM (Voz Editada) · ${state.singingNotes.size} notas · ${state.singingBpm} BPM",
                        telemetry = it.telemetry.copy(waveformPreview = wave),
                        statusMessage = "CANTO RENDERIZADO · ${String.format("%.2f", samples.size.toFloat() / sampleRate)} s"
                    )
                }
                if (samples.isNotEmpty()) playBuffer(samples, "CANTO CON TU VOZ EDITADA")
            }
        }
    }

    fun speakTextWithTrainedVoice() {
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val state = _uiState.value
            val text = state.speechText.trim()
            if (text.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "Escribe texto o sube un documento (.txt/.docx/.pdf) para leerlo.") }
                return@launch
            }

            _uiState.update {
                it.copy(isBusy = true, statusMessage = "Sintetizando lectura con predominio de tu voz editada...")
            }
            val activeProfile = profile.copy(biomechDna = state.biomechDna)
            val (samples, engineLabel) = when (state.speechEngineMode) {
                SpeechEngineMode.HYBRID_TTS_VOCODER -> {
                    hybridVocoder.synthesizeTextWithTrainedVoice(
                        text = text,
                        speakingRate = state.speakingRate,
                        profile = activeProfile,
                        dspSettings = state.dspSettings,
                        dnaOverride = state.biomechDna
                    )
                }
                SpeechEngineMode.USER_DOMINANT_SOVEREIGN -> {
                    withContext(Dispatchers.Default) {
                        val s = VoiceAgentSynthesizer.synthesizeSovereignSpeech(
                            text = text,
                            speakingRate = state.speakingRate,
                            profile = activeProfile,
                            dspSettings = state.dspSettings,
                            dnaOverride = state.biomechDna,
                            sampleRate = sampleRate
                        )
                        s to "Voz Soberana Directa 100% (PSOLA Granos Reales + LF/Fujisaki)"
                    }
                }
            }
            agentSamples = samples
            agentLeft = FloatArray(0)
            agentRight = FloatArray(0)
            val wave = VoiceDspEngine.buildWaveformPreview(samples, 96)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasAgentAudio = samples.isNotEmpty(),
                    agentAudioIsStereo = false,
                    agentLastEngineLabel = engineLabel,
                    telemetry = it.telemetry.copy(waveformPreview = wave),
                    statusMessage = "LECTURA LISTA · $engineLabel"
                )
            }
            if (samples.isNotEmpty()) {
                playBuffer(samples, "LECTURA CON TU VOZ EDITADA")
            }
        }
    }

    /**
     * Canta directamente la frase o documento cargado usando la voz editada real del usuario.
     */
    fun quickSingSpeechText() {
        val clean = _uiState.value.speechText
            .replace(Regex("\\[[^\\]]+\\]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
        if (clean.isNotEmpty()) {
            _uiState.update { it.copy(singingLyrics = clean) }
        }
        singWithTrainedVoice()
    }

    // =========================================================================
    // PILAR 2: ESTUDIO DE AUDIOLIBROS & GUIONES MULTIPERSONAJE (-14.0 LUFS)
    // =========================================================================

    fun updateMultiSpeakerScript(script: String) {
        _uiState.update { it.copy(multiSpeakerScript = script) }
    }

    fun renderMultiSpeakerAudiobook() {
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val state = _uiState.value
            val lines = VoiceAgentSynthesizer.parseMultiSpeakerScript(state.multiSpeakerScript, state.ensemble)
            if (lines.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "Escribe o importa un guion (ej: PERSONAJE: diálogo).") }
                return@launch
            }
            _uiState.update {
                it.copy(isBusy = true, statusMessage = "Renderizando Audiolibro Multipersonaje (${lines.size} líneas · ${state.ensemble.size.coerceAtLeast(1)} voces · -14 LUFS)...")
            }
            val useHybrid = state.speechEngineMode == SpeechEngineMode.HYBRID_TTS_VOCODER
            val (left, right, finalLufs) = withContext(Dispatchers.Default) {
                if (useHybrid) {
                    // Renderizar cada línea con Android TTS + timbre STFT del modelo de cada personaje
                    val preRendered = mutableMapOf<Long, FloatArray>()
                    for (line in lines) {
                        val slot = state.ensemble.firstOrNull { it.id == line.ensembleSlotId }
                        val prof = slot?.profile ?: profile
                        val (pcm, _) = hybridVocoder.synthesizeTextWithTrainedVoice(
                            text = line.text,
                            speakingRate = line.rate,
                            profile = prof,
                            dspSettings = state.dspSettings.copy(reverbMix = (state.dspSettings.reverbMix * 0.7f).coerceAtMost(0.16f)),
                            dnaOverride = prof.biomechDna
                        )
                        preRendered[line.id] = pcm
                    }
                    VoiceAgentSynthesizer.synthesizeMultiSpeakerStudioStereo(
                        lines = lines,
                        ensemble = state.ensemble,
                        fallbackProfile = profile,
                        dspSettings = state.dspSettings,
                        targetLufs = state.multiSpeakerTargetLufs,
                        sampleRate = sampleRate,
                        customLineRenderer = { line, _, _ -> preRendered[line.id] ?: FloatArray(0) }
                    )
                } else {
                    VoiceAgentSynthesizer.synthesizeMultiSpeakerStudioStereo(
                        lines = lines,
                        ensemble = state.ensemble,
                        fallbackProfile = profile,
                        dspSettings = state.dspSettings,
                        targetLufs = state.multiSpeakerTargetLufs,
                        sampleRate = sampleRate
                    )
                }
            }
            val mono = FloatArray(left.size) { i -> 0.5f * (left[i] + right[i]) }
            agentLeft = left
            agentRight = right
            agentSamples = mono
            val wave = VoiceDspEngine.buildWaveformPreview(mono, 96)
            val speakers = lines.map { it.speakerName }.distinct().size
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasAgentAudio = mono.isNotEmpty(),
                    agentAudioIsStereo = true,
                    agentLastEngineLabel = "Audiolibro Multipersonaje ($speakers voces · ${lines.size} líneas · ${String.format("%.1f", finalLufs)} LUFS)",
                    telemetry = it.telemetry.copy(waveformPreview = wave, lufsIntegrated = finalLufs),
                    statusMessage = "AUDIOLIBRO LISTO · $speakers personajes · ${String.format("%.1f", finalLufs)} LUFS Estéreo"
                )
            }
            if (left.isNotEmpty()) playStereoBuffers(left, right, "AUDIOLIBRO MULTIPERSONAJE ESTÉREO")
        }
    }

    // =========================================================================
    // PILAR 3: DOBLAJE MULTILINGÜE CONSERVANDO TU VOZ EDITADA (7 IDIOMAS)
    // =========================================================================

    fun selectDubLanguage(lang: DubLanguage) {
        _uiState.update { cur ->
            val shouldSwapSample = DubLanguage.entries.any { it.samplePhrase == cur.dubText } || cur.dubText.isBlank()
            cur.copy(
                dubLanguage = lang,
                dubText = if (shouldSwapSample) lang.samplePhrase else cur.dubText
            )
        }
    }

    fun updateDubText(text: String) {
        _uiState.update { it.copy(dubText = text) }
    }

    fun setDubSyncDuration(sync: Boolean) {
        _uiState.update { it.copy(dubSyncDuration = sync) }
    }

    fun renderMultilingualDub() {
        viewModelScope.launch {
            val profile = ensureActiveVoiceProfile() ?: return@launch
            val state = _uiState.value
            val text = state.dubText.trim()
            if (text.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "Escribe el texto en ${state.dubLanguage.displayName} para doblarlo con tu voz.") }
                return@launch
            }
            val targetDur = if (state.dubSyncDuration && editedSamples.size > sampleRate / 2) {
                editedSamples.size.toFloat() / sampleRate
            } else null

            _uiState.update {
                it.copy(isBusy = true, statusMessage = "Doblando a ${state.dubLanguage.displayName} conservando tu timbre y ADN vocal...")
            }
            val activeProf = profile.copy(biomechDna = state.biomechDna)
            val (samples, engineLabel) = if (state.speechEngineMode == SpeechEngineMode.HYBRID_TTS_VOCODER) {
                hybridVocoder.synthesizeTextWithTrainedVoice(
                    text = text,
                    speakingRate = state.speakingRate,
                    profile = activeProf,
                    dspSettings = state.dspSettings,
                    dnaOverride = state.biomechDna,
                    language = state.dubLanguage,
                    targetDurationSec = targetDur
                )
            } else {
                withContext(Dispatchers.Default) {
                    val s = VoiceAgentSynthesizer.synthesizeMultilingualDub(
                        text = text,
                        language = state.dubLanguage,
                        speakingRate = state.speakingRate,
                        profile = activeProf,
                        dspSettings = state.dspSettings,
                        dnaOverride = state.biomechDna,
                        targetDurationSec = targetDur,
                        sampleRate = sampleRate
                    )
                    val syncTxt = if (targetDur != null) " · Sync ${String.format("%.1f", targetDur)}s" else ""
                    s to "Doblaje Soberano ${state.dubLanguage.displayName} (Difonos + Tu Timbre$syncTxt)"
                }
            }
            agentSamples = samples
            agentLeft = FloatArray(0)
            agentRight = FloatArray(0)
            val wave = VoiceDspEngine.buildWaveformPreview(samples, 96)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasAgentAudio = samples.isNotEmpty(),
                    agentAudioIsStereo = false,
                    agentLastEngineLabel = engineLabel,
                    telemetry = it.telemetry.copy(waveformPreview = wave),
                    statusMessage = "DOBLAJE LISTO · $engineLabel"
                )
            }
            if (samples.isNotEmpty()) playBuffer(samples, "DOBLAJE ${state.dubLanguage.displayName.uppercase()}")
        }
    }

    // =========================================================================
    // PILAR 4: RACK VOCAL DE HARDWARE EN TIEMPO REAL (BAJA LATENCIA)
    // =========================================================================

    fun updateLiveRackConfig(transform: (LiveRackConfig) -> LiveRackConfig) {
        _uiState.update { it.copy(liveRackConfig = transform(it.liveRackConfig)) }
    }

    fun startLiveVoiceRack() {
        if (_uiState.value.liveRackTelemetry.isRunning) return
        stopLiveRecording()
        stopPlayback()
        _uiState.update {
            it.copy(
                liveRackConfig = it.liveRackConfig.copy(enabled = true),
                liveRackTelemetry = it.liveRackTelemetry.copy(isRunning = true),
                statusMessage = "RACK VOCAL EN VIVO ACTIVO · Usa audífonos · Procesamiento 48 kHz Baja Latencia"
            )
        }
        liveRackJob = viewModelScope.launch {
            try {
                audioIo.runLiveVoiceRack(
                    getDspSettings = { _uiState.value.dspSettings },
                    getRackConfig = { _uiState.value.liveRackConfig },
                    getKeyContext = {
                        val kd = _uiState.value.telemetry.keyDetection
                        kd.rootIndex to kd.scaleId
                    },
                    onTelemetry = { tel ->
                        _uiState.update { cur ->
                            cur.copy(
                                liveRackTelemetry = tel,
                                telemetry = if (tel.isRunning) cur.telemetry.copy(
                                    rmsDb = tel.inputRmsDb,
                                    peakDb = tel.outputPeakDb,
                                    detectedF0Hz = tel.liveF0Hz,
                                    pitchNoteLabel = tel.correctedNoteLabel,
                                    spectrumBands = if (tel.spectrumBands.isNotEmpty()) tel.spectrumBands else cur.telemetry.spectrumBands,
                                    spectrumHistory = if (tel.spectrumBands.isNotEmpty()) {
                                        pushSpectrumHistory(cur.telemetry.spectrumHistory, tel.spectrumBands)
                                    } else cur.telemetry.spectrumHistory
                                ) else cur.telemetry
                            )
                        }
                    }
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        liveRackConfig = it.liveRackConfig.copy(enabled = false),
                        liveRackTelemetry = LiveRackTelemetry(isRunning = false),
                        statusMessage = "Error en Rack Vocal en Vivo: ${e.message}"
                    )
                }
            }
        }
    }

    fun stopLiveVoiceRack() {
        audioIo.stopLiveVoiceRack()
        liveRackJob?.cancel()
        liveRackJob = null
        _uiState.update {
            it.copy(
                liveRackConfig = it.liveRackConfig.copy(enabled = false),
                liveRackTelemetry = LiveRackTelemetry(isRunning = false),
                statusMessage = "Rack Vocal en Vivo detenido."
            )
        }
    }

    // =========================================================================
    // PILAR 5: ESCUDO DE IDENTIDAD VOCAL & FIRMA PSICOACÚSTICA (ANTI-DEEPFAKE)
    // =========================================================================

    fun setAutoWatermark(enabled: Boolean) {
        _uiState.update {
            it.copy(
                autoWatermarkEnabled = enabled,
                statusMessage = if (enabled) "Auto-Firma Psicoacústica (16.4–19.4 kHz) ACTIVADA en exportaciones." else "Auto-Firma desactivada."
            )
        }
    }

    fun embedWatermarkIntoActiveAudio() {
        val state = _uiState.value
        val targetIsAgent = state.hasAgentAudio && agentSamples.isNotEmpty()
        val src = if (targetIsAgent) agentSamples else editedSamples
        if (src.size < 2048) {
            _uiState.update { it.copy(statusMessage = "No hay audio suficiente para incrustar la firma acústica.") }
            return
        }
        val sha = state.trainedProfile?.sha256 ?: state.loadedModel?.sha256 ?: state.modelProfileName
        _uiState.update { it.copy(isBusy = true, statusMessage = "Incrustando marca psicoacústica inaudible (DSSS 16.4–19.4 kHz + CRC-16)...") }
        viewModelScope.launch(Dispatchers.Default) {
            val (watermarked, sig) = AcousticWatermarkEngine.embedWatermark(src, sha, sampleRate)
            if (targetIsAgent) {
                agentSamples = watermarked
                if (state.agentAudioIsStereo && agentLeft.isNotEmpty() && agentRight.isNotEmpty()) {
                    agentLeft = AcousticWatermarkEngine.embedWatermark(agentLeft, sha, sampleRate).first
                    agentRight = AcousticWatermarkEngine.embedWatermark(agentRight, sha, sampleRate).first
                }
            } else {
                editedSamples = watermarked
            }
            val check = AcousticWatermarkEngine.verifyWatermark(watermarked, sampleRate, sha)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastWatermarkSignature = sig,
                    watermarkVerification = check,
                    statusMessage = "✓ FIRMA INCRUSTADA (#$sig) · Verificación inmediata: ${String.format("%.1f", check.confidencePct)}% confianza"
                )
            }
        }
    }

    fun verifyActiveAudioWatermark() {
        val state = _uiState.value
        val src = when {
            state.hasAgentAudio && agentSamples.isNotEmpty() -> agentSamples
            editedSamples.isNotEmpty() -> editedSamples
            else -> rawSamples
        }
        if (src.size < 2048) {
            _uiState.update { it.copy(statusMessage = "Graba, genera o sube un audio primero para verificar su firma acústica.") }
            return
        }
        val expectedSha = state.trainedProfile?.sha256 ?: state.loadedModel?.sha256
        viewModelScope.launch(Dispatchers.Default) {
            val res = AcousticWatermarkEngine.verifyWatermark(src, sampleRate, expectedSha)
            _uiState.update {
                it.copy(
                    watermarkVerification = res,
                    statusMessage = res.summary
                )
            }
        }
    }

    fun verifyExternalAudioUri(uri: Uri) {
        val ctx = getApplication<Application>().applicationContext
        val fileName = queryDisplayName(uri) ?: "pista_externa.wav"
        val expectedSha = _uiState.value.trainedProfile?.sha256 ?: _uiState.value.loadedModel?.sha256
        _uiState.update { it.copy(isBusy = true, statusMessage = "Auditando firma anti-deepfake en $fileName...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (pcm, sr) = audioIo.decodeAudioUri(ctx, uri)
                val res = AcousticWatermarkEngine.verifyWatermark(pcm, sr, expectedSha)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        watermarkVerification = res,
                        statusMessage = "AUDITORÍA [$fileName]: ${res.summary}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Error verificando audio externo: ${e.message}")
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val ctx = getApplication<Application>().applicationContext
        return try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioIo.stopRecording()
        audioIo.stopLiveVoiceRack()
        audioIo.stopPlayback()
        hybridVocoder.release()
    }
}

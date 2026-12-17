package com.example.model

enum class StudioTab(val titleRes: String, val subtitleRes: String) {
    VOICE_STUDIO("VOZ", "Estudio de Voz, Edición en Vivo & Lector"),
    MUSICAL("PARTITURA", "Pentagrama Sibelius, Melodyne & Armonía"),
    AGENT("PRODUCCIÓN", "Canto, Coro, Audiolibros & Doblaje 7 Idiomas"),
    MODEL("REDES", "Entrenamiento, GGUF/TFLite & Coro Multi-Red")
}

enum class ModelFormat {
    GGUF,
    TFLITE,
    RIGVOZ04
}

enum class SpeechEngineMode {
    USER_DOMINANT_SOVEREIGN,
    HYBRID_TTS_VOCODER
}

enum class ReverbSpace(val label: String) {
    SECO("Cabina Seca"),
    ESTUDIO("Estudio 48k"),
    PLACA("Placa EMT-140"),
    CATEDRAL("Catedral")
}

enum class VocalSynthMode(val label: String) {
    OFF("Apagado"),
    SUB_OCTAVE("Sub-Octava"),
    CHOIR_HARMONY("Coro 3ª+5ª"),
    FORMANT_LEAD("Synth Formante"),
    CRYSTAL_VOCODER("Vocoder Cristal")
}

enum class CurveLane(val label: String) {
    PITCH("Pitch Fino (±100c)"),
    PS("Dinámica Ps"),
    RD("Registro Rd (M1↔M2)"),
    TRACTO("Tracto Vocal")
}

enum class StaffClef(val label: String) {
    SOL("Sol"),
    FA("Fa")
}

enum class NoteDuration(val label: String, val beats: Float, val xmlType: String) {
    REDONDA("Redonda (4)", 4.0f, "whole"),
    BLANCA("Blanca (2)", 2.0f, "half"),
    NEGRA("Negra (1)", 1.0f, "quarter"),
    CORCHEA("Corchea (½)", 0.5f, "eighth"),
    SEMICORCHEA("Semicorchea (¼)", 0.25f, "16th")
}

data class BiomechDna(
    val f0Hz: Float = 148f,
    val rd: Float = 0.92f,
    val tractLengthCm: Float = 17.0f,
    val chestPct: Float = 62f,
    val maskPct: Float = 52f,
    val headPct: Float = 58f,
    val squilloPct: Float = 54f,
    val registerPct: Float = 32f,
    val supportPs: Float = 74f,
    val vibratoPct: Float = 42f
)

data class VoiceDspSettings(
    val preampGainDb: Float = 0f,
    val noiseGateDb: Float = -58f,
    val hpfDePlosivePct: Float = 55f,
    val pitchShiftSemitones: Float = 0f,
    val formantShiftSemitones: Float = 0f,
    val eqLowDb: Float = 0f,
    val eqLowMidDb: Float = 0f,
    val eqHighMidDb: Float = 0f,
    val eqHighDb: Float = 0f,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3.0f,
    val compMakeupDb: Float = 2.0f,
    val fetOptoAmountPct: Float = 48f,
    val deEsserPct: Float = 42f,
    val tubeWarmth: Float = 0.16f,
    val echoMix: Float = 0f,
    val echoTimeMs: Float = 240f,
    val echoFeedback: Float = 0.36f,
    val synthMode: VocalSynthMode = VocalSynthMode.OFF,
    val synthMix: Float = 0f,
    val synthDetuneSt: Float = 0f,
    val synthBrightness: Float = 0.58f,
    val reverbMix: Float = 0.14f,
    val reverbDecay: Float = 0.52f,
    val reverbSpace: ReverbSpace = ReverbSpace.ESTUDIO,
    val truePeakCeilingDb: Float = -1.0f,
    val stripEnabled: Boolean = true,
    val bypass: Boolean = false
)

data class DspProcessResult(
    val samples: FloatArray,
    val peakDb: Float,
    val rmsDb: Float,
    val maxGainReductionDb: Float,
    val lufsIntegrated: Float,
    val truePeakDbtp: Float,
    val dynamicRangeDb: Float,
    val nanSanitizedCount: Int,
    val processingTimeMs: Long
)

data class KeyDetectionResult(
    val rootIndex: Int = 9,
    val scaleId: String = "menor",
    val label: String = "La Menor Natural",
    val confidencePct: Int = 0,
    val chroma12: List<Float> = List(12) { 0f }
)

data class AudioTelemetry(
    val rmsDb: Float = -60f,
    val peakDb: Float = -60f,
    val gainReductionDb: Float = 0f,
    val lufsIntegrated: Float = -70f,
    val truePeakDbtp: Float = -70f,
    val dynamicRangeDb: Float = 0f,
    val detectedF0Hz: Float = 0f,
    val pitchNoteLabel: String = "--",
    val pitchCents: Float = 0f,
    val rdLive: Float = 0.92f,
    val formantsLiveHz: List<Float> = listOf(580f, 1520f, 2580f, 3620f),
    val spectrumBands: List<Float> = List(32) { 0f },
    val spectrumHistory: List<List<Float>> = emptyList(),
    val spectrogramCols: List<List<Float>> = emptyList(),
    val waveformPreview: List<Float> = List(96) { 0f },
    val keyDetection: KeyDetectionResult = KeyDetectionResult(),
    val durationSec: Float = 0f,
    val sampleRate: Int = 48000,
    val sampleCount: Int = 0,
    val nanSanitizedCount: Int = 0
)

data class LoadedModelInfo(
    val fileName: String,
    val format: ModelFormat,
    val fileSizeBytes: Long,
    val version: Int,
    val tensorCount: Int,
    val metadataCount: Int,
    val architecture: String,
    val description: String,
    val sha256: String,
    val metadataPreview: List<Pair<String, String>>,
    val tensorPreview: List<String>,
    val hasEmbeddedVoiceProfile: Boolean,
    val rawBytes: ByteArray
)

data class VoicedGrainEntry(
    val vowel: Char,
    val f0Hz: Float,
    val samples: FloatArray
)

data class TrainedVoiceProfile(
    val profileName: String,
    val createdTimestampMs: Long,
    val sampleRate: Int,
    val meanF0Hz: Float,
    val minF0Hz: Float,
    val maxF0Hz: Float,
    val f0StdDevHz: Float,
    val formantsHz: FloatArray,
    val lpcCoeffs: FloatArray,
    val harmonicAmps: FloatArray,
    val melEnvelope24: FloatArray,
    val hnrDb: Float,
    val spectralTilt: Float,
    val vibratoRateHz: Float,
    val vibratoDepthCents: Float,
    val biomechDna: BiomechDna = BiomechDna(),
    val vid1024: FloatArray,
    val adapterWeights: FloatArray,
    val voicedGrains: List<FloatArray>,
    val grainMetaVowels: CharArray = CharArray(0),
    val grainMetaF0s: FloatArray = FloatArray(0),
    val diphoneBank: DiphoneVoiceBank = DiphoneVoiceBank(),
    val dspSnapshot: VoiceDspSettings,
    val trainingEpochs: Int,
    val initialLoss: Float,
    val finalLoss: Float,
    val lossHistory: List<Float>,
    val spectralFidelityPct: Float,
    val nanCheckPassed: Boolean,
    val sha256: String
)

data class EnsembleVoiceSlot(
    val id: String,
    val displayName: String,
    val sourceFileName: String,
    val format: ModelFormat,
    val profile: TrainedVoiceProfile,
    val roleLabel: String = "Lead",
    val intervalDegrees: Int = 0,
    val volume: Float = 1.0f,
    val pan: Float = 0f,
    val formantOffsetSt: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false
)

data class TrainingProgress(
    val isTraining: Boolean = false,
    val currentEpoch: Int = 0,
    val totalEpochs: Int = 24,
    val currentLoss: Float = 0f,
    val stageLabel: String = "",
    val lossCurve: List<Float> = emptyList()
)

data class MelodyNote(
    val midi: Int,
    val beats: Float,
    val noteName: String,
    val syllable: String = "",
    val pitchFineCents: Float = 0f,
    val psGain: Float = 1.0f,
    val rdOverride: Float = 0f,
    val tractShift: Float = 0f
)

data class SingingPreset(
    val id: String,
    val name: String,
    val bpm: Int,
    val defaultLyrics: String,
    val notes: List<MelodyNote>
)

enum class AgentWorkMode(val label: String) {
    SINGING("CANTAR / CORO"),
    SPEECH_DOC("LEER / DOC"),
    MULTISPEAKER("AUDIOLIBRO"),
    DUBBING("DOBLAJE")
}

enum class DubLanguage(
    val code: String,
    val displayName: String,
    val langTag: String,
    val samplePhrase: String
) {
    ES("es", "Español", "es-ES", "Esta es mi voz soberana procesada en tiempo real con rigor de estudio."),
    EN("en", "English", "en-US", "This is my sovereign voice mastered locally with studio acoustic fidelity."),
    FR("fr", "Français", "fr-FR", "Voici ma voix souveraine sculptée localement avec une précision de studio."),
    PT("pt", "Português", "pt-BR", "Esta é a minha voz soberana masterizada localmente com precisão de estúdio."),
    DE("de", "Deutsch", "de-DE", "Dies ist meine souveräne Stimme, lokal im Studio präzise gemastert."),
    IT("it", "Italiano", "it-IT", "Questa è la mia voce sovrana elaborata localmente con rigore da studio."),
    JA("ja", "日本語", "ja-JP", "Kore wa sutajio no seido de seisei sareta watashi no koe desu.")
}

data class DiphoneVoiceBank(
    val breathGrains: List<FloatArray> = emptyList(),
    val fricativeGrains: List<FloatArray> = emptyList(),
    val plosiveGrains: List<FloatArray> = emptyList(),
    val diphoneCount: Int = 0,
    val naturalnessScorePct: Float = 0f
)

data class ScriptDialogueLine(
    val id: Long,
    val speakerName: String,
    val ensembleSlotId: String?,
    val text: String,
    val emotionTag: String = "normal",
    val pan: Float = 0f,
    val rate: Float = 1.0f
)

data class LiveRackConfig(
    val enabled: Boolean = false,
    val autoTuneToKey: Boolean = true,
    val harmonyEnabled: Boolean = false,
    val harmonyIntervalSt: Int = 4, // +3ra mayor por defecto
    val harmonyMix: Float = 0.42f,
    val monitorGain: Float = 0.85f
)

data class LiveRackTelemetry(
    val isRunning: Boolean = false,
    val latencyMs: Float = 0f,
    val inputRmsDb: Float = -60f,
    val outputPeakDb: Float = -60f,
    val liveF0Hz: Float = 0f,
    val correctedNoteLabel: String = "--",
    val framesProcessed: Long = 0L,
    val spectrumBands: List<Float> = emptyList()
)

data class WatermarkVerificationResult(
    val checked: Boolean = false,
    val detected: Boolean = false,
    val signatureHex: String = "",
    val matchesActiveModel: Boolean = false,
    val confidencePct: Float = 0f,
    val snrDb: Float = 0f,
    val summary: String = "Sin verificar"
)

enum class ScoreDynamic(val symbol: String, val gain: Float) {
    PP("pp", 0.52f),
    P("p", 0.68f),
    MP("mp", 0.82f),
    MF("mf", 0.96f),
    F("f", 1.14f),
    FF("ff", 1.32f)
}

enum class ScoreArticulation(val label: String, val symbol: String) {
    NONE("Normal", ""),
    STACCATO("Staccato", "·"),
    ACCENT("Acento", ">"),
    TENUTO("Tenuto", "—"),
    FERMATA("Calderón", "𝄐")
}

data class StaffNote(
    val id: Long,
    val step: Char, // C, D, E, F, G, A, B
    val alter: Int = 0, // -1, 0, +1
    val octave: Int = 4,
    val duration: NoteDuration = NoteDuration.NEGRA,
    val dotted: Boolean = false,
    val isRest: Boolean = false,
    val tieNext: Boolean = false,
    val lyric: String = "ah",
    val dynamic: ScoreDynamic = ScoreDynamic.MF,
    val articulation: ScoreArticulation = ScoreArticulation.NONE
) {
    fun effectiveBeats(): Float = if (dotted) duration.beats * 1.5f else duration.beats
    fun toMidi(): Int {
        val base = when (step.uppercaseChar()) {
            'C' -> 0; 'D' -> 2; 'E' -> 4; 'F' -> 5; 'G' -> 7; 'A' -> 9; 'B' -> 11; else -> 0
        }
        return ((octave + 1) * 12 + base + alter).coerceIn(36, 96)
    }
}

data class StaffVoice(
    val id: Int,
    val name: String,
    val clef: StaffClef = StaffClef.SOL,
    val assignedEnsembleId: String? = null,
    val notes: List<StaffNote> = emptyList()
)

data class StaffScore(
    val title: String = "Nocturno en Oro · Partitura Coral",
    val timeNum: Int = 4,
    val timeDen: Int = 4,
    val bpm: Int = 88,
    val keySignatureFifths: Int = 0, // -7..+7 (sostenidos positivos, bemoles negativos)
    val voices: List<StaffVoice> = listOf(
        StaffVoice(
            id = 1,
            name = "Soprano / Lead",
            clef = StaffClef.SOL,
            notes = listOf(
                StaffNote(1L, 'A', 0, 4, NoteDuration.NEGRA, lyric = "O", dynamic = ScoreDynamic.MF),
                StaffNote(2L, 'C', 0, 5, NoteDuration.NEGRA, lyric = "ro", dynamic = ScoreDynamic.MF),
                StaffNote(3L, 'E', 0, 5, NoteDuration.CORCHEA, lyric = "vi", dynamic = ScoreDynamic.F),
                StaffNote(4L, 'D', 0, 5, NoteDuration.CORCHEA, lyric = "vo", dynamic = ScoreDynamic.F),
                StaffNote(5L, 'C', 0, 5, NoteDuration.NEGRA, lyric = "en", articulation = ScoreArticulation.TENUTO),
                StaffNote(6L, 'B', 0, 4, NoteDuration.NEGRA, lyric = "la", dynamic = ScoreDynamic.MF),
                StaffNote(7L, 'A', 0, 4, NoteDuration.BLANCA, lyric = "voz", dynamic = ScoreDynamic.F, articulation = ScoreArticulation.FERMATA)
            )
        ),
        StaffVoice(
            id = 2,
            name = "Alto / Armonía",
            clef = StaffClef.SOL,
            notes = listOf(
                StaffNote(101L, 'E', 0, 4, NoteDuration.NEGRA, lyric = "O", dynamic = ScoreDynamic.MP),
                StaffNote(102L, 'A', 0, 4, NoteDuration.NEGRA, lyric = "ro", dynamic = ScoreDynamic.MP),
                StaffNote(103L, 'C', 0, 5, NoteDuration.CORCHEA, lyric = "vi", dynamic = ScoreDynamic.MF),
                StaffNote(104L, 'B', 0, 4, NoteDuration.CORCHEA, lyric = "vo", dynamic = ScoreDynamic.MF),
                StaffNote(105L, 'A', 0, 4, NoteDuration.NEGRA, lyric = "en"),
                StaffNote(106L, 'G', 1, 4, NoteDuration.NEGRA, lyric = "la"),
                StaffNote(107L, 'E', 0, 4, NoteDuration.BLANCA, lyric = "voz", articulation = ScoreArticulation.FERMATA)
            )
        ),
        StaffVoice(
            id = 3,
            name = "Bajo / Tenor",
            clef = StaffClef.FA,
            notes = listOf(
                StaffNote(201L, 'A', 0, 2, NoteDuration.BLANCA, lyric = "O", dynamic = ScoreDynamic.MF),
                StaffNote(202L, 'C', 0, 3, NoteDuration.NEGRA, lyric = "vi", dynamic = ScoreDynamic.MF),
                StaffNote(203L, 'D', 0, 3, NoteDuration.NEGRA, lyric = "vo"),
                StaffNote(204L, 'E', 0, 3, NoteDuration.BLANCA, lyric = "la", dynamic = ScoreDynamic.F),
                StaffNote(205L, 'A', 0, 2, NoteDuration.BLANCA, lyric = "voz", articulation = ScoreArticulation.FERMATA)
            )
        )
    )
)

package com.example

import com.example.audio.AcousticWatermarkEngine
import com.example.audio.VoiceAgentSynthesizer
import com.example.audio.VoiceDspEngine
import com.example.ml.ModelBinaryEngine
import com.example.ml.VoiceProfileTrainer
import com.example.model.BiomechDna
import com.example.model.DubLanguage
import com.example.model.EnsembleVoiceSlot
import com.example.model.ModelFormat
import com.example.model.ReverbSpace
import com.example.model.StaffScore
import com.example.model.VoiceDspSettings
import com.example.music.ScoreAndDocEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AurumVoxEngineTest {

    private fun generateSyntheticVoiceSignal(f0Hz: Float = 180f, durationSec: Float = 0.8f): FloatArray {
        val sr = VoiceDspEngine.TARGET_SAMPLE_RATE
        val n = (sr * durationSec).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sr
            val s = 0.55 * sin(2 * PI * f0Hz * t) +
                0.28 * sin(2 * PI * f0Hz * 2 * t) +
                0.14 * sin(2 * PI * f0Hz * 3 * t) +
                0.08 * sin(2 * PI * f0Hz * 4 * t)
            (s * 0.6).toFloat()
        }
    }

    @Test
    fun dspChain_sixStageMastering_broadcastLufs_andKeyDetection() {
        val raw = generateSyntheticVoiceSignal(f0Hz = 220f, durationSec = 0.7f) // A3 = 220 Hz
        val detected = VoiceDspEngine.detectPitchYin(raw.copyOfRange(2048, 4096))
        assertTrue("Expected F0 near 220 Hz, got $detected", abs(detected - 220f) < 6f)

        val settings = VoiceDspSettings(
            preampGainDb = 2.0f,
            pitchShiftSemitones = 2.0f,
            formantShiftSemitones = -1.5f,
            eqLowDb = 2.5f,
            eqHighMidDb = 3.0f,
            fetOptoAmountPct = 60f,
            deEsserPct = 45f,
            tubeWarmth = 0.3f,
            reverbMix = 0.2f,
            reverbSpace = ReverbSpace.PLACA,
            truePeakCeilingDb = -1.0f
        )
        val res = VoiceDspEngine.processChain(raw, settings)
        assertEquals(raw.size, res.samples.size)
        assertEquals(0, res.nanSanitizedCount)
        assertTrue(res.samples.all { it.isFinite() })
        assertTrue("LUFS must be measured above -65", res.lufsIntegrated > -65f)
        assertTrue("True Peak must respect limiter ceiling", res.truePeakDbtp <= 0.2f)

        val key = VoiceDspEngine.detectMusicalKey(raw)
        assertTrue("Chroma must have 12 bins", key.chroma12.size == 12)
        assertTrue("Key confidence > 0", key.confidencePct > 0)
    }

    @Test
    fun binaryCodecs_roundTripGgufTfliteRigvoz04_andMultiModelStereoChoir() = runBlocking {
        val rawLead = generateSyntheticVoiceSignal(f0Hz = 165f, durationSec = 0.8f)
        val rawHarmony = generateSyntheticVoiceSignal(f0Hz = 247f, durationSec = 0.8f)

        val dnaLead = BiomechDna(f0Hz = 165f, rd = 0.82f, tractLengthCm = 17.8f, chestPct = 74f, squilloPct = 64f)
        val profLead = VoiceProfileTrainer.trainFromEditedVoice(
            profileName = "Voz_Lead_Aurum",
            editedSamples = rawLead,
            dspSettings = VoiceDspSettings(),
            dnaSeed = dnaLead,
            epochs = 12,
            onProgress = {}
        )
        val profHarm = VoiceProfileTrainer.trainFromEditedVoice(
            profileName = "Voz_Soprano_Coro",
            editedSamples = rawHarmony,
            dspSettings = VoiceDspSettings(),
            epochs = 10,
            onProgress = {}
        )

        assertTrue("Real voiced grains must be extracted", profLead.voicedGrains.isNotEmpty())
        assertTrue(profLead.nanCheckPassed)

        // 1. GGUF v3 Round-trip (including BiomechDna + real voiced grains)
        val ggufBytes = ModelBinaryEngine.buildGgufV3Bytes("Voz_Lead_Aurum", profLead)
        val (ggufInfo, restoredGguf) = ModelBinaryEngine.parseModelBytes("lead.gguf", ggufBytes)
        assertEquals(ModelFormat.GGUF, ggufInfo.format)
        assertEquals(3, ggufInfo.version)
        assertNotNull(restoredGguf)
        assertEquals(profLead.meanF0Hz, restoredGguf!!.meanF0Hz, 0.5f)
        assertEquals(dnaLead.tractLengthCm, restoredGguf.biomechDna.tractLengthCm, 0.05f)
        assertTrue("GGUF must preserve real voiced grains", restoredGguf.voicedGrains.isNotEmpty())

        // 2. TFLite TFL3 Round-trip
        val tflBytes = ModelBinaryEngine.buildTfliteBytes("Voz_Soprano_Coro", profHarm)
        val (tflInfo, restoredTfl) = ModelBinaryEngine.parseModelBytes("soprano.tflite", tflBytes)
        assertEquals(ModelFormat.TFLITE, tflInfo.format)
        assertNotNull(restoredTfl)
        assertTrue("TFLite must preserve real voiced grains", restoredTfl!!.voicedGrains.isNotEmpty())

        // 3. RIGVOZ04 (352 bytes + CRC32) Round-trip
        val rvzBytes = ModelBinaryEngine.buildRigvoz04Bytes("Voz_Lead_Aurum", profLead)
        assertEquals(352, rvzBytes.size)
        val (rvzInfo, restoredRvz) = ModelBinaryEngine.parseModelBytes("lead.rigvoz", rvzBytes)
        assertEquals(ModelFormat.RIGVOZ04, rvzInfo.format)
        assertNotNull(restoredRvz)
        assertEquals(profLead.meanF0Hz, restoredRvz!!.meanF0Hz, 0.5f)

        // 4. GGUF speaks & sings + Multi-Model Neural Choir renders Stereo 48 kHz
        val spoken = VoiceAgentSynthesizer.synthesizeSovereignSpeech(
            text = "[respira suave] Prueba de lectura con voz editada.",
            speakingRate = 1.0f,
            profile = restoredGguf,
            dspSettings = VoiceDspSettings()
        )
        assertTrue("GGUF speech must be non-empty", spoken.size > 15_000)
        assertTrue(spoken.all { it.isFinite() })

        val ensemble = listOf(
            EnsembleVoiceSlot("e1", "Lead", "lead.gguf", ModelFormat.GGUF, restoredGguf, "Lead", 0, 1.0f, -0.35f),
            EnsembleVoiceSlot("e2", "Soprano", "soprano.tflite", ModelFormat.TFLITE, restoredTfl, "+3ª", 2, 0.85f, 0.45f)
        )
        val (mixL, mixR) = VoiceAgentSynthesizer.synthesizeEnsembleStereo(
            ensemble = ensemble,
            fallbackProfile = restoredGguf,
            dspSettings = VoiceDspSettings(),
            baseNotes = VoiceAgentSynthesizer.SINGING_PRESETS.first().notes.take(3),
            lyrics = "O ro vi",
            bpm = 120,
            keyRoot = 9,
            scaleId = "menor",
            vibratoBoost = 1.0f,
            transposeSemitones = 0,
            staffScore = StaffScore()
        )
        assertTrue("Stereo choir L/R must be equal & non-empty", mixL.size > 20_000 && mixL.size == mixR.size)
        assertTrue(mixL.all { it.isFinite() } && mixR.all { it.isFinite() })
    }

    @Test
    fun scoreAndDocEngine_roundTripsMusicXml_andExtractsDocxText() {
        val originalScore = StaffScore()
        val xml = ScoreAndDocEngine.exportStaffScoreToMusicXml(originalScore)
        assertTrue(xml.contains("<score-partwise"))
        val (reparsed, melody) = ScoreAndDocEngine.parseScoreBytes("test.musicxml", xml.toByteArray(Charsets.UTF_8))
        assertEquals(originalScore.voices.size, reparsed.voices.size)
        assertTrue("Reparsed melody notes must be non-empty", melody.isNotEmpty())

        // Build a real in-memory DOCX ZIP with word/document.xml and verify extraction
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            val docXml = """<?xml version="1.0" encoding="UTF-8"?><w:document><w:body><w:p><w:r><w:t>Hola AurumVox desde DOCX real.</w:t></w:r></w:p></w:body></w:document>"""
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val (extracted, label) = ScoreAndDocEngine.extractDocumentText("prueba.docx", baos.toByteArray())
        assertTrue(label.contains("DOCX"))
        assertEquals("Hola AurumVox desde DOCX real.", extracted)
    }

    @Test
    fun flagshipFivePillars_watermarkDsss_multiSpeakerAudiobook_multilingualDub_andDiphoneBank() = runBlocking {
        // Build rich voice signal with breath/fricative bursts + voiced harmonics so Diphone Bank extracts grains
        val sr = VoiceDspEngine.TARGET_SAMPLE_RATE
        val raw = generateSyntheticVoiceSignal(f0Hz = 172f, durationSec = 1.4f)
        // Inject realistic unvoiced sibilant/breath frames into a small window
        var rng = 123456789
        for (i in 2048 until 7168) {
            rng = rng * 1103515245 + 12345
            val n = ((rng ushr 16) and 0x7FFF) / 16384f - 1f
            raw[i] = n * 0.055f // soft breath-like energy
        }
        val profile = VoiceProfileTrainer.trainFromEditedVoice(
            profileName = "Narrador_Aurum",
            editedSamples = raw,
            dspSettings = VoiceDspSettings(),
            epochs = 10,
            onProgress = {}
        )
        val bank = profile.diphoneBank
        assertTrue("Diphone bank naturalness score must be > 0", bank.naturalnessScorePct > 0f)

        // Pillar 5: DSSS Psychoacoustic Watermark embed + 16-bit PCM quantization survival + anti-deepfake verification
        val sha = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"
        val cleanCheck = AcousticWatermarkEngine.verifyWatermark(raw, sr, sha)
        assertFalse("Unwatermarked audio must not falsely verify", cleanCheck.detected)

        val (watermarked, sigHex) = AcousticWatermarkEngine.embedWatermark(raw, sha, sr)
        assertEquals("9F86D081", sigHex)
        // Simulate 16-bit PCM WAV round-trip quantization
        val pcm16RoundTrip = FloatArray(watermarked.size) { i ->
            val q = (watermarked[i].coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767)
            q / 32767f
        }
        val verified = AcousticWatermarkEngine.verifyWatermark(pcm16RoundTrip, sr, sha)
        assertTrue("Watermark must survive 16-bit PCM WAV export: ${verified.summary}", verified.detected)
        assertTrue("Recovered signature must match active model SHA-256", verified.matchesActiveModel)
        assertEquals("9F86D081", verified.signatureHex)

        // Pillar 2: Multi-Speaker Audiobook / Podcast Stereo Studio (-14 LUFS)
        val script = """
            NARRADOR: [epico] Bienvenidos al estudio soberano.
            ELENA: [susurro] Cada voz tiene su propio modelo neuronal.
        """.trimIndent()
        val slotA = EnsembleVoiceSlot("s1", "Narrador", "narr.gguf", ModelFormat.GGUF, profile, "Lead", 0, 1.0f, -0.35f)
        val slotB = EnsembleVoiceSlot("s2", "Elena", "elena.tflite", ModelFormat.TFLITE, profile, "+3ª", 2, 0.9f, 0.35f)
        val ensemble = listOf(slotA, slotB)
        val parsed = VoiceAgentSynthesizer.parseMultiSpeakerScript(script, ensemble)
        assertEquals(2, parsed.size)
        assertEquals("NARRADOR", parsed[0].speakerName)
        assertEquals("ELENA", parsed[1].speakerName)

        val (abL, abR, lufs) = VoiceAgentSynthesizer.synthesizeMultiSpeakerStudioStereo(
            lines = parsed,
            ensemble = ensemble,
            fallbackProfile = profile,
            dspSettings = VoiceDspSettings(),
            targetLufs = -14.0f
        )
        assertTrue("Audiobook stereo L/R must be non-empty & matched", abL.size > 20_000 && abL.size == abR.size)
        assertTrue("Audiobook must contain zero NaNs", abL.all { it.isFinite() } && abR.all { it.isFinite() })
        assertTrue("Broadcast LUFS must be near -14 LUFS (got $lufs)", lufs in -20.0f..-10.0f)

        // Pillar 3: 7-Language Voice-Preserving Dubbing with WSOLA duration sync
        val dubEn = VoiceAgentSynthesizer.synthesizeMultilingualDub(
            text = "Sovereign voice architecture with preserved timbre.",
            language = DubLanguage.EN,
            speakingRate = 1.0f,
            profile = profile,
            dspSettings = VoiceDspSettings(),
            targetDurationSec = 1.2f
        )
        assertTrue("Dubbed audio must be non-empty", dubEn.size > 20_000)
        assertTrue("Dubbed audio must contain zero NaNs", dubEn.all { it.isFinite() })
    }

    @Test
    fun liveHybridVoiceEngine_realTimePitchEchoSynthAndLatencyBudget() {
        val sr = VoiceDspEngine.TARGET_SAMPLE_RATE
        val baseF0 = 180f
        val raw = generateSyntheticVoiceSignal(f0Hz = baseF0, durationSec = 0.65f)
        val blockSize = 512

        // 1. Subir tono en vivo (+5 semitonos ≈ 240 Hz) con LiveVoiceDspProcessor
        val procUp = com.example.audio.LiveVoiceDspProcessor(sampleRate = sr, sourceBaseF0Hz = baseF0)
        val outUp = FloatArray(raw.size)
        val block = FloatArray(blockSize)
        val paramsUp = com.example.audio.LiveVoiceParams(
            dsp = VoiceDspSettings(pitchShiftSemitones = 5.0f, reverbMix = 0f),
            dna = BiomechDna(f0Hz = baseF0, vibratoPct = 0f),
            loopEnabled = true
        )
        var off = 0
        var writtenTotal = 0
        val t0 = System.nanoTime()
        while (writtenTotal + blockSize <= outUp.size) {
            val (nextOff, w) = procUp.processBlock(raw, off, block, blockSize, paramsUp)
            System.arraycopy(block, 0, outUp, writtenTotal, w)
            off = nextOff
            writtenTotal += w
        }
        val avgMsPerBlock = ((System.nanoTime() - t0) / 1_000_000.0) / (writtenTotal / blockSize).coerceAtLeast(1)
        val measuredUp = VoiceDspEngine.detectPitchYin(outUp.copyOfRange(sr / 4, sr / 4 + 2048), sr)
        assertTrue("Live pitch +5st must raise F0 above 215 Hz (got $measuredUp Hz)", measuredUp > 215f)
        assertTrue("Live block processing must be faster than 10.6ms budget (avg=${"%.2f".format(avgMsPerBlock)} ms)", avgMsPerBlock < 10.6)
        assertTrue("Live pitch-up audio must contain zero NaNs", outUp.all { it.isFinite() })

        // 2. Bajar tono en vivo moviendo únicamente Tono Base F0 Objetivo (180 Hz -> 125 Hz)
        val procDown = com.example.audio.LiveVoiceDspProcessor(sampleRate = sr, sourceBaseF0Hz = baseF0)
        val outDown = FloatArray(raw.size)
        val paramsDown = com.example.audio.LiveVoiceParams(
            dsp = VoiceDspSettings(pitchShiftSemitones = 0f, reverbMix = 0f),
            dna = BiomechDna(f0Hz = 125f, vibratoPct = 0f),
            loopEnabled = true
        )
        off = 0
        writtenTotal = 0
        while (writtenTotal + blockSize <= outDown.size) {
            val (nextOff, w) = procDown.processBlock(raw, off, block, blockSize, paramsDown)
            System.arraycopy(block, 0, outDown, writtenTotal, w)
            off = nextOff
            writtenTotal += w
        }
        val measuredDown = VoiceDspEngine.detectPitchYin(outDown.copyOfRange(sr / 4, sr / 4 + 2048), sr)
        assertTrue("Live F0 target 125 Hz must lower F0 below 150 Hz (got $measuredDown Hz)", measuredDown in 95f..150f)

        // 3. Pecho + Cabeza + Eco + todos los modos del Sintetizador Vocal (Vivo + Render HD)
        for (mode in com.example.model.VocalSynthMode.entries) {
            val dspCfg = VoiceDspSettings(
                pitchShiftSemitones = 2.0f,
                formantShiftSemitones = 1.5f,
                echoMix = 0.35f,
                echoTimeMs = 180f,
                echoFeedback = 0.45f,
                synthMode = mode,
                synthMix = if (mode == com.example.model.VocalSynthMode.OFF) 0f else 0.45f,
                synthDetuneSt = 0f,
                synthBrightness = 0.65f,
                reverbMix = 0.18f
            )
            val dnaCfg = BiomechDna(
                f0Hz = 200f,
                chestPct = 92f,
                headPct = 88f,
                squilloPct = 76f,
                tractLengthCm = 15.8f,
                rd = 1.25f,
                vibratoPct = 55f
            )
            val procMode = com.example.audio.LiveVoiceDspProcessor(sampleRate = sr, sourceBaseF0Hz = baseF0)
            val (_, w) = procMode.processBlock(raw, 0, block, blockSize, com.example.audio.LiveVoiceParams(dspCfg, dnaCfg, true))
            assertEquals(blockSize, w)
            assertTrue("Live block for $mode must be finite", block.all { it.isFinite() && it in -1f..1f })
        }

        // 4. Paridad HD Offline (processChain con F0 sincronizado + Eco + Sintetizador)
        val hdSettings = VoiceDspSettings(
            pitchShiftSemitones = 2.0f,
            echoMix = 0.32f,
            echoTimeMs = 210f,
            echoFeedback = 0.40f,
            synthMode = com.example.model.VocalSynthMode.CHOIR_HARMONY,
            synthMix = 0.42f,
            reverbMix = 0.16f
        )
        val hdRes = VoiceDspEngine.processChain(
            rawSamples = raw,
            settings = hdSettings,
            sampleRate = sr,
            dna = BiomechDna(f0Hz = 200f, chestPct = 85f, headPct = 80f),
            sourceBaseF0Hz = baseF0
        )
        assertEquals(raw.size, hdRes.samples.size)
        assertEquals(0, hdRes.nanSanitizedCount)
        assertTrue("HD render with Echo + Choir Synth must be finite", hdRes.samples.all { it.isFinite() })
    }
}

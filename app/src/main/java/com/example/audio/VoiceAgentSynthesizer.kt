package com.example.audio

import com.example.model.BiomechDna
import com.example.model.DubLanguage
import com.example.model.EnsembleVoiceSlot
import com.example.model.MelodyNote
import com.example.model.ScriptDialogueLine
import com.example.model.SingingPreset
import com.example.model.StaffScore
import com.example.model.StaffVoice
import com.example.model.TrainedVoiceProfile
import com.example.model.VoiceDspSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Agente Vocal Soberano V50.3 (48 kHz Float32 · LF + HNM + Fujisaki + PSOLA Real + Ensamble Multi-Modelo):
 * - Prioriza la VOZ REAL EDITADA del usuario (granos vocales PSOLA adaptativos + envolvente LPC/Formantes
 *   + pesos entrenados W[64x32]) para que su timbre predomine al hablar, leer documentos y cantar.
 * - Fuente glotal fisiológica Liljencrants-Fant (Rd -> Ra, Rk, Rg, Oq) + HNM + 4 resonadores físicos
 *   (Pecho, Máscara nasal, Cabeza, Squillo 3 kHz).
 * - Prosodia superposicional Fujisaki y etiquetas expresivas en línea:
 *   [respira suave], [respira profunda], [suspiro], [enfasis +2st], [registro M1|M2], [vibrato], [glissando].
 * - Motor Multi-Modelo (Coro / Ensamble Estéreo): cada pequeña red neuronal (.gguf / .tflite / .rigvoz)
 *   canta con su propia voz personalizada su línea armónica o su voz en la partitura del Compositor.
 */
object VoiceAgentSynthesizer {

    val SINGING_PRESETS: List<SingingPreset> = listOf(
        SingingPreset(
            id = "nocturno_oro",
            name = "Nocturno en Oro",
            bpm = 88,
            defaultLyrics = "O ro vi vo en la voz que can ta hoy",
            notes = listOf(
                MelodyNote(57, 1.0f, "A3", "O"),
                MelodyNote(60, 1.0f, "C4", "ro"),
                MelodyNote(64, 1.5f, "E4", "vi"),
                MelodyNote(67, 0.5f, "G4", "vo"),
                MelodyNote(65, 1.0f, "F4", "en"),
                MelodyNote(64, 1.0f, "E4", "la"),
                MelodyNote(62, 1.0f, "D4", "voz"),
                MelodyNote(64, 1.0f, "E4", "que"),
                MelodyNote(60, 1.0f, "C4", "can"),
                MelodyNote(57, 2.0f, "A3", "ta")
            )
        ),
        SingingPreset(
            id = "escala_aurea",
            name = "Escala Áurea",
            bpm = 104,
            defaultLyrics = "Do Re Mi Fa Sol La Si Do",
            notes = listOf(
                MelodyNote(60, 1.0f, "C4", "Do"),
                MelodyNote(62, 1.0f, "D4", "Re"),
                MelodyNote(64, 1.0f, "E4", "Mi"),
                MelodyNote(65, 1.0f, "F4", "Fa"),
                MelodyNote(67, 1.0f, "G4", "Sol"),
                MelodyNote(69, 1.0f, "A4", "La"),
                MelodyNote(71, 1.0f, "B4", "Si"),
                MelodyNote(72, 2.0f, "C5", "Do")
            )
        ),
        SingingPreset(
            id = "aria_soberana",
            name = "Aria Soberana",
            bpm = 80,
            defaultLyrics = "Luz de car bo no y o ro sin fin",
            notes = listOf(
                MelodyNote(62, 1.0f, "D4", "Luz"),
                MelodyNote(66, 1.0f, "F#4", "de"),
                MelodyNote(69, 1.5f, "A4", "car"),
                MelodyNote(71, 0.5f, "B4", "bo"),
                MelodyNote(69, 1.0f, "A4", "no"),
                MelodyNote(67, 1.0f, "G4", "y"),
                MelodyNote(66, 1.0f, "F#4", "o"),
                MelodyNote(64, 1.0f, "E4", "ro"),
                MelodyNote(62, 2.0f, "D4", "fin")
            )
        ),
        SingingPreset(
            id = "himno_coro",
            name = "Coral Soberano",
            bpm = 84,
            defaultLyrics = "Mi voz e ter na bri lla al can tar",
            notes = listOf(
                MelodyNote(55, 1.0f, "G3", "Mi"),
                MelodyNote(59, 1.0f, "B3", "voz"),
                MelodyNote(62, 1.0f, "D4", "e"),
                MelodyNote(67, 1.5f, "G4", "ter"),
                MelodyNote(66, 0.5f, "F#4", "na"),
                MelodyNote(64, 1.0f, "E4", "bri"),
                MelodyNote(62, 1.0f, "D4", "lla"),
                MelodyNote(59, 1.0f, "B3", "al"),
                MelodyNote(55, 2.0f, "G3", "tar")
            )
        )
    )

    private data class VowelFormants(val f1: Float, val f2: Float, val f3: Float, val f4: Float)
    private data class LfParams(val rd: Float, val ra: Float, val rk: Float, val rg: Float, val oq: Float)
    private data class ExpressiveEvent(
        val text: String,
        val breathSec: Float = 0f,
        val isSigh: Boolean = false,
        val emphasisSt: Float = 0f,
        val registerRd: Float? = null,
        val extraVibrato: Boolean = false
    )

    private val SPANISH_VOWELS = mapOf(
        'a' to VowelFormants(730f, 1180f, 2520f, 3550f),
        'e' to VowelFormants(510f, 1890f, 2580f, 3600f),
        'i' to VowelFormants(310f, 2280f, 2960f, 3750f),
        'o' to VowelFormants(490f, 890f, 2450f, 3450f),
        'u' to VowelFormants(340f, 760f, 2320f, 3380f),
        'm' to VowelFormants(310f, 1120f, 2340f, 3380f)
    )

    fun midiToHz(midi: Int): Float = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()

    fun midiToName(midi: Int): String {
        val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val octave = (midi / 12) - 1
        return "${names[midi.mod(12)]}$octave"
    }

    /**
     * Mapeo fisiológico Liljencrants-Fant (Fant 1995): Rd -> (Ra, Rk, Rg, Oq).
     * Rd bajo (~0.5) = voz de pecho M1 tensa y brillante; Rd alto (~1.7) = cabeza M2 / aireada.
     */
    private fun mapLfFromRd(rdIn: Float): LfParams {
        val rd = rdIn.coerceIn(0.35f, 2.2f)
        val ra = ((-1.0 + 4.8 * rd) / 100.0).toFloat().coerceIn(0.005f, 0.14f)
        val rk = ((22.4 + 11.8 * rd) / 100.0).toFloat().coerceIn(0.22f, 0.58f)
        val rg = (0.25 * (0.5 + 1.2 * rk) / (0.11 * rd / (0.5 + 1.2 * rk) - ra)).toFloat().coerceIn(0.65f, 1.55f)
        val oq = ((1.0 + rk) / (2.0 * rg)).toFloat().coerceIn(0.35f, 0.88f)
        return LfParams(rd, ra, rk, rg, oq)
    }

    /**
     * Modelo prosódico superposicional de Fujisaki (comando de frase + acentos tónicos).
     */
    private fun evaluateFujisaki(
        tSec: Float,
        durSec: Float,
        accentTimesSec: List<Float>,
        isQuestion: Boolean,
        isExclaim: Boolean
    ): Float {
        val alpha = 2.0
        val beta = 20.0
        val ap = if (isExclaim) 0.22 else 0.14
        val phrase = ap * alpha * alpha * tSec * exp(-alpha * tSec)
        var accent = 0.0
        for (ta in accentTimesSec) {
            val dt = tSec - ta
            if (dt > 0.0) {
                val g = 1.0 - (1.0 + beta * dt) * exp(-beta * dt)
                val decay = exp(-3.5 * dt)
                accent += 0.11 * g * decay
            }
        }
        val prog = (tSec / max(0.05f, durSec)).coerceIn(0f, 1f)
        val finalContour = when {
            isQuestion && prog > 0.72f -> 0.24 * ((prog - 0.72f) / 0.28f)
            !isQuestion && prog > 0.75f -> -0.14 * ((prog - 0.75f) / 0.25f)
            else -> 0.0
        }
        return (phrase + accent + finalContour).toFloat().coerceIn(-0.35f, 0.45f)
    }

    /**
     * Parsea etiquetas expresivas en línea:
     * [respira suave], [respira profunda], [suspiro], [enfasis +2st], [registro M1|M2], [vibrato], [glissando]
     */
    private fun parseExpressiveMarkup(rawText: String): List<ExpressiveEvent> {
        val regex = Regex("\\[([^\\]]+)\\]")
        val events = mutableListOf<ExpressiveEvent>()
        var lastEnd = 0
        var curEmphasis = 0f
        var curRd: Float? = null
        var curVib = false

        for (m in regex.findAll(rawText)) {
            val before = rawText.substring(lastEnd, m.range.first).trim()
            if (before.isNotEmpty()) {
                events.add(ExpressiveEvent(before, 0f, false, curEmphasis, curRd, curVib))
            }
            val tag = m.groupValues[1].trim().lowercase()
            when {
                tag.startsWith("respira") -> {
                    val dur = if ("profund" in tag) 0.38f else 0.20f
                    events.add(ExpressiveEvent("", breathSec = dur))
                }
                tag.startsWith("suspiro") -> {
                    events.add(ExpressiveEvent("", breathSec = 0.34f, isSigh = true))
                }
                tag.startsWith("enfasis") || tag.startsWith("énfasis") -> {
                    val num = Regex("[+-]?[0-9]+(?:\\.[0-9]+)?").find(tag)?.value?.toFloatOrNull() ?: 2f
                    curEmphasis = num.coerceIn(-6f, 6f)
                }
                tag.startsWith("registro") -> {
                    curRd = if ("m2" in tag || "cabeza" in tag) 1.55f else 0.72f
                }
                tag.startsWith("vibrato") -> curVib = true
                tag.startsWith("normal") || tag.startsWith("reset") -> {
                    curEmphasis = 0f; curRd = null; curVib = false
                }
            }
            lastEnd = m.range.last + 1
        }
        val tail = rawText.substring(lastEnd).trim()
        if (tail.isNotEmpty()) {
            events.add(ExpressiveEvent(tail, 0f, false, curEmphasis, curRd, curVib))
        }
        if (events.isEmpty() && rawText.isNotBlank()) {
            events.add(ExpressiveEvent(rawText.trim()))
        }
        return events
    }

    /**
     * Selecciona el grano real de la voz editada del usuario que mejor coincide con la vocal y F0 objetivo.
     */
    private fun selectBestUserGrain(
        profile: TrainedVoiceProfile,
        vowel: Char,
        targetF0: Float,
        fallbackIdx: Int
    ): Pair<FloatArray, Float>? {
        val grains = profile.voicedGrains
        if (grains.isEmpty()) return null
        val vMeta = profile.grainMetaVowels
        val fMeta = profile.grainMetaF0s

        var bestIdx = -1
        var bestScore = Float.MAX_VALUE
        for (i in grains.indices) {
            val g = grains[i]
            if (g.size < 128) continue
            val gVowel = if (i < vMeta.size) vMeta[i] else 'a'
            val gF0 = if (i < fMeta.size && fMeta[i] in 60f..550f) fMeta[i] else profile.meanF0Hz
            val vowelPenalty = if (gVowel == vowel) 0f else 1.35f
            val pitchDist = abs(ln(max(55f, gF0) / max(55f, targetF0)))
            val score = vowelPenalty + pitchDist
            if (score < bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        val chosen = if (bestIdx >= 0) bestIdx else (fallbackIdx % grains.size)
        val f0 = if (chosen < fMeta.size && fMeta[chosen] in 60f..550f) fMeta[chosen] else profile.meanF0Hz
        return grains[chosen] to f0
    }

    /**
     * Aplica pesos del adaptador entrenado W[64x32] para modular ganancias espectrales de los resonadores.
     */
    private fun neuralResonatorBias(profile: TrainedVoiceProfile, f0Hz: Float): FloatArray {
        val w = profile.adapterWeights
        if (w.size < 64 * 32) return floatArrayOf(1f, 1f, 1f, 1f)
        val x = FloatArray(64)
        for (k in 0 until min(17, profile.lpcCoeffs.size)) x[k] = profile.lpcCoeffs[k]
        x[17] = (f0Hz / 400f).coerceIn(0f, 2f)
        x[18] = 0.75f
        for (b in 0 until min(24, profile.melEnvelope24.size)) x[19 + b] = profile.melEnvelope24[b]

        val outBands = FloatArray(32)
        for (c in 0 until 32) {
            var z = 0f
            for (r in 0 until 64) z += x[r] * w[r * 32 + c]
            outBands[c] = 0.5f * (tanh(z.toDouble()).toFloat() + 1f)
        }
        val bLow = (0..7).map { outBands[it] }.average().toFloat()
        val bMid = (8..15).map { outBands[it] }.average().toFloat()
        val bPres = (16..23).map { outBands[it] }.average().toFloat()
        val bAir = (24..31).map { outBands[it] }.average().toFloat()
        return floatArrayOf(
            (0.75f + bLow * 0.55f).coerceIn(0.65f, 1.45f),
            (0.75f + bMid * 0.55f).coerceIn(0.65f, 1.45f),
            (0.75f + bPres * 0.55f).coerceIn(0.65f, 1.45f),
            (0.75f + bAir * 0.55f).coerceIn(0.65f, 1.45f)
        )
    }

    fun synthesizeSingleNote(
        midi: Int,
        vowel: Char,
        profile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        dnaOverride: BiomechDna? = null,
        durationSec: Float = 0.85f
    ): FloatArray {
        val note = MelodyNote(midi, 1f, midiToName(midi), vowel.toString())
        val bpm = (60f / durationSec).roundToInt().coerceIn(40, 180)
        return synthesizeSinging(
            lyrics = vowel.toString(),
            notes = listOf(note),
            bpm = bpm,
            vibratoBoost = 1.0f,
            transposeSemitones = 0,
            profile = profile,
            dspSettings = dspSettings,
            dnaOverride = dnaOverride,
            autoOctaveSnap = false
        )
    }

    /**
     * Sintetiza canto con PREDOMINIO DE LA VOZ REAL EDITADA DEL USUARIO (PSOLA adaptativo de onda completa
     * sobre sus granos reales + LF/HNM fisiológico + resonadores pecho/máscara/squillo/cabeza + pesos W[64x32]).
     * Soporta curvas Melodyne por nota (pitchFineCents, psGain, rdOverride, tractShift).
     */
    fun synthesizeSinging(
        lyrics: String,
        notes: List<MelodyNote>,
        bpm: Int,
        vibratoBoost: Float,
        transposeSemitones: Int,
        profile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        dnaOverride: BiomechDna? = null,
        autoOctaveSnap: Boolean = true,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ): FloatArray {
        if (notes.isEmpty()) return FloatArray(0)
        val syllables = splitIntoSyllables(lyrics)
        val secPerBeat = 60f / bpm.coerceIn(40, 210)
        val dna = dnaOverride ?: profile.biomechDna

        val tractScale = (17.0f / dna.tractLengthCm.coerceIn(13.5f, 19.5f))
        val userScaleF1 = ((profile.formantsHz.getOrElse(0) { 580f } / 580f) * tractScale).coerceIn(0.72f, 1.42f)
        val userScaleF2 = ((profile.formantsHz.getOrElse(1) { 1520f } / 1520f) * tractScale).coerceIn(0.72f, 1.42f)
        val userScaleF3 = ((profile.formantsHz.getOrElse(2) { 2580f } / 2580f) * tractScale).coerceIn(0.76f, 1.34f)
        val userScaleF4 = ((profile.formantsHz.getOrElse(3) { 3620f } / 3620f) * tractScale).coerceIn(0.78f, 1.30f)

        val octaveSnap = if (autoOctaveSnap) {
            val meanNoteMidi = notes.map { it.midi }.average().toFloat()
            val userCenterMidi = (69.0 + 12.0 * ln((profile.meanF0Hz.coerceIn(75f, 440f) / 440.0)) / ln(2.0)).toFloat()
            (((userCenterMidi - meanNoteMidi) / 12f).roundToInt() * 12).coerceIn(-12, 12)
        } else 0
        val totalTranspose = octaveSnap + transposeSemitones

        val totalBeats = notes.sumOf { it.beats.toDouble() }.toFloat()
        val totalSamples = ((totalBeats * secPerBeat + 0.40f) * sampleRate).roundToInt().coerceAtMost(sampleRate * 65)
        val out = FloatArray(totalSamples)

        val f1Filter = VoiceDspEngine.BiquadFilter()
        val f2Filter = VoiceDspEngine.BiquadFilter()
        val f3Filter = VoiceDspEngine.BiquadFilter()
        val f4Filter = VoiceDspEngine.BiquadFilter()
        val chestFilter = VoiceDspEngine.BiquadFilter().apply { setPeaking(175f, sampleRate, ((dna.chestPct - 50f) * 0.16f).coerceIn(-6f, 8f), 0.9f) }
        val maskFilter = VoiceDspEngine.BiquadFilter().apply { setPeaking(1250f, sampleRate, ((dna.maskPct - 50f) * 0.14f).coerceIn(-5f, 7f), 1.4f) }
        val squilloFilter = VoiceDspEngine.BiquadFilter().apply { setPeaking(3050f, sampleRate, ((dna.squilloPct - 45f) * 0.16f).coerceIn(-5f, 8f), 1.8f) }
        val headFilter = VoiceDspEngine.BiquadFilter().apply { setHighShelf(4600f, sampleRate, ((dna.headPct - 50f) * 0.14f).coerceIn(-5f, 7f), 0.8f) }
        val consFilter = VoiceDspEngine.BiquadFilter()

        var phase = 0.0
        var prevGlot = 0f
        var prevFreq = midiToHz(notes.first().midi + totalTranspose)
        var noiseSeed = 0x5EED1234
        fun nextWhite(): Float {
            noiseSeed = noiseSeed * 1664525 + 1013904223
            return ((noiseSeed ushr 8) / 8388608f) - 1f
        }

        val neuralBias = neuralResonatorBias(profile, profile.meanF0Hz)
        val breathRatio = (0.24f * exp(-profile.hnrDb / 14.0).toFloat() + (dna.registerPct / 100f) * 0.06f).coerceIn(0.02f, 0.24f)
        val harmonics = profile.harmonicAmps
        val vibRate = profile.vibratoRateHz.coerceIn(4.2f, 7.0f)
        val baseVibSemis = (profile.vibratoDepthCents / 100f * vibratoBoost * (0.4f + dna.vibratoPct / 80f)).coerceIn(0f, 0.85f)
        val psScale = (dna.supportPs / 75f).coerceIn(0.45f, 1.45f)

        var cursor = 0
        for (nIdx in notes.indices) {
            val note = notes[nIdx]
            val syl = note.syllable.ifBlank { syllables[nIdx % syllables.size] }
            val vowelChar = extractDominantVowel(syl)
            val hasFricativeLead = syl.firstOrNull()?.lowercaseChar() in setOf('s', 'f', 'z', 'c', 'x', 'j', 'h')
            val hasPlosiveLead = syl.firstOrNull()?.lowercaseChar() in setOf('p', 't', 'k', 'b', 'd', 'g')

            val noteTractShift = 2.0.pow(note.tractShift / 12.0).toFloat()
            val baseVowel = SPANISH_VOWELS[vowelChar] ?: SPANISH_VOWELS['a']!!
            val targetF1 = (baseVowel.f1 * userScaleF1 * noteTractShift).coerceIn(230f, 1150f)
            val targetF2 = (baseVowel.f2 * userScaleF2 * noteTractShift).coerceIn(650f, 2900f)
            val targetF3 = (baseVowel.f3 * userScaleF3 * noteTractShift).coerceIn(1900f, 3600f)
            val targetF4 = (baseVowel.f4 * userScaleF4 * noteTractShift).coerceIn(2850f, 4600f)

            f1Filter.setBandPassResonator(targetF1, 74f, sampleRate)
            f2Filter.setBandPassResonator(targetF2, 112f, sampleRate)
            f3Filter.setBandPassResonator(targetF3, 155f, sampleRate)
            f4Filter.setBandPassResonator(targetF4, 215f, sampleRate)
            consFilter.setBandPassResonator(if (syl.startsWith("s", true)) 5600f else 2850f, 1200f, sampleRate)

            val noteDurSec = (note.beats * secPerBeat).coerceAtLeast(0.06f)
            val noteSamples = (noteDurSec * sampleRate).roundToInt().coerceAtLeast(1400)
            val targetFreq = (midiToHz(note.midi + totalTranspose) * 2.0.pow(note.pitchFineCents / 1200.0).toFloat()).coerceIn(62f, 1050f)
            val lf = mapLfFromRd(if (note.rdOverride > 0.2f) note.rdOverride else dna.rd)

            // 1. Capa predominante: PSOLA adaptativo sobre el grano REAL editado del usuario
            val userGrainPair = selectBestUserGrain(profile, vowelChar, targetFreq, nIdx)
            val realUserLayer: FloatArray? = if (userGrainPair != null) {
                val (grainPcm, grainF0) = userGrainPair
                val marks = VoiceDspEngine.detectPitchMarks(grainPcm, sampleRate, grainF0)
                val psola = if (abs(ln(targetFreq / max(55f, grainF0)) / ln(2.0)) < 0.08) {
                    VoiceDspEngine.extendDirectPingPong(grainPcm, sampleRate, noteDurSec, 14f, 52f)
                } else {
                    VoiceDspEngine.psolaFullWave(grainPcm, marks, sampleRate, targetFreq, noteDurSec, 14f, 52f)
                }
                // Moldeo vocal sutil para articular la vocal exacta sin perder la identidad real del usuario
                val vShape1 = VoiceDspEngine.BiquadFilter().apply { setPeaking(targetF1, sampleRate, 4.8f, 3.0f) }
                val vShape2 = VoiceDspEngine.BiquadFilter().apply { setPeaking(targetF2, sampleRate, 4.2f, 3.4f) }
                for (i in psola.indices) {
                    psola[i] = vShape2.process(vShape1.process(psola[i]))
                }
                psola
            } else null

            val portamentoLen = min(noteSamples / 5, (sampleRate * 0.042f).roundToInt())
            val consLen = if (hasFricativeLead) (sampleRate * 0.052f).roundToInt() else if (hasPlosiveLead) (sampleRate * 0.020f).roundToInt() else 0
            val noteGain = note.psGain.coerceIn(0.35f, 1.55f) * psScale

            for (i in 0 until noteSamples) {
                val outIdx = cursor + i
                if (outIdx >= out.size) break
                val tSec = i.toFloat() / sampleRate
                val frac = i.toFloat() / noteSamples

                val glide = if (i < portamentoLen) i.toFloat() / portamentoLen.coerceAtLeast(1) else 1f
                val baseF = prevFreq + (targetFreq - prevFreq) * glide
                val vibEnv = ((tSec - 0.10f) / 0.20f).coerceIn(0f, 1f)
                val vibFactor = 2.0.pow((sin(2.0 * PI * vibRate * tSec) * baseVibSemis * vibEnv) / 12.0).toFloat()
                val instF0 = (baseF * vibFactor).coerceIn(58f, 1180f)

                val attackLen = sampleRate * 0.028f
                val releaseLen = sampleRate * 0.068f
                val env = when {
                    i < attackLen -> i / attackLen
                    i > noteSamples - releaseLen -> ((noteSamples - i) / releaseLen).coerceAtLeast(0f)
                    else -> 1f - 0.06f * frac
                }

                var sample = 0f
                if (i < consLen) {
                    val cEnv = sin(PI * i / consLen).toFloat()
                    sample += consFilter.process(nextWhite()) * cEnv * (if (hasFricativeLead) 0.45f else 0.62f)
                }

                // 2. Capa fisiológica LF + HNM (da dicción cristalina y brillo cantante con los armónicos del modelo)
                phase += instF0 / sampleRate
                if (phase >= 1.0) phase -= 1.0
                val p = phase.toFloat()
                val lfPulse = if (p < lf.oq) {
                    val u = p / lf.oq
                    (sin(PI * u) * exp(1.35 * (u - 0.5) / max(0.35f, lf.rd))).toFloat()
                } else {
                    val u = (p - lf.oq) / max(0.02f, 1f - lf.oq)
                    (-0.42f * exp(-u / max(0.015f, lf.ra))).toFloat()
                }

                var harmSum = 0f
                val maxH = min(harmonics.size, (sampleRate * 0.36f / instF0).toInt().coerceAtLeast(1))
                val twoPiP = 2.0 * PI * phase
                for (h in 1..min(maxH, 16)) {
                    harmSum += harmonics[h - 1] * sin(twoPiP * h).toFloat()
                }
                harmSum /= (1f + min(maxH, 16) * 0.22f)

                val glottalRaw = lfPulse * 0.55f + harmSum * 0.45f + nextWhite() * breathRatio
                val lipRad = glottalRaw - 0.94f * prevGlot // Radiación labial R(z)
                prevGlot = glottalRaw

                val formantSum =
                    f1Filter.process(lipRad) * 1.15f * neuralBias[0] +
                    f2Filter.process(lipRad) * 0.88f * neuralBias[1] +
                    f3Filter.process(lipRad) * 0.46f * neuralBias[2] +
                    f4Filter.process(lipRad) * 0.26f * neuralBias[3]

                val blended = if (realUserLayer != null && i < realUserLayer.size) {
                    // 70% onda real PSOLA de la voz editada del usuario + 30% articulación LF/HNM
                    realUserLayer[i] * 0.72f + formantSum * 0.34f
                } else {
                    formantSum * 0.85f
                }

                val resonant = headFilter.process(squilloFilter.process(maskFilter.process(chestFilter.process(blended))))
                sample += resonant * env * noteGain
                out[outIdx] = (out[outIdx] + sample * 0.74f).coerceIn(-1.6f, 1.6f)
            }
            prevFreq = targetFreq
            cursor += noteSamples
        }

        val masterDsp = dspSettings.copy(
            pitchShiftSemitones = 0f,
            formantShiftSemitones = 0f,
            noiseGateDb = -82f,
            reverbMix = dspSettings.reverbMix.coerceAtLeast(0.14f)
        )
        val processed = VoiceDspEngine.processChain(out, masterDsp, sampleRate).samples
        normalizePeak(processed, 0.88f)
        return processed
    }

    /**
     * Sintetizador de Habla y Lectura de Documentos 100% Soberano (GGUF / TFLite / RIGVOZ04):
     * Combina granos reales editados del usuario (PSOLA/directo) + LF/HNM + prosodia Fujisaki + etiquetas [respira]/[suspiro]/[enfasis].
     */
    fun synthesizeSovereignSpeech(
        text: String,
        speakingRate: Float,
        profile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        dnaOverride: BiomechDna? = null,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ): FloatArray {
        val clean = text.trim()
        if (clean.isEmpty()) return FloatArray(0)
        val events = parseExpressiveMarkup(clean)
        val dna = dnaOverride ?: profile.biomechDna

        val tractScale = (17.0f / dna.tractLengthCm.coerceIn(13.5f, 19.5f))
        val userScaleF1 = ((profile.formantsHz.getOrElse(0) { 580f } / 580f) * tractScale).coerceIn(0.72f, 1.42f)
        val userScaleF2 = ((profile.formantsHz.getOrElse(1) { 1520f } / 1520f) * tractScale).coerceIn(0.72f, 1.42f)
        val userScaleF3 = ((profile.formantsHz.getOrElse(2) { 2580f } / 2580f) * tractScale).coerceIn(0.76f, 1.34f)
        val userScaleF4 = ((profile.formantsHz.getOrElse(3) { 3620f } / 3620f) * tractScale).coerceIn(0.78f, 1.30f)

        val baseF0 = (dna.f0Hz.takeIf { it in 65f..420f } ?: profile.meanF0Hz).coerceIn(75f, 380f)
        val rate = speakingRate.coerceIn(0.65f, 1.65f)
        val neuralBias = neuralResonatorBias(profile, baseF0)

        val pieces = mutableListOf<FloatArray>()
        var seed = 0x13579BDF
        fun white(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8) / 8388608f) - 1f
        }

        val f1Filter = VoiceDspEngine.BiquadFilter()
        val f2Filter = VoiceDspEngine.BiquadFilter()
        val f3Filter = VoiceDspEngine.BiquadFilter()
        val f4Filter = VoiceDspEngine.BiquadFilter()
        val noiseFilter = VoiceDspEngine.BiquadFilter()
        val breathFilter = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(1800f, 1600f, sampleRate) }
        val chestFilter = VoiceDspEngine.BiquadFilter().apply { setPeaking(175f, sampleRate, ((dna.chestPct - 50f) * 0.14f).coerceIn(-6f, 7f), 0.9f) }
        val squilloFilter = VoiceDspEngine.BiquadFilter().apply { setPeaking(3000f, sampleRate, ((dna.squilloPct - 45f) * 0.14f).coerceIn(-5f, 7f), 1.6f) }

        val harmonics = profile.harmonicAmps
        val breathRatio = (0.22f * exp(-profile.hnrDb / 14.0).toFloat()).coerceIn(0.02f, 0.22f)
        var phase = 0.0
        var prevGlot = 0f

        for (ev in events) {
            if (ev.breathSec > 0f) {
                val nB = (ev.breathSec * sampleRate).roundToInt().coerceAtLeast(512)
                val bBuf = FloatArray(nB)
                for (i in 0 until nB) {
                    val env = sin(PI * i / nB).toFloat()
                    val tone = if (ev.isSigh) sin(2.0 * PI * baseF0 * 0.85 * i / sampleRate).toFloat() * 0.12f else 0f
                    bBuf[i] = (breathFilter.process(white()) * 0.16f + tone) * env
                }
                pieces.add(bBuf)
                continue
            }

            val segText = ev.text.take(900) // Tope seguro por bloque
            val isQuestion = segText.endsWith("?")
            val isExclaim = segText.endsWith("!")
            val emphFactor = 2.0.pow(ev.emphasisSt / 12.0).toFloat()
            val lf = mapLfFromRd(ev.registerRd ?: dna.rd)

            val segments = mutableListOf<Triple<Char, Float, Boolean>>()
            val accentTimes = mutableListOf<Float>()
            var accTime = 0f
            var wordCharIdx = 0
            for (ch in segText.lowercase()) {
                val mapped = stripAccent(ch)
                val isAccentedVowel = ch in "áéíóú"
                when {
                    mapped in "aeiou" -> {
                        val d = (if (isAccentedVowel) 0.115f else 0.092f) / rate
                        if (isAccentedVowel || wordCharIdx == 1) accentTimes.add(accTime)
                        segments.add(Triple(mapped, d, true))
                        accTime += d
                        wordCharIdx++
                    }
                    mapped in "lmnrvy" -> {
                        val d = 0.060f / rate; segments.add(Triple(mapped, d, false)); accTime += d; wordCharIdx++
                    }
                    mapped in "sfzjhx" -> {
                        val d = 0.068f / rate; segments.add(Triple(mapped, d, false)); accTime += d; wordCharIdx++
                    }
                    mapped in "ptkbdgcq" -> {
                        val d = 0.042f / rate; segments.add(Triple(mapped, d, false)); accTime += d; wordCharIdx++
                    }
                    mapped == ' ' -> {
                        val d = 0.044f / rate; segments.add(Triple(' ', d, false)); accTime += d; wordCharIdx = 0
                    }
                    mapped == ',' || mapped == ';' -> {
                        val d = 0.155f / rate; segments.add(Triple(' ', d, false)); accTime += d; wordCharIdx = 0
                    }
                    mapped == '.' || mapped == '!' || mapped == '?' -> {
                        val d = 0.240f / rate; segments.add(Triple(' ', d, false)); accTime += d; wordCharIdx = 0
                    }
                }
            }
            if (segments.isEmpty()) continue
            val totalDur = accTime.coerceAtLeast(0.1f)
            val totalSamples = ((totalDur + 0.18f) * sampleRate).roundToInt().coerceAtMost(sampleRate * 45)
            val buf = FloatArray(totalSamples)
            var cursor = 0

            // Coarticulación difónica real: estado continuo de formantes entre fonemas contiguos
            fun phonemeFormants(c: Char): VowelFormants = when (c) {
                'a', 'e', 'i', 'o', 'u' -> SPANISH_VOWELS[c]!!
                'm', 'n' -> SPANISH_VOWELS['m']!!
                'l' -> VowelFormants(410f, 1380f, 2650f, 3550f)
                'r' -> VowelFormants(450f, 1320f, 1980f, 3420f)
                'b', 'p' -> VowelFormants(260f, 760f, 2150f, 3300f)   // Locus bilabial
                'd', 't', 's', 'z' -> VowelFormants(310f, 1780f, 2620f, 3580f) // Locus alveolar
                'g', 'k', 'c', 'q' -> VowelFormants(300f, 1950f, 2400f, 3450f) // Locus velar
                'f', 'v' -> VowelFormants(330f, 1120f, 2320f, 3400f)  // Locus labiodental
                else -> VowelFormants(420f, 1520f, 2520f, 3500f)
            }

            val maskResFilter = VoiceDspEngine.BiquadFilter().apply {
                setPeaking(1350f, sampleRate, ((dna.maskPct - 52f) * 0.14f).coerceIn(-6f, 7f), 1.35f)
            }
            val headResFilter = VoiceDspEngine.BiquadFilter().apply {
                setHighShelf(4400f, sampleRate, ((dna.headPct - 58f) * 0.14f).coerceIn(-6f, 7f), 0.85f)
            }

            var curF1 = (520f * userScaleF1).coerceIn(220f, 1100f)
            var curF2 = (1480f * userScaleF2).coerceIn(650f, 2850f)
            var curF3 = (2520f * userScaleF3).coerceIn(1850f, 3550f)
            var curF4 = (3520f * userScaleF4).coerceIn(2800f, 4500f)
            var jitterLfo = 0.0

            for (idx in segments.indices) {
                val (ch, durSec, isVowel) = segments[idx]
                val segLen = (durSec * sampleRate).roundToInt().coerceAtLeast(280)
                val tMid = cursor.toFloat() / sampleRate
                val fuji = evaluateFujisaki(tMid, totalDur, accentTimes, isQuestion, isExclaim)
                val segF0 = (baseF0 * emphFactor * exp(fuji.toDouble()).toFloat()).coerceIn(65f, 440f)
                val nextCh = segments.getOrNull(idx + 1)?.first ?: ' '

                if (ch == ' ') {
                    cursor += segLen
                    continue
                }

                if (isVowel || ch in "lmnrvy") {
                    val vTarget = phonemeFormants(ch)
                    val targetF1 = (vTarget.f1 * userScaleF1).coerceIn(220f, 1100f)
                    val targetF2 = (vTarget.f2 * userScaleF2).coerceIn(650f, 2850f)
                    val targetF3 = (vTarget.f3 * userScaleF3).coerceIn(1850f, 3550f)
                    val targetF4 = (vTarget.f4 * userScaleF4).coerceIn(2800f, 4500f)

                    val nextForm = if (nextCh != ' ') phonemeFormants(nextCh) else vTarget
                    val nextF1 = (nextForm.f1 * userScaleF1).coerceIn(220f, 1100f)
                    val nextF2 = (nextForm.f2 * userScaleF2).coerceIn(650f, 2850f)

                    val entryF1 = curF1
                    val entryF2 = curF2
                    val entryF3 = curF3
                    val entryF4 = curF4

                    // Grano real editado del usuario para predominio tímbrico auténtico
                    val userGrainLayer: FloatArray? = if (isVowel) {
                        selectBestUserGrain(profile, ch, segF0, idx)?.let { (gPcm, gF0) ->
                            val raw = if (abs(ln(segF0 / max(55f, gF0)) / ln(2.0)) < 0.14) {
                                VoiceDspEngine.extendDirectPingPong(gPcm, sampleRate, durSec, 8f, 16f)
                            } else {
                                val marks = VoiceDspEngine.detectPitchMarks(gPcm, sampleRate, gF0)
                                VoiceDspEngine.psolaFullWave(gPcm, marks, sampleRate, segF0, durSec, 8f, 16f)
                            }
                            val s1 = VoiceDspEngine.BiquadFilter().apply { setPeaking(targetF1, sampleRate, 5.4f, 2.6f) }
                            val s2 = VoiceDspEngine.BiquadFilter().apply { setPeaking(targetF2, sampleRate, 4.8f, 3.0f) }
                            for (k in raw.indices) raw[k] = s2.process(s1.process(raw[k]))
                            raw
                        }
                    } else null

                    val ampScale = when {
                        isVowel -> 0.96f
                        ch == 'm' || ch == 'n' -> 0.56f
                        ch == 'r' -> 0.60f
                        else -> 0.54f
                    }
                    val f2Weight = if (ch == 'm' || ch == 'n') 0.36f else 0.88f

                    for (i in 0 until segLen) {
                        val outIdx = cursor + i
                        if (outIdx >= buf.size) break
                        val frac = i.toFloat() / max(1, segLen - 1)

                        // Transición difónica suave cada 64 muestras (1.3 ms):
                        // 0..25% desliza desde locus previo -> 25..78% núcleo vocal -> 78..100% anticipa siguiente fonema
                        if (i % 64 == 0) {
                            val f1Now: Float
                            val f2Now: Float
                            val f3Now: Float
                            val f4Now: Float
                            when {
                                frac < 0.26f -> {
                                    val u = (frac / 0.26f).coerceIn(0f, 1f)
                                    val s = u * u * (3f - 2f * u)
                                    f1Now = entryF1 + (targetF1 - entryF1) * s
                                    f2Now = entryF2 + (targetF2 - entryF2) * s
                                    f3Now = entryF3 + (targetF3 - entryF3) * s
                                    f4Now = entryF4 + (targetF4 - entryF4) * s
                                }
                                frac > 0.78f && nextCh != ' ' -> {
                                    val u = ((frac - 0.78f) / 0.22f).coerceIn(0f, 1f) * 0.48f
                                    f1Now = targetF1 + (nextF1 - targetF1) * u
                                    f2Now = targetF2 + (nextF2 - targetF2) * u
                                    f3Now = targetF3
                                    f4Now = targetF4
                                }
                                else -> {
                                    f1Now = targetF1
                                    f2Now = targetF2
                                    f3Now = targetF3
                                    f4Now = targetF4
                                }
                            }
                            curF1 = f1Now; curF2 = f2Now; curF3 = f3Now; curF4 = f4Now
                            val bw1 = if (ch == 'm' || ch == 'n') 130f else 82f
                            f1Filter.setBandPassResonator(f1Now, bw1, sampleRate)
                            f2Filter.setBandPassResonator(f2Now, 118f, sampleRate)
                            f3Filter.setBandPassResonator(f3Now, 165f, sampleRate)
                            f4Filter.setBandPassResonator(f4Now, 220f, sampleRate)
                        }

                        // Envolvente orgánica + golpe alveolar para 'r'
                        var env = sin(PI * frac).toFloat().pow(0.36f)
                        if (ch == 'r' && frac in 0.35f..0.62f) {
                            env *= 0.22f
                        }

                        // Micro-jitter y shimmer fisiológico realista (evita sonido sintético rígido)
                        jitterLfo += 2.0 * PI * 19.3 / sampleRate
                        val microJitter = 1.0f + (sin(jitterLfo).toFloat() * 0.0038f + white() * 0.0016f)
                        val shimmer = 1.0f + sin(jitterLfo * 0.67).toFloat() * 0.025f
                        val vib = if (ev.extraVibrato) 2.0.pow(sin(2.0 * PI * 5.6 * i / sampleRate) * 0.25 / 12.0).toFloat() else 1f
                        phase += (segF0 * vib * microJitter) / sampleRate
                        if (phase >= 1.0) phase -= 1.0
                        val p = phase.toFloat()
                        val lfPulse = if (p < lf.oq) {
                            val u = p / lf.oq
                            (sin(PI * u) * exp(1.3 * (u - 0.5) / max(0.35f, lf.rd))).toFloat()
                        } else {
                            (-0.40f * exp(-((p - lf.oq) / max(0.02f, 1f - lf.oq)) / max(0.015f, lf.ra))).toFloat()
                        }
                        var hSum = 0f
                        val maxH = min(14, harmonics.size)
                        val twoPiP = 2.0 * PI * phase
                        for (h in 1..maxH) hSum += harmonics[h - 1] * sin(twoPiP * h).toFloat()
                        val glot = (lfPulse * 0.50f + (hSum / (1f + maxH * 0.22f)) * 0.50f) * shimmer + white() * breathRatio
                        val lip = glot - 0.94f * prevGlot
                        prevGlot = glot

                        val fSum = f1Filter.process(lip) * 1.15f * neuralBias[0] +
                            f2Filter.process(lip) * f2Weight * neuralBias[1] +
                            f3Filter.process(lip) * 0.46f * neuralBias[2] +
                            f4Filter.process(lip) * 0.24f * neuralBias[3]

                        val y = if (userGrainLayer != null && i < userGrainLayer.size) {
                            userGrainLayer[i] * 0.72f + fSum * 0.36f
                        } else fSum * 0.88f
                        val shaped = headResFilter.process(squilloFilter.process(maskResFilter.process(chestFilter.process(y))))
                        buf[outIdx] = (buf[outIdx] + shaped * env * ampScale).coerceIn(-1.6f, 1.6f)
                    }
                } else {
                    // Consonantes oclusivas (sordas p/t/k/c/q y sonoras b/d/g con barra vocal) + fricativas multibanda
                    val cLocus = phonemeFormants(ch)
                    curF1 = (cLocus.f1 * userScaleF1).coerceIn(220f, 1100f)
                    curF2 = (cLocus.f2 * userScaleF2).coerceIn(650f, 2850f)

                    val centerFreq = when (ch) {
                        's', 'z', 'x' -> 5600f
                        'f', 'h', 'j' -> 3100f
                        't', 'd' -> 3500f
                        'p', 'b' -> 1350f
                        else -> 2400f
                    }
                    val bwFreq = when (ch) {
                        's', 'z', 'x' -> 1600f
                        'p', 'b' -> 900f
                        else -> 1300f
                    }
                    noiseFilter.setBandPassResonator(centerFreq, bwFreq, sampleRate)
                    val isPlosive = ch in "ptkbdgcq"
                    val isVoicedStop = ch in "bdg"
                    val bank = profile.diphoneBank
                    val userConsonantGrain: FloatArray? = if (isPlosive && bank.plosiveGrains.isNotEmpty()) {
                        bank.plosiveGrains[idx % bank.plosiveGrains.size]
                    } else if (!isPlosive && bank.fricativeGrains.isNotEmpty()) {
                        bank.fricativeGrains[idx % bank.fricativeGrains.size]
                    } else null

                    for (i in 0 until segLen) {
                        val outIdx = cursor + i
                        if (outIdx >= buf.size) break
                        val frac = i.toFloat() / max(1, segLen - 1)
                        val env = if (isPlosive) {
                            if (frac > 0.56f) exp(-9.5 * (frac - 0.56f)).toFloat() else 0.02f
                        } else {
                            sin(PI * frac).toFloat().pow(0.75f)
                        }
                        val srcNoise = if (userConsonantGrain != null) {
                            userConsonantGrain[i % userConsonantGrain.size] * 0.70f + noiseFilter.process(white()) * 0.30f
                        } else {
                            noiseFilter.process(white())
                        }
                        // Barra de sonoridad grave (voice bar) durante cierre de b/d/g
                        val voiceBar = if (isVoicedStop && frac <= 0.60f) {
                            phase += (segF0 * 0.92f) / sampleRate
                            if (phase >= 1.0) phase -= 1.0
                            sin(2.0 * PI * phase).toFloat() * 0.16f * sin(PI * (frac / 0.60f)).toFloat()
                        } else 0f

                        buf[outIdx] = (buf[outIdx] + srcNoise * env * 0.52f + voiceBar).coerceIn(-1.5f, 1.5f)
                    }
                }
                // Coarticulación difónica real: solapar (~16 ms) entre vocales y consonantes contiguas
                val overlap = if (isVowel || ch in "lmnr") min(segLen / 4, (sampleRate * 0.016f).roundToInt()) else min(segLen / 5, (sampleRate * 0.008f).roundToInt())
                cursor += (segLen - overlap).coerceAtLeast(160)
            }
            // Inyectar micro-respiración real del usuario al final de frases largas
            val breathBank = profile.diphoneBank.breathGrains
            if (breathBank.isNotEmpty() && segText.length > 24) {
                val bGrain = breathBank[pieces.size % breathBank.size]
                val bTake = min(bGrain.size, (sampleRate * 0.13f).roundToInt())
                val segEnd = min(buf.size, cursor + bTake)
                for (i in 0 until (segEnd - cursor)) {
                    val w = sin(PI * i / max(1, bTake)).toFloat()
                    buf[cursor + i] += bGrain[i] * w * 0.45f
                }
                cursor = segEnd
            }
            pieces.add(buf.copyOfRange(0, min(buf.size, cursor + (sampleRate * 0.08f).roundToInt())))
        }

        if (pieces.isEmpty()) return FloatArray(0)
        val totalLen = pieces.sumOf { it.size }.coerceAtMost(sampleRate * 90)
        val merged = FloatArray(totalLen)
        var off = 0
        for (p in pieces) {
            val take = min(p.size, totalLen - off)
            if (take <= 0) break
            System.arraycopy(p, 0, merged, off, take)
            off += take
        }

        val masterDsp = dspSettings.copy(
            pitchShiftSemitones = 0f,
            formantShiftSemitones = 0f,
            noiseGateDb = -82f
        )
        val processed = VoiceDspEngine.processChain(merged, masterDsp, sampleRate, dna).samples
        normalizePeak(processed, 0.88f)
        return processed
    }

    /**
     * Convierte una voz del Compositor de Pentagrama Real a lista de MelodyNote (respetando silencios y ligaduras).
     */
    fun staffVoiceToMelodyNotes(voice: StaffVoice): Pair<List<MelodyNote>, String> {
        val result = mutableListOf<MelodyNote>()
        val lyrics = mutableListOf<String>()
        var i = 0
        while (i < voice.notes.size) {
            val n = voice.notes[i]
            var beats = n.effectiveBeats()
            var tie = n.tieNext
            while (tie && i + 1 < voice.notes.size && !voice.notes[i + 1].isRest && voice.notes[i + 1].toMidi() == n.toMidi()) {
                i++
                beats += voice.notes[i].effectiveBeats()
                tie = voice.notes[i].tieNext
            }
            if (!n.isRest) {
                val midi = n.toMidi()
                val syl = n.lyric.ifBlank { "ah" }
                val baseGain = n.dynamic.gain
                when (n.articulation) {
                    com.example.model.ScoreArticulation.STACCATO -> {
                        val soundBeats = (beats * 0.56f).coerceAtLeast(0.14f)
                        val restBeats = (beats - soundBeats).coerceAtLeast(0.08f)
                        result.add(MelodyNote(midi, soundBeats, midiToName(midi), syl, psGain = baseGain))
                        lyrics.add(syl)
                        result.add(MelodyNote(60, restBeats, "REST", " ", psGain = 0.0f))
                        lyrics.add(" ")
                    }
                    com.example.model.ScoreArticulation.ACCENT -> {
                        result.add(MelodyNote(midi, beats, midiToName(midi), syl, psGain = (baseGain * 1.24f).coerceAtMost(1.55f)))
                        lyrics.add(syl)
                    }
                    com.example.model.ScoreArticulation.TENUTO -> {
                        result.add(MelodyNote(midi, beats * 1.04f, midiToName(midi), syl, psGain = (baseGain * 1.06f).coerceAtMost(1.5f)))
                        lyrics.add(syl)
                    }
                    com.example.model.ScoreArticulation.FERMATA -> {
                        result.add(MelodyNote(midi, beats * 1.55f, midiToName(midi), syl, psGain = baseGain))
                        lyrics.add(syl)
                    }
                    com.example.model.ScoreArticulation.NONE -> {
                        result.add(MelodyNote(midi, beats, midiToName(midi), syl, psGain = baseGain))
                        lyrics.add(syl)
                    }
                }
            } else {
                // Silencio musical con psGain mínimo
                result.add(MelodyNote(60, beats, "REST", " ", psGain = 0.0f))
                lyrics.add(" ")
            }
            i++
        }
        return result to lyrics.joinToString(" ")
    }

    /**
     * Renderizador Multi-Modelo Estéreo (Coro / Ensamble de Pequeñas Redes Neuronales):
     * - Si [staffScore] no es null, cada voz de la partitura canta usando el modelo asignado en [ensemble]
     *   (o el perfil activo si no se asignó ninguno), distribuido en estéreo.
     * - Si [staffScore] es null, cada modelo activo de [ensemble] canta su intervalo diatónico (Lead, 2ª, 3ª, Bajo...)
     *   sobre [baseNotes] y [lyrics] con su propia voz personalizada (.gguf / .tflite / .rigvoz), paneo L/R y volumen.
     */
    fun synthesizeEnsembleStereo(
        ensemble: List<EnsembleVoiceSlot>,
        fallbackProfile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        baseNotes: List<MelodyNote>,
        lyrics: String,
        bpm: Int,
        keyRoot: Int,
        scaleId: String,
        vibratoBoost: Float,
        transposeSemitones: Int,
        staffScore: StaffScore? = null,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ): Pair<FloatArray, FloatArray> {
        val anySolo = ensemble.any { it.solo }
        val activeSlots = ensemble.filter { !it.muted && (!anySolo || it.solo) }

        val tracks = mutableListOf<Triple<FloatArray, Float, Float>>() // (pcm, gain, pan -1..1)

        if (staffScore != null && staffScore.voices.isNotEmpty()) {
            val vCount = staffScore.voices.size
            staffScore.voices.forEachIndexed { idx, staffVoice ->
                val (mNotes, vLyrics) = staffVoiceToMelodyNotes(staffVoice)
                if (mNotes.isEmpty()) return@forEachIndexed
                val assignedSlot = ensemble.firstOrNull { it.id == staffVoice.assignedEnsembleId }
                    ?: activeSlots.getOrNull(idx % max(1, activeSlots.size))
                val prof = assignedSlot?.profile ?: fallbackProfile
                val vol = assignedSlot?.volume ?: 0.9f
                val pan = assignedSlot?.pan ?: if (vCount == 1) 0f else (-0.65f + 1.3f * idx / max(1, vCount - 1))
                val fShift = assignedSlot?.formantOffsetSt ?: 0f
                val voiceDna = prof.biomechDna.copy(
                    tractLengthCm = (prof.biomechDna.tractLengthCm * 2.0.pow(-fShift / 18.0).toFloat()).coerceIn(13.5f, 19.5f)
                )
                val rendered = synthesizeSinging(
                    lyrics = vLyrics,
                    notes = mNotes,
                    bpm = staffScore.bpm,
                    vibratoBoost = vibratoBoost,
                    transposeSemitones = transposeSemitones,
                    profile = prof,
                    dspSettings = dspSettings.copy(reverbMix = (dspSettings.reverbMix * 0.7f).coerceAtMost(0.22f)),
                    dnaOverride = voiceDna,
                    autoOctaveSnap = false,
                    sampleRate = sampleRate
                )
                tracks.add(Triple(rendered, vol, pan))
            }
        } else {
            val singers = if (activeSlots.isNotEmpty()) {
                activeSlots
            } else {
                listOf(
                    EnsembleVoiceSlot("solo_lead", fallbackProfile.profileName, "activo", com.example.model.ModelFormat.GGUF, fallbackProfile, "Lead", 0, 1.0f, 0f)
                )
            }
            for (slot in singers) {
                val shiftedNotes = baseNotes.map { n ->
                    val newMidi = VoiceDspEngine.diatonicShiftMidi(n.midi, keyRoot, scaleId, slot.intervalDegrees)
                    n.copy(midi = newMidi, noteName = midiToName(newMidi))
                }
                val voiceDna = slot.profile.biomechDna.copy(
                    tractLengthCm = (slot.profile.biomechDna.tractLengthCm * 2.0.pow(-slot.formantOffsetSt / 18.0).toFloat()).coerceIn(13.5f, 19.5f)
                )
                val rendered = synthesizeSinging(
                    lyrics = lyrics,
                    notes = shiftedNotes,
                    bpm = bpm,
                    vibratoBoost = vibratoBoost,
                    transposeSemitones = transposeSemitones,
                    profile = slot.profile,
                    dspSettings = dspSettings.copy(reverbMix = (dspSettings.reverbMix * 0.65f).coerceAtMost(0.20f)),
                    dnaOverride = voiceDna,
                    autoOctaveSnap = (slot.intervalDegrees == 0),
                    sampleRate = sampleRate
                )
                tracks.add(Triple(rendered, slot.volume, slot.pan))
            }
        }

        if (tracks.isEmpty()) return FloatArray(0) to FloatArray(0)
        val maxLen = tracks.maxOf { it.first.size }
        val left = FloatArray(maxLen)
        val right = FloatArray(maxLen)
        val normScale = 1f / sqrt(tracks.size.toFloat()).coerceAtLeast(1f)

        for ((pcm, vol, pan) in tracks) {
            // Ley de paneo potencia constante (-1 = L, 0 = Centro, +1 = R)
            val ang = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI)
            val gL = (cos(ang) * vol * normScale).toFloat()
            val gR = (sin(ang) * vol * normScale).toFloat()
            for (i in pcm.indices) {
                left[i] += pcm[i] * gL
                right[i] += pcm[i] * gR
            }
        }

        // True-peak soft ceiling estéreo enlazado
        var maxP = 0f
        for (i in 0 until maxLen) {
            val m = max(abs(left[i]), abs(right[i]))
            if (m > maxP) maxP = m
        }
        val gain = if (maxP > 0.90f) 0.90f / maxP else 1f
        for (i in 0 until maxLen) {
            left[i] = tanh((left[i] * gain).toDouble()).toFloat()
            right[i] = tanh((right[i] * gain).toDouble()).toFloat()
        }
        VoiceDspEngine.sanitizeInPlace(left)
        VoiceDspEngine.sanitizeInPlace(right)
        return left to right
    }

    /**
     * Partner de Canto sobre la grabación REAL del usuario:
     * Genera Lead + 2ª Voz (+3ª o intervalo elegido) + 3ª Voz (-3ª) en Estéreo real usando PSOLA/WSOLA + Formantes.
     */
    fun harmonizeRecordedVoiceStereo(
        leadPcm: FloatArray,
        keyRoot: Int,
        scaleId: String,
        interval2Degrees: Int,
        interval3Degrees: Int,
        leadVol: Float,
        v2Vol: Float,
        v2Pan: Float,
        v3Vol: Float,
        v3Pan: Float,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ): Pair<FloatArray, FloatArray> {
        if (leadPcm.size < 2048) return leadPcm.copyOf() to leadPcm.copyOf()
        val scale = VoiceDspEngine.SCALES[scaleId] ?: VoiceDspEngine.SCALES["menor"]!!
        fun degreesToSemis(deg: Int): Float {
            if (deg == 0) return 0f
            val sign = if (deg > 0) 1 else -1
            val absD = abs(deg)
            val octs = absD / scale.size
            val rem = absD % scale.size
            return sign * (octs * 12f + scale[rem].toFloat())
        }
        val semis2 = degreesToSemis(interval2Degrees).coerceIn(-12f, 12f)
        val semis3 = degreesToSemis(interval3Degrees).coerceIn(-12f, 12f)

        val v2Raw = VoiceDspEngine.pitchShift(leadPcm, semis2, sampleRate)
        val v2 = VoiceDspEngine.formantShiftCepstral(v2Raw, if (semis2 > 0) -1.6f else 1.4f, sampleRate)
        val v3Raw = VoiceDspEngine.pitchShift(leadPcm, semis3, sampleRate)
        val v3 = VoiceDspEngine.formantShiftCepstral(v3Raw, if (semis3 < 0) 1.8f else -1.4f, sampleRate)

        val n = leadPcm.size
        val left = FloatArray(n)
        val right = FloatArray(n)
        val a2 = ((v2Pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI)
        val a3 = ((v3Pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI)
        val g2L = (cos(a2) * v2Vol).toFloat()
        val g2R = (sin(a2) * v2Vol).toFloat()
        val g3L = (cos(a3) * v3Vol).toFloat()
        val g3R = (sin(a3) * v3Vol).toFloat()

        // Micro-retraso humano realista (12 ms en 2ª voz, 21 ms en 3ª voz)
        val d2 = (sampleRate * 0.012f).roundToInt()
        val d3 = (sampleRate * 0.021f).roundToInt()
        for (i in 0 until n) {
            val l0 = leadPcm[i] * leadVol * 0.72f
            val s2 = if (i >= d2 && i - d2 < v2.size) v2[i - d2] else 0f
            val s3 = if (i >= d3 && i - d3 < v3.size) v3[i - d3] else 0f
            left[i] = tanh(((l0 + s2 * g2L + s3 * g3L) * 0.68f).toDouble()).toFloat()
            right[i] = tanh(((l0 + s2 * g2R + s3 * g3R) * 0.68f).toDouble()).toFloat()
        }
        VoiceDspEngine.sanitizeInPlace(left)
        VoiceDspEngine.sanitizeInPlace(right)
        return left to right
    }

    /**
     * Pilar 3: Doblaje Multilingüe Soberano Conservando la Voz Editada del Usuario (7 idiomas).
     * Ajusta espacios formánticos específicos del idioma y cadencia Fujisaki manteniendo el F0,
     * el tracto vocal y los granos reales del usuario, más sincronía opcional de duración con el audio original.
     */
    fun synthesizeMultilingualDub(
        text: String,
        language: DubLanguage,
        speakingRate: Float,
        profile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        dnaOverride: BiomechDna? = null,
        targetDurationSec: Float? = null,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ): FloatArray {
        // Adaptación fonética y prosódica determinista por idioma manteniendo la identidad biomecánica del usuario
        val langRateScale = when (language) {
            DubLanguage.ES -> 1.00f
            DubLanguage.EN -> 0.94f
            DubLanguage.FR -> 1.04f
            DubLanguage.PT -> 0.98f
            DubLanguage.DE -> 0.90f
            DubLanguage.IT -> 1.03f
            DubLanguage.JA -> 1.08f
        }
        val baseDna = dnaOverride ?: profile.biomechDna
        val langDna = when (language) {
            DubLanguage.FR -> baseDna.copy(maskPct = (baseDna.maskPct + 14f).coerceAtMost(100f))
            DubLanguage.EN -> baseDna.copy(chestPct = (baseDna.chestPct + 6f).coerceAtMost(100f))
            DubLanguage.DE -> baseDna.copy(chestPct = (baseDna.chestPct + 10f).coerceAtMost(100f), rd = (baseDna.rd - 0.06f).coerceIn(0.45f, 1.85f))
            DubLanguage.IT -> baseDna.copy(squilloPct = (baseDna.squilloPct + 10f).coerceAtMost(100f))
            DubLanguage.JA -> baseDna.copy(vibratoPct = (baseDna.vibratoPct * 0.6f))
            else -> baseDna
        }
        // Normalizar dígrafos frecuentes de cada idioma hacia fonemas articulables claros
        val phoneticText = when (language) {
            DubLanguage.EN -> text.lowercase()
                .replace("tion", "shon").replace("th", "z").replace("ph", "f")
                .replace("oo", "u").replace("ee", "i").replace("ea", "i").replace("ch", "s")
            DubLanguage.FR -> text.lowercase()
                .replace("eau", "o").replace("ou", "u").replace("ai", "e")
                .replace("oi", "ua").replace("ch", "s").replace("qu", "k")
            DubLanguage.DE -> text.lowercase()
                .replace("sch", "s").replace("ei", "ai").replace("ie", "i")
                .replace("ä", "e").replace("ö", "o").replace("ü", "u").replace("ß", "s")
            DubLanguage.PT -> text.lowercase()
                .replace("ão", "aon").replace("nh", "n").replace("lh", "l").replace("ç", "s")
            DubLanguage.IT -> text.lowercase()
                .replace("gli", "li").replace("gn", "n").replace("ch", "k")
            else -> text
        }

        var rendered = synthesizeSovereignSpeech(
            text = phoneticText,
            speakingRate = (speakingRate * langRateScale).coerceIn(0.6f, 1.6f),
            profile = profile,
            dspSettings = dspSettings,
            dnaOverride = langDna,
            sampleRate = sampleRate
        )
        if (targetDurationSec != null && targetDurationSec > 0.3f && rendered.size > 2048) {
            val curDur = rendered.size.toFloat() / sampleRate
            val ratio = (targetDurationSec / curDur).coerceIn(0.65f, 1.55f)
            if (abs(ratio - 1f) > 0.04f) {
                val targetLen = (rendered.size * ratio).roundToInt().coerceAtLeast(2048)
                val stretched = VoiceDspEngine.resampleCubic(rendered, targetLen)
                val semisComp = (-12.0 * ln(ratio.toDouble()) / ln(2.0)).toFloat().coerceIn(-8f, 8f)
                rendered = VoiceDspEngine.pitchShift(stretched, semisComp, sampleRate)
            }
        }
        return rendered
    }

    /**
     * Pilar 2: Parsea un guion o audiolibro multipersonaje ("PERSONAJE: texto") en líneas estructuradas
     * asignando automáticamente cada personaje a los modelos cargados en el ensamble/coro.
     */
    fun parseMultiSpeakerScript(
        rawScript: String,
        ensemble: List<EnsembleVoiceSlot>
    ): List<ScriptDialogueLine> {
        val lines = rawScript.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val speakerToIdx = linkedMapOf<String, Int>()
        val result = mutableListOf<ScriptDialogueLine>()
        var nextId = 1L

        for (raw in lines) {
            val colon = raw.indexOf(':')
            val (speaker, body) = if (colon in 1..28) {
                raw.substring(0, colon).trim().uppercase() to raw.substring(colon + 1).trim()
            } else {
                "NARRADOR" to raw
            }
            if (body.isEmpty()) continue
            val spIdx = speakerToIdx.getOrPut(speaker) { speakerToIdx.size }
            val slot = if (ensemble.isNotEmpty()) ensemble[spIdx % ensemble.size] else null
            val pan = when (spIdx % 3) {
                0 -> 0f
                1 -> -0.45f
                else -> 0.45f
            }
            val emotion = when {
                body.contains("[susurro]", ignoreCase = true) -> "susurro"
                body.contains("[epico]", ignoreCase = true) || body.contains("[épico]", ignoreCase = true) -> "epico"
                body.contains("[enfasis", ignoreCase = true) || body.contains("[énfasis", ignoreCase = true) -> "enfasis"
                else -> "normal"
            }
            result.add(
                ScriptDialogueLine(
                    id = nextId++,
                    speakerName = speaker,
                    ensembleSlotId = slot?.id,
                    text = body,
                    emotionTag = emotion,
                    pan = slot?.pan ?: pan,
                    rate = 1.0f
                )
            )
        }
        return result
    }

    /**
     * Pilar 2: Estudio Multipersonaje de Audiolibros / Podcasts en 48 kHz Estéreo masterizado a -14.0 LUFS.
     * Renderiza cada diálogo con el modelo neuronal asignado (.gguf/.tflite/.rigvoz), aplica emociones,
     * paneo estéreo de escena, pausas naturales entre turnos y normalización real ITU-R BS.1770-4 a -14 LUFS.
     */
    fun synthesizeMultiSpeakerStudioStereo(
        lines: List<ScriptDialogueLine>,
        ensemble: List<EnsembleVoiceSlot>,
        fallbackProfile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        targetLufs: Float = -14.0f,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
        customLineRenderer: ((ScriptDialogueLine, TrainedVoiceProfile, BiomechDna) -> FloatArray)? = null
    ): Triple<FloatArray, FloatArray, Float> {
        if (lines.isEmpty()) return Triple(FloatArray(0), FloatArray(0), -70f)
        val renderedClips = mutableListOf<Triple<FloatArray, Float, Int>>() // (pcm, pan, gapAfterSamples)

        for (line in lines) {
            val slot = ensemble.firstOrNull { it.id == line.ensembleSlotId }
            val prof = slot?.profile ?: fallbackProfile
            val baseDna = prof.biomechDna
            val emoDna = when (line.emotionTag.lowercase()) {
                "susurro" -> baseDna.copy(rd = 1.72f, supportPs = 52f, chestPct = 35f)
                "epico", "épico" -> baseDna.copy(rd = 0.65f, supportPs = 92f, squilloPct = 80f, chestPct = 82f)
                "enfasis", "énfasis" -> baseDna.copy(rd = 0.76f, supportPs = 86f)
                else -> baseDna
            }
            val pcm = customLineRenderer?.invoke(line, prof, emoDna)
                ?: synthesizeSovereignSpeech(
                    text = line.text,
                    speakingRate = line.rate,
                    profile = prof,
                    dspSettings = dspSettings.copy(reverbMix = (dspSettings.reverbMix * 0.75f).coerceAtMost(0.18f)),
                    dnaOverride = emoDna,
                    sampleRate = sampleRate
                )
            val gapSamples = (sampleRate * 0.24f).roundToInt()
            renderedClips.add(Triple(pcm, line.pan.coerceIn(-0.85f, 0.85f), gapSamples))
        }

        val totalLen = renderedClips.sumOf { it.first.size + it.third }.coerceAtLeast(1)
        val left = FloatArray(totalLen)
        val right = FloatArray(totalLen)
        var cursor = 0
        for ((pcm, pan, gap) in renderedClips) {
            val ang = ((pan + 1f) * 0.25f * PI)
            val gL = cos(ang).toFloat()
            val gR = sin(ang).toFloat()
            for (i in pcm.indices) {
                val idx = cursor + i
                if (idx >= totalLen) break
                left[idx] += pcm[i] * gL
                right[idx] += pcm[i] * gR
            }
            cursor += pcm.size + gap
        }

        // Normalización Broadcast real ITU-R BS.1770-4 hacia targetLufs (-14.0 LUFS) + True-Peak Ceiling -1.0 dBTP
        val monoRef = FloatArray(totalLen) { i -> 0.5f * (left[i] + right[i]) }
        val (curLufs, _, _) = VoiceDspEngine.measureBroadcastLoudness(monoRef, sampleRate)
        val gainDb = (targetLufs - curLufs).coerceIn(-12f, 16f)
        val gainLin = VoiceDspEngine.dbToLinear(gainDb)
        val ceiling = VoiceDspEngine.dbToLinear(-1.0f)

        for (i in 0 until totalLen) {
            val l = left[i] * gainLin
            val r = right[i] * gainLin
            val peak = max(abs(l), abs(r))
            val lim = if (peak > ceiling) ceiling / peak else 1f
            left[i] = (l * lim).coerceIn(-0.99f, 0.99f)
            right[i] = (r * lim).coerceIn(-0.99f, 0.99f)
        }
        VoiceDspEngine.sanitizeInPlace(left)
        VoiceDspEngine.sanitizeInPlace(right)
        val monoFinal = FloatArray(totalLen) { i -> 0.5f * (left[i] + right[i]) }
        val (finalLufs, _, _) = VoiceDspEngine.measureBroadcastLoudness(monoFinal, sampleRate)
        return Triple(left, right, finalLufs)
    }

    private fun normalizePeak(buf: FloatArray, targetPeak: Float) {
        var peak = 0f
        for (v in buf) {
            val a = abs(v)
            if (a > peak) peak = a
        }
        if (peak > 1e-4f) {
            val gain = targetPeak / peak
            for (i in buf.indices) {
                buf[i] = tanh((buf[i] * gain).toDouble()).toFloat()
            }
        }
    }

    private fun stripAccent(c: Char): Char = when (c) {
        'á', 'à', 'ä', 'â' -> 'a'
        'é', 'è', 'ë', 'ê' -> 'e'
        'í', 'ì', 'ï', 'î' -> 'i'
        'ó', 'ò', 'ö', 'ô' -> 'o'
        'ú', 'ù', 'ü', 'û' -> 'u'
        'ñ' -> 'n'
        else -> c
    }

    private fun splitIntoSyllables(lyrics: String): List<String> {
        val tokens = lyrics.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return if (tokens.isNotEmpty()) tokens else listOf("La")
    }

    private fun extractDominantVowel(syllable: String): Char {
        for (c in syllable.lowercase()) {
            val clean = stripAccent(c)
            if (clean in "aeioum") return clean
        }
        return 'a'
    }
}

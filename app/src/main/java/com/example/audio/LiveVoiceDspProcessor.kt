package com.example.audio

import com.example.model.BiomechDna
import com.example.model.ReverbSpace
import com.example.model.VocalSynthMode
import com.example.model.VoiceDspSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Snapshot inmutable y lock-free leído por el hilo de audio en tiempo real (<1 µs).
 * Permite actualizar todos los controles vocales (Tono F0/Semitonos, Pecho, Cabeza,
 * Resonancia/Formantes, Eco, Sintetizador, EQ, Dinámica y Reverb) sin bloqueos.
 */
data class LiveVoiceParams(
    val dsp: VoiceDspSettings = VoiceDspSettings(),
    val dna: BiomechDna = BiomechDna(),
    val loopEnabled: Boolean = true
)

/**
 * Procesador DSP Vocal en Tiempo Real de Cero Asignaciones (48 kHz Float32):
 * - PSOLA sincrónico al periodo glotal (2·T0) con interpolación cúbica Hermite y suavizado por muestra
 * - Sincronización exacta de Tono (F0 Objetivo Hz + Semitonos) + Vibrato LFO natural
 * - Resonadores fisiológicos reales: Voz de Pecho (185 Hz + sub-peso torácico),
 *   Voz de Cabeza (4.2 kHz + aire M2 controlado por Rd), Máscara (1.35 kHz), Squillo (3.05 kHz),
 *   Longitud de Tracto y Formantes F1/F2/F3 dinámicos
 * - Sintetizador Vocal Armónico en tiempo real guiado por la envolvente y el F0 vivo
 * - Eco Analógico con retardo interpolado y amortiguación cálida en el lazo de realimentación
 * - EQ 4 Bandas + Compresor Dual FET/Óptico + De-Esser + Válvula tanh + Reverb Espacial + Limitador Regla #37
 */
class LiveVoiceDspProcessor(
    private val sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
    sourceBaseF0Hz: Float = 148f
) {
    private val baseF0Hz: Float = sourceBaseF0Hz.coerceIn(65f, 480f)

    // Ventana PSOLA sincrónica al periodo glotal base (exactamente 2 ciclos glotales)
    private val basePitchWindowSamples: Double =
        (2.0 * sampleRate / baseF0Hz.toDouble()).coerceIn(320.0, 1600.0)

    // Anillo circular de retardo para PSOLA en tiempo real (potencia de 2 para máscara rápida)
    private val pitchBufSize = 8192
    private val pitchMask = pitchBufSize - 1
    private val pitchRing = FloatArray(pitchBufSize)
    private var pitchWrite = 0
    private var pitchPhase = 0.0

    // Filtros biquad preasignados (cero asignaciones en proceso)
    private val hpf80 = VoiceDspEngine.BiquadFilter().apply { setHighPass(80f, sampleRate, 0.707f) }
    private val dcBlock = VoiceDspEngine.BiquadFilter().apply { setHighPass(28f, sampleRate, 0.707f) }
    private val lowEq = VoiceDspEngine.BiquadFilter()
    private val lowMidEq = VoiceDspEngine.BiquadFilter()
    private val highMidEq = VoiceDspEngine.BiquadFilter()
    private val highEq = VoiceDspEngine.BiquadFilter()

    // Resonadores biomecánicos y formantes vocales
    private val chestF = VoiceDspEngine.BiquadFilter()
    private val chestSubLp = VoiceDspEngine.BiquadFilter().apply { setLowPass(230f, sampleRate, 0.707f) }
    private val maskF = VoiceDspEngine.BiquadFilter()
    private val squilloF = VoiceDspEngine.BiquadFilter()
    private val headF = VoiceDspEngine.BiquadFilter()
    private val breathBp = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(3900f, 2400f, sampleRate) }
    private val tractF = VoiceDspEngine.BiquadFilter()
    private val formantF1 = VoiceDspEngine.BiquadFilter()
    private val formantF2 = VoiceDspEngine.BiquadFilter()
    private val formantTiltF = VoiceDspEngine.BiquadFilter()
    private val sibBp = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(6800f, 2800f, sampleRate) }

    // Filtros del sintetizador vocal paralelo
    private val synthLp = VoiceDspEngine.BiquadFilter().apply { setLowPass(2800f, sampleRate, 0.85f) }
    private val synthFormant1 = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(720f, 260f, sampleRate) }
    private val synthFormant2 = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(1650f, 380f, sampleRate) }
    private val vocoderSenseBp = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(2100f, 1600f, sampleRate) }

    // Línea de retardo circular para Eco Analógico (hasta 1 segundo a 48 kHz)
    private val echoBufSize = (sampleRate * 1.0f).roundToInt().coerceAtLeast(16384)
    private val echoBuf = FloatArray(echoBufSize)
    private var echoWrite = 0
    private var echoLpState = 0f

    // Reverb Schroeder persistente
    private val scaleSr = sampleRate / 48000f
    private val combDelays = intArrayOf(
        (1117 * scaleSr).roundToInt().coerceAtLeast(32),
        (1307 * scaleSr).roundToInt().coerceAtLeast(32),
        (1557 * scaleSr).roundToInt().coerceAtLeast(32),
        (1789 * scaleSr).roundToInt().coerceAtLeast(32)
    )
    private val combBufs = Array(combDelays.size) { FloatArray(combDelays[it]) }
    private val combIdx = IntArray(combDelays.size)
    private val combStore = FloatArray(combDelays.size)
    private val apDelays = intArrayOf(
        (225 * scaleSr).roundToInt().coerceAtLeast(16),
        (556 * scaleSr).roundToInt().coerceAtLeast(16)
    )
    private val apBufs = Array(apDelays.size) { FloatArray(apDelays[it]) }
    private val apIdx = IntArray(apDelays.size)

    // Parámetros suavizados por muestra (cero "zipper noise" al arrastrar barras)
    private var smoothPitchRatio = 1.0
    private var smoothEchoMix = 0f
    private var smoothEchoDelaySamples = (0.240f * sampleRate)
    private var smoothEchoFb = 0.36f
    private var smoothSynthMix = 0f
    private var smoothRevMix = 0.14f
    private var smoothSupportScale = 1f
    private var smoothPreampLin = 1f
    private var smoothMakeupLin = 1f
    private val paramSmoothAlpha = (1.0 - exp(-1.0 / (0.014 * sampleRate))).toFloat()

    // Osciladores de fase para Vibrato, Voz de Pecho sub-armónica y Sintetizador Vocal
    private var vibPhase = 0.0
    private var chestSubPhase = 0.0
    private var synthPhase1 = 0.0
    private var synthPhase2 = 0.0
    private var synthPhase3 = 0.0
    private var noiseState = 0x5EED1234

    // Estados de dinámica y envolvente
    private var gateEnv = 0f
    private var gateOpen = true
    private var gateGain = 1f
    private var voiceEnv = 0f
    private var vocoderHighEnv = 0f
    private var fetEnv = 1e-5f
    private var optoEnv = 1e-5f
    private var sibEnv = 1e-5f
    private var limGain = 1f

    private val gateAtt = exp(-1.0 / (0.003 * sampleRate)).toFloat()
    private val gateRel = exp(-1.0 / (0.085 * sampleRate)).toFloat()
    private val voiceAtt = exp(-1.0 / (0.004 * sampleRate)).toFloat()
    private val voiceRel = exp(-1.0 / (0.038 * sampleRate)).toFloat()
    private val fetAtt = exp(-1.0 / (0.0025 * sampleRate)).toFloat()
    private val fetRel = exp(-1.0 / (0.048 * sampleRate)).toFloat()
    private val optoAtt = exp(-1.0 / (0.018 * sampleRate)).toFloat()
    private val optoRel = exp(-1.0 / (0.200 * sampleRate)).toFloat()
    private val limRel = exp(-1.0 / (0.040 * sampleRate)).toFloat()

    // Caché sucio para evitar recalcular biquads innecesariamente
    private var lastEqL = Float.NaN; private var lastEqLM = Float.NaN
    private var lastEqHM = Float.NaN; private var lastEqH = Float.NaN
    private var lastChest = Float.NaN; private var lastMask = Float.NaN
    private var lastSquillo = Float.NaN; private var lastHead = Float.NaN
    private var lastTract = Float.NaN; private var lastFormant = Float.NaN
    private var lastSynthBright = Float.NaN

    // Resultado ligero por bloque (sin asignaciones)
    var lastBlockMaxGainReductionDb: Float = 0f
        private set
    var lastEffectiveF0Hz: Float = baseF0Hz
        private set

    private fun nextWhiteNoise(): Float {
        noiseState = noiseState * 1664525 + 1013904223
        return ((noiseState ushr 16) and 0x7FFF) / 16384f - 1f
    }

    private fun readRingCubic(pos: Double): Float {
        val wrapped = ((pos % pitchBufSize) + pitchBufSize) % pitchBufSize
        val idx = wrapped.toInt() and pitchMask
        val t = (wrapped - idx).toFloat()
        val y0 = pitchRing[(idx - 1) and pitchMask]
        val y1 = pitchRing[idx]
        val y2 = pitchRing[(idx + 1) and pitchMask]
        val y3 = pitchRing[(idx + 2) and pitchMask]
        val c0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
        val c1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
        val c2 = -0.5f * y0 + 0.5f * y2
        return ((c0 * t + c1) * t + c2) * t + y1
    }

    private fun updateFilterCoefficientsIfNeeded(dsp: VoiceDspSettings, dna: BiomechDna) {
        if (dsp.eqLowDb != lastEqL) {
            lowEq.setLowShelf(115f, sampleRate, dsp.eqLowDb)
            lastEqL = dsp.eqLowDb
        }
        if (dsp.eqLowMidDb != lastEqLM) {
            lowMidEq.setPeaking(450f, sampleRate, dsp.eqLowMidDb, 1.15f)
            lastEqLM = dsp.eqLowMidDb
        }
        if (dsp.eqHighMidDb != lastEqHM) {
            highMidEq.setPeaking(2800f, sampleRate, dsp.eqHighMidDb, 1.25f)
            lastEqHM = dsp.eqHighMidDb
        }
        if (dsp.eqHighDb != lastEqH) {
            highEq.setHighShelf(8200f, sampleRate, dsp.eqHighDb)
            lastEqH = dsp.eqHighDb
        }

        // Voz de Pecho (185 Hz torácico) + Máscara (1.35 kHz) + Squillo (3.05 kHz) + Voz de Cabeza (4.2 kHz + aire Rd)
        val chestGain = ((dna.chestPct - 62f) * 0.22f).coerceIn(-10f, 11f)
        val maskGain = ((dna.maskPct - 52f) * 0.18f).coerceIn(-8f, 9f)
        val squilloGain = ((dna.squilloPct - 54f) * 0.20f).coerceIn(-8f, 10f)
        val headGain = ((dna.headPct - 58f) * 0.20f + (dna.rd - 0.92f) * 2.1f).coerceIn(-9f, 11f)
        val tractTilt = ((17.0f - dna.tractLengthCm) * 1.85f).coerceIn(-7.5f, 7.5f)

        if (chestGain != lastChest) {
            chestF.setLowShelf(210f, sampleRate, chestGain, 0.85f)
            lastChest = chestGain
        }
        if (maskGain != lastMask) {
            maskF.setPeaking(1350f, sampleRate, maskGain, 1.35f)
            lastMask = maskGain
        }
        if (squilloGain != lastSquillo) {
            squilloF.setPeaking(3050f, sampleRate, squilloGain, 1.65f)
            lastSquillo = squilloGain
        }
        if (headGain != lastHead) {
            headF.setHighShelf(3900f, sampleRate, headGain, 0.82f)
            lastHead = headGain
        }
        if (tractTilt != lastTract) {
            tractF.setHighShelf(1150f, sampleRate, tractTilt, 0.72f)
            lastTract = tractTilt
        }

        // Esculpido real de formantes F1/F2 en tiempo real (combina barra de formantes + longitud de tracto)
        val tractFormantSt = ((17.0f - dna.tractLengthCm) * 0.65f).coerceIn(-3.5f, 3.5f)
        val totalFormantSt = (dsp.formantShiftSemitones + tractFormantSt).coerceIn(-12f, 12f)
        if (totalFormantSt != lastFormant) {
            val fRatio = 2.0.pow(totalFormantSt / 12.0).toFloat()
            formantTiltF.setHighShelf(1250f, sampleRate, (totalFormantSt * 0.85f).coerceIn(-10f, 10f), 0.72f)
            val f1Target = (560f * fRatio).coerceIn(240f, 1250f)
            val f2Target = (1580f * fRatio).coerceIn(680f, 3850f)
            val boostF1 = (abs(totalFormantSt) * 0.48f).coerceIn(0f, 6.0f)
            val boostF2 = (abs(totalFormantSt) * 0.55f).coerceIn(0f, 6.8f)
            formantF1.setPeaking(f1Target, sampleRate, if (totalFormantSt < 0f) boostF1 else -boostF1 * 0.35f, 1.5f)
            formantF2.setPeaking(f2Target, sampleRate, if (totalFormantSt >= 0f) boostF2 else -boostF2 * 0.4f, 1.6f)
            lastFormant = totalFormantSt
        }

        val synthBright = dsp.synthBrightness.coerceIn(0.1f, 1.0f)
        if (synthBright != lastSynthBright) {
            val cutoff = (480f + synthBright * 5400f).coerceIn(400f, 6800f)
            synthLp.setLowPass(cutoff, sampleRate, 0.85f)
            lastSynthBright = synthBright
        }
    }

    /**
     * Procesa un bloque completo de muestras (ej. 512 muestras = 10.67 ms a 48 kHz)
     * desde [rawSource] hacia [outFloat] sin ninguna asignación en el heap.
     * Retorna el nuevo offset de lectura dentro de [rawSource] (y cuántos frames válidos se escribieron).
     */
    fun processBlock(
        rawSource: FloatArray,
        startOffset: Int,
        outFloat: FloatArray,
        blockLength: Int,
        params: LiveVoiceParams
    ): Pair<Int, Int> {
        val dsp = params.dsp
        val dna = params.dna
        updateFilterCoefficientsIfNeeded(dsp, dna)

        val targetPreamp = VoiceDspEngine.dbToLinear(dsp.preampGainDb)
        val gateOpenLin = VoiceDspEngine.dbToLinear(dsp.noiseGateDb)
        val gateCloseLin = VoiceDspEngine.dbToLinear(dsp.noiseGateDb - 4.5f)
        val hpfAmt = if (dsp.stripEnabled) (dsp.hpfDePlosivePct / 100f).coerceIn(0f, 1f) else 0f

        // Tono maestro sincronizado: Semitonos + desplazamiento desde el F0 base real hacia dna.f0Hz
        val effectivePitchSt = VoiceDspEngine.computeEffectivePitchSemitones(
            dspPitchSt = dsp.pitchShiftSemitones,
            targetF0Hz = dna.f0Hz,
            sourceBaseF0Hz = baseF0Hz
        )
        val targetPitchRatio = 2.0.pow(effectivePitchSt.toDouble() / 12.0).coerceIn(0.35, 2.85)
        lastEffectiveF0Hz = (baseF0Hz * targetPitchRatio).toFloat().coerceIn(55f, 980f)

        val vibDepthRatio = if (dna.vibratoPct > 18f) {
            ((dna.vibratoPct - 18f) / 82f) * 0.022 // hasta ±38 cents musicales
        } else 0.0
        val vibPhaseInc = 2.0 * PI * 5.4 / sampleRate

        val targetMakeup = VoiceDspEngine.dbToLinear(dsp.compMakeupDb)
        val fetOptoMix = if (dsp.stripEnabled) (dsp.fetOptoAmountPct / 100f).coerceIn(0f, 1f) else 0f
        val deEssAmt = if (dsp.stripEnabled) (dsp.deEsserPct / 100f).coerceIn(0f, 1f) else 0f
        val warmthDrive = 1f + dsp.tubeWarmth * 4.5f
        val warmthNorm = 1f / tanh(warmthDrive.toDouble()).toFloat().coerceAtLeast(0.1f)
        val targetSupportScale = (0.72f + (dna.supportPs / 100f) * 0.42f).coerceIn(0.65f, 1.25f)
        val ceilingLin = VoiceDspEngine.dbToLinear(dsp.truePeakCeilingDb.coerceIn(-4.0f, -0.1f))

        // Intensidad de sub-peso de Pecho y aire de Cabeza
        val chestSubAmount = ((dna.chestPct - 58f) / 42f).coerceIn(0f, 1f) * 0.24f
        val headAirAmount = (((dna.headPct - 58f) / 42f).coerceIn(0f, 1f) * 0.55f +
            ((dna.rd - 1.0f) / 1.2f).coerceIn(0f, 1f) * 0.45f).coerceIn(0f, 1f) * 0.095f

        val targetEchoMix = dsp.echoMix.coerceIn(0f, 0.78f)
        val targetEchoDelay = (dsp.echoTimeMs.coerceIn(55f, 750f) * 0.001f * sampleRate)
            .coerceIn(64f, (echoBufSize - 8).toFloat())
        val targetEchoFb = dsp.echoFeedback.coerceIn(0f, 0.80f)

        val synthMode = dsp.synthMode
        val targetSynthMix = if (synthMode == VocalSynthMode.OFF) 0f else dsp.synthMix.coerceIn(0f, 0.88f)
        val synthDetuneRatio = 2.0.pow(dsp.synthDetuneSt.toDouble() / 12.0)

        val targetRevMix = if (dsp.reverbSpace == ReverbSpace.SECO) 0f else dsp.reverbMix.coerceIn(0f, 0.82f)
        val (maxFb, damp) = when (dsp.reverbSpace) {
            ReverbSpace.ESTUDIO -> 0.72f to 0.34f
            ReverbSpace.PLACA -> 0.84f to 0.24f
            ReverbSpace.CATEDRAL -> 0.91f to 0.19f
            ReverbSpace.SECO -> 0f to 0.4f
        }
        val revFb = (0.42f + dsp.reverbDecay * 0.46f).coerceAtMost(maxFb)

        val useFormant = abs(lastFormant) > 0.08f
        val useChest = abs(lastChest) > 0.08f
        val useMask = abs(lastMask) > 0.08f
        val useSquillo = abs(lastSquillo) > 0.08f
        val useHead = abs(lastHead) > 0.08f
        val useTract = abs(lastTract) > 0.08f
        val useEqL = abs(dsp.eqLowDb) > 0.05f
        val useEqLM = abs(dsp.eqLowMidDb) > 0.05f
        val useEqHM = abs(dsp.eqHighMidDb) > 0.05f
        val useEqH = abs(dsp.eqHighDb) > 0.05f

        var offset = startOffset
        var blockMaxGr = 0f
        var written = 0

        while (written < blockLength) {
            if (offset >= rawSource.size) {
                if (params.loopEnabled) {
                    offset = 0
                } else {
                    break
                }
            }

            // Suavizado por muestra de controles principales (evita clics al arrastrar)
            smoothPreampLin += (targetPreamp - smoothPreampLin) * paramSmoothAlpha
            smoothMakeupLin += (targetMakeup - smoothMakeupLin) * paramSmoothAlpha
            smoothSupportScale += (targetSupportScale - smoothSupportScale) * paramSmoothAlpha
            smoothPitchRatio += (targetPitchRatio - smoothPitchRatio) * paramSmoothAlpha
            smoothEchoMix += (targetEchoMix - smoothEchoMix) * paramSmoothAlpha
            smoothEchoDelaySamples += (targetEchoDelay - smoothEchoDelaySamples) * (paramSmoothAlpha * 0.25f)
            smoothEchoFb += (targetEchoFb - smoothEchoFb) * paramSmoothAlpha
            smoothSynthMix += (targetSynthMix - smoothSynthMix) * paramSmoothAlpha
            smoothRevMix += (targetRevMix - smoothRevMix) * paramSmoothAlpha

            var x = rawSource[offset++]

            if (!dsp.bypass) {
                // 1. Preamp + Noise Gate con Histéresis
                x *= smoothPreampLin
                val axIn = abs(x)
                gateEnv = if (axIn > gateEnv) gateAtt * gateEnv + (1f - gateAtt) * axIn
                else gateRel * gateEnv + (1f - gateRel) * axIn
                if (gateOpen && gateEnv < gateCloseLin) gateOpen = false
                else if (!gateOpen && gateEnv >= gateOpenLin) gateOpen = true
                gateGain = gateGain * 0.992f + (if (gateOpen) 1f else 0.03f) * 0.008f
                x *= gateGain

                // 2. HPF 80 Hz
                if (hpfAmt > 0.02f) {
                    val hp = hpf80.process(x)
                    x = x * (1f - hpfAmt) + hp * hpfAmt
                }

                // 3. PSOLA Sincrónico en Tiempo Real (ventana = 2·T0 + interpolación cúbica + Vibrato LFO)
                pitchRing[pitchWrite] = x
                val vibMod = if (vibDepthRatio > 0.0005) {
                    val v = 1.0 + sin(vibPhase) * vibDepthRatio
                    vibPhase += vibPhaseInc
                    if (vibPhase >= 2.0 * PI) vibPhase -= 2.0 * PI
                    v
                } else 1.0

                val instPitchRatio = (smoothPitchRatio * vibMod).coerceIn(0.35, 2.85)
                if (abs(instPitchRatio - 1.0) > 0.003) {
                    val ph1 = pitchPhase
                    val ph2 = (pitchPhase + 0.5) % 1.0
                    val d1 = ph1 * basePitchWindowSamples
                    val d2 = ph2 * basePitchWindowSamples
                    val s1 = readRingCubic(pitchWrite - d1)
                    val s2 = readRingCubic(pitchWrite - d2)
                    val w1 = (0.5 - 0.5 * cos(2.0 * PI * ph1)).toFloat()
                    val w2 = (0.5 - 0.5 * cos(2.0 * PI * ph2)).toFloat()
                    x = s1 * w1 + s2 * w2
                    val pitchDelta = (1.0 - instPitchRatio) / basePitchWindowSamples
                    pitchPhase = (pitchPhase + pitchDelta) % 1.0
                    if (pitchPhase < 0.0) pitchPhase += 1.0
                }
                pitchWrite = (pitchWrite + 1) and pitchMask

                // Seguidor de envolvente vocal para Pecho sub-armónico, Aire de Cabeza y Sintetizador
                val axVoice = abs(x)
                voiceEnv = if (axVoice > voiceEnv) voiceAtt * voiceEnv + (1f - voiceAtt) * axVoice
                else voiceRel * voiceEnv + (1f - voiceRel) * axVoice

                // 4. Resonancia, Formantes, Voz de Pecho y Voz de Cabeza en Vivo
                x *= smoothSupportScale
                if (useFormant) {
                    x = formantF2.process(formantF1.process(formantTiltF.process(x)))
                }
                if (useChest) x = chestF.process(x)
                if (chestSubAmount > 0.005f && voiceEnv > 0.008f) {
                    val subFreq = (baseF0Hz * instPitchRatio * 0.5).coerceIn(45.0, 220.0)
                    chestSubPhase += 2.0 * PI * subFreq / sampleRate
                    if (chestSubPhase >= 2.0 * PI) chestSubPhase -= 2.0 * PI
                    val subWave = sin(chestSubPhase).toFloat() * voiceEnv * chestSubAmount
                    x += chestSubLp.process(subWave)
                }
                if (useMask) x = maskF.process(x)
                if (useSquillo) x = squilloF.process(x)
                if (useHead) x = headF.process(x)
                if (headAirAmount > 0.002f && voiceEnv > 0.006f) {
                    val air = breathBp.process(nextWhiteNoise()) * voiceEnv * headAirAmount
                    x += air
                }
                if (useTract) x = tractF.process(x)

                // 5. Sintetizador Vocal Armónico en Tiempo Real (seguido por envolvente y F0 vivo)
                if (smoothSynthMix > 0.004f && synthMode != VocalSynthMode.OFF) {
                    val synthF0 = (baseF0Hz * instPitchRatio * synthDetuneRatio).coerceIn(52.0, 1100.0)
                    val synthSample = when (synthMode) {
                        VocalSynthMode.SUB_OCTAVE -> {
                            val f = (synthF0 * 0.5).coerceIn(40.0, 420.0)
                            synthPhase1 += 2.0 * PI * f / sampleRate
                            if (synthPhase1 >= 2.0 * PI) synthPhase1 -= 2.0 * PI
                            val rawSub = 0.72f * sin(synthPhase1).toFloat() + 0.28f * sin(synthPhase1 * 2.0).toFloat()
                            synthLp.process(rawSub) * voiceEnv * 1.45f
                        }
                        VocalSynthMode.CHOIR_HARMONY -> {
                            // Acorde vocal cálido: Unísono + 3ra Mayor (1.2599×) + 5ta Justa (1.4983×)
                            synthPhase1 += 2.0 * PI * synthF0 / sampleRate
                            synthPhase2 += 2.0 * PI * (synthF0 * 1.25992) / sampleRate
                            synthPhase3 += 2.0 * PI * (synthF0 * 1.49831) / sampleRate
                            if (synthPhase1 >= 2.0 * PI) synthPhase1 -= 2.0 * PI
                            if (synthPhase2 >= 2.0 * PI) synthPhase2 -= 2.0 * PI
                            if (synthPhase3 >= 2.0 * PI) synthPhase3 -= 2.0 * PI
                            val v1 = sin(synthPhase1).toFloat() + 0.35f * sin(synthPhase1 * 2.0).toFloat()
                            val v2 = sin(synthPhase2).toFloat() + 0.30f * sin(synthPhase2 * 2.0).toFloat()
                            val v3 = sin(synthPhase3).toFloat() + 0.25f * sin(synthPhase3 * 2.0).toFloat()
                            val choir = synthLp.process((v1 * 0.38f + v2 * 0.34f + v3 * 0.28f))
                            (synthFormant1.process(choir) * 0.65f + choir * 0.45f) * voiceEnv * 1.65f
                        }
                        VocalSynthMode.FORMANT_LEAD -> {
                            // Oscilador Sawtooth suave esculpido por formantes vocales F1 + F2
                            synthPhase1 += synthF0 / sampleRate
                            if (synthPhase1 >= 1.0) synthPhase1 -= 1.0
                            synthPhase2 += (synthF0 * 1.004) / sampleRate
                            if (synthPhase2 >= 1.0) synthPhase2 -= 1.0
                            val saw1 = (2.0 * synthPhase1 - 1.0).toFloat()
                            val saw2 = (2.0 * synthPhase2 - 1.0).toFloat()
                            val osc = synthLp.process((saw1 + saw2) * 0.42f)
                            val shaped = synthFormant1.process(osc) * 0.72f + synthFormant2.process(osc) * 0.58f
                            shaped * voiceEnv * 1.85f
                        }
                        VocalSynthMode.CRYSTAL_VOCODER -> {
                            // Portadora cristalina modulada por banda de inteligibilidad de tu propia voz
                            val hiVoice = abs(vocoderSenseBp.process(x))
                            vocoderHighEnv = vocoderHighEnv * 0.94f + hiVoice * 0.06f
                            synthPhase1 += 2.0 * PI * synthF0 / sampleRate
                            synthPhase2 += 2.0 * PI * (synthF0 * 2.0) / sampleRate
                            synthPhase3 += 2.0 * PI * (synthF0 * 3.0) / sampleRate
                            if (synthPhase1 >= 2.0 * PI) synthPhase1 -= 2.0 * PI
                            if (synthPhase2 >= 2.0 * PI) synthPhase2 -= 2.0 * PI
                            if (synthPhase3 >= 2.0 * PI) synthPhase3 -= 2.0 * PI
                            val carrier = sin(synthPhase1).toFloat() * 0.52f +
                                sin(synthPhase2).toFloat() * 0.32f +
                                sin(synthPhase3).toFloat() * 0.22f
                            val envMod = (voiceEnv * 0.75f + vocoderHighEnv * 1.4f).coerceIn(0f, 1.5f)
                            synthLp.process(carrier) * envMod * 1.75f
                        }
                        VocalSynthMode.OFF -> 0f
                    }
                    x = x * (1f - smoothSynthMix * 0.42f) + synthSample * smoothSynthMix
                }

                // 6. EQ 4 Bandas
                if (useEqL) x = lowEq.process(x)
                if (useEqLM) x = lowMidEq.process(x)
                if (useEqHM) x = highMidEq.process(x)
                if (useEqH) x = highEq.process(x)

                // 7. Compresor Dual FET + Óptico LA-2A + De-Esser + Calidez Valvular
                val ax = abs(x)
                fetEnv = if (ax > fetEnv) fetAtt * fetEnv + (1f - fetAtt) * ax else fetRel * fetEnv + (1f - fetRel) * ax
                val overFet = VoiceDspEngine.linearToDb(fetEnv) - dsp.compThresholdDb
                val grFet = if (overFet > 0f && dsp.compRatio > 1.01f) overFet * (1f - 1f / dsp.compRatio) else 0f
                x *= VoiceDspEngine.dbToLinear(-grFet)

                var grOpto = 0f
                if (fetOptoMix > 0.02f) {
                    val ax2 = abs(x)
                    optoEnv = if (ax2 > optoEnv) optoAtt * optoEnv + (1f - optoAtt) * ax2 else optoRel * optoEnv + (1f - optoRel) * ax2
                    val overOpto = VoiceDspEngine.linearToDb(optoEnv) - (dsp.compThresholdDb - 2f)
                    if (overOpto > 0f) {
                        grOpto = overOpto * 0.45f * fetOptoMix
                        x *= VoiceDspEngine.dbToLinear(-grOpto)
                    }
                }
                val grTotal = grFet + grOpto
                if (grTotal > blockMaxGr) blockMaxGr = grTotal
                x *= smoothMakeupLin

                if (deEssAmt > 0.02f) {
                    val sib = sibBp.process(x)
                    sibEnv = sibEnv * 0.96f + abs(sib) * 0.04f
                    val sibThresh = 0.065f * (1.25f - deEssAmt * 0.65f)
                    if (sibEnv > sibThresh) {
                        val cut = ((sibEnv - sibThresh) / sibEnv * deEssAmt * 0.85f).coerceIn(0f, 0.78f)
                        x -= sib * cut
                    }
                }

                if (dsp.tubeWarmth > 0.01f) {
                    val shaped = tanh((x * warmthDrive + 0.04f * dsp.tubeWarmth).toDouble()).toFloat() * warmthNorm
                    x = x * (1f - dsp.tubeWarmth * 0.65f) + shaped * (dsp.tubeWarmth * 0.65f)
                }
                x = dcBlock.process(x)

                // 8. Eco Analógico en Tiempo Real (retardo interpolado + filtro cálido en feedback)
                if (smoothEchoMix > 0.004f || echoLpState != 0f) {
                    var readPos = echoWrite - smoothEchoDelaySamples
                    if (readPos < 0f) readPos += echoBufSize
                    val rIdx0 = readPos.toInt() % echoBufSize
                    val rIdx1 = (rIdx0 + 1) % echoBufSize
                    val rFrac = readPos - readPos.toInt()
                    val delayed = echoBuf[rIdx0] * (1f - rFrac) + echoBuf[rIdx1] * rFrac
                    // Amortiguación cálida de cinta (~3.8 kHz) en el lazo de eco
                    echoLpState = delayed * 0.48f + echoLpState * 0.52f
                    val fbSample = if (smoothEchoMix > 0.004f) (x + echoLpState * smoothEchoFb) else (echoLpState * smoothEchoFb * 0.85f)
                    echoBuf[echoWrite] = fbSample.coerceIn(-2f, 2f)
                    echoWrite = (echoWrite + 1) % echoBufSize
                    if (smoothEchoMix > 0.004f) {
                        x = x * (1f - smoothEchoMix * 0.28f) + echoLpState * smoothEchoMix
                    }
                }

                // 9. Reverb Espacial Schroeder en Vivo
                if (smoothRevMix > 0.005f) {
                    var wet = 0f
                    for (c in combDelays.indices) {
                        val cb = combBufs[c]
                        val ci = combIdx[c]
                        val del = cb[ci]
                        combStore[c] = del * (1f - damp) + combStore[c] * damp
                        cb[ci] = x + combStore[c] * revFb
                        combIdx[c] = (ci + 1) % cb.size
                        wet += del
                    }
                    wet *= 0.25f
                    for (a in apDelays.indices) {
                        val ab = apBufs[a]
                        val ai = apIdx[a]
                        val bo = ab[ai]
                        val yAp = -wet + bo
                        ab[ai] = wet + bo * 0.5f
                        apIdx[a] = (ai + 1) % ab.size
                        wet = yAp
                    }
                    x = x * (1f - smoothRevMix * 0.42f) + wet * smoothRevMix
                }

                // 10. Limitador True-Peak suave + Regla #37 (0 NaN / Inf)
                val absOut = abs(x)
                val need = if (absOut > ceilingLin) ceilingLin / absOut else 1f
                limGain = if (need < limGain) need else limGain * limRel + (1f - limRel)
                x = (x * limGain).coerceIn(-ceilingLin, ceilingLin)
            }

            outFloat[written++] = if (x.isFinite()) x.coerceIn(-1f, 1f) else 0f
        }

        lastBlockMaxGainReductionDb = blockMaxGr
        return offset to written
    }
}

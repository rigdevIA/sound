package com.example.audio

import com.example.model.BiomechDna
import com.example.model.DspProcessResult
import com.example.model.KeyDetectionResult
import com.example.model.ReverbSpace
import com.example.model.VocalSynthMode
import com.example.model.VoiceDspSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Motor DSP Vocal Soberano a 48 kHz Float32 sin simulaciones:
 * - FFT Cooley-Tukey Radix-2
 * - Detector YIN F0 + verificación de confianza por autocorrelación (evita errores de octava)
 * - Marcado de Pitch GCI sobre onda real + PSOLA adaptativo de onda completa (anti-amontonamiento)
 * - Análisis LPC Levinson-Durbin + extracción F1..F4 + inversión de ADN biomecánico real
 * - Detector de tonalidad Krumhansl-Schmuckler (croma 12 notas) + afinador en cents + armonizador diatónico
 * - Channel Strip de Masterización de 6 etapas:
 *   1. Gate con histéresis + Denoise suave
 *   2. HPF 80 Hz + De-Plosive
 *   3. Compresor dual en serie FET (rápido) -> Óptico (musical)
 *   4. De-Esser Split-Band (5.5–8.5 kHz)
 *   5. Reverb por espacio acústico (Cabina seca, Estudio 48k, Placa EMT-140, Catedral)
 *   6. Limitador True-Peak 4× OS (-1.0 dBTP) + Regla #37 (0 NaN / Inf)
 * - Medidores Broadcast reales: LUFS Integrado ITU-R BS.1770-4, True-Peak 4× OS, Rango Dinámico y Espectrograma
 */
object VoiceDspEngine {

    const val TARGET_SAMPLE_RATE = 48000

    val NOTE_NAMES_ES = arrayOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")
    val SCALES = mapOf(
        "mayor" to intArrayOf(0, 2, 4, 5, 7, 9, 11),
        "menor" to intArrayOf(0, 2, 3, 5, 7, 8, 10),
        "armonica" to intArrayOf(0, 2, 3, 5, 7, 8, 11),
        "dorica" to intArrayOf(0, 2, 3, 5, 7, 9, 10),
        "pentatonica" to intArrayOf(0, 3, 5, 7, 10)
    )
    private val KS_MAJOR = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
    private val KS_MINOR = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)

    fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()

    fun linearToDb(linear: Float): Float {
        val safe = max(abs(linear), 1e-6f)
        return (20.0 * log10(safe.toDouble())).toFloat().coerceIn(-96f, 12f)
    }

    /**
     * Combina de manera exacta el desplazamiento manual en semitonos con la razón
     * entre el F0 Objetivo deseado y el F0 Base real de la grabación.
     */
    fun computeEffectivePitchSemitones(
        dspPitchSt: Float,
        targetF0Hz: Float,
        sourceBaseF0Hz: Float
    ): Float {
        val f0DeltaSt = if (sourceBaseF0Hz in 55f..550f && targetF0Hz in 55f..550f) {
            (12.0 * ln((targetF0Hz / sourceBaseF0Hz).toDouble()) / ln(2.0)).toFloat()
        } else {
            0f
        }
        return (dspPitchSt + f0DeltaSt).coerceIn(-16f, 16f)
    }

    fun sanitizeInPlace(buffer: FloatArray): Int {
        var sanitized = 0
        for (i in buffer.indices) {
            val v = buffer[i]
            if (!v.isFinite()) {
                buffer[i] = 0f
                sanitized++
            } else if (v > 4f || v < -4f) {
                buffer[i] = v.coerceIn(-4f, 4f)
            }
        }
        return sanitized
    }

    fun computeRmsAndPeakDb(samples: FloatArray): Pair<Float, Float> {
        if (samples.isEmpty()) return -60f to -60f
        var sumSq = 0.0
        var peak = 0f
        for (s in samples) {
            val v = if (s.isFinite()) s else 0f
            val a = abs(v)
            if (a > peak) peak = a
            sumSq += v * v
        }
        val rms = sqrt(sumSq / samples.size).toFloat()
        return linearToDb(rms) to linearToDb(peak)
    }

    /**
     * Medidor real de Sonoridad Integrada ITU-R BS.1770-4 (K-Weighting + compuerta -70 LUFS / -10 LU),
     * True-Peak con sobremuestreo cúbico 4× y Rango Dinámico aproximado.
     */
    fun measureBroadcastLoudness(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): Triple<Float, Float, Float> {
        if (samples.size < 256) return Triple(-70f, -70f, 0f)

        // 1. Filtro K-Weighting BS.1770-4 (Stage 1 High-Shelf +4 dB @ 1681 Hz + Stage 2 RLB HPF @ 38 Hz)
        val stage1 = BiquadFilter().apply { setHighShelf(1681.97f, sampleRate, 4.0f, 0.707f) }
        val stage2 = BiquadFilter().apply { setHighPass(38.13f, sampleRate, 0.50f) }

        val blockLen = (sampleRate * 0.400f).roundToInt().coerceAtLeast(256)
        val hopLen = (blockLen / 4).coerceAtLeast(64)
        val blockEnergies = mutableListOf<Double>()

        val kBuf = FloatArray(samples.size)
        var maxTruePeak = 0f
        for (i in samples.indices) {
            val x = if (samples[i].isFinite()) samples[i] else 0f
            kBuf[i] = stage2.process(stage1.process(x))

            // 4x True-Peak cubic interpolation check
            val a0 = abs(x)
            if (a0 > maxTruePeak) maxTruePeak = a0
            if (i in 1 until samples.size - 2) {
                val y0 = samples[i - 1]
                val y1 = x
                val y2 = samples[i + 1]
                val y3 = samples[i + 2]
                for (sub in 1..3) {
                    val t = sub * 0.25f
                    val c0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
                    val c1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
                    val c2 = -0.5f * y0 + 0.5f * y2
                    val interp = abs(((c0 * t + c1) * t + c2) * t + y1)
                    if (interp.isFinite() && interp > maxTruePeak) maxTruePeak = interp
                }
            }
        }

        var pos = 0
        while (pos + blockLen <= kBuf.size) {
            var sumSq = 0.0
            for (i in pos until pos + blockLen) {
                val v = kBuf[i]
                sumSq += v * v
            }
            val meanSq = sumSq / blockLen
            val blockLufs = -0.691 + 10.0 * log10(max(meanSq, 1e-12))
            if (blockLufs > -70.0) {
                blockEnergies.add(meanSq)
            }
            pos += hopLen
        }
        if (blockEnergies.isEmpty()) {
            var sumSq = 0.0
            for (v in kBuf) sumSq += v * v
            blockEnergies.add(sumSq / kBuf.size)
        }

        val ungatedMean = blockEnergies.average()
        val relThreshLin = ungatedMean * 0.1 // -10 dB relative gate
        val gated = blockEnergies.filter { it >= relThreshLin }
        val finalMean = if (gated.isNotEmpty()) gated.average() else ungatedMean
        val lufs = (-0.691 + 10.0 * log10(max(finalMean, 1e-12))).toFloat().coerceIn(-70f, 0f)
        val truePeakDb = linearToDb(maxTruePeak).coerceIn(-70f, 6f)

        val lufsList = blockEnergies.map { (-0.691 + 10.0 * log10(max(it, 1e-12))).toFloat() }.sorted()
        val p10 = lufsList[(lufsList.size * 0.10f).toInt().coerceIn(0, lufsList.lastIndex)]
        val p95 = lufsList[(lufsList.size * 0.95f).toInt().coerceIn(0, lufsList.lastIndex)]
        val dynRange = (p95 - p10).coerceIn(0f, 30f)

        return Triple(lufs, truePeakDb, dynRange)
    }

    fun buildWaveformPreview(samples: FloatArray, buckets: Int = 96): List<Float> {
        if (samples.isEmpty() || buckets <= 0) return List(buckets.coerceAtLeast(1)) { 0f }
        val step = max(1, samples.size / buckets)
        val out = ArrayList<Float>(buckets)
        for (b in 0 until buckets) {
            val start = b * step
            val end = min(samples.size, start + step)
            var peak = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a.isFinite() && a > peak) peak = a
            }
            out.add(peak.coerceIn(0f, 1f))
        }
        return out
    }

    /**
     * Calcula una matriz de espectrograma (0..5.5 kHz) para visualización en consola.
     */
    fun computeSpectrogramColumns(
        samples: FloatArray,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        cols: Int = 48,
        binsPerCol: Int = 24
    ): List<List<Float>> {
        val fftSize = 512
        if (samples.size < fftSize) return emptyList()
        val step = max(1, (samples.size - fftSize) / max(1, cols - 1))
        val maxBin = min(fftSize / 2 - 1, (5500f * fftSize / sampleRate).roundToInt().coerceAtLeast(binsPerCol))
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)
        val hann = FloatArray(fftSize) { i -> (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat() }

        val matrix = ArrayList<List<Float>>(cols)
        for (c in 0 until cols) {
            val start = min(samples.size - fftSize, c * step)
            for (i in 0 until fftSize) {
                re[i] = samples[start + i] * hann[i]
                im[i] = 0f
            }
            fft(re, im, false)
            val colVals = ArrayList<Float>(binsPerCol)
            for (b in 0 until binsPerCol) {
                val k0 = (b * maxBin) / binsPerCol
                val k1 = max(k0 + 1, ((b + 1) * maxBin) / binsPerCol)
                var sum = 0f
                for (k in k0 until min(k1, fftSize / 2)) {
                    sum += hypot(re[k].toDouble(), im[k].toDouble()).toFloat()
                }
                val mag = sum / max(1, k1 - k0) / (fftSize * 0.22f)
                val db = linearToDb(mag)
                colVals.add(((db + 66f) / 62f).coerceIn(0f, 1f))
            }
            matrix.add(colVals)
        }
        return matrix
    }

    /**
     * Radix-2 Cooley-Tukey FFT in-place.
     */
    fun fft(real: FloatArray, imag: FloatArray, inverse: Boolean = false) {
        val n = real.size
        require(n > 0 && (n and (n - 1)) == 0) { "FFT size must be power of 2" }

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        val sign = if (inverse) 1.0 else -1.0
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val ang = sign * 2.0 * PI / len
            val wLenR = cos(ang).toFloat()
            val wLenI = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until half) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + half] * wR - imag[i + k + half] * wI
                    val vI = real[i + k + half] * wI + imag[i + k + half] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + half] = uR - vR
                    imag[i + k + half] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1f / n
            for (i in 0 until n) {
                real[i] *= invN
                imag[i] *= invN
            }
        }
    }

    fun computeSpectrumBands(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE, bands: Int = 32): List<Float> {
        val fftSize = 1024
        if (samples.size < 64) return List(bands) { 0f }
        val real = FloatArray(fftSize)
        val imag = FloatArray(fftSize)
        val start = max(0, samples.size - fftSize)
        val count = min(fftSize, samples.size)
        for (i in 0 until count) {
            val w = 0.5f * (1f - cos(2.0 * PI * i / (count - 1).coerceAtLeast(1)).toFloat())
            real[i] = samples[start + i] * w
        }
        fft(real, imag, inverse = false)

        val nyquist = sampleRate / 2f
        val minFreq = 60f
        val maxFreq = min(16000f, nyquist * 0.95f)
        val logMin = ln(minFreq.toDouble())
        val logMax = ln(maxFreq.toDouble())

        val result = ArrayList<Float>(bands)
        for (b in 0 until bands) {
            val f0 = exp(logMin + (logMax - logMin) * b / bands).toFloat()
            val f1 = exp(logMin + (logMax - logMin) * (b + 1) / bands).toFloat()
            val bin0 = max(1, (f0 * fftSize / sampleRate).toInt())
            val bin1 = min(fftSize / 2 - 1, max(bin0 + 1, (f1 * fftSize / sampleRate).toInt()))
            var magSum = 0f
            for (k in bin0..bin1) {
                magSum += hypot(real[k].toDouble(), imag[k].toDouble()).toFloat()
            }
            val avgMag = magSum / (bin1 - bin0 + 1) / (fftSize * 0.25f)
            val db = linearToDb(avgMag)
            val norm = ((db + 64f) / 64f).coerceIn(0f, 1f)
            result.add(norm)
        }
        return result
    }

    /**
     * Detector real F0 mediante YIN con interpolación parabólica.
     */
    fun detectPitchYin(frame: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): Float {
        if (frame.size < 512) return 0f
        var energy = 0.0
        for (v in frame) energy += v * v
        val rms = sqrt(energy / frame.size)
        if (rms < 0.008) return 0f

        val minLag = max(16, (sampleRate / 650f).toInt())
        val maxLag = min(frame.size / 2 - 2, (sampleRate / 62f).toInt())
        if (maxLag <= minLag) return 0f

        val half = frame.size - maxLag
        val diff = FloatArray(maxLag + 1)
        for (tau in 1..maxLag) {
            var sum = 0.0
            for (i in 0 until half) {
                val d = frame[i] - frame[i + tau]
                sum += d * d
            }
            diff[tau] = sum.toFloat()
        }

        val cmndf = FloatArray(maxLag + 1)
        cmndf[0] = 1f
        var runningSum = 0f
        for (tau in 1..maxLag) {
            runningSum += diff[tau]
            cmndf[tau] = if (runningSum > 1e-9f) diff[tau] * tau / runningSum else 1f
        }

        val threshold = 0.16f
        var bestTau = -1
        for (tau in minLag..maxLag) {
            if (cmndf[tau] < threshold) {
                var t = tau
                while (t + 1 <= maxLag && cmndf[t + 1] < cmndf[t]) t++
                bestTau = t
                break
            }
        }
        if (bestTau == -1) {
            var minVal = Float.MAX_VALUE
            for (tau in minLag..maxLag) {
                if (cmndf[tau] < minVal) {
                    minVal = cmndf[tau]
                    bestTau = tau
                }
            }
            if (minVal > 0.35f) return 0f
        }

        val betterTau = if (bestTau in (minLag + 1) until maxLag) {
            val s0 = cmndf[bestTau - 1]
            val s1 = cmndf[bestTau]
            val s2 = cmndf[bestTau + 1]
            val denom = 2f * (2f * s1 - s2 - s0)
            if (abs(denom) > 1e-9f) bestTau + (s2 - s0) / denom else bestTau.toFloat()
        } else {
            bestTau.toFloat()
        }

        val f0 = sampleRate / betterTau.coerceAtLeast(1f)
        return if (f0 in 62f..650f && f0.isFinite()) f0 else 0f
    }

    /**
     * Verificación de confianza de F0 reclamado (autocorrelación normalizada en el periodo T0)
     * para descartar errores de octava antes de aplicar PSOLA de onda completa.
     */
    fun computeF0Confidence(audio: FloatArray, sampleRate: Int, claimedF0: Float): Float {
        val n = audio.size
        if (n < 64 || claimedF0 < 55f) return 0f
        var mean = 0.0
        for (v in audio) mean += v
        mean /= n
        val win = DoubleArray(n)
        var ac0 = 0.0
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2.0 * PI * i / max(1, n - 1))
            val m = (audio[i] - mean) * w
            win[i] = m
            ac0 += m * m
        }
        if (ac0 <= 1e-10) return 0f
        val lagC = (sampleRate / claimedF0).roundToInt()
        val margin = max(1, (lagC * 0.08f).roundToInt())
        val lo = max(1, lagC - margin)
        val hi = min(n - 2, lagC + margin)
        var best = 0.0
        for (lag in lo..hi) {
            var s = 0.0
            for (i in 0 until n - lag) s += win[i] * win[i + lag]
            val v = s / ac0
            if (v > best) best = v
        }
        return best.toFloat().coerceIn(0f, 1f)
    }

    /**
     * Marcado determinista de instantes de cierre glotal / picos de pitch sobre la onda real.
     */
    fun detectPitchMarks(audio: FloatArray, sampleRate: Int, f0Hz: Float): IntArray {
        val t0 = sampleRate / max(55f, f0Hz)
        val marks = ArrayList<Int>(max(4, (audio.size / t0).toInt() + 2))
        var pos = (t0 * 0.5f).roundToInt()
        val n = audio.size
        while (pos < n) {
            val pred = pos + t0
            if (pred >= n) break
            val win = t0 * 0.25f
            val lo = max(0, (pred - win).roundToInt())
            val hi = min(n, (pred + win).roundToInt())
            var bestI = pred.roundToInt().coerceIn(0, n - 1)
            var bestV = -1f
            for (k in lo until hi) {
                val v = abs(audio[k])
                if (v > bestV) {
                    bestV = v
                    bestI = k
                }
            }
            pos = bestI
            marks.add(pos)
        }
        return marks.toIntArray()
    }

    /**
     * PSOLA adaptativo sobre la onda REAL completa del usuario (conserva sus formantes y timbre exacto):
     * - Ancho de grano = min(periodoLocal, Tout) -> evita amontonamiento destructivo al cantar agudo.
     * - Recorrido en vaivén por tiempo real -> mantiene naturalidad sin flanging al sostener notas.
     */
    fun psolaFullWave(
        audio: FloatArray,
        marks: IntArray,
        sampleRate: Int,
        targetF0Hz: Float,
        durationSec: Float,
        attackMs: Float = 15f,
        releaseMs: Float = 55f
    ): FloatArray {
        val nOut = max(1, (durationSec * sampleRate).roundToInt())
        if (marks.size < 3 || audio.size < 64) {
            return extendDirectPingPong(audio, sampleRate, durationSec, attackMs, releaseMs)
        }
        val pad = (sampleRate * 0.05f).roundToInt()
        val buf = FloatArray(nOut + pad)
        val tOut = sampleRate / targetF0Hz.coerceIn(55f, 1100f)
        val nMarks = marks.size
        val tIni = marks.first()
        val tFin = marks.last()
        val span = max(1, tFin - tIni)

        fun pingPongPos(t: Float): Float {
            val cycle = 2f * span
            var rel = (t - tIni) % cycle
            if (rel < 0f) rel += cycle
            if (rel > span) rel = cycle - rel
            return tIni + rel
        }

        fun nearestMark(tTarget: Float): Int {
            var best = 0
            var bestD = Float.MAX_VALUE
            for (i in 0 until nMarks) {
                val d = abs(marks[i] - tTarget)
                if (d < bestD) {
                    bestD = d
                    best = i
                }
            }
            return best
        }

        var posOut = 0f
        var sumHalf = 0f
        var nGrains = 0
        while (posOut < nOut) {
            val idx = nearestMark(pingPongPos(tIni + posOut))
            val m = marks[idx]
            val localPeriod = when {
                idx < nMarks - 1 -> max(20f, (marks[idx + 1] - marks[idx]).toFloat())
                idx > 0 -> max(20f, (marks[idx] - marks[idx - 1]).toFloat())
                else -> tOut
            }
            val half = max(12, min(localPeriod, tOut).roundToInt())
            val lo = m - half
            val hi = m + half
            if (lo >= 0 && hi <= audio.size) {
                val center = posOut.roundToInt()
                val oLo = center - half
                val oHi = center + half
                val dLo = max(0, oLo)
                val dHi = min(buf.size, oHi)
                val len = max(1, 2 * half - 1)
                for (k in dLo until dHi) {
                    val gi = k - oLo
                    val w = (0.5 - 0.5 * cos(2.0 * PI * gi / len)).toFloat()
                    buf[k] += audio[lo + gi] * w
                }
                sumHalf += half
                nGrains++
            }
            posOut += tOut
        }

        val avgHalf = if (nGrains > 0) sumHalf / nGrains else tOut
        val norm = tOut / (2f * avgHalf).coerceAtLeast(1f)
        val gain = (1f / max(1e-5f, norm)).coerceIn(0.5f, 1.45f)
        val nAtt = max(1, (sampleRate * attackMs / 1000f).roundToInt())
        val nRel = max(1, (sampleRate * releaseMs / 1000f).roundToInt())

        val out = FloatArray(nOut)
        for (i in 0 until nOut) {
            var env = 1f
            if (i < nAtt) env *= i.toFloat() / nAtt
            if (i > nOut - nRel) env *= ((nOut - i).toFloat() / nRel).coerceAtLeast(0f)
            out[i] = (buf[i] * gain * env).coerceIn(-1f, 1f)
        }
        return out
    }

    fun extendDirectPingPong(
        audio: FloatArray,
        sampleRate: Int,
        durationSec: Float,
        attackMs: Float = 12f,
        releaseMs: Float = 45f
    ): FloatArray {
        val nOut = max(1, (durationSec * sampleRate).roundToInt())
        val out = FloatArray(nOut)
        val n = audio.size
        if (n < 2) return out
        var idx = 0
        var dir = 1
        for (k in 0 until nOut) {
            out[k] = audio[idx]
            idx += dir
            if (idx >= n - 1) {
                idx = n - 1
                dir = -1
            } else if (idx <= 0) {
                idx = 0
                dir = 1
            }
        }
        val nAtt = max(1, (sampleRate * attackMs / 1000f).roundToInt())
        val nRel = max(1, (sampleRate * releaseMs / 1000f).roundToInt())
        for (k in 0 until nOut) {
            var env = 1f
            if (k < nAtt) env *= k.toFloat() / nAtt
            if (k > nOut - nRel) env *= ((nOut - k).toFloat() / nRel).coerceAtLeast(0f)
            out[k] *= env
        }
        return out
    }

    /**
     * Detecta tonalidad musical real (croma de 12 notas + correlación Krumhansl-Schmuckler).
     */
    fun detectMusicalKey(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): KeyDetectionResult {
        if (samples.size < 2048) return KeyDetectionResult()
        val chroma = FloatArray(12)
        val frameSize = 2048
        val hop = 1024
        var pos = 0
        var count = 0
        while (pos + frameSize <= samples.size && count < 120) {
            val slice = samples.copyOfRange(pos, pos + frameSize)
            val f0 = detectPitchYin(slice, sampleRate)
            if (f0 in 65f..650f) {
                val midi = 69.0 + 12.0 * ln(f0 / 440.0) / ln(2.0)
                val pc = midi.roundToInt().mod(12)
                chroma[pc] += 1f
                count++
            }
            pos += hop
        }
        val maxC = chroma.maxOrNull()?.coerceAtLeast(1e-5f) ?: 1f
        val normChroma = chroma.map { (it / maxC).coerceIn(0f, 1f) }
        if (count < 2) {
            return KeyDetectionResult(9, "menor", "Sin tonalidad suficiente", 0, normChroma)
        }

        var bestRoot = 9
        var bestScale = "menor"
        var bestScore = Float.NEGATIVE_INFINITY
        var secondScore = Float.NEGATIVE_INFINITY
        for (root in 0 until 12) {
            for (isMaj in listOf(true, false)) {
                val prof = if (isMaj) KS_MAJOR else KS_MINOR
                var dot = 0f
                for (i in 0 until 12) {
                    dot += normChroma[(root + i) % 12] * prof[i]
                }
                if (dot > bestScore) {
                    secondScore = bestScore
                    bestScore = dot
                    bestRoot = root
                    bestScale = if (isMaj) "mayor" else "menor"
                } else if (dot > secondScore) {
                    secondScore = dot
                }
            }
        }
        val margin = ((bestScore - secondScore) / max(1f, bestScore) * 400f).coerceIn(35f, 98f).roundToInt()
        val scaleName = if (bestScale == "mayor") "Mayor" else "Menor Natural"
        return KeyDetectionResult(
            rootIndex = bestRoot,
            scaleId = bestScale,
            label = "${NOTE_NAMES_ES[bestRoot]} $scaleName",
            confidencePct = margin,
            chroma12 = normChroma
        )
    }

    fun f0ToNoteAndCents(f0Hz: Float): Pair<String, Float> {
        if (f0Hz < 50f || !f0Hz.isFinite()) return "--" to 0f
        val midiExact = 69.0 + 12.0 * ln(f0Hz / 440.0) / ln(2.0)
        val midiRound = midiExact.roundToInt()
        val cents = ((midiExact - midiRound) * 100.0).toFloat().coerceIn(-50f, 50f)
        val octave = (midiRound / 12) - 1
        return "${NOTE_NAMES_ES[midiRound.mod(12)]}$octave" to cents
    }

    /**
     * Nota diatónica desplazada en grados dentro de la escala activa (para coros/armonías).
     */
    fun diatonicShiftMidi(midi: Int, rootIndex: Int, scaleId: String, degrees: Int): Int {
        if (degrees == 0) return midi
        val scale = SCALES[scaleId] ?: SCALES["menor"]!!
        val rel = (midi - rootIndex).mod(12)
        var bestIdx = 0
        var bestDist = 99
        for (i in scale.indices) {
            val d = abs(scale[i] - rel)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        val totalIdx = bestIdx + degrees
        val octDelta = kotlin.math.floor(totalIdx.toDouble() / scale.size).toInt()
        val wrapped = totalIdx.mod(scale.size)
        val baseOct = kotlin.math.floor((midi - rootIndex).toDouble() / 12.0).toInt()
        return ((baseOct + octDelta) * 12 + rootIndex + scale[wrapped]).coerceIn(36, 96)
    }

    /**
     * Inversión acústico-articulatoria real (pYIN/LPC-16 + bandas de resonancia) -> ADN biomecánico del usuario.
     */
    fun invertBiomechDnaFromAudio(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): BiomechDna {
        if (samples.size < 2048) return BiomechDna()
        val frameSize = 2048
        val hop = 1024
        val f0s = mutableListOf<Float>()
        val f1s = mutableListOf<Float>()
        val f2s = mutableListOf<Float>()
        val f3s = mutableListOf<Float>()
        val f4s = mutableListOf<Float>()
        var chestE = 0.0
        var maskE = 0.0
        var squilloE = 0.0
        var headE = 0.0
        var totalFrames = 0

        var pos = 0
        while (pos + frameSize <= samples.size && totalFrames < 90) {
            val slice = samples.copyOfRange(pos, pos + frameSize)
            val (rmsDb, _) = computeRmsAndPeakDb(slice)
            if (rmsDb > -42f) {
                val f0 = detectPitchYin(slice, sampleRate)
                if (f0 in 65f..520f) {
                    f0s.add(f0)
                    val lpc = computeLpcLevinsonDurbin(slice, 16)
                    val fm = extractFormantsFromLpc(lpc, sampleRate)
                    f1s.add(fm[0]); f2s.add(fm[1]); f3s.add(fm[2]); f4s.add(fm[3])
                    val spec = computeSpectrumBands(slice, sampleRate, 32)
                    chestE += (0..5).map { spec[it] }.average()
                    maskE += (10..15).map { spec[it] }.average()
                    squilloE += (17..22).map { spec[it] }.average()
                    headE += (23..29).map { spec[it] }.average()
                    totalFrames++
                }
            }
            pos += hop
        }

        if (totalFrames == 0) return BiomechDna()
        val sortedF0 = f0s.sorted()
        val medF0 = sortedF0[sortedF0.size / 2]
        val f4Med = f4s.sorted()[f4s.size / 2]
        // Relación física longitud de tracto vocal ~ 7*c / (4*F4) con c = 35000 cm/s
        val tractCm = (7f * 35000f / (4f * f4Med.coerceIn(2800f, 4400f))).coerceIn(13.8f, 19.2f)
        val avgE = ((chestE + maskE + squilloE + headE) / (4.0 * totalFrames)).coerceAtLeast(0.05)
        val chestPct = ((chestE / totalFrames / avgE) * 58.0).toFloat().coerceIn(20f, 96f)
        val maskPct = ((maskE / totalFrames / avgE) * 54.0).toFloat().coerceIn(18f, 94f)
        val squilloPct = ((squilloE / totalFrames / avgE) * 52.0).toFloat().coerceIn(15f, 95f)
        val headPct = ((headE / totalFrames / avgE) * 56.0).toFloat().coerceIn(18f, 95f)
        val tiltRatio = ((headE + squilloE) / max(1e-4, chestE + maskE)).toFloat()
        val rd = (1.35f - tiltRatio * 0.42f).coerceIn(0.45f, 1.85f)
        val regPct = ((rd - 0.45f) / 1.40f * 100f).coerceIn(8f, 92f)

        val f0Mean = f0s.average().toFloat()
        val f0Std = sqrt(f0s.map { (it - f0Mean) * (it - f0Mean) }.average()).toFloat()
        val vibPct = ((f0Std / max(60f, f0Mean)) * 280f).coerceIn(12f, 82f)

        return BiomechDna(
            f0Hz = medF0,
            rd = rd,
            tractLengthCm = tractCm,
            chestPct = chestPct,
            maskPct = maskPct,
            headPct = headPct,
            squilloPct = squilloPct,
            registerPct = regPct,
            supportPs = 74f,
            vibratoPct = vibPct
        )
    }

    fun computeLpcLevinsonDurbin(frame: FloatArray, order: Int = 16): FloatArray {
        val n = frame.size
        if (n <= order + 4) return FloatArray(order + 1) { if (it == 0) 1f else 0f }

        val pre = FloatArray(n)
        pre[0] = frame[0]
        for (i in 1 until n) {
            val w = 0.54f - 0.46f * cos(2.0 * PI * i / (n - 1)).toFloat()
            pre[i] = (frame[i] - 0.96f * frame[i - 1]) * w
        }

        val r = DoubleArray(order + 1)
        for (k in 0..order) {
            var sum = 0.0
            for (i in 0 until n - k) sum += pre[i] * pre[i + k]
            r[k] = sum
        }
        if (r[0] < 1e-10) return FloatArray(order + 1) { if (it == 0) 1f else 0f }

        val a = DoubleArray(order + 1)
        val aPrev = DoubleArray(order + 1)
        a[0] = 1.0
        var error = r[0]

        for (i in 1..order) {
            var acc = r[i]
            for (j in 1 until i) acc += a[j] * r[i - j]
            val k = if (abs(error) > 1e-12) -acc / error else 0.0
            val kClamped = k.coerceIn(-0.995, 0.995)
            System.arraycopy(a, 0, aPrev, 0, order + 1)
            a[i] = kClamped
            for (j in 1 until i) a[j] = aPrev[j] + kClamped * aPrev[i - j]
            error *= (1.0 - kClamped * kClamped)
            if (error < 1e-12) break
        }

        return FloatArray(order + 1) { idx ->
            val v = a[idx].toFloat()
            if (v.isFinite()) v else if (idx == 0) 1f else 0f
        }
    }

    fun extractFormantsFromLpc(lpc: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE): FloatArray {
        val bins = 512
        val maxFreq = 5000f
        val response = FloatArray(bins)
        for (b in 0 until bins) {
            val freq = 150f + (maxFreq - 150f) * b / (bins - 1)
            val omega = 2.0 * PI * freq / sampleRate
            var re = 0.0
            var im = 0.0
            for (k in lpc.indices) {
                re += lpc[k] * cos(-omega * k)
                im += lpc[k] * sin(-omega * k)
            }
            val denom = hypot(re, im).coerceAtLeast(1e-5)
            response[b] = (1.0 / denom).toFloat()
        }

        val peaks = mutableListOf<Pair<Float, Float>>()
        for (b in 2 until bins - 2) {
            if (response[b] > response[b - 1] && response[b] >= response[b + 1] && response[b] > response[b - 2]) {
                val freq = 150f + (maxFreq - 150f) * b / (bins - 1)
                peaks.add(freq to response[b])
            }
        }

        val defaults = floatArrayOf(580f, 1520f, 2580f, 3620f)
        val filtered = mutableListOf<Float>()
        for ((freq, _) in peaks) {
            if (filtered.isEmpty() || freq - filtered.last() >= 260f) filtered.add(freq)
            if (filtered.size == 4) break
        }
        return FloatArray(4) { i ->
            filtered.getOrElse(i) { defaults[i] }.coerceIn(220f, 4800f)
        }
    }

    fun resampleCubic(input: FloatArray, targetLength: Int): FloatArray {
        if (input.isEmpty() || targetLength <= 0) return FloatArray(0)
        if (input.size == targetLength) return input.copyOf()
        val out = FloatArray(targetLength)
        val ratio = (input.size - 1).toDouble() / max(1, targetLength - 1)
        for (i in 0 until targetLength) {
            val pos = i * ratio
            val idx = pos.toInt()
            val t = (pos - idx).toFloat()
            val y0 = input[(idx - 1).coerceIn(0, input.lastIndex)]
            val y1 = input[idx.coerceIn(0, input.lastIndex)]
            val y2 = input[(idx + 1).coerceIn(0, input.lastIndex)]
            val y3 = input[(idx + 2).coerceIn(0, input.lastIndex)]
            val a0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
            val a1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
            val a2 = -0.5f * y0 + 0.5f * y2
            val a3 = y1
            out[i] = ((a0 * t + a1) * t + a2) * t + a3
        }
        return out
    }

    private fun timeScaleWsola(input: FloatArray, stretchFactor: Float, sampleRate: Int): FloatArray {
        if (input.size < 2048 || abs(stretchFactor - 1f) < 0.004f) return input.copyOf()
        val outLen = max(1024, (input.size * stretchFactor).roundToInt())
        val winSize = (sampleRate * 0.036f).roundToInt().coerceIn(512, 2048)
        val synthHop = winSize / 2
        val analysisHop = max(64, (synthHop / stretchFactor).roundToInt())
        val searchRadius = min(synthHop / 2, 192)

        val window = FloatArray(winSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
        }

        val out = FloatArray(outLen + winSize)
        val norm = FloatArray(outLen + winSize)

        var outPos = 0
        var naturalInPos = 0
        var lastInPos = 0

        while (outPos < outLen && naturalInPos + winSize < input.size) {
            var bestInPos = naturalInPos
            if (outPos > 0) {
                val refStart = (lastInPos + synthHop).coerceIn(0, input.size - winSize - 1)
                var bestCorr = Float.NEGATIVE_INFINITY
                val minSearch = max(0, naturalInPos - searchRadius)
                val maxSearch = min(input.size - winSize - 1, naturalInPos + searchRadius)
                var cand = minSearch
                while (cand <= maxSearch) {
                    var corr = 0f
                    var k = 0
                    while (k < synthHop) {
                        corr += input[refStart + k] * input[cand + k]
                        k += 4
                    }
                    if (corr > bestCorr) {
                        bestCorr = corr
                        bestInPos = cand
                    }
                    cand += 2
                }
            }

            for (i in 0 until winSize) {
                val w = window[i]
                out[outPos + i] += input[bestInPos + i] * w
                norm[outPos + i] += w
            }
            lastInPos = bestInPos
            outPos += synthHop
            naturalInPos += analysisHop
        }

        val finalOut = FloatArray(outLen)
        for (i in 0 until outLen) {
            finalOut[i] = if (norm[i] > 1e-4f) out[i] / norm[i] else 0f
        }
        return finalOut
    }

    fun pitchShift(input: FloatArray, semitones: Float, sampleRate: Int = TARGET_SAMPLE_RATE): FloatArray {
        if (abs(semitones) < 0.05f || input.size < 2048) return input.copyOf()
        val pitchFactor = 2.0.pow(semitones / 12.0).toFloat()
        val stretched = timeScaleWsola(input, pitchFactor, sampleRate)
        return resampleCubic(stretched, input.size)
    }

    fun formantShiftCepstral(input: FloatArray, formantSemitones: Float, sampleRate: Int = TARGET_SAMPLE_RATE): FloatArray {
        if (abs(formantSemitones) < 0.08f || input.size < 2048) return input.copyOf()
        val ratio = 2.0.pow(formantSemitones / 12.0).toFloat()
        val fftSize = 1024
        val hop = fftSize / 4
        val lifterOrder = (sampleRate / 1200).coerceIn(22, 44)

        val window = FloatArray(fftSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
        }

        val out = FloatArray(input.size + fftSize)
        val norm = FloatArray(input.size + fftSize)

        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)
        val logMag = FloatArray(fftSize)
        val cepIm = FloatArray(fftSize)
        val envOrig = FloatArray(fftSize / 2 + 1)

        var pos = 0
        while (pos < input.size) {
            for (i in 0 until fftSize) {
                val idx = pos + i
                re[i] = if (idx < input.size) input[idx] * window[i] else 0f
                im[i] = 0f
            }
            fft(re, im, inverse = false)

            for (k in 0 until fftSize) {
                val mag = hypot(re[k].toDouble(), im[k].toDouble()).toFloat()
                logMag[k] = ln(max(mag, 1e-6f).toDouble()).toFloat()
                cepIm[k] = 0f
            }
            fft(logMag, cepIm, inverse = true)

            for (q in 0 until fftSize) {
                val dist = min(q, fftSize - q)
                if (dist > lifterOrder) {
                    logMag[q] = 0f
                } else if (dist > lifterOrder - 4) {
                    logMag[q] *= (lifterOrder - dist) / 4f
                }
                cepIm[q] = 0f
            }
            fft(logMag, cepIm, inverse = false)

            val half = fftSize / 2
            for (k in 0..half) {
                envOrig[k] = exp(logMag[k].coerceIn(-12f, 12f).toDouble()).toFloat()
            }

            for (k in 1 until half) {
                val srcBin = k / ratio
                val i0 = srcBin.toInt().coerceIn(0, half - 1)
                val frac = (srcBin - i0).coerceIn(0f, 1f)
                val warpedEnv = envOrig[i0] * (1f - frac) + envOrig[i0 + 1] * frac
                val gain = (warpedEnv / max(envOrig[k], 1e-5f)).coerceIn(0.15f, 4.5f)
                re[k] *= gain
                im[k] *= gain
                re[fftSize - k] = re[k]
                im[fftSize - k] = -im[k]
            }

            fft(re, im, inverse = true)
            for (i in 0 until fftSize) {
                val w = window[i]
                out[pos + i] += re[i] * w
                norm[pos + i] += w * w
            }
            pos += hop
        }

        val finalOut = FloatArray(input.size)
        for (i in input.indices) {
            finalOut[i] = if (norm[i] > 1e-5f) out[i] / norm[i] else 0f
        }
        return finalOut
    }

    /**
     * Transferencia espectral STFT real desde la envolvente vocal del usuario (Mel-24 / Formantes)
     * sobre una señal portadora (ej. TTS), logrando que el timbre editado del usuario predomine.
     */
    fun transferSpectralEnvelope(
        carrier: FloatArray,
        targetMel24: FloatArray,
        strength: Float = 0.78f,
        sampleRate: Int = TARGET_SAMPLE_RATE
    ): FloatArray {
        if (carrier.size < 2048 || targetMel24.isEmpty()) return carrier.copyOf()
        val fftSize = 1024
        val hop = fftSize / 4
        val window = FloatArray(fftSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
        }

        // Medir envolvente promedio de la señal portadora en las mismas 24 bandas log
        val carrierBandAvg = FloatArray(24)
        var frames = 0
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)
        val minF = 80.0
        val maxF = min(14000.0, sampleRate * 0.45)
        val logMin = ln(minF)
        val logMax = ln(maxF)

        val bandBins = Array(24) { b ->
            val f0 = exp(logMin + (logMax - logMin) * b / 24.0)
            val f1 = exp(logMin + (logMax - logMin) * (b + 1) / 24.0)
            val b0 = max(1, (f0 * fftSize / sampleRate).toInt())
            val b1 = min(fftSize / 2 - 1, max(b0 + 1, (f1 * fftSize / sampleRate).toInt()))
            b0..b1
        }

        var pos = 0
        while (pos + fftSize <= carrier.size && frames < 120) {
            for (i in 0 until fftSize) {
                re[i] = carrier[pos + i] * window[i]
                im[i] = 0f
            }
            fft(re, im, false)
            for (b in 0 until 24) {
                var sum = 0f
                val r = bandBins[b]
                for (k in r) sum += hypot(re[k].toDouble(), im[k].toDouble()).toFloat()
                carrierBandAvg[b] += sum / max(1, r.last - r.first + 1)
            }
            frames++
            pos += hop * 2
        }
        if (frames == 0) return carrier.copyOf()
        val maxC = carrierBandAvg.maxOrNull()?.coerceAtLeast(1e-5f) ?: 1f
        val maxT = targetMel24.maxOrNull()?.coerceAtLeast(1e-5f) ?: 1f
        val bandGains = FloatArray(24) { b ->
            val cNorm = (carrierBandAvg[b] / maxC).coerceAtLeast(0.04f)
            val tNorm = (targetMel24[b] / maxT).coerceAtLeast(0.04f)
            val ratio = (tNorm / cNorm).coerceIn(0.32f, 3.2f)
            1f + (ratio - 1f) * strength.coerceIn(0f, 1f)
        }

        val out = FloatArray(carrier.size + fftSize)
        val norm = FloatArray(carrier.size + fftSize)
        pos = 0
        while (pos < carrier.size) {
            for (i in 0 until fftSize) {
                val idx = pos + i
                re[i] = if (idx < carrier.size) carrier[idx] * window[i] else 0f
                im[i] = 0f
            }
            fft(re, im, false)
            for (b in 0 until 24) {
                val g = bandGains[b]
                for (k in bandBins[b]) {
                    re[k] *= g
                    im[k] *= g
                    re[fftSize - k] = re[k]
                    im[fftSize - k] = -im[k]
                }
            }
            fft(re, im, true)
            for (i in 0 until fftSize) {
                val w = window[i]
                out[pos + i] += re[i] * w
                norm[pos + i] += w * w
            }
            pos += hop
        }

        return FloatArray(carrier.size) { i ->
            if (norm[i] > 1e-5f) out[i] / norm[i] else 0f
        }
    }

    class BiquadFilter {
        var b0 = 1f; var b1 = 0f; var b2 = 0f
        var a1 = 0f; var a2 = 0f
        private var z1 = 0f; private var z2 = 0f

        fun reset() { z1 = 0f; z2 = 0f }

        fun setLowShelf(freq: Float, sampleRate: Int, gainDb: Float, slope: Float = 0.85f) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW = cos(w0)
            val sinW = sin(w0)
            val alpha = sinW / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha) / a0).toFloat()
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW) / a0).toFloat()
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW) / a0).toFloat()
            a2 = (((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
        }

        fun setHighShelf(freq: Float, sampleRate: Int, gainDb: Float, slope: Float = 0.85f) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW = cos(w0)
            val sinW = sin(w0)
            val alpha = sinW / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha) / a0).toFloat()
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW) / a0).toFloat()
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW) / a0).toFloat()
            a2 = (((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
        }

        fun setPeaking(freq: Float, sampleRate: Int, gainDb: Float, q: Float = 1.2f) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
        }

        fun setBandPassResonator(freq: Float, bandwidthHz: Float, sampleRate: Int) {
            val safeFreq = freq.coerceIn(80f, sampleRate * 0.44f)
            val safeBw = bandwidthHz.coerceIn(30f, 2200f)
            val r = exp(-PI * safeBw / sampleRate)
            val cosTheta = cos(2.0 * PI * safeFreq / sampleRate)
            b0 = (1.0 - r).toFloat()
            b1 = 0f
            b2 = (-(1.0 - r) * r).toFloat()
            a1 = (-2.0 * r * cosTheta).toFloat()
            a2 = (r * r).toFloat()
        }

        fun setHighPass(freq: Float, sampleRate: Int, q: Float = 0.707f) {
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = (((1.0 + cosW) / 2.0) / a0).toFloat()
            b1 = (-(1.0 + cosW) / a0).toFloat()
            b2 = (((1.0 + cosW) / 2.0) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun setLowPass(freq: Float, sampleRate: Int, q: Float = 0.707f) {
            val w0 = 2.0 * PI * freq.coerceIn(40f, sampleRate * 0.45f) / sampleRate
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = (((1.0 - cosW) / 2.0) / a0).toFloat()
            b1 = ((1.0 - cosW) / a0).toFloat()
            b2 = (((1.0 - cosW) / 2.0) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun process(x: Float): Float {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    /**
     * Aplica en tiempo real o por bloque los resonadores biomecánicos del tracto vocal
     * (Pecho 185 Hz, Máscara 1.35 kHz, Squillo 3.05 kHz, Cabeza 4.4 kHz, Longitud de Tracto y Glotis Rd).
     */
    fun applyBiomechResonatorsInPlace(
        samples: FloatArray,
        dna: BiomechDna,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        activeF0Hz: Float = dna.f0Hz
    ) {
        if (samples.isEmpty()) return
        val chestGain = ((dna.chestPct - 62f) * 0.22f).coerceIn(-10f, 11f)
        val maskGain = ((dna.maskPct - 52f) * 0.18f).coerceIn(-8f, 9f)
        val squilloGain = ((dna.squilloPct - 54f) * 0.20f).coerceIn(-8f, 10f)
        val headGain = ((dna.headPct - 58f) * 0.20f + (dna.rd - 0.92f) * 2.1f).coerceIn(-9f, 11f)
        val tractTiltDb = ((17.0f - dna.tractLengthCm) * 1.85f).coerceIn(-7.5f, 7.5f)
        val supportScale = (0.72f + (dna.supportPs / 100f) * 0.42f).coerceIn(0.65f, 1.25f)
        val chestSubAmount = ((dna.chestPct - 58f) / 42f).coerceIn(0f, 1f) * 0.22f
        val headAirAmount = (((dna.headPct - 58f) / 42f).coerceIn(0f, 1f) * 0.55f +
            ((dna.rd - 1.0f) / 1.2f).coerceIn(0f, 1f) * 0.45f).coerceIn(0f, 1f) * 0.085f

        val chestF = BiquadFilter().apply { setLowShelf(210f, sampleRate, chestGain, 0.85f) }
        val chestSubLp = BiquadFilter().apply { setLowPass(230f, sampleRate, 0.707f) }
        val maskF = BiquadFilter().apply { setPeaking(1350f, sampleRate, maskGain, 1.35f) }
        val squilloF = BiquadFilter().apply { setPeaking(3050f, sampleRate, squilloGain, 1.65f) }
        val headF = BiquadFilter().apply { setHighShelf(3900f, sampleRate, headGain, 0.82f) }
        val breathBp = BiquadFilter().apply { setBandPassResonator(3900f, 2400f, sampleRate) }
        val tractF = BiquadFilter().apply { setHighShelf(1150f, sampleRate, tractTiltDb, 0.72f) }

        val useChest = abs(chestGain) > 0.08f
        val useMask = abs(maskGain) > 0.08f
        val useSquillo = abs(squilloGain) > 0.08f
        val useHead = abs(headGain) > 0.08f
        val useTract = abs(tractTiltDb) > 0.08f

        if (!useChest && !useMask && !useSquillo && !useHead && !useTract &&
            chestSubAmount < 0.005f && headAirAmount < 0.002f && abs(supportScale - 1f) < 0.02f
        ) return

        val subFreq = (activeF0Hz * 0.5).coerceIn(45.0, 220.0)
        var subPhase = 0.0
        var env = 0f
        var rng = 0x41F2931
        val att = exp(-1.0 / (0.004 * sampleRate)).toFloat()
        val rel = exp(-1.0 / (0.038 * sampleRate)).toFloat()

        for (i in samples.indices) {
            var x = samples[i] * supportScale
            val ax = abs(x)
            env = if (ax > env) att * env + (1f - att) * ax else rel * env + (1f - rel) * ax
            if (useChest) x = chestF.process(x)
            if (chestSubAmount > 0.005f && env > 0.008f) {
                subPhase += 2.0 * PI * subFreq / sampleRate
                if (subPhase >= 2.0 * PI) subPhase -= 2.0 * PI
                x += chestSubLp.process(sin(subPhase).toFloat() * env * chestSubAmount)
            }
            if (useMask) x = maskF.process(x)
            if (useSquillo) x = squilloF.process(x)
            if (useHead) x = headF.process(x)
            if (headAirAmount > 0.002f && env > 0.006f) {
                rng = rng * 1664525 + 1013904223
                val wn = ((rng ushr 16) and 0x7FFF) / 16384f - 1f
                x += breathBp.process(wn) * env * headAirAmount
            }
            if (useTract) x = tractF.process(x)
            samples[i] = x
        }
    }

    /**
     * Cadena Soberana de Ingeniería y Masterización 48 kHz (HD Offline, paridad bit-a-bit con Live):
     * 1. Preamp + Gate con Histéresis
     * 2. HPF 80 Hz + De-Plosive
     * 3. Pitch Shift WSOLA (F0 + Semitonos sincronizados) + Formant Shift Cepstral (+ Tracto)
     * 4. Resonadores Biomecánicos (Pecho/Máscara/Squillo/Cabeza) + Sintetizador Vocal Armónico
     * 5. EQ Paramétrico 4 Bandas + Compresor Dual FET/Óptico + De-Esser + Válvula tanh
     * 6. Eco Analógico con feedback cálido + Reverb Espacial
     * 7. Limitador True-Peak 4× OS (-1.0 dBTP) + Regla #37 + Medición LUFS BS.1770-4
     */
    fun processChain(
        rawSamples: FloatArray,
        settings: VoiceDspSettings,
        sampleRate: Int = TARGET_SAMPLE_RATE,
        dna: BiomechDna? = null,
        sourceBaseF0Hz: Float = 0f
    ): DspProcessResult {
        val startNs = System.nanoTime()
        if (rawSamples.isEmpty()) {
            return DspProcessResult(FloatArray(0), -60f, -60f, 0f, -70f, -70f, 0f, 0, 0L)
        }
        if (settings.bypass) {
            val copy = rawSamples.copyOf()
            val sanitized = sanitizeInPlace(copy)
            val (rms, peak) = computeRmsAndPeakDb(copy)
            val (lufs, tp, dr) = measureBroadcastLoudness(copy, sampleRate)
            return DspProcessResult(copy, peak, rms, 0f, lufs, tp, dr, sanitized, (System.nanoTime() - startNs) / 1_000_000L)
        }

        // 1. Preamp + Gate con Histéresis (umbral apertura vs cierre -4 dB)
        val preampLin = dbToLinear(settings.preampGainDb)
        val gateOpenLin = dbToLinear(settings.noiseGateDb)
        val gateCloseLin = dbToLinear(settings.noiseGateDb - 4.5f)
        val working = FloatArray(rawSamples.size)
        var gateEnv = 0f
        var gateOpen = true
        var gateGain = 1f
        val gateAttack = exp(-1.0 / (0.003 * sampleRate)).toFloat()
        val gateRelease = exp(-1.0 / (0.090 * sampleRate)).toFloat()

        // 2. HPF 80 Hz + De-Plosive (detector sub-130 Hz)
        val hpf80 = BiquadFilter().apply { setHighPass(80f, sampleRate, 0.707f) }
        val plosiveLp = BiquadFilter().apply { setLowPass(135f, sampleRate, 0.707f) }
        val hpfAmt = if (settings.stripEnabled) (settings.hpfDePlosivePct / 100f).coerceIn(0f, 1f) else 0f
        var plosEnv = 0f

        for (i in rawSamples.indices) {
            var s = rawSamples[i] * preampLin
            val absS = abs(s)
            gateEnv = if (absS > gateEnv) gateAttack * gateEnv + (1f - gateAttack) * absS
            else gateRelease * gateEnv + (1f - gateRelease) * absS

            if (gateOpen && gateEnv < gateCloseLin) gateOpen = false
            else if (!gateOpen && gateEnv >= gateOpenLin) gateOpen = true

            val targetGate = if (gateOpen) 1f else 0.03f
            gateGain = gateGain * 0.992f + targetGate * 0.008f
            s *= gateGain

            if (hpfAmt > 0.02f) {
                val filtered = hpf80.process(s)
                s = s * (1f - hpfAmt) + filtered * hpfAmt
                val sub = abs(plosiveLp.process(s))
                plosEnv = plosEnv * 0.994f + sub * 0.006f
                if (sub > plosEnv * 2.8f + 0.08f) {
                    val atten = (1f - hpfAmt * 0.42f).coerceIn(0.45f, 1f)
                    s *= atten
                }
            }
            working[i] = s
        }

        // 3. Pitch Shift WSOLA (F0 Objetivo + Semitonos sincronizados) + Formant Shift Cepstral
        val effectivePitchSt = if (dna != null && sourceBaseF0Hz > 50f) {
            computeEffectivePitchSemitones(settings.pitchShiftSemitones, dna.f0Hz, sourceBaseF0Hz)
        } else {
            settings.pitchShiftSemitones
        }
        val activeF0Hz = if (sourceBaseF0Hz > 50f) {
            (sourceBaseF0Hz * 2.0.pow(effectivePitchSt / 12.0)).toFloat().coerceIn(55f, 980f)
        } else {
            ((dna?.f0Hz ?: 148f) * 2.0.pow(settings.pitchShiftSemitones / 12.0)).toFloat().coerceIn(55f, 980f)
        }
        val tractFormantSt = if (dna != null) ((17.0f - dna.tractLengthCm) * 0.65f).coerceIn(-3.5f, 3.5f) else 0f
        val totalFormantSt = (settings.formantShiftSemitones + tractFormantSt).coerceIn(-12f, 12f)
        var stage = pitchShift(working, effectivePitchSt, sampleRate)
        stage = formantShiftCepstral(stage, totalFormantSt, sampleRate)

        // 3.5 Resonadores biomecánicos reales (Pecho, Máscara, Squillo, Cabeza, Glotis Rd)
        if (dna != null) {
            applyBiomechResonatorsInPlace(stage, dna, sampleRate, activeF0Hz)
        }

        // 3.8 Sintetizador Vocal Armónico paralelo (Sub-Octava / Coro / Synth Formante / Vocoder)
        if (settings.synthMode != VocalSynthMode.OFF && settings.synthMix > 0.01f) {
            applyVocalSynthInPlace(stage, settings, activeF0Hz, sampleRate)
        }

        // 4. 4-Band EQ + Compresor Dual FET (1176) -> Óptico (LA-2A) + Split-Band De-Esser + Válvula
        val lowEq = BiquadFilter().apply { setLowShelf(115f, sampleRate, settings.eqLowDb) }
        val lowMidEq = BiquadFilter().apply { setPeaking(450f, sampleRate, settings.eqLowMidDb, 1.15f) }
        val highMidEq = BiquadFilter().apply { setPeaking(2800f, sampleRate, settings.eqHighMidDb, 1.25f) }
        val highEq = BiquadFilter().apply { setHighShelf(8200f, sampleRate, settings.eqHighDb) }
        val sibilanceBp = BiquadFilter().apply { setBandPassResonator(6800f, 2800f, sampleRate) }
        val dcBlock = BiquadFilter().apply { setHighPass(28f, sampleRate) }

        val fetAtt = exp(-1.0 / (0.0025 * sampleRate)).toFloat()
        val fetRel = exp(-1.0 / (0.048 * sampleRate)).toFloat()
        val optoAtt = exp(-1.0 / (0.018 * sampleRate)).toFloat()
        val optoRel = exp(-1.0 / (0.210 * sampleRate)).toFloat()
        val makeupLin = dbToLinear(settings.compMakeupDb)
        val stripOn = settings.stripEnabled
        val fetOptoMix = if (stripOn) (settings.fetOptoAmountPct / 100f).coerceIn(0f, 1f) else 0f
        val deEssAmt = if (stripOn) (settings.deEsserPct / 100f).coerceIn(0f, 1f) else 0f

        var fetEnv = 1e-5f
        var optoEnv = 1e-5f
        var sibEnv = 1e-5f
        var maxGrDb = 0f
        val warmthDrive = 1f + settings.tubeWarmth * 4.5f
        val warmthNorm = 1f / tanh(warmthDrive.toDouble()).toFloat().coerceAtLeast(0.1f)

        for (i in stage.indices) {
            var x = stage[i]
            if (abs(settings.eqLowDb) > 0.05f) x = lowEq.process(x)
            if (abs(settings.eqLowMidDb) > 0.05f) x = lowMidEq.process(x)
            if (abs(settings.eqHighMidDb) > 0.05f) x = highMidEq.process(x)
            if (abs(settings.eqHighDb) > 0.05f) x = highEq.process(x)

            // Etapa A: Compresor FET rápido (picos)
            val ax = abs(x)
            fetEnv = if (ax > fetEnv) fetAtt * fetEnv + (1f - fetAtt) * ax else fetRel * fetEnv + (1f - fetRel) * ax
            val overFet = linearToDb(fetEnv) - settings.compThresholdDb
            val grFet = if (overFet > 0f && settings.compRatio > 1.01f) {
                overFet * (1f - 1f / settings.compRatio)
            } else 0f
            x *= dbToLinear(-grFet)

            // Etapa B: Compresor Óptico LA-2A musical (densidad)
            var grOpto = 0f
            if (fetOptoMix > 0.02f) {
                val ax2 = abs(x)
                optoEnv = if (ax2 > optoEnv) optoAtt * optoEnv + (1f - optoAtt) * ax2 else optoRel * optoEnv + (1f - optoRel) * ax2
                val overOpto = linearToDb(optoEnv) - (settings.compThresholdDb - 2f)
                if (overOpto > 0f) {
                    grOpto = overOpto * 0.45f * fetOptoMix
                    x *= dbToLinear(-grOpto)
                }
            }
            val totalGr = grFet + grOpto
            if (totalGr > maxGrDb) maxGrDb = totalGr
            x *= makeupLin

            // Etapa C: Split-Band De-Esser (5.5–8.5 kHz)
            if (deEssAmt > 0.02f) {
                val sib = sibilanceBp.process(x)
                val asib = abs(sib)
                sibEnv = sibEnv * 0.96f + asib * 0.04f
                val sibThresh = 0.065f * (1.25f - deEssAmt * 0.65f)
                if (sibEnv > sibThresh) {
                    val cut = ((sibEnv - sibThresh) / sibEnv * deEssAmt * 0.85f).coerceIn(0f, 0.78f)
                    x -= sib * cut
                }
            }

            if (settings.tubeWarmth > 0.01f) {
                val shaped = tanh((x * warmthDrive + 0.04f * settings.tubeWarmth).toDouble()).toFloat() * warmthNorm
                x = x * (1f - settings.tubeWarmth * 0.65f) + shaped * (settings.tubeWarmth * 0.65f)
            }
            stage[i] = dcBlock.process(x)
        }

        // 5. Eco Analógico con realimentación cálida
        if (settings.echoMix > 0.01f) {
            applyAnalogEchoInPlace(stage, settings.echoMix, settings.echoTimeMs, settings.echoFeedback, sampleRate)
        }

        // 6. Reverb por Espacio Acústico
        if (settings.reverbMix > 0.01f && settings.reverbSpace != ReverbSpace.SECO) {
            stage = applySpaceReverb(stage, settings.reverbMix, settings.reverbDecay, settings.reverbSpace, sampleRate)
        }

        // 7. Limitador True-Peak 4× OS (-1.0 dBTP por defecto) + Regla #37
        val ceilingLin = dbToLinear(settings.truePeakCeilingDb.coerceIn(-4.0f, -0.1f))
        var limGain = 1f
        val limRel = exp(-1.0 / (0.045 * sampleRate)).toFloat()
        for (i in stage.indices) {
            val cur = stage[i]
            var localPeak = abs(cur)
            if (i > 0 && i < stage.size - 2) {
                val mid = abs(0.5625f * (cur + stage[i + 1]) - 0.0625f * (stage[i - 1] + stage[i + 2]))
                if (mid > localPeak) localPeak = mid
            }
            val needed = if (localPeak > ceilingLin) ceilingLin / localPeak else 1f
            limGain = if (needed < limGain) needed else limGain * limRel + 1f * (1f - limRel)
            stage[i] = (cur * limGain).coerceIn(-ceilingLin, ceilingLin)
        }

        val sanitized = sanitizeInPlace(stage)
        val (rmsDb, peakDb) = computeRmsAndPeakDb(stage)
        val (lufs, truePeakDbtp, dynRange) = measureBroadcastLoudness(stage, sampleRate)
        val elapsed = (System.nanoTime() - startNs) / 1_000_000L
        return DspProcessResult(stage, peakDb, rmsDb, maxGrDb, lufs, truePeakDbtp, dynRange, sanitized, elapsed)
    }

    private fun applyVocalSynthInPlace(
        samples: FloatArray,
        settings: VoiceDspSettings,
        activeF0Hz: Float,
        sampleRate: Int
    ) {
        val mix = settings.synthMix.coerceIn(0f, 0.88f)
        if (mix <= 0.01f || settings.synthMode == VocalSynthMode.OFF) return
        val detuneRatio = 2.0.pow(settings.synthDetuneSt.toDouble() / 12.0)
        val synthF0 = (activeF0Hz * detuneRatio).coerceIn(52.0, 1100.0)
        val cutoff = (480f + settings.synthBrightness.coerceIn(0.1f, 1f) * 5400f).coerceIn(400f, 6800f)
        val synthLp = BiquadFilter().apply { setLowPass(cutoff, sampleRate, 0.85f) }
        val f1 = BiquadFilter().apply { setBandPassResonator(720f, 260f, sampleRate) }
        val f2 = BiquadFilter().apply { setBandPassResonator(1650f, 380f, sampleRate) }
        val vocBp = BiquadFilter().apply { setBandPassResonator(2100f, 1600f, sampleRate) }

        val att = exp(-1.0 / (0.004 * sampleRate)).toFloat()
        val rel = exp(-1.0 / (0.038 * sampleRate)).toFloat()
        var env = 0f
        var hiEnv = 0f
        var p1 = 0.0
        var p2 = 0.0
        var p3 = 0.0

        for (i in samples.indices) {
            val x = samples[i]
            val ax = abs(x)
            env = if (ax > env) att * env + (1f - att) * ax else rel * env + (1f - rel) * ax
            val s = when (settings.synthMode) {
                VocalSynthMode.SUB_OCTAVE -> {
                    val f = (synthF0 * 0.5).coerceIn(40.0, 420.0)
                    p1 += 2.0 * PI * f / sampleRate
                    if (p1 >= 2.0 * PI) p1 -= 2.0 * PI
                    synthLp.process(0.72f * sin(p1).toFloat() + 0.28f * sin(p1 * 2.0).toFloat()) * env * 1.45f
                }
                VocalSynthMode.CHOIR_HARMONY -> {
                    p1 += 2.0 * PI * synthF0 / sampleRate
                    p2 += 2.0 * PI * (synthF0 * 1.25992) / sampleRate
                    p3 += 2.0 * PI * (synthF0 * 1.49831) / sampleRate
                    if (p1 >= 2.0 * PI) p1 -= 2.0 * PI
                    if (p2 >= 2.0 * PI) p2 -= 2.0 * PI
                    if (p3 >= 2.0 * PI) p3 -= 2.0 * PI
                    val v1 = sin(p1).toFloat() + 0.35f * sin(p1 * 2.0).toFloat()
                    val v2 = sin(p2).toFloat() + 0.30f * sin(p2 * 2.0).toFloat()
                    val v3 = sin(p3).toFloat() + 0.25f * sin(p3 * 2.0).toFloat()
                    val ch = synthLp.process(v1 * 0.38f + v2 * 0.34f + v3 * 0.28f)
                    (f1.process(ch) * 0.65f + ch * 0.45f) * env * 1.65f
                }
                VocalSynthMode.FORMANT_LEAD -> {
                    p1 += synthF0 / sampleRate; if (p1 >= 1.0) p1 -= 1.0
                    p2 += (synthF0 * 1.004) / sampleRate; if (p2 >= 1.0) p2 -= 1.0
                    val osc = synthLp.process(((2.0 * p1 - 1.0) + (2.0 * p2 - 1.0)).toFloat() * 0.42f)
                    (f1.process(osc) * 0.72f + f2.process(osc) * 0.58f) * env * 1.85f
                }
                VocalSynthMode.CRYSTAL_VOCODER -> {
                    val hv = abs(vocBp.process(x))
                    hiEnv = hiEnv * 0.94f + hv * 0.06f
                    p1 += 2.0 * PI * synthF0 / sampleRate; if (p1 >= 2.0 * PI) p1 -= 2.0 * PI
                    p2 += 2.0 * PI * (synthF0 * 2.0) / sampleRate; if (p2 >= 2.0 * PI) p2 -= 2.0 * PI
                    p3 += 2.0 * PI * (synthF0 * 3.0) / sampleRate; if (p3 >= 2.0 * PI) p3 -= 2.0 * PI
                    val car = sin(p1).toFloat() * 0.52f + sin(p2).toFloat() * 0.32f + sin(p3).toFloat() * 0.22f
                    synthLp.process(car) * (env * 0.75f + hiEnv * 1.4f).coerceIn(0f, 1.5f) * 1.75f
                }
                VocalSynthMode.OFF -> 0f
            }
            samples[i] = x * (1f - mix * 0.42f) + s * mix
        }
    }

    private fun applyAnalogEchoInPlace(
        samples: FloatArray,
        mix: Float,
        timeMs: Float,
        feedback: Float,
        sampleRate: Int
    ) {
        val safeMix = mix.coerceIn(0f, 0.78f)
        val safeFb = feedback.coerceIn(0f, 0.80f)
        val delaySamples = (timeMs.coerceIn(55f, 750f) * 0.001f * sampleRate).roundToInt().coerceAtLeast(64)
        val buf = FloatArray(delaySamples)
        var idx = 0
        var lpState = 0f
        for (i in samples.indices) {
            val x = samples[i]
            val delayed = buf[idx]
            lpState = delayed * 0.48f + lpState * 0.52f
            buf[idx] = (x + lpState * safeFb).coerceIn(-2f, 2f)
            idx = (idx + 1) % delaySamples
            samples[i] = x * (1f - safeMix * 0.28f) + lpState * safeMix
        }
    }


    private fun applySpaceReverb(
        input: FloatArray,
        mix: Float,
        decay: Float,
        space: ReverbSpace,
        sampleRate: Int
    ): FloatArray {
        val scale = sampleRate / 48000f
        val (baseCombs, baseAps, preDelayMs, fbScale, damp) = when (space) {
            ReverbSpace.ESTUDIO -> SpaceParams(intArrayOf(983, 1117, 1277, 1429), intArrayOf(181, 397), 12f, 0.72f, 0.34f)
            ReverbSpace.PLACA -> SpaceParams(intArrayOf(1557, 1617, 1491, 1422), intArrayOf(225, 556), 18f, 0.84f, 0.24f)
            ReverbSpace.CATEDRAL -> SpaceParams(intArrayOf(2111, 2473, 2791, 3163), intArrayOf(419, 887), 32f, 0.91f, 0.19f)
            ReverbSpace.SECO -> return input
        }
        val preDelay = (preDelayMs * 0.001f * sampleRate).roundToInt().coerceAtLeast(1)
        val combDelays = IntArray(baseCombs.size) { (baseCombs[it] * scale).roundToInt().coerceAtLeast(16) }
        val allpassDelays = IntArray(baseAps.size) { (baseAps[it] * scale).roundToInt().coerceAtLeast(16) }
        val feedback = (0.45f + decay * 0.44f).coerceAtMost(fbScale)

        val preBuf = FloatArray(preDelay)
        var preIdx = 0
        val combBuffers = Array(combDelays.size) { FloatArray(combDelays[it]) }
        val combIdx = IntArray(combDelays.size)
        val combStore = FloatArray(combDelays.size)
        val apBuffers = Array(allpassDelays.size) { FloatArray(allpassDelays[it]) }
        val apIdx = IntArray(allpassDelays.size)

        val out = FloatArray(input.size)
        val dry = 1f - mix * 0.48f

        for (i in input.indices) {
            val x = input[i]
            val delayedIn = preBuf[preIdx]
            preBuf[preIdx] = x
            preIdx = (preIdx + 1) % preDelay

            var wet = 0f
            for (c in combDelays.indices) {
                val buf = combBuffers[c]
                val idx = combIdx[c]
                val delayed = buf[idx]
                combStore[c] = delayed * (1f - damp) + combStore[c] * damp
                buf[idx] = delayedIn + combStore[c] * feedback
                combIdx[c] = (idx + 1) % buf.size
                wet += delayed
            }
            wet *= 0.25f

            for (a in allpassDelays.indices) {
                val buf = apBuffers[a]
                val idx = apIdx[a]
                val bufOut = buf[idx]
                val y = -wet + bufOut
                buf[idx] = wet + bufOut * 0.5f
                apIdx[a] = (idx + 1) % buf.size
                wet = y
            }
            out[i] = x * dry + wet * mix
        }
        return out
    }

    private data class SpaceParams(
        val combs: IntArray,
        val aps: IntArray,
        val preDelayMs: Float,
        val maxFb: Float,
        val damp: Float
    )
}

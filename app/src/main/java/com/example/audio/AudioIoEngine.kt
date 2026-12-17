package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Motor de Entrada/Salida de Audio Real a 48 kHz PCM:
 * - Grabación en vivo real con AudioRecord (48 kHz mono 16-bit -> Float32)
 * - Decodificador universal de archivos WAV / MP3 / M4A / AAC / OGG / FLAC vía MediaExtractor+MediaCodec
 * - Reproducción AudioTrack en tiempo real con telemetría VU + espectro
 * - Escritor estándar WAV PCM 16-bit 48 kHz
 */
class AudioIoEngine {

    private val isRecordingFlag = AtomicBoolean(false)
    private val isPlayingFlag = AtomicBoolean(false)
    private val isLiveRackFlag = AtomicBoolean(false)
    @Volatile
    private var activeTrack: AudioTrack? = null

    fun stopRecording() {
        isRecordingFlag.set(false)
    }

    fun stopLiveVoiceRack() {
        isLiveRackFlag.set(false)
    }

    fun stopPlayback() {
        isPlayingFlag.set(false)
        try {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        } finally {
            activeTrack = null
        }
    }

    /**
     * Pilar 4: Rack Vocal de Hardware en Tiempo Real (Baja Latencia · Full-Duplex 48 kHz Estéreo).
     * Procesa el micrófono cuadro a cuadro (512 muestras ~ 10.6 ms) con:
     * - Compuerta de ruido + Filtro pasa-altas de-plosivo + EQ analógico de 4 bandas (estado persistente)
     * - Calidez de bulbo (tanh) + Limitador suave
     * - Afinación musical en vivo a la escala detectada (Delay-Line Pitch Shifter en anillo circular)
     * - Armonizador estéreo en vivo (+intervalo configurable paneado L/R)
     */
    @SuppressLint("MissingPermission")
    suspend fun runLiveVoiceRack(
        getDspSettings: () -> com.example.model.VoiceDspSettings,
        getRackConfig: () -> com.example.model.LiveRackConfig,
        getKeyContext: () -> Pair<Int, String>,
        onTelemetry: (com.example.model.LiveRackTelemetry) -> Unit
    ) = withContext(Dispatchers.IO) {
        stopPlayback()
        stopRecording()
        val sr = pickSupportedSampleRate()
        val frameSize = 512
        val minIn = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(frameSize * 4)
        val minOut = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(frameSize * 8)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sr,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minIn
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("No se pudo iniciar captura full-duplex en vivo a $sr Hz.")
        }

        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minOut)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        val track = trackBuilder.build()

        // Filtros analógicos con estado persistente entre cuadros (cero clics)
        val hpf = VoiceDspEngine.BiquadFilter()
        val lowEq = VoiceDspEngine.BiquadFilter()
        val lmEq = VoiceDspEngine.BiquadFilter()
        val hmEq = VoiceDspEngine.BiquadFilter()
        val hiEq = VoiceDspEngine.BiquadFilter()

        // Líneas de retardo circulares de 4096 muestras para pitch-shift y armonía en vivo (sin latencia de bloque FFT)
        val ringMask = 4095
        val ring = FloatArray(4096)
        var writeIdx = 0
        var phaseMain = 0.0
        var phaseHarm = 0.0
        val winLen = 1024.0

        fun readRingFrac(delaySamples: Double): Float {
            val pos = writeIdx - delaySamples
            var i0 = kotlin.math.floor(pos).toInt()
            val frac = (pos - i0).toFloat()
            i0 = i0 and ringMask
            val i1 = (i0 + 1) and ringMask
            return ring[i0] * (1f - frac) + ring[i1] * frac
        }

        fun pitchShiftSample(ratio: Double, phaseIn: Double): Pair<Float, Double> {
            val rate = (1.0 - ratio) / winLen
            var p1 = (phaseIn + rate) % 1.0
            if (p1 < 0.0) p1 += 1.0
            val p2 = (p1 + 0.5) % 1.0
            val w1 = (0.5 - 0.5 * kotlin.math.cos(2.0 * kotlin.math.PI * p1)).toFloat()
            val w2 = (0.5 - 0.5 * kotlin.math.cos(2.0 * kotlin.math.PI * p2)).toFloat()
            val d1 = 64.0 + p1 * winLen
            val d2 = 64.0 + p2 * winLen
            val out = readRingFrac(d1) * w1 + readRingFrac(d2) * w2
            return out to p1
        }

        val inShorts = ShortArray(frameSize)
        val outStereo = ShortArray(frameSize * 2)
        val analysisBuf = FloatArray(2048)
        var analysisPos = 0
        var framesDone = 0L
        var lastF0 = 0f
        var lastNoteLabel = "--"
        var targetRatio = 1.0
        var smoothRatio = 1.0
        var gateEnv = 0f

        isLiveRackFlag.set(true)
        try {
            recorder.startRecording()
            track.play()
            while (isLiveRackFlag.get() && isActive) {
                val t0 = System.nanoTime()
                val read = recorder.read(inShorts, 0, frameSize)
                if (read <= 0) continue

                val dsp = getDspSettings()
                val rack = getRackConfig()
                val (keyRoot, scaleId) = getKeyContext()

                hpf.setHighPass((55f + dsp.hpfDePlosivePct * 0.65f).coerceIn(55f, 130f), sr)
                lowEq.setLowShelf(130f, sr, dsp.eqLowDb)
                lmEq.setPeaking(460f, sr, dsp.eqLowMidDb, 1.1f)
                hmEq.setPeaking(2600f, sr, dsp.eqHighMidDb, 1.3f)
                hiEq.setHighShelf(7600f, sr, dsp.eqHighDb)

                val preamp = VoiceDspEngine.dbToLinear(dsp.preampGainDb)
                val gateThr = VoiceDspEngine.dbToLinear(dsp.noiseGateDb)
                val harmRatio = Math.pow(2.0, rack.harmonyIntervalSt / 12.0)
                val basePitchRatio = Math.pow(2.0, dsp.pitchShiftSemitones / 12.0)

                var inSq = 0.0
                var outPeak = 0f
                for (i in 0 until read) {
                    val raw = inShorts[i] / 32768f
                    inSq += (raw * raw).toDouble()
                    analysisBuf[analysisPos] = raw
                    analysisPos = (analysisPos + 1) and 2047

                    // Compuerta suave + EQ analógico + calidez de bulbo
                    val absRaw = kotlin.math.abs(raw)
                    gateEnv = if (absRaw > gateThr) gateEnv * 0.88f + 0.12f else gateEnv * 0.992f
                    var x = raw * preamp * gateEnv
                    if (!dsp.bypass) {
                        x = hiEq.process(hmEq.process(lmEq.process(lowEq.process(hpf.process(x)))))
                        if (dsp.tubeWarmth > 0.01f) {
                            val d = 1f + dsp.tubeWarmth * 3.2f
                            x = (kotlin.math.tanh((x * d).toDouble()) / kotlin.math.tanh(d.toDouble())).toFloat()
                        }
                    }

                    ring[writeIdx] = x
                    writeIdx = (writeIdx + 1) and ringMask

                    smoothRatio = smoothRatio * 0.992 + (targetRatio * basePitchRatio) * 0.008
                    val mainSample = if (kotlin.math.abs(smoothRatio - 1.0) > 0.005) {
                        val (s, p) = pitchShiftSample(smoothRatio.coerceIn(0.65, 1.6), phaseMain)
                        phaseMain = p
                        s
                    } else x

                    var lOut = mainSample
                    var rOut = mainSample
                    if (rack.harmonyEnabled) {
                        val (hSample, ph) = pitchShiftSample((smoothRatio * harmRatio).coerceIn(0.55, 1.95), phaseHarm)
                        phaseHarm = ph
                        val hMix = rack.harmonyMix.coerceIn(0f, 0.85f)
                        lOut = mainSample * 0.82f + hSample * hMix * 0.95f
                        rOut = mainSample * 0.82f + hSample * hMix * 0.45f
                    }

                    val gain = rack.monitorGain.coerceIn(0.1f, 1.35f)
                    val lFinal = kotlin.math.tanh((lOut * gain).toDouble()).toFloat().coerceIn(-0.98f, 0.98f)
                    val rFinal = kotlin.math.tanh((rOut * gain).toDouble()).toFloat().coerceIn(-0.98f, 0.98f)
                    outPeak = kotlin.math.max(outPeak, kotlin.math.max(kotlin.math.abs(lFinal), kotlin.math.abs(rFinal)))
                    outStereo[i * 2] = (lFinal * 32767f).roundToInt().toShort()
                    outStereo[i * 2 + 1] = (rFinal * 32767f).roundToInt().toShort()
                }
                track.write(outStereo, 0, read * 2)
                framesDone++

                // Cada 4 cuadros (~42 ms) estimar F0 real y cuantizar a la escala detectada + emitir telemetría
                if (framesDone % 4L == 0L) {
                    val rms = kotlin.math.sqrt(inSq / read).toFloat()
                    val rmsDb = VoiceDspEngine.linearToDb(rms)
                    val peakDb = VoiceDspEngine.linearToDb(outPeak)
                    if (rms > 0.012f) {
                        val f0 = VoiceDspEngine.detectPitchYin(analysisBuf, sr)
                        if (f0 in 70f..680f) {
                            lastF0 = f0
                            val midiExact = 69.0 + 12.0 * kotlin.math.ln(f0 / 440.0) / kotlin.math.ln(2.0)
                            val midiRound = midiExact.roundToInt()
                            val scale = VoiceDspEngine.SCALES[scaleId] ?: VoiceDspEngine.SCALES["menor"]!!
                            var bestMidi = midiRound
                            var bestDist = 999.0
                            for (cand in (midiRound - 2)..(midiRound + 2)) {
                                val rel = (cand - keyRoot).mod(12)
                                if (rel in scale) {
                                    val d = kotlin.math.abs(cand - midiExact)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestMidi = cand
                                    }
                                }
                            }
                            lastNoteLabel = VoiceAgentSynthesizer.midiToName(bestMidi)
                            targetRatio = if (rack.autoTuneToKey) {
                                val targetHz = VoiceAgentSynthesizer.midiToHz(bestMidi)
                                (targetHz / f0).toDouble().coerceIn(0.82, 1.22)
                            } else 1.0
                        }
                    } else {
                        targetRatio = 1.0
                    }
                    val liveSpec = VoiceDspEngine.computeSpectrumBands(analysisBuf, sr, 32)
                    val frameLatencyMs = ((System.nanoTime() - t0) / 1_000_000f) + (frameSize * 1000f / sr)
                    onTelemetry(
                        com.example.model.LiveRackTelemetry(
                            isRunning = true,
                            latencyMs = frameLatencyMs,
                            inputRmsDb = rmsDb,
                            outputPeakDb = peakDb,
                            liveF0Hz = lastF0,
                            correctedNoteLabel = lastNoteLabel,
                            framesProcessed = framesDone,
                            spectrumBands = liveSpec
                        )
                    )
                }
            }
        } finally {
            isLiveRackFlag.set(false)
            try { recorder.stop() } catch (_: Exception) {}
            recorder.release()
            try { track.stop() } catch (_: Exception) {}
            track.release()
            onTelemetry(com.example.model.LiveRackTelemetry(isRunning = false))
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun recordLiveAudio(
        onLiveFrame: (rmsDb: Float, peakDb: Float, f0Hz: Float, spectrum: List<Float>, waveform: List<Float>, durationSec: Float) -> Unit
    ): Pair<FloatArray, Int> = withContext(Dispatchers.IO) {
        val sampleRate = pickSupportedSampleRate()
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("No se pudo inicializar el micrófono en $sampleRate Hz.")
        }

        val chunks = mutableListOf<FloatArray>()
        var totalSamples = 0
        val readBuf = ShortArray(2048)
        isRecordingFlag.set(true)

        try {
            recorder.startRecording()
            while (isRecordingFlag.get() && isActive) {
                val read = recorder.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    val floats = FloatArray(read) { readBuf[it] / 32768f }
                    chunks.add(floats)
                    totalSamples += read
                    val (rmsDb, peakDb) = VoiceDspEngine.computeRmsAndPeakDb(floats)
                    val f0 = VoiceDspEngine.detectPitchYin(floats, sampleRate)
                    val spec = VoiceDspEngine.computeSpectrumBands(floats, sampleRate, 32)
                    val wave = VoiceDspEngine.buildWaveformPreview(floats, 96)
                    val dur = totalSamples.toFloat() / sampleRate
                    onLiveFrame(rmsDb, peakDb, f0, spec, wave, dur)
                }
            }
        } finally {
            isRecordingFlag.set(false)
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }

        val merged = FloatArray(totalSamples)
        var offset = 0
        for (c in chunks) {
            System.arraycopy(c, 0, merged, offset, c.size)
            offset += c.size
        }

        val resampled = if (sampleRate != VoiceDspEngine.TARGET_SAMPLE_RATE && merged.isNotEmpty()) {
            val targetLen = (merged.size.toDouble() * VoiceDspEngine.TARGET_SAMPLE_RATE / sampleRate).roundToInt()
            VoiceDspEngine.resampleCubic(merged, targetLen)
        } else {
            merged
        }
        VoiceDspEngine.sanitizeInPlace(resampled)
        resampled to VoiceDspEngine.TARGET_SAMPLE_RATE
    }

    private fun pickSupportedSampleRate(): Int {
        for (rate in intArrayOf(48000, 44100, 32000, 16000)) {
            val sz = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (sz > 0) return rate
        }
        return 44100
    }

    suspend fun playSamples(
        samples: FloatArray,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
        onLiveMeter: (rmsDb: Float, peakDb: Float, f0Hz: Float, spectrum: List<Float>, progress: Float) -> Unit,
        onComplete: () -> Unit
    ) = withContext(Dispatchers.IO) {
        stopPlayback()
        if (samples.isEmpty()) {
            onComplete()
            return@withContext
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBuf * 2)
            .build()

        activeTrack = track
        isPlayingFlag.set(true)

        try {
            track.play()
            val chunkSize = 2048
            val pcmBuf = ShortArray(chunkSize)
            var offset = 0
            while (offset < samples.size && isPlayingFlag.get() && isActive) {
                val len = min(chunkSize, samples.size - offset)
                val slice = FloatArray(len)
                for (i in 0 until len) {
                    val v = samples[offset + i].coerceIn(-1f, 1f)
                    slice[i] = v
                    pcmBuf[i] = (v * 32767f).roundToInt().toShort()
                }
                val (rmsDb, peakDb) = VoiceDspEngine.computeRmsAndPeakDb(slice)
                val f0 = VoiceDspEngine.detectPitchYin(slice, sampleRate)
                val spec = VoiceDspEngine.computeSpectrumBands(slice, sampleRate, 32)
                onLiveMeter(rmsDb, peakDb, f0, spec, offset.toFloat() / samples.size.coerceAtLeast(1))
                track.write(pcmBuf, 0, len)
                offset += len
            }
        } finally {
            stopPlayback()
            onComplete()
        }
    }

    /**
     * Motor de Audición y Edición en Tiempo Real (<12 ms por bloque a 48 kHz):
     * Reproduce la voz grabada/subida aplicando EN VIVO todos los sliders de:
     * - Preamp, Noise Gate, HPF 80 Hz
     * - Pitch Shift en tiempo real (línea de retardo dual con crossfade Hann sin clics)
     * - Formant Shift + Longitud de Tracto + Resonadores Biomecánicos (Pecho, Máscara, Squillo, Cabeza, Glotis Rd)
     * - EQ Paramétrico 4 Bandas + Compresor FET/Opto + De-Esser + Calidez de Válvula
     * - Reverb Schroeder por Espacio Acústico + Limitador True-Peak
     * Cualquier barra que mueva el usuario transforma el sonido AL INSTANTE y alimenta los visualizadores 3D.
     */
    suspend fun playRawWithLiveDsp(
        rawSamples: FloatArray,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
        getDspSettings: () -> com.example.model.VoiceDspSettings,
        getBiomechDna: () -> com.example.model.BiomechDna,
        getLoopEnabled: () -> Boolean,
        onLiveMeter: (rmsDb: Float, peakDb: Float, f0Hz: Float, spectrum: List<Float>, gainReductionDb: Float, progress: Float) -> Unit,
        onComplete: () -> Unit
    ) = withContext(Dispatchers.IO) {
        stopPlayback()
        if (rawSamples.isEmpty()) {
            onComplete()
            return@withContext
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBuf)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()

        activeTrack = track
        isPlayingFlag.set(true)

        // Filtros persistentes entre bloques para 0 clics al mover barras en vivo
        val hpf80 = VoiceDspEngine.BiquadFilter().apply { setHighPass(80f, sampleRate, 0.707f) }
        val dcBlock = VoiceDspEngine.BiquadFilter().apply { setHighPass(28f, sampleRate, 0.707f) }
        val lowEq = VoiceDspEngine.BiquadFilter()
        val lowMidEq = VoiceDspEngine.BiquadFilter()
        val highMidEq = VoiceDspEngine.BiquadFilter()
        val highEq = VoiceDspEngine.BiquadFilter()
        val chestF = VoiceDspEngine.BiquadFilter()
        val maskF = VoiceDspEngine.BiquadFilter()
        val squilloF = VoiceDspEngine.BiquadFilter()
        val headF = VoiceDspEngine.BiquadFilter()
        val tractF = VoiceDspEngine.BiquadFilter()
        val formantTiltF = VoiceDspEngine.BiquadFilter()
        val formantPeakF = VoiceDspEngine.BiquadFilter()
        val sibBp = VoiceDspEngine.BiquadFilter().apply { setBandPassResonator(6800f, 2800f, sampleRate) }

        // Línea de retardo circular para Pitch Shift en tiempo real (doble tap Hann)
        val pitchBufSize = 4096
        val pitchMask = pitchBufSize - 1
        val pitchRing = FloatArray(pitchBufSize)
        var pitchWrite = 0
        var pitchPhase = 0.0
        val pitchWindowSamples = (sampleRate * 0.028).coerceIn(512.0, 2048.0)

        // Reverb Schroeder persistente en tiempo real
        val scaleSr = sampleRate / 48000f
        val combDelays = intArrayOf(
            (1117 * scaleSr).roundToInt().coerceAtLeast(32),
            (1307 * scaleSr).roundToInt().coerceAtLeast(32),
            (1557 * scaleSr).roundToInt().coerceAtLeast(32),
            (1789 * scaleSr).roundToInt().coerceAtLeast(32)
        )
        val combBufs = Array(combDelays.size) { FloatArray(combDelays[it]) }
        val combIdx = IntArray(combDelays.size)
        val combStore = FloatArray(combDelays.size)
        val apDelays = intArrayOf(
            (225 * scaleSr).roundToInt().coerceAtLeast(16),
            (556 * scaleSr).roundToInt().coerceAtLeast(16)
        )
        val apBufs = Array(apDelays.size) { FloatArray(apDelays[it]) }
        val apIdx = IntArray(apDelays.size)

        // Estados de envolvente persistentes
        var gateEnv = 0f
        var gateOpen = true
        var gateGain = 1f
        var fetEnv = 1e-5f
        var optoEnv = 1e-5f
        var sibEnv = 1e-5f
        var limGain = 1f
        val gateAtt = kotlin.math.exp(-1.0 / (0.003 * sampleRate)).toFloat()
        val gateRel = kotlin.math.exp(-1.0 / (0.085 * sampleRate)).toFloat()
        val fetAtt = kotlin.math.exp(-1.0 / (0.0025 * sampleRate)).toFloat()
        val fetRel = kotlin.math.exp(-1.0 / (0.048 * sampleRate)).toFloat()
        val optoAtt = kotlin.math.exp(-1.0 / (0.018 * sampleRate)).toFloat()
        val optoRel = kotlin.math.exp(-1.0 / (0.200 * sampleRate)).toFloat()
        val limRel = kotlin.math.exp(-1.0 / (0.040 * sampleRate)).toFloat()

        // Cache de coeficientes para recalcular solo cuando el usuario mueve una barra
        var lastEqL = Float.NaN; var lastEqLM = Float.NaN; var lastEqHM = Float.NaN; var lastEqH = Float.NaN
        var lastChest = Float.NaN; var lastMask = Float.NaN; var lastSquillo = Float.NaN; var lastHead = Float.NaN
        var lastTract = Float.NaN; var lastFormant = Float.NaN

        val blockSize = 512 // 10.6 ms a 48 kHz
        val pcmBuf = ShortArray(blockSize)
        val analysisRing = FloatArray(2048)
        var analysisPos = 0
        var framesSinceUi = 0
        var offset = 0

        try {
            track.play()
            while (isPlayingFlag.get() && isActive) {
                if (offset >= rawSamples.size) {
                    if (getLoopEnabled()) {
                        offset = 0
                    } else {
                        break
                    }
                }
                val dsp = getDspSettings()
                val dna = getBiomechDna()

                // Actualizar coeficientes biquad instantáneamente si cambió algún slider
                if (dsp.eqLowDb != lastEqL) { lowEq.setLowShelf(115f, sampleRate, dsp.eqLowDb); lastEqL = dsp.eqLowDb }
                if (dsp.eqLowMidDb != lastEqLM) { lowMidEq.setPeaking(450f, sampleRate, dsp.eqLowMidDb, 1.15f); lastEqLM = dsp.eqLowMidDb }
                if (dsp.eqHighMidDb != lastEqHM) { highMidEq.setPeaking(2800f, sampleRate, dsp.eqHighMidDb, 1.25f); lastEqHM = dsp.eqHighMidDb }
                if (dsp.eqHighDb != lastEqH) { highEq.setHighShelf(8200f, sampleRate, dsp.eqHighDb); lastEqH = dsp.eqHighDb }

                val chestGain = ((dna.chestPct - 62f) * 0.16f).coerceIn(-8f, 9f)
                val maskGain = ((dna.maskPct - 52f) * 0.15f).coerceIn(-7f, 8f)
                val squilloGain = ((dna.squilloPct - 54f) * 0.17f).coerceIn(-7f, 9f)
                val headGain = ((dna.headPct - 58f) * 0.14f + (dna.rd - 0.92f) * 1.45f).coerceIn(-8f, 9f)
                val tractTilt = ((17.0f - dna.tractLengthCm) * 1.55f).coerceIn(-6.5f, 6.5f)
                if (chestGain != lastChest) { chestF.setPeaking(185f, sampleRate, chestGain, 0.95f); lastChest = chestGain }
                if (maskGain != lastMask) { maskF.setPeaking(1350f, sampleRate, maskGain, 1.35f); lastMask = maskGain }
                if (squilloGain != lastSquillo) { squilloF.setPeaking(3050f, sampleRate, squilloGain, 1.75f); lastSquillo = squilloGain }
                if (headGain != lastHead) { headF.setHighShelf(4400f, sampleRate, headGain, 0.85f); lastHead = headGain }
                if (tractTilt != lastTract) { tractF.setHighShelf(1150f, sampleRate, tractTilt, 0.72f); lastTract = tractTilt }
                if (dsp.formantShiftSemitones != lastFormant) {
                    val fShift = dsp.formantShiftSemitones.coerceIn(-12f, 12f)
                    formantTiltF.setHighShelf(1300f, sampleRate, (fShift * 0.72f).coerceIn(-8.5f, 8.5f), 0.70f)
                    val peakFreq = (1450f * Math.pow(2.0, fShift / 12.0).toFloat()).coerceIn(520f, 3900f)
                    formantPeakF.setPeaking(peakFreq, sampleRate, (kotlin.math.abs(fShift) * 0.45f).coerceIn(0f, 5.5f), 1.45f)
                    lastFormant = dsp.formantShiftSemitones
                }

                val preampLin = VoiceDspEngine.dbToLinear(dsp.preampGainDb)
                val gateOpenLin = VoiceDspEngine.dbToLinear(dsp.noiseGateDb)
                val gateCloseLin = VoiceDspEngine.dbToLinear(dsp.noiseGateDb - 4.5f)
                val hpfAmt = if (dsp.stripEnabled) (dsp.hpfDePlosivePct / 100f).coerceIn(0f, 1f) else 0f
                val pitchRatio = Math.pow(2.0, dsp.pitchShiftSemitones.toDouble() / 12.0)
                val usePitchShift = !dsp.bypass && kotlin.math.abs(dsp.pitchShiftSemitones) > 0.08f
                val pitchDelta = (1.0 - pitchRatio) / pitchWindowSamples
                val makeupLin = VoiceDspEngine.dbToLinear(dsp.compMakeupDb)
                val fetOptoMix = if (dsp.stripEnabled) (dsp.fetOptoAmountPct / 100f).coerceIn(0f, 1f) else 0f
                val deEssAmt = if (dsp.stripEnabled) (dsp.deEsserPct / 100f).coerceIn(0f, 1f) else 0f
                val warmthDrive = 1f + dsp.tubeWarmth * 4.5f
                val warmthNorm = 1f / kotlin.math.tanh(warmthDrive.toDouble()).toFloat().coerceAtLeast(0.1f)
                val supportScale = (0.72f + (dna.supportPs / 100f) * 0.42f).coerceIn(0.65f, 1.25f)
                val ceilingLin = VoiceDspEngine.dbToLinear(dsp.truePeakCeilingDb.coerceIn(-4.0f, -0.1f))
                val revMix = if (dsp.reverbSpace == com.example.model.ReverbSpace.SECO) 0f else dsp.reverbMix.coerceIn(0f, 0.85f)
                val (maxFb, damp) = when (dsp.reverbSpace) {
                    com.example.model.ReverbSpace.ESTUDIO -> 0.72f to 0.34f
                    com.example.model.ReverbSpace.PLACA -> 0.84f to 0.24f
                    com.example.model.ReverbSpace.CATEDRAL -> 0.91f to 0.19f
                    com.example.model.ReverbSpace.SECO -> 0f to 0.4f
                }
                val revFb = (0.42f + dsp.reverbDecay * 0.46f).coerceAtMost(maxFb)

                var blockMaxGr = 0f
                var i = 0
                while (i < blockSize) {
                    if (offset >= rawSamples.size) {
                        if (getLoopEnabled()) offset = 0 else break
                    }
                    var x = rawSamples[offset++]

                    if (!dsp.bypass) {
                        // 1. Preamp + Noise Gate
                        x *= preampLin
                        val axIn = kotlin.math.abs(x)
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

                        // 3. Pitch Shift en vivo (doble tap Hann en anillo circular)
                        pitchRing[pitchWrite] = x
                        if (usePitchShift) {
                            val ph1 = pitchPhase
                            val ph2 = (pitchPhase + 0.5) % 1.0
                            val d1 = ph1 * pitchWindowSamples
                            val d2 = ph2 * pitchWindowSamples
                            val r1 = (pitchWrite - d1 + pitchBufSize * 4.0) % pitchBufSize
                            val r2 = (pitchWrite - d2 + pitchBufSize * 4.0) % pitchBufSize
                            val i1 = r1.toInt() and pitchMask
                            val f1 = (r1 - i1).toFloat()
                            val s1 = pitchRing[i1] * (1f - f1) + pitchRing[(i1 + 1) and pitchMask] * f1
                            val i2 = r2.toInt() and pitchMask
                            val f2 = (r2 - i2).toFloat()
                            val s2 = pitchRing[i2] * (1f - f2) + pitchRing[(i2 + 1) and pitchMask] * f2
                            val w1 = (0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * ph1)).toFloat()
                            val w2 = (0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * ph2)).toFloat()
                            x = s1 * w1 + s2 * w2
                            pitchPhase = (pitchPhase + pitchDelta) % 1.0
                            if (pitchPhase < 0.0) pitchPhase += 1.0
                        }
                        pitchWrite = (pitchWrite + 1) and pitchMask

                        // 4. Formantes + Resonadores Biomecánicos en vivo
                        x *= supportScale
                        if (kotlin.math.abs(dsp.formantShiftSemitones) > 0.08f) {
                            x = formantPeakF.process(formantTiltF.process(x))
                        }
                        if (kotlin.math.abs(chestGain) > 0.08f) x = chestF.process(x)
                        if (kotlin.math.abs(maskGain) > 0.08f) x = maskF.process(x)
                        if (kotlin.math.abs(squilloGain) > 0.08f) x = squilloF.process(x)
                        if (kotlin.math.abs(headGain) > 0.08f) x = headF.process(x)
                        if (kotlin.math.abs(tractTilt) > 0.08f) x = tractF.process(x)

                        // 5. EQ 4 Bandas en vivo
                        if (kotlin.math.abs(dsp.eqLowDb) > 0.05f) x = lowEq.process(x)
                        if (kotlin.math.abs(dsp.eqLowMidDb) > 0.05f) x = lowMidEq.process(x)
                        if (kotlin.math.abs(dsp.eqHighMidDb) > 0.05f) x = highMidEq.process(x)
                        if (kotlin.math.abs(dsp.eqHighDb) > 0.05f) x = highEq.process(x)

                        // 6. Compresor FET + Opto + De-Esser + Válvula
                        val ax = kotlin.math.abs(x)
                        fetEnv = if (ax > fetEnv) fetAtt * fetEnv + (1f - fetAtt) * ax else fetRel * fetEnv + (1f - fetRel) * ax
                        val overFet = VoiceDspEngine.linearToDb(fetEnv) - dsp.compThresholdDb
                        val grFet = if (overFet > 0f && dsp.compRatio > 1.01f) overFet * (1f - 1f / dsp.compRatio) else 0f
                        x *= VoiceDspEngine.dbToLinear(-grFet)

                        var grOpto = 0f
                        if (fetOptoMix > 0.02f) {
                            val ax2 = kotlin.math.abs(x)
                            optoEnv = if (ax2 > optoEnv) optoAtt * optoEnv + (1f - optoAtt) * ax2 else optoRel * optoEnv + (1f - optoRel) * ax2
                            val overOpto = VoiceDspEngine.linearToDb(optoEnv) - (dsp.compThresholdDb - 2f)
                            if (overOpto > 0f) {
                                grOpto = overOpto * 0.45f * fetOptoMix
                                x *= VoiceDspEngine.dbToLinear(-grOpto)
                            }
                        }
                        val grTotal = grFet + grOpto
                        if (grTotal > blockMaxGr) blockMaxGr = grTotal
                        x *= makeupLin

                        if (deEssAmt > 0.02f) {
                            val sib = sibBp.process(x)
                            sibEnv = sibEnv * 0.96f + kotlin.math.abs(sib) * 0.04f
                            val sibThresh = 0.065f * (1.25f - deEssAmt * 0.65f)
                            if (sibEnv > sibThresh) {
                                val cut = ((sibEnv - sibThresh) / sibEnv * deEssAmt * 0.85f).coerceIn(0f, 0.78f)
                                x -= sib * cut
                            }
                        }

                        if (dsp.tubeWarmth > 0.01f) {
                            val shaped = kotlin.math.tanh((x * warmthDrive + 0.04f * dsp.tubeWarmth).toDouble()).toFloat() * warmthNorm
                            x = x * (1f - dsp.tubeWarmth * 0.65f) + shaped * (dsp.tubeWarmth * 0.65f)
                        }
                        x = dcBlock.process(x)

                        // 7. Reverb Schroeder en vivo
                        if (revMix > 0.01f) {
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
                            x = x * (1f - revMix * 0.45f) + wet * revMix
                        }

                        // 8. Limitador True-Peak suave
                        val absOut = kotlin.math.abs(x)
                        val need = if (absOut > ceilingLin) ceilingLin / absOut else 1f
                        limGain = if (need < limGain) need else limGain * limRel + (1f - limRel)
                        x = (x * limGain).coerceIn(-ceilingLin, ceilingLin)
                    }

                    val safeX = if (x.isFinite()) x.coerceIn(-1f, 1f) else 0f
                    pcmBuf[i] = (safeX * 32767f).roundToInt().toShort()
                    analysisRing[analysisPos] = safeX
                    analysisPos = (analysisPos + 1) % analysisRing.size
                    i++
                }

                if (i > 0) {
                    track.write(pcmBuf, 0, i)
                    framesSinceUi += i
                    if (framesSinceUi >= 1536) {
                        framesSinceUi = 0
                        val (rmsDb, peakDb) = VoiceDspEngine.computeRmsAndPeakDb(analysisRing)
                        val f0 = VoiceDspEngine.detectPitchYin(analysisRing, sampleRate)
                        val spec = VoiceDspEngine.computeSpectrumBands(analysisRing, sampleRate, 32)
                        val progress = offset.toFloat() / rawSamples.size.coerceAtLeast(1)
                        onLiveMeter(rmsDb, peakDb, f0, spec, blockMaxGr, progress)
                    }
                }
            }
        } finally {
            stopPlayback()
            onComplete()
        }
    }


    suspend fun playStereoSamples(
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
        onLiveMeter: (rmsDb: Float, peakDb: Float, f0Hz: Float, spectrum: List<Float>, progress: Float) -> Unit,
        onComplete: () -> Unit
    ) = withContext(Dispatchers.IO) {
        stopPlayback()
        val n = min(left.size, right.size)
        if (n <= 0) {
            onComplete()
            return@withContext
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBuf * 2)
            .build()

        activeTrack = track
        isPlayingFlag.set(true)

        try {
            track.play()
            val chunkFrames = 2048
            val pcmBuf = ShortArray(chunkFrames * 2)
            var offset = 0
            while (offset < n && isPlayingFlag.get() && isActive) {
                val len = min(chunkFrames, n - offset)
                val monoSlice = FloatArray(len)
                for (i in 0 until len) {
                    val l = left[offset + i].coerceIn(-1f, 1f)
                    val r = right[offset + i].coerceIn(-1f, 1f)
                    monoSlice[i] = 0.5f * (l + r)
                    pcmBuf[i * 2] = (l * 32767f).roundToInt().toShort()
                    pcmBuf[i * 2 + 1] = (r * 32767f).roundToInt().toShort()
                }
                val (rmsDb, peakDb) = VoiceDspEngine.computeRmsAndPeakDb(monoSlice)
                val f0 = VoiceDspEngine.detectPitchYin(monoSlice, sampleRate)
                val spec = VoiceDspEngine.computeSpectrumBands(monoSlice, sampleRate, 32)
                onLiveMeter(rmsDb, peakDb, f0, spec, offset.toFloat() / n.coerceAtLeast(1))
                track.write(pcmBuf, 0, len * 2)
                offset += len
            }
        } finally {
            stopPlayback()
            onComplete()
        }
    }

    /**
     * Decodifica cualquier archivo de audio seleccionado por el usuario (WAV, MP3, M4A, AAC, FLAC, OGG)
     * a Float32 mono 48,000 Hz real.
     */
    suspend fun decodeAudioUri(context: Context, uri: Uri): Pair<FloatArray, Int> = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("No se pudo abrir el archivo de audio.")

        // 1. Intento directo si es WAV RIFF estándar
        if (rawBytes.size > 44 &&
            rawBytes[0] == 'R'.code.toByte() && rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() && rawBytes[3] == 'F'.code.toByte()
        ) {
            val decoded = decodeWavBytes(rawBytes)
            if (decoded != null) return@withContext decoded
        }

        // 2. Decodificador nativo Android MediaExtractor + MediaCodec para MP3/M4A/AAC/OGG/FLAC
        val extractor = MediaExtractor()
        try {
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
                ?: throw IllegalStateException("No se pudo leer el descriptor del archivo.")
            afd.use {
                extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                throw IllegalStateException("El archivo no contiene una pista de audio decodificable.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxBytes = srcRate * channels * 2 * 90 // Tope de seguridad 90s para RAM móvil

            try {
                while (!outputDone && pcmOut.size() < maxBytes) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val chunk = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            } finally {
                codec.stop()
                codec.release()
            }

            val pcmBytes = pcmOut.toByteArray()
            val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            val totalShorts = pcmBytes.size / 2
            val frameCount = totalShorts / channels
            val mono = FloatArray(frameCount)
            for (f in 0 until frameCount) {
                var sum = 0f
                for (c in 0 until channels) {
                    sum += bb.short / 32768f
                }
                mono[f] = sum / channels
            }

            val resampled = if (srcRate != VoiceDspEngine.TARGET_SAMPLE_RATE && mono.isNotEmpty()) {
                val targetLen = (mono.size.toDouble() * VoiceDspEngine.TARGET_SAMPLE_RATE / srcRate).roundToInt()
                VoiceDspEngine.resampleCubic(mono, targetLen)
            } else {
                mono
            }
            VoiceDspEngine.sanitizeInPlace(resampled)
            resampled to VoiceDspEngine.TARGET_SAMPLE_RATE
        } finally {
            extractor.release()
        }
    }

    fun decodeWavBytes(bytes: ByteArray): Pair<FloatArray, Int>? {
        if (bytes.size < 44) return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes[0] != 'R'.code.toByte() || bytes[8] != 'W'.code.toByte()) return null

        var pos = 12
        var audioFormat = 1
        var channels = 1
        var sampleRate = 48000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            pos += 8
            if (id == "fmt " && pos + 16 <= bytes.size) {
                audioFormat = bb.getShort(pos).toInt() and 0xFFFF
                channels = (bb.getShort(pos + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                sampleRate = bb.getInt(pos + 4).coerceAtLeast(8000)
                bitsPerSample = bb.getShort(pos + 14).toInt() and 0xFFFF
            } else if (id == "data") {
                dataOffset = pos
                dataSize = min(chunkSize.coerceAtLeast(0), bytes.size - pos)
                break
            }
            pos += chunkSize + (chunkSize and 1)
        }
        if (dataOffset < 0 || dataSize <= 0) return null

        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        val frameCount = dataSize / (bytesPerSample * channels)
        val mono = FloatArray(frameCount)
        var cursor = dataOffset
        for (f in 0 until frameCount) {
            var acc = 0f
            for (c in 0 until channels) {
                val sample = when {
                    audioFormat == 3 && bitsPerSample == 32 -> bb.getFloat(cursor)
                    bitsPerSample == 16 -> bb.getShort(cursor) / 32768f
                    bitsPerSample == 8 -> ((bytes[cursor].toInt() and 0xFF) - 128) / 128f
                    bitsPerSample == 24 -> {
                        val b0 = bytes[cursor].toInt() and 0xFF
                        val b1 = bytes[cursor + 1].toInt() and 0xFF
                        val b2 = bytes[cursor + 2].toInt()
                        val v = (b2 shl 16) or (b1 shl 8) or b0
                        v / 8388608f
                    }
                    bitsPerSample == 32 -> bb.getInt(cursor) / 2147483648f
                    else -> 0f
                }
                acc += sample
                cursor += bytesPerSample
            }
            mono[f] = acc / channels
        }

        val resampled = if (sampleRate != VoiceDspEngine.TARGET_SAMPLE_RATE && mono.isNotEmpty()) {
            val targetLen = (mono.size.toDouble() * VoiceDspEngine.TARGET_SAMPLE_RATE / sampleRate).roundToInt()
            VoiceDspEngine.resampleCubic(mono, targetLen)
        } else {
            mono
        }
        VoiceDspEngine.sanitizeInPlace(resampled)
        return resampled to VoiceDspEngine.TARGET_SAMPLE_RATE
    }

    fun writeWavPcm16(samples: FloatArray, output: OutputStream, sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // Mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        output.write(header.array())

        val buf = ByteBuffer.allocate(min(samples.size, 8192) * 2).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 0
        while (offset < samples.size) {
            val count = min(8192, samples.size - offset)
            buf.clear()
            for (i in 0 until count) {
                val s = (samples[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                buf.putShort(s)
            }
            output.write(buf.array(), 0, count * 2)
            offset += count
        }
        output.flush()
    }

    fun writeStereoWavPcm16(
        left: FloatArray,
        right: FloatArray,
        output: OutputStream,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE
    ) {
        val frames = min(left.size, right.size)
        val dataSize = frames * 4
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(2) // Stereo
        header.putInt(sampleRate)
        header.putInt(sampleRate * 4)
        header.putShort(4)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        output.write(header.array())

        val buf = ByteBuffer.allocate(min(frames, 4096) * 4).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 0
        while (offset < frames) {
            val count = min(4096, frames - offset)
            buf.clear()
            for (i in 0 until count) {
                val l = (left[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                val r = (right[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                buf.putShort(l)
                buf.putShort(r)
            }
            output.write(buf.array(), 0, count * 4)
            offset += count
        }
        output.flush()
    }

    fun readStreamLimited(input: InputStream, maxBytes: Int = 64 * 1024 * 1024): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        var total = 0
        while (true) {
            val r = input.read(buf)
            if (r <= 0) break
            out.write(buf, 0, r)
            total += r
            if (total >= maxBytes) break
        }
        return out.toByteArray()
    }
}

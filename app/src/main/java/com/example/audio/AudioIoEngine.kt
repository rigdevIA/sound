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
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
     * Motor de Audición y Edición en Tiempo Real Sin Bloqueos (48 kHz · 512 muestras ≈ 10.6 ms):
     * - Hilo de audio prioritario (URGENT_AUDIO) con CERO asignaciones por bloque y lectura atómica (@Volatile).
     * - Procesa en vivo PSOLA sincrónico (F0 Objetivo + Semitonos), Voz de Pecho, Voz de Cabeza,
     *   Resonancia/Formantes, Eco Analógico, Sintetizador Vocal, EQ 4B, Dinámica, Válvula y Reverb.
     * - La telemetría (RMS/Peak/FFT 32-bandas/F0) corre en una corrutina desacoplada a ~16 fps
     *   para que jamás bloquee ni produzca cortes en AudioTrack.
     */
    suspend fun playRawWithLiveDsp(
        rawSamples: FloatArray,
        sampleRate: Int = VoiceDspEngine.TARGET_SAMPLE_RATE,
        sourceBaseF0Hz: Float = 148f,
        getLiveParams: () -> LiveVoiceParams,
        onLiveMeter: (rmsDb: Float, peakDb: Float, f0Hz: Float, spectrum: List<Float>, gainReductionDb: Float, progress: Float) -> Unit,
        onComplete: () -> Unit
    ) = coroutineScope {
        stopPlayback()
        if (rawSamples.isEmpty()) {
            onComplete()
            return@coroutineScope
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
            .setBufferSizeInBytes((minBuf * 2).coerceAtLeast(4096))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()

        activeTrack = track
        isPlayingFlag.set(true)

        // Doble búfer lock-free entre hilo de audio (productor) y telemetría UI (consumidor)
        val telemetryWindowSize = 1024
        val telemetryRing = FloatArray(telemetryWindowSize)
        val telemetrySeq = AtomicLong(0L)
        val sharedTelemetry = object {
            @Volatile var ringPos: Int = 0
            @Volatile var grDb: Float = 0f
            @Volatile var progress: Float = 0f
            @Volatile var targetF0: Float = sourceBaseF0Hz
        }

        // Corrutina desacoplada de telemetría (~16 fps): nunca frena ni compite con AudioTrack
        val telemetryJob = launch(Dispatchers.Default) {
            val localCopy = FloatArray(telemetryWindowSize)
            var lastSeenSeq = 0L
            while (isPlayingFlag.get() && isActive) {
                delay(62)
                val seq = telemetrySeq.get()
                if (seq == lastSeenSeq) continue
                lastSeenSeq = seq

                val startPos = sharedTelemetry.ringPos
                for (k in 0 until telemetryWindowSize) {
                    localCopy[k] = telemetryRing[(startPos + k) % telemetryWindowSize]
                }
                val (rmsDb, peakDb) = VoiceDspEngine.computeRmsAndPeakDb(localCopy)
                val spec = VoiceDspEngine.computeSpectrumBands(localCopy, sampleRate, 32)
                val measuredF0 = if (rmsDb > -42f) {
                    val yin = VoiceDspEngine.detectPitchYin(localCopy, sampleRate)
                    if (yin > 55f) yin else sharedTelemetry.targetF0
                } else 0f
                onLiveMeter(rmsDb, peakDb, measuredF0, spec, sharedTelemetry.grDb, sharedTelemetry.progress)
            }
        }

        try {
            withContext(Dispatchers.IO) {
                try {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                } catch (_: Throwable) {
                    // Ignorar si la plataforma restringe prioridad
                }

                val processor = LiveVoiceDspProcessor(
                    sampleRate = sampleRate,
                    sourceBaseF0Hz = sourceBaseF0Hz
                )
                val blockSize = 512 // 10.67 ms a 48 kHz
                val floatBlock = FloatArray(blockSize)
                val pcmBuf = ShortArray(blockSize)
                val fadeInSamples = (sampleRate * 0.008f).roundToInt().coerceAtLeast(64)
                var totalOutSamples = 0
                var offset = 0
                var ringWrite = 0

                track.play()
                while (isPlayingFlag.get() && isActive) {
                    val params = getLiveParams()
                    if (offset >= rawSamples.size) {
                        if (params.loopEnabled) {
                            offset = 0
                        } else {
                            break
                        }
                    }

                    val (nextOffset, written) = processor.processBlock(
                        rawSource = rawSamples,
                        startOffset = offset,
                        outFloat = floatBlock,
                        blockLength = blockSize,
                        params = params
                    )
                    offset = nextOffset
                    if (written <= 0) break

                    for (i in 0 until written) {
                        var s = floatBlock[i]
                        if (totalOutSamples < fadeInSamples) {
                            s *= (totalOutSamples.toFloat() / fadeInSamples)
                        }
                        totalOutSamples++
                        pcmBuf[i] = (s * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                        telemetryRing[ringWrite] = s
                        ringWrite = (ringWrite + 1) % telemetryWindowSize
                    }

                    sharedTelemetry.ringPos = ringWrite
                    sharedTelemetry.grDb = processor.lastBlockMaxGainReductionDb
                    sharedTelemetry.progress = offset.toFloat() / rawSamples.size.coerceAtLeast(1)
                    sharedTelemetry.targetF0 = processor.lastEffectiveF0Hz
                    telemetrySeq.incrementAndGet()

                    val res = track.write(pcmBuf, 0, written, AudioTrack.WRITE_BLOCKING)
                    if (res < 0) break
                }
            }
        } finally {
            telemetryJob.cancel()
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

package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.model.BiomechDna
import com.example.model.TrainedVoiceProfile
import com.example.model.VoiceDspSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.ln
import kotlin.math.min

/**
 * Vocoder Híbrido con Predominio de la Voz Editada del Usuario:
 * 1. Usa Android TTS offline como portadora de dicción clara (soportando documentos largos fragmentados).
 * 2. Mide F0 base y aplica transferencia real hacia el F0 + tracto vocal (formantes F1-F4) del usuario.
 * 3. Aplica Transferencia Espectral STFT real (24 bandas Mel del usuario editado) para que el timbre
 *    de la voz grabada/subida y editada predomine al leer textos o documentos.
 * 4. Pasa la señal por el Channel Strip Soberano de 6 etapas (LUFS / De-Esser / True-Peak).
 */
class HybridTtsVocoder(private val context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false

    private suspend fun ensureReady(): Boolean {
        if (isReady && tts != null) return true
        return withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                var instance: TextToSpeech? = null
                instance = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val spanish = Locale("es", "ES")
                        val res = instance?.setLanguage(spanish)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            instance?.setLanguage(Locale.getDefault())
                        }
                        tts = instance
                        isReady = true
                        if (cont.isActive) cont.resume(true)
                    } else {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            }
        } ?: false
    }

    suspend fun synthesizeTextWithTrainedVoice(
        text: String,
        speakingRate: Float,
        profile: TrainedVoiceProfile,
        dspSettings: VoiceDspSettings,
        dnaOverride: BiomechDna? = null,
        language: com.example.model.DubLanguage = com.example.model.DubLanguage.ES,
        targetDurationSec: Float? = null
    ): Pair<FloatArray, String> = withContext(Dispatchers.IO) {
        val cleanText = text.replace(Regex("\\[[^\\]]+\\]"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleanText.isEmpty()) return@withContext FloatArray(0) to "Sin texto"

        val ready = ensureReady()
        val engine = tts
        if (!ready || engine == null) {
            val fallback = VoiceAgentSynthesizer.synthesizeMultilingualDub(
                text = text,
                language = language,
                speakingRate = speakingRate,
                profile = profile,
                dspSettings = dspSettings,
                dnaOverride = dnaOverride,
                targetDurationSec = targetDurationSec
            )
            return@withContext fallback to "Voz Soberana ${language.displayName} (Difonos+PSOLA · TTS no disponible)"
        }

        val targetLocale = Locale.forLanguageTag(language.langTag)
        val langSupport = engine.setLanguage(targetLocale)
        if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = VoiceAgentSynthesizer.synthesizeMultilingualDub(
                text = text,
                language = language,
                speakingRate = speakingRate,
                profile = profile,
                dspSettings = dspSettings,
                dnaOverride = dnaOverride,
                targetDurationSec = targetDurationSec
            )
            return@withContext fallback to "Doblaje Soberano ${language.displayName} (Motor Fonético + Tu Timbre)"
        }

        // Para documentos largos, leer en fragmentos ordenados hasta ~2000 caracteres para respuesta ágil
        val chunks = splitDocumentChunks(cleanText.take(2000), 380)
        val renderedParts = mutableListOf<FloatArray>()
        val audioIo = AudioIoEngine()
        var srOut = VoiceDspEngine.TARGET_SAMPLE_RATE

        for (chunk in chunks) {
            val tempFile = File(context.cacheDir, "aurumvox_tts_${UUID.randomUUID()}.wav")
            try {
                engine.setSpeechRate(speakingRate.coerceIn(0.6f, 1.6f))
                engine.setPitch(1.0f)
                val uttId = "aurumvox_${System.nanoTime()}"
                val rendered = withTimeoutOrNull(9500L) {
                    suspendCancellableCoroutine { cont ->
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) {
                                if (utteranceId == uttId && cont.isActive) cont.resume(true)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                if (utteranceId == uttId && cont.isActive) cont.resume(false)
                            }
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                if (utteranceId == uttId && cont.isActive) cont.resume(false)
                            }
                        })
                        val code = engine.synthesizeToFile(chunk, Bundle(), tempFile, uttId)
                        if (code != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
                    }
                } ?: false

                if (rendered && tempFile.exists() && tempFile.length() > 128) {
                    val decoded = audioIo.decodeWavBytes(tempFile.readBytes())
                    if (decoded != null && decoded.first.size > 512) {
                        renderedParts.add(decoded.first)
                        srOut = decoded.second
                    }
                }
            } finally {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: Exception) {
                }
            }
        }

        if (renderedParts.isEmpty()) {
            val fallback = VoiceAgentSynthesizer.synthesizeMultilingualDub(
                text = text,
                language = language,
                speakingRate = speakingRate,
                profile = profile,
                dspSettings = dspSettings,
                dnaOverride = dnaOverride,
                targetDurationSec = targetDurationSec
            )
            return@withContext fallback to "Voz Soberana ${language.displayName} (Difonos + LF/HNM)"
        }

        val totalLen = renderedParts.sumOf { it.size }
        var rawTts = FloatArray(totalLen)
        var offset = 0
        for (p in renderedParts) {
            System.arraycopy(p, 0, rawTts, offset, p.size)
            offset += p.size
        }

        // Sincronía opcional de duración con grabación original para doblaje labial/temporal
        if (targetDurationSec != null && targetDurationSec > 0.3f && rawTts.size > 2048) {
            val curDur = rawTts.size.toFloat() / srOut
            val ratio = (targetDurationSec / curDur).coerceIn(0.65f, 1.55f)
            if (kotlin.math.abs(ratio - 1f) > 0.04f) {
                val targetLen = (rawTts.size * ratio).toInt().coerceAtLeast(2048)
                val stretched = VoiceDspEngine.resampleCubic(rawTts, targetLen)
                val semisComp = (-12.0 * ln(ratio.toDouble()) / ln(2.0)).toFloat().coerceIn(-8f, 8f)
                rawTts = VoiceDspEngine.pitchShift(stretched, semisComp, srOut)
            }
        }

        val dna = dnaOverride ?: profile.biomechDna
        val ttsF0s = mutableListOf<Float>()
        var pos = 0
        while (pos + 2048 < rawTts.size && ttsF0s.size < 44) {
            val f0 = VoiceDspEngine.detectPitchYin(rawTts.copyOfRange(pos, pos + 2048), srOut)
            if (f0 in 70f..450f) ttsF0s.add(f0)
            pos += 2048
        }
        val ttsBaseF0 = if (ttsF0s.isNotEmpty()) ttsF0s.sorted()[ttsF0s.size / 2] else 165f
        val targetF0 = (dna.f0Hz.takeIf { it in 65f..420f } ?: profile.meanF0Hz).coerceIn(72f, 420f)
        val autoPitchSemis = (12.0 * ln((targetF0 / ttsBaseF0).toDouble()) / ln(2.0)).toFloat().coerceIn(-10f, 10f)

        val tractScale = 17.0f / dna.tractLengthCm.coerceIn(13.5f, 19.5f)
        val userF1F2Ratio = (
            (profile.formantsHz.getOrElse(0) { 580f } / 580f) +
                (profile.formantsHz.getOrElse(1) { 1520f } / 1520f)
            ) * 0.5f * tractScale
        val autoFormantSemis = (12.0 * ln(userF1F2Ratio.coerceIn(0.68f, 1.48f).toDouble()) / ln(2.0)).toFloat().coerceIn(-7f, 7f)

        // 1. Transferencia de pitch y tracto vocal hacia la voz editada del usuario
        val pitched = VoiceDspEngine.pitchShift(rawTts, (autoPitchSemis + dspSettings.pitchShiftSemitones * 0.4f).coerceIn(-12f, 12f), srOut)
        val formanted = VoiceDspEngine.formantShiftCepstral(pitched, (autoFormantSemis + dspSettings.formantShiftSemitones * 0.4f).coerceIn(-8f, 8f), srOut)

        // 2. Transferencia Espectral STFT real desde la envolvente Mel-24 del usuario editado (predominio timbral 86%)
        val envelopeTransferred = VoiceDspEngine.transferSpectralEnvelope(formanted, profile.melEnvelope24, strength = 0.86f, sampleRate = srOut)

        // 3. Inyección sutil de respiración real del usuario al inicio si existe en el banco difónico
        val withBreath = if (profile.diphoneBank.breathGrains.isNotEmpty()) {
            val br = profile.diphoneBank.breathGrains.first()
            val leadIn = min(br.size, (srOut * 0.14f).toInt())
            val combined = FloatArray(leadIn + envelopeTransferred.size)
            for (i in 0 until leadIn) {
                val w = kotlin.math.sin(Math.PI * i / leadIn).toFloat()
                combined[i] = br[i] * w * 0.42f
            }
            System.arraycopy(envelopeTransferred, 0, combined, leadIn, envelopeTransferred.size)
            combined
        } else {
            envelopeTransferred
        }

        // 4. Masterización en el Channel Strip con los ajustes de consola del usuario
        val mel = profile.melEnvelope24
        val lowE = (0 until 6).map { mel[it] }.average().toFloat()
        val midE = (6 until 16).map { mel[it] }.average().toFloat()
        val highE = (16 until min(24, mel.size)).map { mel[it] }.average().toFloat()
        val avgE = ((lowE + midE + highE) / 3f).coerceAtLeast(0.05f)
        val profileLowBoost = ((lowE - avgE) * 14f).coerceIn(-4f, 4f)
        val profileHighBoost = ((highE - avgE) * 14f).coerceIn(-4f, 4f)

        val transferDsp = dspSettings.copy(
            pitchShiftSemitones = 0f,
            formantShiftSemitones = 0f,
            eqLowDb = (dspSettings.eqLowDb + profileLowBoost).coerceIn(-12f, 12f),
            eqHighDb = (dspSettings.eqHighDb + profileHighBoost).coerceIn(-12f, 12f),
            noiseGateDb = -76f
        )

        val transformed = VoiceDspEngine.processChain(withBreath, transferDsp, srOut).samples
        val syncTag = if (targetDurationSec != null) " · Sync ${String.format("%.1f", targetDurationSec)}s" else ""
        transformed to "Vocoder Timbre Usuario [${language.displayName}] (F0 ${targetF0.toInt()} Hz · STFT-Mel 86%$syncTag)"
    }

    private fun splitDocumentChunks(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[.!?])\\s+"))
        val cur = StringBuilder()
        for (s in sentences) {
            if (cur.length + s.length + 1 > maxChars && cur.isNotEmpty()) {
                out.add(cur.toString().trim())
                cur.clear()
            }
            if (s.length > maxChars) {
                var i = 0
                while (i < s.length) {
                    out.add(s.substring(i, min(s.length, i + maxChars)).trim())
                    i += maxChars
                }
            } else {
                cur.append(s).append(' ')
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }
}

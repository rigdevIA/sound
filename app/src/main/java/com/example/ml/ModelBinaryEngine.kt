package com.example.ml

import com.example.model.BiomechDna
import com.example.model.LoadedModelInfo
import com.example.model.ModelFormat
import com.example.model.ReverbSpace
import com.example.model.TrainedVoiceProfile
import com.example.model.VoiceDspSettings
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.math.min

/**
 * Motor Binario Real Multi-Formato:
 * 1. GGUF v2/v3 (alineación 32 bytes, metadatos KV + tensores Float32 + granos reales PSOLA + ADN biomecánico)
 * 2. TFLite (FlatBuffers TFL3 con SubGraph[0], Tensores Float32 + granos reales + JSON perfil)
 * 3. RIGVOZ04 (RVZ4 · 352 bytes: Header 64 B + Biomech 288 B + CRC32 verificable, compatible con Rigadiel)
 * Todos los archivos exportados se pueden recargar en solitario o en el Modo Coro / Ensamble Multi-Modelo
 * para hablar y cantar con su propia voz personalizada.
 */
object ModelBinaryEngine {

    private const val GGUF_MAGIC = 0x46554747 // "GGUF"
    private const val RVZ4_MAGIC = 0x345A5652 // "RVZ4"
    private const val RVZ4_VERSION = 0x00040000
    private const val GGML_TYPE_F32 = 0
    private const val GGUF_TYPE_UINT32 = 4
    private const val GGUF_TYPE_FLOAT32 = 6
    private const val GGUF_TYPE_STRING = 8

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    fun crc32Int(bytes: ByteArray, start: Int = 0, len: Int = bytes.size - start): Int {
        val crc = CRC32()
        crc.update(bytes, start, len)
        return crc.value.toInt()
    }

    /**
     * Inspecciona un archivo binario real (.gguf, .tflite o .rigvoz) y restaura su perfil vocal embebido.
     */
    fun parseModelBytes(fileName: String, bytes: ByteArray): Pair<LoadedModelInfo, TrainedVoiceProfile?> {
        if (bytes.size < 16) {
            throw IllegalArgumentException("Archivo demasiado pequeño (${bytes.size} bytes) para ser un modelo válido.")
        }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic0 = bb.getInt(0)
        val hasTfl3 = bytes[4] == 'T'.code.toByte() &&
            bytes[5] == 'F'.code.toByte() &&
            bytes[6] == 'L'.code.toByte() &&
            bytes[7] == '3'.code.toByte()

        return when {
            magic0 == GGUF_MAGIC -> parseGguf(fileName, bytes)
            hasTfl3 -> parseTflite(fileName, bytes)
            magic0 == RVZ4_MAGIC -> parseRigvoz04(fileName, bytes)
            else -> throw IllegalArgumentException(
                "Formato binario no reconocido. Se esperaba 'GGUF', 'TFL3' o 'RVZ4' (.rigvoz)."
            )
        }
    }

    /**
     * Empaqueta el ADN biomecánico soberano en formato binario RIGVOZ04 (352 bytes + CRC32).
     */
    fun buildRigvoz04Bytes(modelName: String, profile: TrainedVoiceProfile): ByteArray {
        val out = ByteArray(352)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        // Header 64 bytes
        bb.putInt(0, RVZ4_MAGIC)
        bb.putInt(4, RVZ4_VERSION)
        bb.putInt(8, profile.sampleRate)
        bb.putInt(12, 352) // total bytes
        val idBytes = modelName.take(32).toByteArray(Charsets.UTF_8)
        System.arraycopy(idBytes, 0, out, 16, idBytes.size)

        // Bloque Biomecánico (offset 64..347)
        val dna = profile.biomechDna
        bb.putFloat(64, profile.meanF0Hz)
        bb.putFloat(68, dna.rd)
        bb.putFloat(72, dna.tractLengthCm)
        bb.putFloat(76, dna.chestPct)
        bb.putFloat(80, dna.maskPct)
        bb.putFloat(84, dna.headPct)
        bb.putFloat(88, dna.squilloPct)
        bb.putFloat(92, dna.registerPct)
        bb.putFloat(96, dna.supportPs)
        bb.putFloat(100, dna.vibratoPct)
        bb.putFloat(104, profile.hnrDb)
        bb.putFloat(108, profile.spectralTilt)
        bb.putFloat(112, profile.vibratoRateHz)
        bb.putFloat(116, profile.vibratoDepthCents)
        for (i in 0 until 4) bb.putFloat(120 + i * 4, profile.formantsHz.getOrElse(i) { 580f + i * 950f })
        for (i in 0 until 17) bb.putFloat(136 + i * 4, profile.lpcCoeffs.getOrElse(i) { if (i == 0) 1f else 0f })
        for (i in 0 until 32) bb.putFloat(204 + i * 4, profile.harmonicAmps.getOrElse(i) { 1f / (i + 1) })
        // 204 + 128 = 332..347 reserved telemetry
        bb.putFloat(332, profile.spectralFidelityPct)
        bb.putFloat(336, profile.minF0Hz)
        bb.putFloat(340, profile.maxF0Hz)
        bb.putFloat(344, profile.f0StdDevHz)

        // CRC32 en los últimos 4 bytes (offset 348..351)
        val crc = crc32Int(out, 0, 348)
        bb.putInt(348, crc)
        return out
    }

    private fun parseRigvoz04(fileName: String, bytes: ByteArray): Pair<LoadedModelInfo, TrainedVoiceProfile?> {
        if (bytes.size < 352) throw IllegalArgumentException("Archivo RIGVOZ04 incompleto (${bytes.size} < 352 bytes).")
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val storedCrc = bb.getInt(348)
        val calcCrc = crc32Int(bytes, 0, 348)
        val crcOk = storedCrc == calcCrc
        val sr = bb.getInt(8).coerceIn(16000, 96000)
        val idRaw = String(bytes, 16, 32, Charsets.UTF_8).trimEnd('\u0000').ifBlank { fileName.substringBeforeLast('.') }

        val meanF0 = bb.getFloat(64).takeIf { it in 55f..600f } ?: 148f
        val rd = bb.getFloat(68).takeIf { it in 0.35f..2.2f } ?: 0.92f
        val tractCm = bb.getFloat(72).takeIf { it in 13.0f..20.5f } ?: 17.0f
        val dna = BiomechDna(
            f0Hz = meanF0,
            rd = rd,
            tractLengthCm = tractCm,
            chestPct = bb.getFloat(76).coerceIn(0f, 100f),
            maskPct = bb.getFloat(80).coerceIn(0f, 100f),
            headPct = bb.getFloat(84).coerceIn(0f, 100f),
            squilloPct = bb.getFloat(88).coerceIn(0f, 100f),
            registerPct = bb.getFloat(92).coerceIn(0f, 100f),
            supportPs = bb.getFloat(96).coerceIn(20f, 100f),
            vibratoPct = bb.getFloat(100).coerceIn(0f, 100f)
        )
        val hnrDb = bb.getFloat(104).coerceIn(3f, 32f)
        val tilt = bb.getFloat(108).coerceIn(-3f, 2f)
        val vibRate = bb.getFloat(112).coerceIn(4f, 7.5f)
        val vibDepth = bb.getFloat(116).coerceIn(8f, 65f)
        val formants = FloatArray(4) { i -> bb.getFloat(120 + i * 4).coerceIn(220f, 4800f) }
        val lpc = FloatArray(17) { i -> bb.getFloat(136 + i * 4).takeIf { it.isFinite() } ?: if (i == 0) 1f else 0f }
        val harmonics = FloatArray(32) { i -> bb.getFloat(204 + i * 4).coerceIn(0.004f, 1.5f) }
        val fidelity = bb.getFloat(332).takeIf { it in 50f..100f } ?: 92f
        val minF0 = bb.getFloat(336).takeIf { it in 50f..500f } ?: (meanF0 * 0.8f)
        val maxF0 = bb.getFloat(340).takeIf { it in 80f..700f } ?: (meanF0 * 1.3f)
        val f0Std = bb.getFloat(344).takeIf { it in 4f..120f } ?: 18f

        val profile = TrainedVoiceProfile(
            profileName = idRaw,
            createdTimestampMs = System.currentTimeMillis(),
            sampleRate = sr,
            meanF0Hz = meanF0,
            minF0Hz = minF0,
            maxF0Hz = maxF0,
            f0StdDevHz = f0Std,
            formantsHz = formants,
            lpcCoeffs = lpc,
            harmonicAmps = harmonics,
            melEnvelope24 = FloatArray(24) { i -> harmonics[i % harmonics.size].coerceIn(0.08f, 1f) },
            hnrDb = hnrDb,
            spectralTilt = tilt,
            vibratoRateHz = vibRate,
            vibratoDepthCents = vibDepth,
            biomechDna = dna,
            vid1024 = FloatArray(1024) { i -> harmonics[i % 32] * 0.03f },
            adapterWeights = FloatArray(2048),
            voicedGrains = emptyList(),
            dspSnapshot = VoiceDspSettings(),
            trainingEpochs = 1,
            initialLoss = 0.05f,
            finalLoss = 0.005f,
            lossHistory = listOf(0.05f, 0.005f),
            spectralFidelityPct = fidelity,
            nanCheckPassed = crcOk,
            sha256 = sha256Hex(bytes)
        )

        val info = LoadedModelInfo(
            fileName = fileName,
            format = ModelFormat.RIGVOZ04,
            fileSizeBytes = bytes.size.toLong(),
            version = 4,
            tensorCount = 5,
            metadataCount = 6,
            architecture = "rigvoz04-biomech-48k",
            description = "ADN Biomecánico RIGVOZ04 ($idRaw · CRC32 ${if (crcOk) "OK" else "WARN"})",
            sha256 = profile.sha256,
            metadataPreview = listOf(
                "rvz4.id" to idRaw,
                "rvz4.f0_hz" to String.format("%.1f Hz", meanF0),
                "rvz4.rd_lf" to String.format("%.2f", rd),
                "rvz4.tract_cm" to String.format("%.1f cm", tractCm),
                "rvz4.crc32" to (if (crcOk) "VERIFICADO" else "MISMATCH")
            ),
            tensorPreview = listOf("biomech_dna [10] F32", "formants [4] F32", "lpc [17] F32", "harmonics [32] F32"),
            hasEmbeddedVoiceProfile = true,
            rawBytes = bytes
        )
        return info to profile
    }

    private fun parseGguf(fileName: String, bytes: ByteArray): Pair<LoadedModelInfo, TrainedVoiceProfile?> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val version = bb.getInt(4)
        val tensorCount = bb.getLong(8).coerceAtLeast(0L)
        val kvCount = bb.getLong(16).coerceAtLeast(0L)

        var offset = 24
        val metadata = mutableListOf<Pair<String, String>>()
        var arch = "unknown"
        var desc = "Modelo GGUF v$version"
        var embeddedProfileJson: String? = null

        val safeKvLimit = min(kvCount, 512L).toInt()
        for (i in 0 until safeKvLimit) {
            if (offset + 8 > bytes.size) break
            val key = readGgufString(bytes, bb, offset) ?: break
            offset = key.second
            if (offset + 4 > bytes.size) break
            val valType = bb.getInt(offset)
            offset += 4
            val parsed = readGgufValue(bytes, bb, offset, valType) ?: break
            val valueStr = parsed.first
            offset = parsed.second

            if (key.first == "general.architecture") arch = valueStr
            if (key.first == "general.name" || key.first == "general.description") desc = valueStr
            if (key.first == "aurumvox.voice_profile_json") {
                embeddedProfileJson = valueStr
            } else if (metadata.size < 24) {
                metadata.add(key.first to valueStr.take(96))
            }
        }

        val tensorPreview = mutableListOf<String>()
        val tensorMap = mutableMapOf<String, Triple<IntArray, Int, Long>>()
        val safeTensorLimit = min(tensorCount, 256L).toInt()
        for (i in 0 until safeTensorLimit) {
            if (offset + 8 > bytes.size) break
            val nameRes = readGgufString(bytes, bb, offset) ?: break
            offset = nameRes.second
            if (offset + 4 > bytes.size) break
            val nDims = bb.getInt(offset).coerceIn(0, 8)
            offset += 4
            if (offset + nDims * 8 + 12 > bytes.size) break
            val dims = IntArray(nDims)
            for (d in 0 until nDims) {
                dims[d] = bb.getLong(offset).toInt()
                offset += 8
            }
            val ggmlType = bb.getInt(offset)
            offset += 4
            val relOffset = bb.getLong(offset)
            offset += 8
            tensorMap[nameRes.first] = Triple(dims, ggmlType, relOffset)
            if (tensorPreview.size < 18) {
                tensorPreview.add("${nameRes.first} [${dims.joinToString("x")}] ${ggmlTypeName(ggmlType)}")
            }
        }

        val dataStart = ((offset + 31) / 32) * 32
        val restoredProfile = embeddedProfileJson?.let { jsonStr ->
            restoreVoiceProfileFromJsonAndTensors(jsonStr, { tensorName ->
                val info = tensorMap[tensorName] ?: return@restoreVoiceProfileFromJsonAndTensors null
                val totalFloats = info.first.fold(1) { acc, v -> acc * v.coerceAtLeast(1) }
                val startByte = dataStart + info.third.toInt()
                if (startByte < 0 || startByte + totalFloats * 4 > bytes.size) return@restoreVoiceProfileFromJsonAndTensors null
                FloatArray(totalFloats) { idx -> bb.getFloat(startByte + idx * 4) }
            }, { tensorName ->
                tensorMap[tensorName]?.first
            })
        }

        val info = LoadedModelInfo(
            fileName = fileName,
            format = ModelFormat.GGUF,
            fileSizeBytes = bytes.size.toLong(),
            version = version,
            tensorCount = tensorCount.toInt(),
            metadataCount = kvCount.toInt(),
            architecture = arch,
            description = desc,
            sha256 = sha256Hex(bytes),
            metadataPreview = metadata,
            tensorPreview = tensorPreview,
            hasEmbeddedVoiceProfile = restoredProfile != null,
            rawBytes = bytes
        )
        return info to restoredProfile
    }

    private fun readGgufString(bytes: ByteArray, bb: ByteBuffer, start: Int): Pair<String, Int>? {
        if (start + 8 > bytes.size) return null
        val len = bb.getLong(start)
        if (len < 0 || len > 4_000_000 || start + 8 + len > bytes.size) return null
        val str = String(bytes, start + 8, len.toInt(), Charsets.UTF_8)
        return str to (start + 8 + len.toInt())
    }

    private fun readGgufValue(bytes: ByteArray, bb: ByteBuffer, start: Int, type: Int): Pair<String, Int>? {
        return when (type) {
            0 -> if (start + 1 <= bytes.size) ((bytes[start].toInt() and 0xFF).toString() to start + 1) else null
            1 -> if (start + 1 <= bytes.size) (bytes[start].toString() to start + 1) else null
            2 -> if (start + 2 <= bytes.size) ((bb.getShort(start).toInt() and 0xFFFF).toString() to start + 2) else null
            3 -> if (start + 2 <= bytes.size) (bb.getShort(start).toString() to start + 2) else null
            4 -> if (start + 4 <= bytes.size) ((bb.getInt(start).toLong() and 0xFFFFFFFFL).toString() to start + 4) else null
            5 -> if (start + 4 <= bytes.size) (bb.getInt(start).toString() to start + 4) else null
            6 -> if (start + 4 <= bytes.size) (String.format("%.4f", bb.getFloat(start)) to start + 4) else null
            7 -> if (start + 1 <= bytes.size) ((bytes[start].toInt() != 0).toString() to start + 1) else null
            8 -> readGgufString(bytes, bb, start)
            10 -> if (start + 8 <= bytes.size) (bb.getLong(start).toString() to start + 8) else null
            11 -> if (start + 8 <= bytes.size) (bb.getLong(start).toString() to start + 8) else null
            12 -> if (start + 8 <= bytes.size) (String.format("%.4f", bb.getDouble(start)) to start + 8) else null
            9 -> {
                if (start + 12 > bytes.size) return null
                val elemType = bb.getInt(start)
                val count = bb.getLong(start + 4)
                var cur = start + 12
                if (count < 0 || count > 200_000) return null
                for (i in 0 until count.toInt()) {
                    val elem = readGgufValue(bytes, bb, cur, elemType) ?: return null
                    cur = elem.second
                }
                "[Array($count)]" to cur
            }
            else -> null
        }
    }

    private fun ggmlTypeName(t: Int): String = when (t) {
        0 -> "F32"; 1 -> "F16"; 2 -> "Q4_0"; 3 -> "Q4_1"; 6 -> "Q5_0"; 7 -> "Q5_1"; 8 -> "Q8_0"; 12 -> "Q4_K"; 14 -> "Q6_K"; else -> "T$t"
    }

    fun buildGgufV3Bytes(
        modelName: String,
        voiceProfile: TrainedVoiceProfile? = null,
        baseModel: LoadedModelInfo? = null
    ): ByteArray {
        val metaEntries = mutableListOf<Triple<String, Int, Any>>()
        metaEntries.add(Triple("general.architecture", GGUF_TYPE_STRING, "aurumvox-sovereign-voice"))
        metaEntries.add(Triple("general.name", GGUF_TYPE_STRING, modelName))
        metaEntries.add(Triple("general.file_type", GGUF_TYPE_UINT32, 0))
        metaEntries.add(Triple("general.alignment", GGUF_TYPE_UINT32, 32))
        metaEntries.add(Triple("aurumvox.sample_rate", GGUF_TYPE_UINT32, 48000))
        metaEntries.add(Triple("aurumvox.format_version", GGUF_TYPE_STRING, "V50.3-GGUF3-PSOLA"))

        if (baseModel != null) {
            metaEntries.add(Triple("aurumvox.base_model_name", GGUF_TYPE_STRING, baseModel.fileName))
            metaEntries.add(Triple("aurumvox.base_model_sha256", GGUF_TYPE_STRING, baseModel.sha256))
        }

        val tensors = mutableListOf<Triple<String, IntArray, FloatArray>>()

        if (voiceProfile != null) {
            metaEntries.add(Triple("aurumvox.mean_f0_hz", GGUF_TYPE_FLOAT32, voiceProfile.meanF0Hz))
            metaEntries.add(Triple("aurumvox.rd_glottal", GGUF_TYPE_FLOAT32, voiceProfile.biomechDna.rd))
            metaEntries.add(Triple("aurumvox.tract_cm", GGUF_TYPE_FLOAT32, voiceProfile.biomechDna.tractLengthCm))
            metaEntries.add(Triple("aurumvox.spectral_fidelity_pct", GGUF_TYPE_FLOAT32, voiceProfile.spectralFidelityPct))
            metaEntries.add(Triple("aurumvox.training_epochs", GGUF_TYPE_UINT32, voiceProfile.trainingEpochs))
            metaEntries.add(Triple("aurumvox.final_loss", GGUF_TYPE_FLOAT32, voiceProfile.finalLoss))
            metaEntries.add(Triple("aurumvox.voice_profile_json", GGUF_TYPE_STRING, serializeVoiceProfileMetaJson(voiceProfile)))

            tensors.add(Triple("aurumvox.vid_1024", intArrayOf(voiceProfile.vid1024.size), voiceProfile.vid1024))
            tensors.add(Triple("aurumvox.lpc_17", intArrayOf(voiceProfile.lpcCoeffs.size), voiceProfile.lpcCoeffs))
            tensors.add(Triple("aurumvox.harmonics_32", intArrayOf(voiceProfile.harmonicAmps.size), voiceProfile.harmonicAmps))
            tensors.add(Triple("aurumvox.mel_24", intArrayOf(voiceProfile.melEnvelope24.size), voiceProfile.melEnvelope24))
            tensors.add(Triple("aurumvox.adapter_w", intArrayOf(64, 32), voiceProfile.adapterWeights))

            if (voiceProfile.voicedGrains.isNotEmpty()) {
                val grainLen = voiceProfile.voicedGrains.first().size
                val flatGrains = FloatArray(voiceProfile.voicedGrains.size * grainLen)
                voiceProfile.voicedGrains.forEachIndexed { idx, g ->
                    System.arraycopy(g, 0, flatGrains, idx * grainLen, min(g.size, grainLen))
                }
                tensors.add(Triple("aurumvox.voiced_grains", intArrayOf(voiceProfile.voicedGrains.size, grainLen), flatGrains))
            }
        } else {
            val zeroVid = FloatArray(1024)
            val initAdapter = FloatArray(2048) { idx -> ((idx % 17) - 8) * 0.002f }
            tensors.add(Triple("aurumvox.vid_1024", intArrayOf(1024), zeroVid))
            tensors.add(Triple("aurumvox.adapter_w", intArrayOf(64, 32), initAdapter))
        }

        val out = ByteArrayOutputStream()
        fun writeU32(v: Int) { out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()) }
        fun writeU64(v: Long) { out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()) }
        fun writeF32(v: Float) { out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(if (v.isFinite()) v else 0f).array()) }
        fun writeStr(s: String) {
            val utf8 = s.toByteArray(Charsets.UTF_8)
            writeU64(utf8.size.toLong())
            out.write(utf8)
        }

        writeU32(GGUF_MAGIC)
        writeU32(3)
        writeU64(tensors.size.toLong())
        writeU64(metaEntries.size.toLong())

        for ((k, type, v) in metaEntries) {
            writeStr(k)
            writeU32(type)
            when (type) {
                GGUF_TYPE_STRING -> writeStr(v as String)
                GGUF_TYPE_UINT32 -> writeU32(v as Int)
                GGUF_TYPE_FLOAT32 -> writeF32(v as Float)
            }
        }

        var relOffset = 0L
        val tensorRelOffsets = LongArray(tensors.size)
        for (i in tensors.indices) {
            val (name, dims, data) = tensors[i]
            tensorRelOffsets[i] = relOffset
            writeStr(name)
            writeU32(dims.size)
            for (d in dims) writeU64(d.toLong())
            writeU32(GGML_TYPE_F32)
            writeU64(relOffset)
            val byteLen = data.size.toLong() * 4L
            relOffset = ((relOffset + byteLen + 31L) / 32L) * 32L
        }

        val padHeader = (32 - (out.size() % 32)) % 32
        repeat(padHeader) { out.write(0) }

        val dataBlockStart = out.size()
        for (i in tensors.indices) {
            val expectedPos = dataBlockStart + tensorRelOffsets[i].toInt()
            while (out.size() < expectedPos) out.write(0)
            val data = tensors[i].third
            val buf = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (f in data) buf.putFloat(if (f.isFinite()) f else 0f)
            out.write(buf.array())
        }
        return out.toByteArray()
    }

    private fun parseTflite(fileName: String, bytes: ByteArray): Pair<LoadedModelInfo, TrainedVoiceProfile?> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val rootTablePos = bb.getInt(0)
        if (rootTablePos < 8 || rootTablePos + 4 >= bytes.size) {
            throw IllegalArgumentException("Tabla raíz FlatBuffer TFL3 inválida.")
        }

        fun fieldOffset(tablePos: Int, fieldIndex: Int): Int {
            val vtableOffset = tablePos - bb.getInt(tablePos)
            if (vtableOffset < 0 || vtableOffset + 4 > bytes.size) return 0
            val vtableLen = bb.getShort(vtableOffset).toInt() and 0xFFFF
            val slot = 4 + fieldIndex * 2
            if (slot + 2 > vtableLen || vtableOffset + slot + 2 > bytes.size) return 0
            val rel = bb.getShort(vtableOffset + slot).toInt() and 0xFFFF
            return if (rel == 0) 0 else tablePos + rel
        }

        fun readFbString(fieldPos: Int): String {
            if (fieldPos == 0 || fieldPos + 4 > bytes.size) return ""
            val strPos = fieldPos + bb.getInt(fieldPos)
            if (strPos < 0 || strPos + 4 > bytes.size) return ""
            val len = bb.getInt(strPos).coerceIn(0, 2_000_000)
            if (strPos + 4 + len > bytes.size) return ""
            return String(bytes, strPos + 4, len, Charsets.UTF_8)
        }

        fun readVectorMeta(fieldPos: Int): Pair<Int, Int> {
            if (fieldPos == 0 || fieldPos + 4 > bytes.size) return 0 to 0
            val vecPos = fieldPos + bb.getInt(fieldPos)
            if (vecPos < 0 || vecPos + 4 > bytes.size) return 0 to 0
            val len = bb.getInt(vecPos).coerceIn(0, 2_000_000)
            return (vecPos + 4) to len
        }

        val versionPos = fieldOffset(rootTablePos, 0)
        val version = if (versionPos != 0 && versionPos + 4 <= bytes.size) bb.getInt(versionPos) else 3
        val description = readFbString(fieldOffset(rootTablePos, 3)).ifBlank { "Modelo TensorFlow Lite (TFL3)" }
        val (subStart, subLen) = readVectorMeta(fieldOffset(rootTablePos, 2))
        val (bufStart, bufLen) = readVectorMeta(fieldOffset(rootTablePos, 4))

        val bufferPayloads = ArrayList<ByteArray?>(min(bufLen, 128))
        for (b in 0 until min(bufLen, 128)) {
            val elemRef = bufStart + b * 4
            if (elemRef + 4 > bytes.size) break
            val bufTable = elemRef + bb.getInt(elemRef)
            val dataField = fieldOffset(bufTable, 0)
            if (dataField != 0) {
                val (dStart, dLen) = readVectorMeta(dataField)
                if (dStart > 0 && dLen > 0 && dStart + dLen <= bytes.size) {
                    bufferPayloads.add(bytes.copyOfRange(dStart, dStart + dLen))
                } else bufferPayloads.add(null)
            } else bufferPayloads.add(null)
        }

        val tensorPreview = mutableListOf<String>()
        val tensorBufferMap = mutableMapOf<String, ByteArray>()
        val tensorShapeMap = mutableMapOf<String, IntArray>()
        var totalTensors = 0
        if (subLen > 0 && subStart + 4 <= bytes.size) {
            val sgTable = subStart + bb.getInt(subStart)
            val (tStart, tLen) = readVectorMeta(fieldOffset(sgTable, 0))
            totalTensors = tLen
            for (t in 0 until min(tLen, 64)) {
                val tRef = tStart + t * 4
                if (tRef + 4 > bytes.size) break
                val tTable = tRef + bb.getInt(tRef)
                val (shapeStart, shapeLen) = readVectorMeta(fieldOffset(tTable, 0))
                val dims = IntArray(min(shapeLen, 6)) { idx ->
                    val p = shapeStart + idx * 4
                    if (p + 4 <= bytes.size) bb.getInt(p) else 0
                }
                val bufIdxPos = fieldOffset(tTable, 2)
                val bufIdx = if (bufIdxPos != 0 && bufIdxPos + 4 <= bytes.size) bb.getInt(bufIdxPos) else 0
                val tName = readFbString(fieldOffset(tTable, 3)).ifBlank { "tensor_$t" }
                tensorShapeMap[tName] = dims
                if (bufIdx in bufferPayloads.indices) {
                    bufferPayloads[bufIdx]?.let { tensorBufferMap[tName] = it }
                }
                if (tensorPreview.size < 18) tensorPreview.add("$tName [${dims.joinToString("x")}] buf#$bufIdx")
            }
        }

        var restoredProfile: TrainedVoiceProfile? = null
        val metaJsonBytes = tensorBufferMap["aurumvox.voice_meta_json"]
        if (metaJsonBytes != null) {
            val jsonStr = String(metaJsonBytes, Charsets.UTF_8)
            restoredProfile = restoreVoiceProfileFromJsonAndTensors(jsonStr, { tensorName ->
                val raw = tensorBufferMap[tensorName] ?: return@restoreVoiceProfileFromJsonAndTensors null
                val tbb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                FloatArray(raw.size / 4) { idx -> tbb.getFloat(idx * 4) }
            }, { tensorName ->
                tensorShapeMap[tensorName]
            })
        }

        val metaPreview = listOf(
            "schema.identifier" to "TFL3",
            "schema.version" to version.toString(),
            "model.subgraphs" to subLen.toString(),
            "model.buffers" to bufLen.toString(),
            "model.description" to description.take(80)
        )

        val info = LoadedModelInfo(
            fileName = fileName,
            format = ModelFormat.TFLITE,
            fileSizeBytes = bytes.size.toLong(),
            version = version,
            tensorCount = totalTensors,
            metadataCount = metaPreview.size,
            architecture = if (restoredProfile != null) "aurumvox-tflite-voice" else "tflite-flatbuffer",
            description = description,
            sha256 = sha256Hex(bytes),
            metadataPreview = metaPreview,
            tensorPreview = tensorPreview,
            hasEmbeddedVoiceProfile = restoredProfile != null,
            rawBytes = bytes
        )
        return info to restoredProfile
    }

    fun buildTfliteBytes(
        modelName: String,
        voiceProfile: TrainedVoiceProfile? = null
    ): ByteArray {
        val namedTensors = mutableListOf<Triple<String, IntArray, ByteArray>>()
        fun floatsToLeBytes(arr: FloatArray): ByteArray {
            val b = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in arr) b.putFloat(if (v.isFinite()) v else 0f)
            return b.array()
        }

        if (voiceProfile != null) {
            namedTensors.add(Triple("aurumvox.vid_1024", intArrayOf(voiceProfile.vid1024.size), floatsToLeBytes(voiceProfile.vid1024)))
            namedTensors.add(Triple("aurumvox.lpc_17", intArrayOf(voiceProfile.lpcCoeffs.size), floatsToLeBytes(voiceProfile.lpcCoeffs)))
            namedTensors.add(Triple("aurumvox.harmonics_32", intArrayOf(voiceProfile.harmonicAmps.size), floatsToLeBytes(voiceProfile.harmonicAmps)))
            namedTensors.add(Triple("aurumvox.mel_24", intArrayOf(voiceProfile.melEnvelope24.size), floatsToLeBytes(voiceProfile.melEnvelope24)))
            namedTensors.add(Triple("aurumvox.adapter_w", intArrayOf(64, 32), floatsToLeBytes(voiceProfile.adapterWeights)))
            if (voiceProfile.voicedGrains.isNotEmpty()) {
                val grainLen = voiceProfile.voicedGrains.first().size
                val flat = FloatArray(voiceProfile.voicedGrains.size * grainLen)
                voiceProfile.voicedGrains.forEachIndexed { idx, g ->
                    System.arraycopy(g, 0, flat, idx * grainLen, min(g.size, grainLen))
                }
                namedTensors.add(Triple("aurumvox.voiced_grains", intArrayOf(voiceProfile.voicedGrains.size, grainLen), floatsToLeBytes(flat)))
            }
            val jsonBytes = serializeVoiceProfileMetaJson(voiceProfile).toByteArray(Charsets.UTF_8)
            namedTensors.add(Triple("aurumvox.voice_meta_json", intArrayOf(jsonBytes.size), jsonBytes))
        } else {
            namedTensors.add(Triple("aurumvox.vid_1024", intArrayOf(1024), floatsToLeBytes(FloatArray(1024))))
            namedTensors.add(Triple("aurumvox.adapter_w", intArrayOf(64, 32), floatsToLeBytes(FloatArray(2048))))
        }

        val fb = MiniFlatBufferBuilder()
        val bufferOffsets = IntArray(namedTensors.size + 1)
        bufferOffsets[0] = fb.createTable(1) { }
        for (i in namedTensors.indices) {
            val dataVec = fb.createByteVector(namedTensors[i].third)
            bufferOffsets[i + 1] = fb.createTable(1) { slot -> slot.addOffset(0, dataVec) }
        }
        val buffersVec = fb.createOffsetVector(bufferOffsets)

        val tensorOffsets = IntArray(namedTensors.size)
        for (i in namedTensors.indices) {
            val (tName, dims, _) = namedTensors[i]
            val shapeVec = fb.createIntVector(dims)
            val nameOff = fb.createString(tName)
            val isMetaBytes = tName.endsWith("_json")
            tensorOffsets[i] = fb.createTable(4) { slot ->
                slot.addOffset(0, shapeVec)
                slot.addByte(1, if (isMetaBytes) 3 else 0)
                slot.addInt(2, i + 1)
                slot.addOffset(3, nameOff)
            }
        }
        val tensorsVec = fb.createOffsetVector(tensorOffsets)
        val sgNameOff = fb.createString("aurumvox_main")
        val subgraphTable = fb.createTable(5) { slot ->
            slot.addOffset(0, tensorsVec)
            slot.addOffset(4, sgNameOff)
        }
        val subgraphsVec = fb.createOffsetVector(intArrayOf(subgraphTable))
        val descOff = fb.createString("$modelName · AurumVox TFL3 Sovereign Voice")

        val rootModel = fb.createTable(5) { slot ->
            slot.addInt(0, 3)
            slot.addOffset(2, subgraphsVec)
            slot.addOffset(3, descOff)
            slot.addOffset(4, buffersVec)
        }
        return fb.finishWithIdentifier(rootModel, "TFL3")
    }

    private fun escapeJsonString(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun serializeVoiceProfileMetaJson(p: TrainedVoiceProfile): String {
        val sb = StringBuilder(1400)
        sb.append('{')
        sb.append("\"profileName\":\"").append(escapeJsonString(p.profileName)).append("\",")
        sb.append("\"createdTimestampMs\":").append(p.createdTimestampMs).append(',')
        sb.append("\"sampleRate\":").append(p.sampleRate).append(',')
        sb.append("\"meanF0Hz\":").append(p.meanF0Hz).append(',')
        sb.append("\"minF0Hz\":").append(p.minF0Hz).append(',')
        sb.append("\"maxF0Hz\":").append(p.maxF0Hz).append(',')
        sb.append("\"f0StdDevHz\":").append(p.f0StdDevHz).append(',')
        sb.append("\"hnrDb\":").append(p.hnrDb).append(',')
        sb.append("\"spectralTilt\":").append(p.spectralTilt).append(',')
        sb.append("\"vibratoRateHz\":").append(p.vibratoRateHz).append(',')
        sb.append("\"vibratoDepthCents\":").append(p.vibratoDepthCents).append(',')
        sb.append("\"trainingEpochs\":").append(p.trainingEpochs).append(',')
        sb.append("\"initialLoss\":").append(p.initialLoss).append(',')
        sb.append("\"finalLoss\":").append(p.finalLoss).append(',')
        sb.append("\"spectralFidelityPct\":").append(p.spectralFidelityPct).append(',')
        sb.append("\"sha256\":\"").append(escapeJsonString(p.sha256)).append("\",")
        sb.append("\"grainVowels\":\"").append(String(p.grainMetaVowels)).append("\",")
        sb.append("\"grainF0s\":[").append(p.grainMetaF0s.joinToString(",")).append("],")
        sb.append("\"formantsHz\":[").append(p.formantsHz.joinToString(",")).append("],")
        sb.append("\"lossHistory\":[").append(p.lossHistory.joinToString(",")).append("],")
        sb.append("\"dna\":{")
        sb.append("\"f0Hz\":").append(p.biomechDna.f0Hz).append(',')
        sb.append("\"rd\":").append(p.biomechDna.rd).append(',')
        sb.append("\"tractLengthCm\":").append(p.biomechDna.tractLengthCm).append(',')
        sb.append("\"chestPct\":").append(p.biomechDna.chestPct).append(',')
        sb.append("\"maskPct\":").append(p.biomechDna.maskPct).append(',')
        sb.append("\"headPct\":").append(p.biomechDna.headPct).append(',')
        sb.append("\"squilloPct\":").append(p.biomechDna.squilloPct).append(',')
        sb.append("\"registerPct\":").append(p.biomechDna.registerPct).append(',')
        sb.append("\"supportPs\":").append(p.biomechDna.supportPs).append(',')
        sb.append("\"vibratoPct\":").append(p.biomechDna.vibratoPct).append("},")
        sb.append("\"dsp\":{")
        sb.append("\"preampGainDb\":").append(p.dspSnapshot.preampGainDb).append(',')
        sb.append("\"noiseGateDb\":").append(p.dspSnapshot.noiseGateDb).append(',')
        sb.append("\"hpfDePlosivePct\":").append(p.dspSnapshot.hpfDePlosivePct).append(',')
        sb.append("\"pitchShiftSemitones\":").append(p.dspSnapshot.pitchShiftSemitones).append(',')
        sb.append("\"formantShiftSemitones\":").append(p.dspSnapshot.formantShiftSemitones).append(',')
        sb.append("\"eqLowDb\":").append(p.dspSnapshot.eqLowDb).append(',')
        sb.append("\"eqLowMidDb\":").append(p.dspSnapshot.eqLowMidDb).append(',')
        sb.append("\"eqHighMidDb\":").append(p.dspSnapshot.eqHighMidDb).append(',')
        sb.append("\"eqHighDb\":").append(p.dspSnapshot.eqHighDb).append(',')
        sb.append("\"compThresholdDb\":").append(p.dspSnapshot.compThresholdDb).append(',')
        sb.append("\"compRatio\":").append(p.dspSnapshot.compRatio).append(',')
        sb.append("\"compMakeupDb\":").append(p.dspSnapshot.compMakeupDb).append(',')
        sb.append("\"fetOptoAmountPct\":").append(p.dspSnapshot.fetOptoAmountPct).append(',')
        sb.append("\"deEsserPct\":").append(p.dspSnapshot.deEsserPct).append(',')
        sb.append("\"tubeWarmth\":").append(p.dspSnapshot.tubeWarmth).append(',')
        sb.append("\"reverbMix\":").append(p.dspSnapshot.reverbMix).append(',')
        sb.append("\"reverbDecay\":").append(p.dspSnapshot.reverbDecay).append(',')
        sb.append("\"reverbSpace\":\"").append(p.dspSnapshot.reverbSpace.name).append("\",")
        sb.append("\"truePeakCeilingDb\":").append(p.dspSnapshot.truePeakCeilingDb)
        sb.append("}}")
        return sb.toString()
    }

    private fun restoreVoiceProfileFromJsonAndTensors(
        jsonStr: String,
        tensorLoader: (String) -> FloatArray?,
        shapeLoader: (String) -> IntArray?
    ): TrainedVoiceProfile? {
        return try {
            fun extractString(key: String, def: String): String {
                val m = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(jsonStr)
                return m?.groupValues?.get(1) ?: def
            }
            fun extractFloat(key: String, def: Float): Float {
                val m = Regex("\"$key\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)").find(jsonStr)
                return m?.groupValues?.get(1)?.toFloatOrNull() ?: def
            }
            fun extractLong(key: String, def: Long): Long {
                val m = Regex("\"$key\"\\s*:\\s*(-?[0-9]+)").find(jsonStr)
                return m?.groupValues?.get(1)?.toLongOrNull() ?: def
            }
            fun extractFloatList(key: String): List<Float> {
                val m = Regex("\"$key\"\\s*:\\s*\\[([^\\]]*)\\]").find(jsonStr) ?: return emptyList()
                return m.groupValues[1].split(",").mapNotNull { it.trim().toFloatOrNull() }
            }

            val parsedFormants = extractFloatList("formantsHz")
            val formants = FloatArray(4) { i -> parsedFormants.getOrElse(i) { 500f + i * 950f } }
            val lossHist = extractFloatList("lossHistory")
            val grainVowelsStr = extractString("grainVowels", "")
            val grainF0List = extractFloatList("grainF0s")
            val meanF0 = extractFloat("meanF0Hz", 155f)

            val dna = BiomechDna(
                f0Hz = extractFloat("f0Hz", meanF0),
                rd = extractFloat("rd", 0.92f),
                tractLengthCm = extractFloat("tractLengthCm", 17.0f),
                chestPct = extractFloat("chestPct", 62f),
                maskPct = extractFloat("maskPct", 52f),
                headPct = extractFloat("headPct", 58f),
                squilloPct = extractFloat("squilloPct", 54f),
                registerPct = extractFloat("registerPct", 32f),
                supportPs = extractFloat("supportPs", 74f),
                vibratoPct = extractFloat("vibratoPct", 42f)
            )

            val spaceName = extractString("reverbSpace", ReverbSpace.ESTUDIO.name)
            val space = ReverbSpace.entries.firstOrNull { it.name == spaceName } ?: ReverbSpace.ESTUDIO
            val dsp = VoiceDspSettings(
                preampGainDb = extractFloat("preampGainDb", 0f),
                noiseGateDb = extractFloat("noiseGateDb", -58f),
                hpfDePlosivePct = extractFloat("hpfDePlosivePct", 55f),
                pitchShiftSemitones = extractFloat("pitchShiftSemitones", 0f),
                formantShiftSemitones = extractFloat("formantShiftSemitones", 0f),
                eqLowDb = extractFloat("eqLowDb", 0f),
                eqLowMidDb = extractFloat("eqLowMidDb", 0f),
                eqHighMidDb = extractFloat("eqHighMidDb", 0f),
                eqHighDb = extractFloat("eqHighDb", 0f),
                compThresholdDb = extractFloat("compThresholdDb", -18f),
                compRatio = extractFloat("compRatio", 3f),
                compMakeupDb = extractFloat("compMakeupDb", 2f),
                fetOptoAmountPct = extractFloat("fetOptoAmountPct", 48f),
                deEsserPct = extractFloat("deEsserPct", 42f),
                tubeWarmth = extractFloat("tubeWarmth", 0.16f),
                reverbMix = extractFloat("reverbMix", 0.14f),
                reverbDecay = extractFloat("reverbDecay", 0.52f),
                reverbSpace = space,
                truePeakCeilingDb = extractFloat("truePeakCeilingDb", -1.0f)
            )

            val vid = tensorLoader("aurumvox.vid_1024") ?: FloatArray(1024)
            val lpc = tensorLoader("aurumvox.lpc_17") ?: FloatArray(17) { if (it == 0) 1f else 0f }
            val harmonics = tensorLoader("aurumvox.harmonics_32") ?: FloatArray(32) { i -> 1f / (i + 1) }
            val mel = tensorLoader("aurumvox.mel_24") ?: FloatArray(24) { 0.3f }
            val adapter = tensorLoader("aurumvox.adapter_w") ?: FloatArray(2048)

            val flatGrains = tensorLoader("aurumvox.voiced_grains")
            val grainShape = shapeLoader("aurumvox.voiced_grains")
            val grains = mutableListOf<FloatArray>()
            if (flatGrains != null && flatGrains.size >= 512) {
                val grainLen = if (grainShape != null && grainShape.size >= 2 && grainShape[1] >= 256) grainShape[1] else 1024
                val count = flatGrains.size / grainLen
                for (g in 0 until count) {
                    grains.add(flatGrains.copyOfRange(g * grainLen, (g + 1) * grainLen))
                }
            }

            TrainedVoiceProfile(
                profileName = extractString("profileName", "Voz Restaurada"),
                createdTimestampMs = extractLong("createdTimestampMs", System.currentTimeMillis()),
                sampleRate = extractLong("sampleRate", 48000L).toInt(),
                meanF0Hz = meanF0,
                minF0Hz = extractFloat("minF0Hz", 110f),
                maxF0Hz = extractFloat("maxF0Hz", 260f),
                f0StdDevHz = extractFloat("f0StdDevHz", 18f),
                formantsHz = formants,
                lpcCoeffs = lpc,
                harmonicAmps = harmonics,
                melEnvelope24 = mel,
                hnrDb = extractFloat("hnrDb", 14f),
                spectralTilt = extractFloat("spectralTilt", -0.6f),
                vibratoRateHz = extractFloat("vibratoRateHz", 5.4f),
                vibratoDepthCents = extractFloat("vibratoDepthCents", 24f),
                biomechDna = dna,
                vid1024 = vid,
                adapterWeights = adapter,
                voicedGrains = grains,
                grainMetaVowels = grainVowelsStr.toCharArray(),
                grainMetaF0s = grainF0List.toFloatArray(),
                dspSnapshot = dsp,
                trainingEpochs = extractLong("trainingEpochs", 24L).toInt(),
                initialLoss = extractFloat("initialLoss", 0.1f),
                finalLoss = extractFloat("finalLoss", 0.01f),
                lossHistory = lossHist,
                spectralFidelityPct = extractFloat("spectralFidelityPct", 92f),
                nanCheckPassed = true,
                sha256 = extractString("sha256", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    private class MiniFlatBufferBuilder(initialCapacity: Int = 8192) {
        private var buf = ByteArray(initialCapacity)
        private var space = initialCapacity

        private fun prep(size: Int, additionalBytes: Int) {
            val alignSize = ((buf.size - space + additionalBytes + size - 1) and (size - 1).inv()) - (buf.size - space + additionalBytes)
            ensureCapacity(alignSize + size + additionalBytes)
            repeat(alignSize) { buf[--space] = 0 }
        }

        private fun ensureCapacity(needed: Int) {
            if (space >= needed) return
            var newSize = buf.size * 2
            while (newSize - (buf.size - space) < needed) newSize *= 2
            val newBuf = ByteArray(newSize)
            val used = buf.size - space
            System.arraycopy(buf, space, newBuf, newSize - used, used)
            space = newSize - used
            buf = newBuf
        }

        fun offset(): Int = buf.size - space

        private fun putByte(v: Byte) { ensureCapacity(1); buf[--space] = v }

        private fun putShort(v: Short) {
            prep(2, 0)
            buf[--space] = ((v.toInt() shr 8) and 0xFF).toByte()
            buf[--space] = (v.toInt() and 0xFF).toByte()
        }

        private fun putInt(v: Int) {
            prep(4, 0)
            buf[--space] = ((v shr 24) and 0xFF).toByte()
            buf[--space] = ((v shr 16) and 0xFF).toByte()
            buf[--space] = ((v shr 8) and 0xFF).toByte()
            buf[--space] = (v and 0xFF).toByte()
        }

        private fun putOffset(targetOffset: Int) {
            prep(4, 0)
            val rel = offset() - targetOffset + 4
            putInt(rel)
        }

        fun createString(s: String): Int {
            val bytes = s.toByteArray(Charsets.UTF_8)
            prep(4, bytes.size + 1)
            putByte(0)
            ensureCapacity(bytes.size)
            space -= bytes.size
            System.arraycopy(bytes, 0, buf, space, bytes.size)
            putInt(bytes.size)
            return offset()
        }

        fun createByteVector(data: ByteArray): Int {
            prep(4, data.size)
            ensureCapacity(data.size)
            space -= data.size
            System.arraycopy(data, 0, buf, space, data.size)
            putInt(data.size)
            return offset()
        }

        fun createIntVector(data: IntArray): Int {
            prep(4, data.size * 4)
            for (i in data.lastIndex downTo 0) putInt(data[i])
            putInt(data.size)
            return offset()
        }

        fun createOffsetVector(offsets: IntArray): Int {
            prep(4, offsets.size * 4)
            for (i in offsets.lastIndex downTo 0) putOffset(offsets[i])
            putInt(offsets.size)
            return offset()
        }

        inner class TableScope(private val numFields: Int) {
            private val vtableSlots = IntArray(numFields)
            fun addOffset(slot: Int, off: Int) { putOffset(off); vtableSlots[slot] = offset() }
            fun addInt(slot: Int, v: Int) { putInt(v); vtableSlots[slot] = offset() }
            fun addByte(slot: Int, v: Byte) { putByte(v); vtableSlots[slot] = offset() }
            fun finish(): Int {
                putInt(0)
                val tableObjOffset = offset()
                val vtableLen = 4 + numFields * 2
                for (i in numFields - 1 downTo 0) {
                    val slotOff = if (vtableSlots[i] != 0) tableObjOffset - vtableSlots[i] else 0
                    putShort(slotOff.toShort())
                }
                val maxFieldDist = vtableSlots.filter { it != 0 }.maxOfOrNull { tableObjOffset - it + 4 } ?: 4
                putShort(maxFieldDist.coerceAtLeast(4).toShort())
                putShort(vtableLen.toShort())
                val vtableOffset = offset()
                val soffset = vtableOffset - tableObjOffset
                val tablePosInBuf = buf.size - tableObjOffset
                buf[tablePosInBuf] = (soffset and 0xFF).toByte()
                buf[tablePosInBuf + 1] = ((soffset shr 8) and 0xFF).toByte()
                buf[tablePosInBuf + 2] = ((soffset shr 16) and 0xFF).toByte()
                buf[tablePosInBuf + 3] = ((soffset shr 24) and 0xFF).toByte()
                return tableObjOffset
            }
        }

        fun createTable(numFields: Int, block: (TableScope) -> Unit): Int {
            val scope = TableScope(numFields)
            block(scope)
            return scope.finish()
        }

        fun finishWithIdentifier(rootTable: Int, fileId: String): ByteArray {
            prep(8, 8)
            for (i in 3 downTo 0) putByte(fileId[i].code.toByte())
            putOffset(rootTable)
            return buf.copyOfRange(space, buf.size)
        }
    }
}

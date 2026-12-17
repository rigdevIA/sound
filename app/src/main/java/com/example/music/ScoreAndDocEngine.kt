package com.example.music

import com.example.audio.VoiceAgentSynthesizer
import com.example.model.MelodyNote
import com.example.model.NoteDuration
import com.example.model.StaffClef
import com.example.model.StaffNote
import com.example.model.StaffScore
import com.example.model.StaffVoice
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Motor 100% real (cero dependencias externas) para:
 * 1) Extracción de texto de documentos (.txt, .md, .docx, .pdf con /FlateDecode + BT..ET Tj/TJ)
 * 2) Importación real de partituras (.mid / .midi SMF, .musicxml / .xml, .mxl ZIP)
 * 3) Exportación real de partituras del Compositor de Pentagrama a MusicXML 3.1 estándar.
 */
object ScoreAndDocEngine {

    // =========================================================================
    // 1. EXTRACTOR REAL DE DOCUMENTOS (.TXT, .MD, .DOCX, .PDF)
    // =========================================================================

    fun extractDocumentText(fileName: String, bytes: ByteArray): Pair<String, String> {
        val lower = fileName.lowercase()
        val head = if (bytes.size >= 8) String(bytes, 0, min(64, bytes.size), StandardCharsets.ISO_8859_1) else ""
        return when {
            lower.endsWith(".docx") -> extractDocx(bytes) to "DOCX (word/document.xml)"
            lower.endsWith(".pdf") || head.startsWith("%PDF") -> extractPdf(bytes) to "PDF (FlateDecode + BT/ET)"
            lower.endsWith(".rtf") || head.startsWith("{\\rtf") -> extractRtf(bytes) to "RTF (Texto enriquecido)"
            lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xml") -> extractMarkup(bytes) to "HTML/XML"
            else -> {
                val raw = bytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF")
                cleanExtractedText(raw) to "Texto UTF-8"
            }
        }
    }

    private fun extractRtf(bytes: ByteArray): String {
        val raw = String(bytes, StandardCharsets.ISO_8859_1)
        val noGroups = raw
            .replace(Regex("\\{\\\\\\*\\\\[^{}]*\\}"), " ")
            .replace(Regex("\\\\par\\b|\\\\line\\b"), "\n")
            .replace(Regex("\\\\'([0-9a-fA-F]{2})")) { m ->
                val code = m.groupValues[1].toIntOrNull(16) ?: 32
                code.toChar().toString()
            }
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
        return cleanExtractedText(noGroups)
    }

    private fun extractMarkup(bytes: ByteArray): String {
        val raw = bytes.toString(StandardCharsets.UTF_8)
        val stripped = raw
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("</?(?:p|div|br|li|h[1-6]|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        return cleanExtractedText(unescapeXml(stripped))
    }

    private fun extractDocx(bytes: ByteArray): String {
        var xml: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (name.equals("word/document.xml", ignoreCase = true)) {
                    xml = readZipEntryBytes(zis).toString(StandardCharsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        val docXml = xml ?: throw IllegalArgumentException("DOCX inválido: no contiene word/document.xml")
        val sb = StringBuilder()
        val pRegex = Regex("<w:p[\\s>][\\s\\S]*?</w:p>")
        val tRegex = Regex("<w:t(?:\\s[^>]*)?>([\\s\\S]*?)</w:t>")
        for (pMatch in pRegex.findAll(docXml)) {
            val line = StringBuilder()
            for (tMatch in tRegex.findAll(pMatch.value)) {
                line.append(unescapeXml(tMatch.groupValues[1]))
            }
            val trimmed = line.toString().trim()
            if (trimmed.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append(trimmed)
            }
        }
        return cleanExtractedText(sb.toString())
    }

    private fun extractPdf(bytes: ByteArray): String {
        val latin = String(bytes, StandardCharsets.ISO_8859_1)
        val collected = StringBuilder()

        // 1) Buscar todos los flujos stream ... endstream
        var pos = 0
        while (pos < latin.length) {
            val sIdx = latin.indexOf("stream", pos)
            if (sIdx < 0) break
            // Verificar que no sea "endstream"
            if (sIdx >= 3 && latin.substring(sIdx - 3, sIdx) == "end") {
                pos = sIdx + 6
                continue
            }
            val headerStart = max(0, sIdx - 320)
            val dictHeader = latin.substring(headerStart, sIdx)
            var dataStart = sIdx + 6
            if (dataStart < latin.length && latin[dataStart] == '\r') dataStart++
            if (dataStart < latin.length && latin[dataStart] == '\n') dataStart++

            val eIdx = latin.indexOf("endstream", dataStart)
            if (eIdx < 0) break
            var dataEnd = eIdx
            if (dataEnd > dataStart && latin[dataEnd - 1] == '\n') dataEnd--
            if (dataEnd > dataStart && latin[dataEnd - 1] == '\r') dataEnd--

            val chunkBytes = bytes.copyOfRange(dataStart, max(dataStart, dataEnd))
            val isFlate = dictHeader.contains("/FlateDecode", ignoreCase = true)
            val decodedText = if (isFlate) {
                inflatePdfStream(chunkBytes)?.let { String(it, StandardCharsets.ISO_8859_1) } ?: ""
            } else {
                String(chunkBytes, StandardCharsets.ISO_8859_1)
            }
            if (decodedText.contains("BT") && (decodedText.contains("Tj") || decodedText.contains("TJ"))) {
                val extracted = extractPdfTextOperators(decodedText)
                if (extracted.isNotBlank()) {
                    if (collected.isNotEmpty()) collected.append("\n")
                    collected.append(extracted)
                }
            }
            pos = eIdx + 9
        }

        // 2) Fallback: si el PDF tiene operadores BT/ET sin comprimir fuera de streams normales
        if (collected.isEmpty() && latin.contains("BT") && (latin.contains("Tj") || latin.contains("TJ"))) {
            collected.append(extractPdfTextOperators(latin))
        }

        val cleaned = cleanExtractedText(collected.toString())
        if (cleaned.isBlank()) {
            throw IllegalArgumentException("El PDF no contiene capa de texto extraíble (posiblemente es un PDF escaneado como imagen).")
        }
        return cleaned
    }

    private fun inflatePdfStream(input: ByteArray): ByteArray? {
        if (input.isEmpty()) return null
        for (nowrap in listOf(false, true)) {
            val inflater = Inflater(nowrap)
            try {
                inflater.setInput(input)
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var guard = 0
                while (!inflater.finished() && guard < 2048) {
                    val count = inflater.inflate(buf)
                    if (count <= 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        baos.write(buf, 0, count)
                    }
                    guard++
                }
                val out = baos.toByteArray()
                if (out.isNotEmpty()) return out
            } catch (_: Exception) {
                // Reintentar con nowrap = true
            } finally {
                inflater.end()
            }
        }
        return null
    }

    private fun extractPdfTextOperators(content: String): String {
        val sb = StringBuilder()
        val btRegex = Regex("BT([\\s\\S]*?)ET")
        for (bt in btRegex.findAll(content)) {
            val block = bt.groupValues[1]
            // Soportar tanto (texto) Tj como [(te) -15 (xto)] TJ
            var i = 0
            while (i < block.length) {
                when (block[i]) {
                    '(' -> {
                        val (str, nextIdx) = readPdfParenString(block, i)
                        sb.append(str)
                        i = nextIdx
                    }
                    '[' -> {
                        val endBracket = block.indexOf(']', i + 1)
                        if (endBracket > i) {
                            var j = i + 1
                            while (j < endBracket) {
                                if (block[j] == '(') {
                                    val (str, nextJ) = readPdfParenString(block, j)
                                    sb.append(str)
                                    j = nextJ
                                } else if (block[j] == '-' && j + 1 < endBracket && block[j + 1].isDigit()) {
                                    // Kerning negativo grande equivale a espacio entre palabras en PDF
                                    var k = j + 1
                                    while (k < endBracket && (block[k].isDigit() || block[k] == '.')) k++
                                    val kern = block.substring(j + 1, k).toFloatOrNull() ?: 0f
                                    if (kern > 140f) sb.append(' ')
                                    j = k
                                } else {
                                    j++
                                }
                            }
                            i = endBracket + 1
                        } else {
                            i++
                        }
                    }
                    'T' -> {
                        if (i + 1 < block.length && (block[i + 1] == 'd' || block[i + 1] == 'D' || block[i + 1] == '*')) {
                            if (sb.isNotEmpty() && sb.last() != ' ' && sb.last() != '\n') sb.append(' ')
                        }
                        i++
                    }
                    else -> i++
                }
            }
            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
        }
        return sb.toString()
    }

    private fun readPdfParenString(src: String, startParen: Int): Pair<String, Int> {
        val out = StringBuilder()
        var i = startParen + 1
        var depth = 1
        while (i < src.length && depth > 0) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length) {
                val n = src[i + 1]
                when (n) {
                    'n' -> { out.append('\n'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    't' -> { out.append(' '); i += 2 }
                    'b', 'f' -> { i += 2 }
                    '(', ')', '\\' -> { out.append(n); i += 2 }
                    in '0'..'7' -> {
                        var oct = ""
                        var k = i + 1
                        while (k < src.length && oct.length < 3 && src[k] in '0'..'7') {
                            oct += src[k]; k++
                        }
                        val code = oct.toIntOrNull(8) ?: 32
                        if (code in 32..255) out.append(code.toChar())
                        i = k
                    }
                    else -> { out.append(n); i += 2 }
                }
            } else if (c == '(') {
                depth++; out.append(c); i++
            } else if (c == ')') {
                depth--
                if (depth > 0) out.append(c)
                i++
            } else {
                if (c.code in 32..255 || c == '\n') out.append(c)
                i++
            }
        }
        return out.toString() to i
    }

    private fun cleanExtractedText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    // =========================================================================
    // 2. IMPORTADOR REAL DE PARTITURAS (.MID / .MIDI, .MUSICXML / .XML, .MXL)
    // =========================================================================

    fun parseScoreBytes(fileName: String, bytes: ByteArray): Pair<StaffScore, List<MelodyNote>> {
        val lower = fileName.lowercase()
        val score = when {
            lower.endsWith(".mid") || lower.endsWith(".midi") ||
                (bytes.size >= 4 && bytes[0] == 'M'.code.toByte() && bytes[1] == 'T'.code.toByte() && bytes[2] == 'h'.code.toByte() && bytes[3] == 'd'.code.toByte()) ->
                parseMidiFile(fileName, bytes)
            lower.endsWith(".mxl") -> parseMxlZip(fileName, bytes)
            else -> parseMusicXml(fileName, bytes.toString(StandardCharsets.UTF_8))
        }
        val leadVoice = score.voices.firstOrNull()
        val melodyNotes = if (leadVoice != null) {
            VoiceAgentSynthesizer.staffVoiceToMelodyNotes(leadVoice).first.filter { it.psGain > 0.05f }
        } else emptyList()
        return score to melodyNotes
    }

    private fun parseMxlZip(fileName: String, bytes: ByteArray): StaffScore {
        var xmlContent: String? = null
        var fallbackXml: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !name.startsWith("META-INF", ignoreCase = true) &&
                    (name.endsWith(".xml", true) || name.endsWith(".musicxml", true))
                ) {
                    val content = readZipEntryBytes(zis).toString(StandardCharsets.UTF_8)
                    if (content.contains("<score-partwise") || content.contains("<part")) {
                        xmlContent = content
                        break
                    } else if (fallbackXml == null) {
                        fallbackXml = content
                    }
                }
                entry = zis.nextEntry
            }
        }
        val finalXml = xmlContent ?: fallbackXml
            ?: throw IllegalArgumentException("Archivo MXL sin partitura MusicXML interna.")
        return parseMusicXml(fileName, finalXml)
    }

    fun parseMusicXml(fileName: String, xml: String): StaffScore {
        val title = Regex("<work-title>([\\s\\S]*?)</work-title>").find(xml)?.groupValues?.get(1)?.let(::unescapeXml)?.trim()
            ?: Regex("<movement-title>([\\s\\S]*?)</movement-title>").find(xml)?.groupValues?.get(1)?.let(::unescapeXml)?.trim()
            ?: fileName.substringBeforeLast('.')

        // Nombres de partes desde <part-list>
        val partNames = mutableMapOf<String, String>()
        val scorePartRegex = Regex("<score-part\\s+id=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</score-part>")
        for (sp in scorePartRegex.findAll(xml)) {
            val id = sp.groupValues[1]
            val pName = Regex("<part-name[^>]*>([\\s\\S]*?)</part-name>").find(sp.groupValues[2])?.groupValues?.get(1)?.let(::unescapeXml)?.trim()
            if (!pName.isNullOrBlank()) partNames[id] = pName
        }

        var globalBpm = 90
        Regex("tempo=\"([0-9]+(?:\\.[0-9]+)?)\"").find(xml)?.groupValues?.get(1)?.toFloatOrNull()?.let {
            globalBpm = it.roundToInt().coerceIn(40, 210)
        }
        Regex("<per-minute>([0-9]+)</per-minute>").find(xml)?.groupValues?.get(1)?.toIntOrNull()?.let {
            globalBpm = it.coerceIn(40, 210)
        }

        var timeNum = 4
        var timeDen = 4
        Regex("<time[^>]*>[\\s\\S]*?<beats>([0-9]+)</beats>[\\s\\S]*?<beat-type>([0-9]+)</beat-type>").find(xml)?.let { m ->
            timeNum = m.groupValues[1].toIntOrNull()?.coerceIn(2, 12) ?: 4
            timeDen = m.groupValues[2].toIntOrNull()?.coerceIn(2, 16) ?: 4
        }
        val keyFifths = Regex("<key[^>]*>[\\s\\S]*?<fifths>(-?[0-9]+)</fifths>").find(xml)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(-7, 7) ?: 0

        val voices = mutableListOf<StaffVoice>()
        val partRegex = Regex("<part\\s+id=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</part>")
        var noteIdCounter = 1L
        var voiceIdx = 1

        for (pMatch in partRegex.findAll(xml)) {
            val partId = pMatch.groupValues[1]
            val body = pMatch.groupValues[2]
            var divisions = 1f
            var clef = StaffClef.SOL
            val staffNotes = mutableListOf<StaffNote>()

            // Recorrer medidas para mantener divisions actualizado
            val measureRegex = Regex("<measure[^>]*>([\\s\\S]*?)</measure>")
            for (meas in measureRegex.findAll(body)) {
                val mBody = meas.groupValues[1]
                Regex("<divisions>([0-9]+)</divisions>").find(mBody)?.groupValues?.get(1)?.toFloatOrNull()?.let {
                    if (it > 0f) divisions = it
                }
                Regex("<clef[^>]*>[\\s\\S]*?<sign>([A-Z])</sign>").find(mBody)?.groupValues?.get(1)?.let { sign ->
                    clef = if (sign == "F") StaffClef.FA else StaffClef.SOL
                }

                val noteRegex = Regex("<note[^>]*>([\\s\\S]*?)</note>")
                for (nMatch in noteRegex.findAll(mBody)) {
                    val nb = nMatch.groupValues[1]
                    if (nb.contains("<chord")) continue // Evitar superposición simultánea dentro de la misma voz monofónica
                    val isRest = nb.contains("<rest")
                    val durRaw = Regex("<duration>([0-9]+)</duration>").find(nb)?.groupValues?.get(1)?.toFloatOrNull() ?: divisions
                    val beats = (durRaw / max(1f, divisions)).coerceIn(0.25f, 6.0f)
                    val (durEnum, isDotted) = beatsToNoteDuration(beats)
                    val hasTie = nb.contains("<tie type=\"start\"")
                    val lyric = Regex("<lyric[^>]*>[\\s\\S]*?<text[^>]*>([\\s\\S]*?)</text>").find(nb)?.groupValues?.get(1)?.let(::unescapeXml)?.trim() ?: "ah"

                    if (isRest) {
                        staffNotes.add(
                            StaffNote(
                                id = noteIdCounter++,
                                step = 'B',
                                alter = 0,
                                octave = 4,
                                duration = durEnum,
                                dotted = isDotted,
                                isRest = true,
                                lyric = ""
                            )
                        )
                    } else {
                        val step = Regex("<step>([A-G])</step>").find(nb)?.groupValues?.get(1)?.firstOrNull() ?: 'C'
                        val alter = Regex("<alter>(-?[0-9]+)</alter>").find(nb)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(-1, 1) ?: 0
                        val octave = Regex("<octave>([0-9])</octave>").find(nb)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(2, 6) ?: 4
                        staffNotes.add(
                            StaffNote(
                                id = noteIdCounter++,
                                step = step,
                                alter = alter,
                                octave = octave,
                                duration = durEnum,
                                dotted = isDotted,
                                isRest = false,
                                tieNext = hasTie,
                                lyric = lyric
                            )
                        )
                    }
                    if (staffNotes.size >= 160) break
                }
                if (staffNotes.size >= 160) break
            }

            if (staffNotes.isNotEmpty()) {
                voices.add(
                    StaffVoice(
                        id = voiceIdx,
                        name = partNames[partId] ?: "Voz $voiceIdx",
                        clef = clef,
                        notes = staffNotes
                    )
                )
                voiceIdx++
            }
        }

        if (voices.isEmpty()) {
            throw IllegalArgumentException("MusicXML válido pero sin notas musicales detectadas.")
        }
        return StaffScore(
            title = title,
            timeNum = timeNum,
            timeDen = timeDen,
            bpm = globalBpm,
            keySignatureFifths = keyFifths,
            voices = voices
        )
    }

    private fun parseMidiFile(fileName: String, bytes: ByteArray): StaffScore {
        if (bytes.size < 14 || String(bytes, 0, 4, StandardCharsets.US_ASCII) != "MThd") {
            throw IllegalArgumentException("Archivo MIDI inválido: falta cabecera MThd.")
        }
        fun u16(o: Int): Int = ((bytes[o].toInt() and 0xFF) shl 8) or (bytes[o + 1].toInt() and 0xFF)
        fun u32(o: Int): Int = ((bytes[o].toInt() and 0xFF) shl 24) or
            ((bytes[o + 1].toInt() and 0xFF) shl 16) or
            ((bytes[o + 2].toInt() and 0xFF) shl 8) or
            (bytes[o + 3].toInt() and 0xFF)

        val headerLen = u32(4)
        val numTracks = u16(10)
        val division = u16(12).coerceAtLeast(1)
        val tpq = if ((division and 0x8000) == 0) division.toFloat() else 480f

        var pos = 8 + headerLen
        var bpm = 96
        var timeNum = 4
        var timeDen = 4
        val voices = mutableListOf<StaffVoice>()
        var noteIdCounter = 1L
        var voiceIdx = 1

        data class RawMidiNote(val midi: Int, val startTick: Long, val endTick: Long, val lyric: String)

        for (t in 0 until numTracks) {
            if (pos + 8 > bytes.size) break
            val chunkId = String(bytes, pos, 4, StandardCharsets.US_ASCII)
            val chunkLen = u32(pos + 4)
            pos += 8
            val trackEnd = min(bytes.size, pos + chunkLen)
            if (chunkId != "MTrk") {
                pos = trackEnd
                continue
            }

            var p = pos
            var absTick = 0L
            var runningStatus = 0
            var trackName = "Voz $voiceIdx"
            val activeNotes = mutableMapOf<Int, Pair<Long, String>>()
            val lyricsQueue = ArrayDeque<String>()
            val finishedNotes = mutableListOf<RawMidiNote>()

            fun readVlq(): Int {
                var v = 0
                var count = 0
                while (p < trackEnd && count < 4) {
                    val b = bytes[p++].toInt() and 0xFF
                    v = (v shl 7) or (b and 0x7F)
                    if ((b and 0x80) == 0) break
                    count++
                }
                return v
            }

            while (p < trackEnd) {
                val delta = readVlq()
                absTick += delta
                if (p >= trackEnd) break
                val peek = bytes[p].toInt() and 0xFF
                val status: Int
                if (peek >= 0x80) {
                    status = peek
                    p++
                    if (status < 0xF0) runningStatus = status
                } else {
                    status = runningStatus
                }

                when {
                    status == 0xFF -> { // Meta Event
                        if (p >= trackEnd) break
                        val metaType = bytes[p++].toInt() and 0xFF
                        val len = readVlq()
                        val dataEnd = min(trackEnd, p + len)
                        when (metaType) {
                            0x03 -> { // Track Name
                                val nm = String(bytes, p, dataEnd - p, StandardCharsets.UTF_8).trim()
                                if (nm.isNotEmpty()) trackName = nm
                            }
                            0x05 -> { // Lyric
                                val ly = String(bytes, p, dataEnd - p, StandardCharsets.UTF_8).trim()
                                if (ly.isNotEmpty()) lyricsQueue.addLast(ly)
                            }
                            0x51 -> { // Tempo
                                if (dataEnd - p >= 3) {
                                    val usPerBeat = ((bytes[p].toInt() and 0xFF) shl 16) or
                                        ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                                        (bytes[p + 2].toInt() and 0xFF)
                                    if (usPerBeat > 0) bpm = (60_000_000.0 / usPerBeat).roundToInt().coerceIn(40, 210)
                                }
                            }
                            0x58 -> { // Time Signature
                                if (dataEnd - p >= 2) {
                                    timeNum = (bytes[p].toInt() and 0xFF).coerceIn(2, 12)
                                    val pow2 = (bytes[p + 1].toInt() and 0xFF).coerceIn(1, 4)
                                    timeDen = 1 shl pow2
                                }
                            }
                        }
                        p = dataEnd
                    }
                    status == 0xF0 || status == 0xF7 -> {
                        val len = readVlq()
                        p = min(trackEnd, p + len)
                    }
                    (status and 0xF0) == 0x90 -> { // Note On
                        if (p + 1 >= trackEnd) break
                        val key = bytes[p++].toInt() and 0x7F
                        val vel = bytes[p++].toInt() and 0x7F
                        val ch = status and 0x0F
                        if (ch == 9) continue // Ignorar percusión GM canal 10
                        if (vel > 0) {
                            val ly = if (lyricsQueue.isNotEmpty()) lyricsQueue.removeFirst() else "ah"
                            activeNotes[key] = absTick to ly
                        } else {
                            activeNotes.remove(key)?.let { (st, ly) ->
                                if (absTick > st) finishedNotes.add(RawMidiNote(key, st, absTick, ly))
                            }
                        }
                    }
                    (status and 0xF0) == 0x80 -> { // Note Off
                        if (p + 1 >= trackEnd) break
                        val key = bytes[p++].toInt() and 0x7F
                        p++ // velocity
                        activeNotes.remove(key)?.let { (st, ly) ->
                            if (absTick > st) finishedNotes.add(RawMidiNote(key, st, absTick, ly))
                        }
                    }
                    (status and 0xF0) in listOf(0xA0, 0xB0, 0xE0) -> p = min(trackEnd, p + 2)
                    (status and 0xF0) in listOf(0xC0, 0xD0) -> p = min(trackEnd, p + 1)
                    else -> p++
                }
            }

            if (finishedNotes.isNotEmpty()) {
                finishedNotes.sortBy { it.startTick }
                val medianMidi = finishedNotes[finishedNotes.size / 2].midi
                val clef = if (medianMidi < 57) StaffClef.FA else StaffClef.SOL
                val staffNotes = mutableListOf<StaffNote>()
                var lastEnd = finishedNotes.first().startTick

                for (rn in finishedNotes.take(140)) {
                    val gapBeats = (rn.startTick - lastEnd) / tpq
                    if (gapBeats >= 0.45f) {
                        val (rDur, rDot) = beatsToNoteDuration(gapBeats.coerceAtMost(4f))
                        staffNotes.add(StaffNote(noteIdCounter++, 'B', 0, 4, rDur, rDot, isRest = true, lyric = ""))
                    }
                    val beats = ((rn.endTick - rn.startTick) / tpq).coerceIn(0.25f, 4.0f)
                    val (durEnum, dotted) = beatsToNoteDuration(beats)
                    val (step, alter, oct) = midiToStepAlterOctave(rn.midi)
                    staffNotes.add(
                        StaffNote(
                            id = noteIdCounter++,
                            step = step,
                            alter = alter,
                            octave = oct,
                            duration = durEnum,
                            dotted = dotted,
                            isRest = false,
                            lyric = rn.lyric
                        )
                    )
                    lastEnd = max(lastEnd, rn.endTick)
                }

                voices.add(StaffVoice(id = voiceIdx++, name = trackName, clef = clef, notes = staffNotes))
                if (voices.size >= 6) break
            }
            pos = trackEnd
        }

        if (voices.isEmpty()) {
            throw IllegalArgumentException("El archivo MIDI no contiene pistas melódicas con notas.")
        }
        return StaffScore(
            title = fileName.substringBeforeLast('.'),
            timeNum = timeNum,
            timeDen = timeDen,
            bpm = bpm,
            voices = voices
        )
    }

    // =========================================================================
    // 3. EXPORTADOR REAL A MUSICXML 3.1 (.MUSICXML)
    // =========================================================================

    fun exportStaffScoreToMusicXml(score: StaffScore): String {
        val sb = StringBuilder()
        val divisions = 4 // 1 negra = 4 divisiones, semicorchea = 1 división
        val beatsPerMeasure = score.timeNum.toFloat() * (4f / score.timeDen.coerceAtLeast(1))

        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 3.1 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">""")
        sb.appendLine("""<score-partwise version="3.1">""")
        sb.appendLine("""  <work><work-title>${escapeXml(score.title)}</work-title></work>""")
        sb.appendLine("""  <identification><encoding><software>AurumVox Studio V50.3</software></encoding></identification>""")
        sb.appendLine("""  <part-list>""")
        for (v in score.voices) {
            sb.appendLine("""    <score-part id="P${v.id}"><part-name>${escapeXml(v.name)}</part-name></score-part>""")
        }
        sb.appendLine("""  </part-list>""")

        for (v in score.voices) {
            sb.appendLine("""  <part id="P${v.id}">""")
            var measureNum = 1
            var beatAcc = 0f
            var measureOpen = false

            fun openMeasure(first: Boolean) {
                sb.appendLine("""    <measure number="$measureNum">""")
                if (first) {
                    val sign = if (v.clef == StaffClef.FA) "F" else "G"
                    val line = if (v.clef == StaffClef.FA) 4 else 2
                    sb.appendLine("""      <attributes>""")
                    sb.appendLine("""        <divisions>$divisions</divisions>""")
                    sb.appendLine("""        <key><fifths>${score.keySignatureFifths}</fifths></key>""")
                    sb.appendLine("""        <time><beats>${score.timeNum}</beats><beat-type>${score.timeDen}</beat-type></time>""")
                    sb.appendLine("""        <clef><sign>$sign</sign><line>$line</line></clef>""")
                    sb.appendLine("""      </attributes>""")
                    sb.appendLine("""      <direction placement="above"><direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>${score.bpm}</per-minute></metronome></direction-type><sound tempo="${score.bpm}"/></direction>""")
                }
                measureOpen = true
            }

            openMeasure(first = true)
            for (n in v.notes) {
                val nBeats = n.effectiveBeats()
                if (beatAcc + nBeats > beatsPerMeasure + 0.05f && beatAcc > 0.01f) {
                    sb.appendLine("""    </measure>""")
                    measureNum++
                    beatAcc = 0f
                    openMeasure(first = false)
                }
                val durDiv = (nBeats * divisions).roundToInt().coerceAtLeast(1)
                sb.appendLine("""      <note>""")
                if (n.isRest) {
                    sb.appendLine("""        <rest/>""")
                } else {
                    sb.appendLine("""        <pitch><step>${n.step.uppercaseChar()}</step>${if (n.alter != 0) "<alter>${n.alter}</alter>" else ""}<octave>${n.octave}</octave></pitch>""")
                }
                sb.appendLine("""        <duration>$durDiv</duration>""")
                if (n.tieNext && !n.isRest) sb.appendLine("""        <tie type="start"/>""")
                sb.appendLine("""        <type>${n.duration.xmlType}</type>""")
                if (n.dotted) sb.appendLine("""        <dot/>""")
                if (!n.isRest && n.articulation != com.example.model.ScoreArticulation.NONE) {
                    val artTag = when (n.articulation) {
                        com.example.model.ScoreArticulation.STACCATO -> "<articulations><staccato/></articulations>"
                        com.example.model.ScoreArticulation.ACCENT -> "<articulations><accent/></articulations>"
                        com.example.model.ScoreArticulation.TENUTO -> "<articulations><tenuto/></articulations>"
                        com.example.model.ScoreArticulation.FERMATA -> "<fermata type=\"upright\"/>"
                        com.example.model.ScoreArticulation.NONE -> ""
                    }
                    if (artTag.isNotEmpty()) sb.appendLine("""        <notations>$artTag</notations>""")
                }
                if (!n.isRest && n.lyric.isNotBlank()) {
                    sb.appendLine("""        <lyric number="1"><syllabic>single</syllabic><text>${escapeXml(n.lyric)}</text></lyric>""")
                }
                sb.appendLine("""      </note>""")
                beatAcc += nBeats
            }
            if (measureOpen) {
                sb.appendLine("""    </measure>""")
            }
            sb.appendLine("""  </part>""")
        }
        sb.appendLine("""</score-partwise>""")
        return sb.toString()
    }

    // =========================================================================
    // UTILIDADES
    // =========================================================================

    fun midiToStepAlterOctave(midi: Int): Triple<Char, Int, Int> {
        val oct = (midi / 12) - 1
        return when (midi.mod(12)) {
            0 -> Triple('C', 0, oct)
            1 -> Triple('C', 1, oct)
            2 -> Triple('D', 0, oct)
            3 -> Triple('D', 1, oct)
            4 -> Triple('E', 0, oct)
            5 -> Triple('F', 0, oct)
            6 -> Triple('F', 1, oct)
            7 -> Triple('G', 0, oct)
            8 -> Triple('G', 1, oct)
            9 -> Triple('A', 0, oct)
            10 -> Triple('A', 1, oct)
            else -> Triple('B', 0, oct)
        }
    }

    private fun beatsToNoteDuration(beats: Float): Pair<NoteDuration, Boolean> {
        val candidates = listOf(
            Triple(NoteDuration.REDONDA, false, 4.0f),
            Triple(NoteDuration.BLANCA, true, 3.0f),
            Triple(NoteDuration.BLANCA, false, 2.0f),
            Triple(NoteDuration.NEGRA, true, 1.5f),
            Triple(NoteDuration.NEGRA, false, 1.0f),
            Triple(NoteDuration.CORCHEA, true, 0.75f),
            Triple(NoteDuration.CORCHEA, false, 0.5f),
            Triple(NoteDuration.SEMICORCHEA, false, 0.25f)
        )
        val best = candidates.minBy { abs(it.third - beats) }
        return best.first to best.second
    }

    private fun readZipEntryBytes(zis: ZipInputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var r = zis.read(buf)
        while (r > 0) {
            baos.write(buf, 0, r)
            r = zis.read(buf)
        }
        return baos.toByteArray()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace(Regex("&#([0-9]+);")) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..65535) code.toChar().toString() else ""
        }
}

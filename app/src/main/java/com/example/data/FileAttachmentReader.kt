package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.model.AttachedFile
import com.example.model.ImageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class FileAttachmentReader(private val context: Context) {

    sealed interface PickedItem {
        data class Photo(val attachment: ImageAttachment) : PickedItem
        data class Document(val file: AttachedFile) : PickedItem
        data class ZipBundle(val files: List<AttachedFile>, val omitted: Int) : PickedItem
        data class Failure(val message: String) : PickedItem
    }

    suspend fun readUri(uri: Uri): PickedItem = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.lowercase().orEmpty()
        val name = queryFileName(uri) ?: "file"
        val size = queryFileSize(uri)

        if (mime.startsWith("image/") || IMAGE_EXT_RE.containsMatchIn(name)) {
            return@withContext readPhoto(uri, name, mime, size)
        }

        if (name.endsWith(".zip", ignoreCase = true) ||
            mime == "application/zip" ||
            mime == "application/x-zip-compressed"
        ) {
            return@withContext readZip(uri, size)
        }

        if (size > MAX_DOC_BYTES) {
            return@withContext PickedItem.Failure("$name could not be read: it is larger than 8 MB.")
        }

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext PickedItem.Failure("$name could not be opened.")

        if (bytes.size > MAX_DOC_BYTES) {
            return@withContext PickedItem.Failure("$name could not be read: it is larger than 8 MB.")
        }

        if (mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)) {
            return@withContext readPdf(name, bytes)
        }

        if (mime.startsWith("text/") || TEXT_NAME_RE.containsMatchIn(name)) {
            val full = bytes.toString(StandardCharsets.UTF_8).replace("\u0000", "").trim()
            if (full.isEmpty()) {
                return@withContext PickedItem.Failure("$name could not be read: it appears to be empty.")
            }
            val truncated = full.length > MAX_TEXT_CHARS
            return@withContext PickedItem.Document(
                AttachedFile(
                    name = name,
                    text = full.take(MAX_TEXT_CHARS),
                    truncated = truncated
                )
            )
        }

        PickedItem.Failure(
            "$name could not be read: that file type is not supported — use a photo, PDF, text file, or zip."
        )
    }

    private fun readPhoto(uri: Uri, name: String, mime: String, size: Long): PickedItem {
        if (size > MAX_IMAGE_BYTES) {
            return PickedItem.Failure("That photo is larger than 15 MB. Choose a smaller one.")
        }
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return PickedItem.Failure("Could not read that image.")
        if (bytes.size > MAX_IMAGE_BYTES) {
            return PickedItem.Failure("That photo is larger than 15 MB. Choose a smaller one.")
        }
        if (mime.isNotBlank() && !ALLOWED_IMAGE_MIME_RE.containsMatchIn(mime) && !IMAGE_EXT_RE.containsMatchIn(name)) {
            return PickedItem.Failure("Use a JPEG, PNG, WebP or GIF photo.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return PickedItem.Failure("Use a JPEG, PNG, WebP or GIF photo.")
        }
        if (bounds.outWidth > 8000 || bounds.outHeight > 8000) {
            return PickedItem.Failure("That photo is too large. Choose one under 8000 pixels per side.")
        }

        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 2048) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return PickedItem.Failure("Could not read that image.")

        val scale = min(1f, 1024f / max(decoded.width, decoded.height).toFloat())
        val width = max(1, (decoded.width * scale).roundToInt())
        val height = max(1, (decoded.height * scale).roundToInt())
        val scaled = if (decoded.width != width || decoded.height != height) {
            Bitmap.createScaledBitmap(decoded, width, height, true)
        } else {
            decoded
        }

        // White backing so transparent PNGs do not turn black when encoded as JPEG.
        val flattened = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)

        val out = ByteArrayOutputStream()
        flattened.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        flattened.recycle()

        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return PickedItem.Photo(
            ImageAttachment(
                name = name,
                dataUrl = "data:image/jpeg;base64,$b64"
            )
        )
    }

    private fun readZip(uri: Uri, size: Long): PickedItem {
        if (size > MAX_ZIP_BYTES) {
            return PickedItem.Failure("That zip is too large.")
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return PickedItem.Failure("That zip could not be opened.")
        if (bytes.size > MAX_ZIP_BYTES) {
            return PickedItem.Failure("That zip is too large.")
        }

        data class ZipCandidate(val name: String, val text: String)

        val candidates = mutableListOf<ZipCandidate>()
        var omitted = 0
        var totalDecoded = 0

        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val entryName = entry.name
                    val isTextName = TEXT_NAME_RE.containsMatchIn(entryName)
                    val wanted = !entry.isDirectory &&
                        entryName.isNotBlank() &&
                        !ZIP_SKIP_RE.containsMatchIn(entryName) &&
                        isTextName
                    if (!entry.isDirectory && isTextName && !wanted) {
                        omitted += 1
                    } else if (wanted) {
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(4096)
                        var entryBytes = 0
                        var overflow = false
                        while (true) {
                            val read = zis.read(chunk)
                            if (read <= 0) break
                            entryBytes += read
                            totalDecoded += read
                            if (entryBytes > 500_000 || totalDecoded > 4_000_000) {
                                overflow = true
                                break
                            }
                            buffer.write(chunk, 0, read)
                        }
                        if (!overflow) {
                            val decoded = buffer.toByteArray().toString(StandardCharsets.UTF_8)
                            if (!decoded.contains('\u0000')) {
                                val trimmed = decoded.trim()
                                if (trimmed.isNotEmpty()) {
                                    candidates.add(ZipCandidate(entryName, trimmed))
                                }
                            }
                        } else {
                            omitted += 1
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return PickedItem.Failure("That zip could not be opened.")
        }

        candidates.sortWith(compareBy<ZipCandidate>({ rankZipEntry(it.name) }, { it.name }))

        val files = mutableListOf<AttachedFile>()
        var budget = 14_000
        for (candidate in candidates) {
            if (files.size >= 24 || budget < 200) {
                omitted += 1
                continue
            }
            val cap = min(4000, budget)
            val part = candidate.text.take(cap)
            budget -= part.length
            files.add(
                AttachedFile(
                    name = candidate.name,
                    text = part,
                    truncated = candidate.text.length > cap
                )
            )
        }
        return PickedItem.ZipBundle(files = files, omitted = omitted)
    }

    private fun rankZipEntry(name: String): Int {
        val base = name.substringAfterLast('/')
        return when {
            base.equals("readme.md", ignoreCase = true) ||
                base.equals("package.json", ignoreCase = true) ||
                base.equals("index.html", ignoreCase = true) -> 0
            Regex("\\.(html|tsx|jsx|vue|svelte)$", RegexOption.IGNORE_CASE).containsMatchIn(base) -> 1
            Regex("\\.(ts|js|css|py|md|kt)$", RegexOption.IGNORE_CASE).containsMatchIn(base) -> 2
            else -> 3
        }
    }

    private fun readPdf(name: String, bytes: ByteArray): PickedItem {
        val latin = String(bytes, StandardCharsets.ISO_8859_1)
        if (!latin.startsWith("%PDF")) {
            return PickedItem.Failure("$name could not be read: it does not look like a valid PDF.")
        }
        if (Regex("/Encrypt\\b").containsMatchIn(latin)) {
            return PickedItem.Failure(
                "$name could not be read: it is password-protected, so its text cannot be read here."
            )
        }
        val text = cleanPdfText(extractPdfText(bytes, latin))
        if (text.length < 20 || !looksLikeText(text)) {
            return PickedItem.Failure(
                "$name could not be read: no readable text was found in it — it may be scanned pages (pictures of text) rather than a text PDF. Try pasting the text instead."
            )
        }
        return PickedItem.Document(
            AttachedFile(
                name = name,
                text = text.take(MAX_TEXT_CHARS),
                truncated = text.length > MAX_TEXT_CHARS
            )
        )
    }

    private fun looksLikeText(text: String): Boolean {
        val letters = text.count { it.isLetter() }
        val words = text.split(Regex("\\s+")).filter { word ->
            word.count { it.isLetter() } >= 2
        }
        return letters.toDouble() / max(1, text.length) > 0.45 && words.size >= 3
    }

    private fun cleanPdfText(raw: String): String {
        return raw
            .replace("\u0000", "")
            .replace("\uFB00", "ff")
            .replace("\uFB01", "fi")
            .replace("\uFB02", "fl")
            .replace("\uFB03", "ffi")
            .replace("\uFB04", "ffl")
            .replace("\u00AD", "")
            .replace(Regex("-\\n(?=[a-z])"), "")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" ([,.;:!?%)\\]])"), "$1")
            .replace(Regex("([(\\[]) "), "$1")
            .replace(Regex("\\n{3,}"), "\n\n")
            .lineSequence()
            .map { it.trim() }
            .joinToString("\n")
            .trim()
    }

    private fun extractPdfText(bytes: ByteArray, latin: String): String {
        val streams = mutableListOf<String>()
        var inflatedTotal = 0
        val marker = Regex("(?:^|\\r?\\n)stream\\r?\\n")
        var searchFrom = 0
        while (searchFrom < latin.length) {
            val match = marker.find(latin, searchFrom) ?: break
            val start = match.range.last + 1
            val end = latin.indexOf("endstream", start)
            if (end < 0) break
            searchFrom = end + "endstream".length
            val dictStart = latin.lastIndexOf("<<", match.range.first)
            val dict = if (dictStart >= 0) latin.substring(dictStart, match.range.first) else ""
            if (Regex("/Subtype\\s*/Image|/FontFile").containsMatchIn(dict)) continue

            var endTrim = end
            while (endTrim > start && (bytes[endTrim - 1] == 0x0A.toByte() || bytes[endTrim - 1] == 0x0D.toByte())) {
                endTrim -= 1
            }
            if (dict.contains("FlateDecode")) {
                val slice = bytes.copyOfRange(start, endTrim)
                val inflated = inflatePdfStream(slice)
                if (inflated != null) {
                    inflatedTotal += inflated.size
                    if (inflatedTotal > 4_000_000) break
                    streams.add(String(inflated, StandardCharsets.ISO_8859_1))
                }
            } else {
                streams.add(latin.substring(start, endTrim))
            }
        }
        val btStreams = streams.filter { Regex("\\bBT\\b").containsMatchIn(it) }
        return (if (btStreams.isNotEmpty()) btStreams else streams)
            .joinToString("\n") { textFromContentStream(it) }
    }

    private fun inflatePdfStream(data: ByteArray): ByteArray? {
        for (nowrap in listOf(false, true)) {
            val inflater = Inflater(nowrap)
            try {
                inflater.setInput(data)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput()) break
                        if (inflater.needsDictionary()) break
                    } else {
                        total += count
                        if (total > 2_000_000) return null
                        out.write(buf, 0, count)
                    }
                }
                if (out.size() > 0) return out.toByteArray()
            } catch (_: Exception) {
                // try alternate zlib wrapping
            } finally {
                inflater.end()
            }
        }
        return null
    }

    private fun textFromContentStream(stream: String): String {
        val out = StringBuilder()
        val operands = mutableListOf<Any>()
        var i = 0

        fun breakLine() {
            if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
        }

        while (i < stream.length) {
            val ch = stream[i]
            if (ch == '(') {
                val (value, next) = parsePdfLiteralString(stream, i)
                operands.add(value)
                i = next
                continue
            }
            if (ch == '<' && stream.getOrNull(i + 1) != '<') {
                val close = stream.indexOf('>', i)
                if (close < 0) break
                operands.add(parsePdfHexString(stream.substring(i + 1, close)))
                i = close + 1
                continue
            }
            if (ch == '[') {
                val (arr, next) = parsePdfArray(stream, i)
                operands.add(arr)
                i = next
                continue
            }
            if (ch == '%') {
                val nl = stream.indexOf('\n', i)
                i = if (nl < 0) stream.length else nl + 1
                continue
            }
            val wordMatch = PDF_WORD_RE.find(stream, i)
            if (wordMatch == null || wordMatch.range.first != i) {
                i += 1
                continue
            }
            val token = wordMatch.value
            i += token.length
            val num = token.toDoubleOrNull()
            if (num != null && PDF_NUM_RE.matches(token)) {
                operands.add(num)
                continue
            }
            when (token) {
                "Tj", "'", "\"" -> {
                    if (token != "Tj") breakLine()
                    val value = operands.lastOrNull() as? String
                    if (!value.isNullOrEmpty()) out.append(value)
                }
                "TJ" -> {
                    val value = operands.lastOrNull() as? List<*>
                    value?.forEach { part ->
                        when (part) {
                            is String -> if (part.isNotEmpty()) out.append(part)
                            is Double -> if (part < -120.0) out.append(' ')
                        }
                    }
                }
                "Td", "TD" -> {
                    val y = operands.lastOrNull() as? Double
                    if (y != null && y != 0.0) breakLine()
                }
                "T*", "ET" -> breakLine()
            }
            operands.clear()
        }
        return out.toString()
    }

    private fun parsePdfLiteralString(stream: String, start: Int): Pair<String, Int> {
        var depth = 1
        var i = start + 1
        val sb = StringBuilder()
        while (i < stream.length && depth > 0) {
            val ch = stream[i]
            if (ch == '\\') {
                val next = stream.getOrNull(i + 1) ?: '\u0000'
                when (next) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'b', 'f' -> sb.append(' ')
                    '(', ')', '\\' -> sb.append(next)
                    in '0'..'7' -> {
                        val octal = Regex("^[0-7]{1,3}").find(stream.substring(i + 1))?.value.orEmpty()
                        if (octal.isNotEmpty()) {
                            sb.append(octal.toInt(8).toChar())
                            i += octal.length
                        }
                    }
                    '\n', '\r' -> {
                        if (next == '\r' && stream.getOrNull(i + 2) == '\n') i += 1
                    }
                    else -> sb.append(next)
                }
                i += 2
                continue
            }
            if (ch == '(') depth += 1
            if (ch == ')') {
                depth -= 1
                if (depth == 0) {
                    i += 1
                    break
                }
            }
            sb.append(ch)
            i += 1
        }
        return sb.toString() to i
    }

    private fun parsePdfHexString(hex: String): String {
        val clean = hex.replace(Regex("[^0-9A-Fa-f]"), "")
        val padded = if (clean.length % 2 == 1) "${clean}0" else clean
        val bytes = ByteArray(padded.length / 2)
        for (i in bytes.indices) {
            bytes[i] = padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val sb = StringBuilder()
            var i = 2
            while (i + 1 < bytes.size) {
                val code = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
                sb.append(code.toChar())
                i += 2
            }
            return sb.toString()
        }
        return String(bytes, StandardCharsets.ISO_8859_1)
    }

    private fun parsePdfArray(stream: String, start: Int): Pair<List<Any>, Int> {
        val value = mutableListOf<Any>()
        var i = start + 1
        while (i < stream.length && stream[i] != ']') {
            val ch = stream[i]
            if (ch == '(') {
                val (str, next) = parsePdfLiteralString(stream, i)
                value.add(str)
                i = next
                continue
            }
            if (ch == '<' && stream.getOrNull(i + 1) != '<') {
                val close = stream.indexOf('>', i)
                if (close < 0) break
                value.add(parsePdfHexString(stream.substring(i + 1, close)))
                i = close + 1
                continue
            }
            val wordMatch = PDF_WORD_RE.find(stream, i)
            if (wordMatch != null && wordMatch.range.first == i) {
                val token = wordMatch.value
                if (PDF_NUM_RE.matches(token)) {
                    token.toDoubleOrNull()?.let { value.add(it) }
                }
                i += token.length
                continue
            }
            i += 1
        }
        return value to min(i + 1, stream.length)
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun queryFileSize(uri: Uri): Long {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
            } else {
                -1L
            }
        } ?: -1L
    }

    companion object {
        private const val MAX_IMAGE_BYTES = 15_000_000L
        private const val MAX_DOC_BYTES = 8_000_000L
        private const val MAX_ZIP_BYTES = 12_000_000L
        private const val MAX_TEXT_CHARS = 14_000

        private val IMAGE_EXT_RE = Regex("\\.(jpe?g|png|webp|gif)$", RegexOption.IGNORE_CASE)
        private val ALLOWED_IMAGE_MIME_RE = Regex("^image/(jpeg|png|webp|gif)$", RegexOption.IGNORE_CASE)
        private val TEXT_NAME_RE = Regex(
            "\\.(txt|md|markdown|json|csv|tsv|log|xml|ya?ml|html?|css|jsx?|tsx?|vue|svelte|py|rb|go|rs|java|kt|kts|c|cpp|h|hpp|sh|sql|toml|svg)$",
            RegexOption.IGNORE_CASE
        )
        private val ZIP_SKIP_RE = Regex(
            "(^|/)(node_modules|\\.git|dist|build|coverage|__MACOSX|\\.next|vendor)(/|$)|(^|/)\\.env($|\\.)|(^|/)(credentials?|secrets?|private[-_]?key|id_rsa|id_ed25519)(\\.|$)|\\.(pem|key|p12|pfx)$|\\.(png|jpe?g|gif|webp|ico|pdf|zip|wasm|map|lock)$",
            RegexOption.IGNORE_CASE
        )
        private val PDF_WORD_RE = Regex("[^\\s()<>\\[\\]{}/%]+")
        private val PDF_NUM_RE = Regex("^-?\\d*\\.?\\d+$")
    }
}

package com.example.data.computer

import com.example.domain.model.BrowseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Live HTTP/HTTPS page reader with SSRF protections, manual redirect re-validation,
 * byte caps, and HTML-to-text extraction for safe agent browsing.
 */
class SafeWebBrowserService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) {
    suspend fun browse(rawUrl: String): BrowseResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var currentUrl = normalizeUrl(rawUrl)
        var hops = 0

        while (hops <= MAX_REDIRECTS) {
            validatePublicHttpUrl(currentUrl)
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "OpenCodeBot-AgentBrowser/1.0")
                .header("Accept", "text/html,application/xhtml+xml,text/plain,application/json;q=0.9,*/*;q=0.5")
                .get()
                .build()

            val redirectLocation: String?
            val responseResult: BrowseResult?
            client.newCall(request).execute().use { response ->
                val code = response.code
                if (code in 300..399) {
                    val loc = response.header("Location")
                        ?: throw IOException("Redirect (HTTP $code) missing Location header.")
                    redirectLocation = URI(currentUrl).resolve(loc).toString()
                    responseResult = null
                } else {
                    val body = response.body ?: throw IOException("Empty response body (HTTP $code).")
                    val rawBytes = readBoundedBytes(body.byteStream(), MAX_RESPONSE_BYTES)
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    val rawText = rawBytes.toString(Charsets.UTF_8)

                    val isHtml = "html" in contentType || rawText.trimStart().startsWith("<!doctype", ignoreCase = true) ||
                        rawText.trimStart().startsWith("<html", ignoreCase = true)
                    val title = if (isHtml) extractTitle(rawText) else currentUrl
                    val text = if (isHtml) {
                        htmlToReadableText(rawText)
                    } else {
                        rawText.take(MAX_EXTRACTED_CHARS)
                    }
                    val links = if (isHtml) extractLinks(rawText, currentUrl) else emptyList()
                    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

                    redirectLocation = null
                    responseResult = BrowseResult(
                        requestedUrl = rawUrl.trim(),
                        finalUrl = currentUrl,
                        statusCode = code,
                        title = title.ifBlank { currentUrl },
                        textContent = text,
                        links = links,
                        elapsedMs = elapsedMs
                    )
                }
            }

            if (responseResult != null) return@withContext responseResult
            hops++
            if (hops > MAX_REDIRECTS) {
                throw IOException("Too many redirects (limit $MAX_REDIRECTS).")
            }
            currentUrl = redirectLocation!!
        }
        throw IOException("Too many redirects (limit $MAX_REDIRECTS).")
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 256 * 1024
        private const val MAX_EXTRACTED_CHARS = 12_000
        private const val MAX_REDIRECTS = 4

        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) throw IllegalArgumentException("URL cannot be empty.")
            return if ("://" in trimmed) trimmed else "https://$trimmed"
        }

        fun validatePublicHttpUrl(url: String) {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase()
                ?: throw SecurityException("URL is missing a scheme.")
            if (scheme != "http" && scheme != "https") {
                throw SecurityException("Only http:// and https:// URLs are allowed.")
            }
            val host = uri.host?.lowercase()
                ?: throw SecurityException("URL is missing a valid host.")
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
                throw SecurityException("Browsing local/internal hosts is blocked.")
            }
            val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
                ?: throw IOException("Could not resolve host: $host")
            for (addr in addresses) {
                if (isBlockedAddress(addr)) {
                    throw SecurityException("Browsing private, loopback, or metadata IP addresses is blocked.")
                }
            }
        }

        internal fun isBlockedAddress(addr: InetAddress): Boolean {
            if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress ||
                addr.isAnyLocalAddress || addr.isMulticastAddress
            ) {
                return true
            }
            val bytes = addr.address
            if (bytes.size == 4) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                // Block CGNAT 100.64.0.0/10 and cloud metadata 169.254.0.0/16
                if (b0 == 100 && b1 in 64..127) return true
                if (b0 == 169 && b1 == 254) return true
                if (b0 == 0) return true
            } else if (bytes.size == 16) {
                val b0 = bytes[0].toInt() and 0xFF
                // Unique local IPv6 fc00::/7
                if (b0 == 0xFC || b0 == 0xFD) return true
            }
            return false
        }

        fun extractTitle(html: String): String {
            val len = html.length
            var pos = indexOfIgnoreCase(html, "<title", 0)
            while (pos >= 0) {
                val after = pos + 6
                if (after >= len || isTagDelimiter(html[after])) {
                    val openEnd = html.indexOf('>', after)
                    if (openEnd < 0) return ""
                    val closeStart = indexOfIgnoreCase(html, "</title", openEnd + 1)
                    if (closeStart < 0) return ""
                    val out = StringBuilder((closeStart - openEnd).coerceIn(0, 160))
                    appendStrippedText(html, openEnd + 1, closeStart, out, maxChars = 160)
                    return out.toString().trim().take(160)
                }
                pos = indexOfIgnoreCase(html, "<title", after)
            }
            return ""
        }

        /**
         * Single-pass O(N) HTML-to-readable-text extractor with zero regex backtracking,
         * inline entity decoding, whitespace collapsing, and early termination at [MAX_EXTRACTED_CHARS].
         */
        fun htmlToReadableText(html: String): String {
            val len = html.length
            if (len == 0) return ""
            val out = StringBuilder(minOf(len, MAX_EXTRACTED_CHARS + 64))

            var i = 0
            var pendingSpace = false
            var pendingNewlines = 0
            var hasContent = false

            fun emitSpace() {
                if (hasContent && pendingNewlines == 0) {
                    pendingSpace = true
                }
            }

            fun emitNewline() {
                if (hasContent && pendingNewlines < 2) {
                    pendingNewlines++
                    pendingSpace = false
                }
            }

            fun flushWhitespace() {
                if (pendingNewlines > 0) {
                    for (n in 0 until pendingNewlines) {
                        if (out.length >= MAX_EXTRACTED_CHARS) return
                        out.append('\n')
                    }
                    pendingNewlines = 0
                    pendingSpace = false
                } else if (pendingSpace) {
                    if (out.length < MAX_EXTRACTED_CHARS) out.append(' ')
                    pendingSpace = false
                }
            }

            fun emitChar(ch: Char) {
                if (ch <= ' ' || ch == '\u00A0') {
                    if (ch == '\n' || ch == '\r') emitSpace() else emitSpace()
                    return
                }
                flushWhitespace()
                if (out.length < MAX_EXTRACTED_CHARS) {
                    out.append(ch)
                    hasContent = true
                }
            }

            while (i < len && out.length < MAX_EXTRACTED_CHARS) {
                val ch = html[i]
                if (ch == '<') {
                    // HTML comment: <!-- ... -->
                    if (i + 3 < len && html[i + 1] == '!' && html[i + 2] == '-' && html[i + 3] == '-') {
                        val close = html.indexOf("-->", i + 4)
                        i = if (close >= 0) close + 3 else len
                        emitSpace()
                        continue
                    }
                    // Parse tag name
                    var p = i + 1
                    val isClosing = p < len && html[p] == '/'
                    if (isClosing) p++
                    if (p < len && (isAsciiLetter(html[p]) || html[p] == '!' || html[p] == '?')) {
                        val nameStart = p
                        while (p < len && isTagNameChar(html[p])) p++
                        val nameLen = p - nameStart

                        // Skip raw-content elements in strict O(N) without regex backtracking
                        if (!isClosing && isRawSkipTag(html, nameStart, nameLen)) {
                            val tagEnd = findTagEnd(html, p)
                            if (tagEnd < 0) break
                            val isSelfClosing = tagEnd > p && html[tagEnd - 1] == '/'
                            if (!isSelfClosing) {
                                val closeIdx = findClosingTag(html, nameStart, nameLen, tagEnd + 1)
                                i = if (closeIdx >= 0) {
                                    val closeEnd = findTagEnd(html, closeIdx + 2 + nameLen)
                                    if (closeEnd >= 0) closeEnd + 1 else len
                                } else {
                                    len
                                }
                            } else {
                                i = tagEnd + 1
                            }
                            emitSpace()
                            continue
                        }

                        val tagEnd = findTagEnd(html, p)
                        if (tagEnd < 0) break
                        if (isBlockTag(html, nameStart, nameLen)) {
                            emitNewline()
                        } else {
                            emitSpace()
                        }
                        i = tagEnd + 1
                        continue
                    }
                }

                if (ch == '&') {
                    val decoded = tryDecodeEntity(html, i)
                    if (decoded != null) {
                        val (entityChar, nextIdx) = decoded
                        emitChar(entityChar)
                        i = nextIdx
                        continue
                    }
                }

                if (ch <= ' ') {
                    emitSpace()
                    i++
                    while (i < len && html[i] <= ' ') i++
                    continue
                }

                // Bulk append contiguous plain text run directly without per-char closure calls
                val runStart = i
                i++
                while (i < len) {
                    val c = html[i]
                    if (c == '<' || c == '&' || c <= ' ') break
                    i++
                }
                flushWhitespace()
                val remaining = MAX_EXTRACTED_CHARS - out.length
                if (remaining > 0) {
                    val copyEnd = minOf(i, runStart + remaining)
                    out.append(html, runStart, copyEnd)
                    hasContent = true
                }
            }

            return out.toString().trim()
        }

        fun extractLinks(html: String, baseUrl: String, limit: Int = 18): List<Pair<String, String>> {
            if (limit <= 0 || html.isEmpty()) return emptyList()
            val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
            val seen = linkedSetOf<String>()
            val links = ArrayList<Pair<String, String>>(minOf(limit, 18))
            val len = html.length
            val labelBuf = StringBuilder(96)
            var i = 0

            while (i < len && links.size < limit) {
                val aStart = indexOfIgnoreCase(html, "<a", i)
                if (aStart < 0) break
                val afterA = aStart + 2
                if (afterA >= len || !isTagWhitespace(html[afterA])) {
                    i = afterA
                    continue
                }
                val openEnd = findTagEnd(html, afterA)
                if (openEnd < 0) break
                val href = extractAttributeValue(html, afterA, openEnd, "href")
                val closeStart = indexOfIgnoreCase(html, "</a>", openEnd + 1)
                if (closeStart < 0) break
                i = closeStart + 4

                if (href.isNullOrEmpty()) continue
                val rawHref = href.trim()
                if (rawHref.isEmpty() ||
                    rawHref.startsWith("javascript:", ignoreCase = true) ||
                    rawHref.startsWith("mailto:", ignoreCase = true) ||
                    rawHref.startsWith("data:", ignoreCase = true) ||
                    rawHref.startsWith("#")
                ) {
                    continue
                }
                val resolved = runCatching { baseUri.resolve(rawHref).toString() }.getOrNull() ?: continue
                if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) continue
                if (!seen.add(resolved)) continue

                labelBuf.setLength(0)
                appendStrippedText(html, openEnd + 1, closeStart, labelBuf, maxChars = 80)
                val label = labelBuf.toString().trim().take(80).ifBlank { resolved }
                links.add(label to resolved)
            }
            return links
        }

        private fun appendStrippedText(
            html: String,
            start: Int,
            end: Int,
            out: StringBuilder,
            maxChars: Int
        ) {
            var i = start
            var pendingSpace = false
            while (i < end && out.length < maxChars) {
                val ch = html[i]
                if (ch == '<') {
                    val tagEnd = findTagEnd(html, i + 1, end)
                    if (tagEnd < 0) break
                    i = tagEnd + 1
                    if (out.isNotEmpty()) pendingSpace = true
                    continue
                }
                if (ch <= ' ') {
                    if (out.isNotEmpty()) pendingSpace = true
                    i++
                    continue
                }
                if (ch == '&') {
                    val decoded = tryDecodeEntity(html, i, end)
                    if (decoded != null) {
                        val (entityChar, nextIdx) = decoded
                        if (entityChar <= ' ' || entityChar == '\u00A0') {
                            if (out.isNotEmpty()) pendingSpace = true
                        } else {
                            if (pendingSpace && out.length < maxChars) {
                                out.append(' ')
                                pendingSpace = false
                            }
                            if (out.length < maxChars) out.append(entityChar)
                        }
                        i = nextIdx
                        continue
                    }
                }
                if (pendingSpace && out.length < maxChars) {
                    out.append(' ')
                    pendingSpace = false
                }
                if (out.length < maxChars) out.append(ch)
                i++
            }
        }

        private fun extractAttributeValue(
            html: String,
            start: Int,
            end: Int,
            attrName: String
        ): String? {
            val attrLen = attrName.length
            var i = start
            while (i < end) {
                while (i < end && isTagWhitespace(html[i])) i++
                val nameStart = i
                while (i < end && html[i] != '=' && !isTagWhitespace(html[i]) && html[i] != '>') i++
                val nameLen = i - nameStart
                while (i < end && isTagWhitespace(html[i])) i++
                if (i < end && html[i] == '=') {
                    i++
                    while (i < end && isTagWhitespace(html[i])) i++
                    val valueStart: Int
                    val valueEnd: Int
                    if (i < end && (html[i] == '"' || html[i] == '\'')) {
                        val q = html[i++]
                        valueStart = i
                        val close = html.indexOf(q, i)
                        valueEnd = if (close in i until end) close else end
                        i = if (close in i until end) close + 1 else end
                    } else {
                        valueStart = i
                        while (i < end && !isTagWhitespace(html[i]) && html[i] != '>') i++
                        valueEnd = i
                    }
                    if (nameLen == attrLen && html.regionMatches(nameStart, attrName, 0, attrLen, ignoreCase = true)) {
                        return html.substring(valueStart, valueEnd)
                    }
                }
            }
            return null
        }

        private fun findTagEnd(html: String, start: Int, limit: Int = html.length): Int {
            var i = start
            var quote = '\u0000'
            while (i < limit) {
                val c = html[i]
                if (quote != '\u0000') {
                    if (c == quote) quote = '\u0000'
                } else {
                    if (c == '"' || c == '\'') quote = c
                    else if (c == '>') return i
                }
                i++
            }
            return -1
        }

        private fun findClosingTag(html: String, nameStart: Int, nameLen: Int, fromIndex: Int): Int {
            val len = html.length
            var pos = html.indexOf("</", fromIndex)
            while (pos >= 0) {
                val candidate = pos + 2
                if (candidate + nameLen <= len &&
                    html.regionMatches(candidate, html, nameStart, nameLen, ignoreCase = true)
                ) {
                    val after = candidate + nameLen
                    if (after >= len || isTagDelimiter(html[after])) {
                        return pos
                    }
                }
                pos = html.indexOf("</", pos + 2)
            }
            return -1
        }

        private fun indexOfIgnoreCase(text: String, needle: String, startIndex: Int): Int {
            val max = text.length - needle.length
            if (max < startIndex) return -1
            val firstLower = needle[0].lowercaseChar()
            val firstUpper = needle[0].uppercaseChar()
            var i = startIndex
            while (i <= max) {
                val c = text[i]
                if ((c == firstLower || c == firstUpper) &&
                    text.regionMatches(i, needle, 0, needle.length, ignoreCase = true)
                ) {
                    return i
                }
                i++
            }
            return -1
        }

        private fun isRawSkipTag(html: String, start: Int, len: Int): Boolean = when (len) {
            3 -> html.regionMatches(start, "svg", 0, 3, ignoreCase = true)
            4 -> html.regionMatches(start, "head", 0, 4, ignoreCase = true)
            5 -> html.regionMatches(start, "style", 0, 5, ignoreCase = true)
            6 -> html.regionMatches(start, "script", 0, 6, ignoreCase = true)
            8 -> html.regionMatches(start, "noscript", 0, 8, ignoreCase = true) ||
                html.regionMatches(start, "template", 0, 8, ignoreCase = true)
            else -> false
        }

        private fun isBlockTag(html: String, start: Int, len: Int): Boolean = when (len) {
            1 -> {
                val c = html[start].lowercaseChar()
                c == 'p'
            }
            2 -> html.regionMatches(start, "br", 0, 2, ignoreCase = true) ||
                html.regionMatches(start, "li", 0, 2, ignoreCase = true) ||
                html.regionMatches(start, "tr", 0, 2, ignoreCase = true) ||
                html.regionMatches(start, "ul", 0, 2, ignoreCase = true) ||
                html.regionMatches(start, "ol", 0, 2, ignoreCase = true) ||
                html.regionMatches(start, "hr", 0, 2, ignoreCase = true) ||
                (html[start].lowercaseChar() == 'h' && html[start + 1] in '1'..'6')
            3 -> html.regionMatches(start, "div", 0, 3, ignoreCase = true) ||
                html.regionMatches(start, "pre", 0, 3, ignoreCase = true)
            5 -> html.regionMatches(start, "table", 0, 5, ignoreCase = true)
            6 -> html.regionMatches(start, "header", 0, 6, ignoreCase = true) ||
                html.regionMatches(start, "footer", 0, 6, ignoreCase = true)
            7 -> html.regionMatches(start, "section", 0, 7, ignoreCase = true) ||
                html.regionMatches(start, "article", 0, 7, ignoreCase = true)
            10 -> html.regionMatches(start, "blockquote", 0, 10, ignoreCase = true)
            else -> false
        }

        private fun tryDecodeEntity(
            html: String,
            ampIndex: Int,
            limit: Int = html.length
        ): Pair<Char, Int>? {
            val maxSemi = minOf(limit, ampIndex + 10)
            var semi = ampIndex + 1
            while (semi < maxSemi && html[semi] != ';') {
                if (html[semi] <= ' ' || html[semi] == '&' || html[semi] == '<') return null
                semi++
            }
            if (semi >= maxSemi || html[semi] != ';') return null
            val eStart = ampIndex + 1
            val eLen = semi - eStart
            val next = semi + 1
            if (eLen == 0) return null

            if (html[eStart] == '#' && eLen >= 2) {
                val isHex = html[eStart + 1] == 'x' || html[eStart + 1] == 'X'
                val numStart = if (isHex) eStart + 2 else eStart + 1
                var code = 0
                for (k in numStart until semi) {
                    val c = html[k]
                    val digit = when {
                        c in '0'..'9' -> c - '0'
                        isHex && c in 'a'..'f' -> c - 'a' + 10
                        isHex && c in 'A'..'F' -> c - 'A' + 10
                        else -> return null
                    }
                    code = code * (if (isHex) 16 else 10) + digit
                    if (code > 0xFFFF) return null
                }
                return if (code in 1..0xFFFF) code.toChar() to next else null
            }

            val ch = when (eLen) {
                2 -> when {
                    html.regionMatches(eStart, "lt", 0, 2, ignoreCase = false) -> '<'
                    html.regionMatches(eStart, "gt", 0, 2, ignoreCase = false) -> '>'
                    else -> null
                }
                3 -> if (html.regionMatches(eStart, "amp", 0, 3, ignoreCase = false)) '&' else null
                4 -> when {
                    html.regionMatches(eStart, "quot", 0, 4, ignoreCase = false) -> '"'
                    html.regionMatches(eStart, "apos", 0, 4, ignoreCase = false) -> '\''
                    html.regionMatches(eStart, "nbsp", 0, 4, ignoreCase = false) -> ' '
                    else -> null
                }
                5 -> when {
                    html.regionMatches(eStart, "mdash", 0, 5, ignoreCase = false) -> '\u2014'
                    html.regionMatches(eStart, "ndash", 0, 5, ignoreCase = false) -> '\u2013'
                    else -> null
                }
                6 -> if (html.regionMatches(eStart, "hellip", 0, 6, ignoreCase = false)) '\u2026' else null
                else -> null
            }
            return ch?.let { it to next }
        }

        private fun isAsciiLetter(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')
        private fun isTagNameChar(c: Char): Boolean = isAsciiLetter(c) || (c in '0'..'9') || c == '-' || c == ':'
        private fun isTagWhitespace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\r'
        private fun isTagDelimiter(c: Char): Boolean = isTagWhitespace(c) || c == '>' || c == '/'
    }
}

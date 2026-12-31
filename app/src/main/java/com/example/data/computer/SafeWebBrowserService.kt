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

        private val SCRIPT_STYLE_REGEX = Regex("<(script|style|noscript|svg)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val COMMENT_REGEX = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        private val TITLE_REGEX = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val LINK_REGEX = Regex("<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val BLOCK_BREAK_REGEX = Regex("</?(p|div|br|li|h[1-6]|tr|section|article|header|footer)[^>]*>", RegexOption.IGNORE_CASE)
        private val TAG_REGEX = Regex("<[^>]+>")
        private val MULTISPACE_REGEX = Regex("[ \\t\\x0B\\f\\r]+")
        private val MULTINEWLINE_REGEX = Regex("\\n{3,}")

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
            val match = TITLE_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty()
            return decodeEntities(TAG_REGEX.replace(match, "")).trim().take(160)
        }

        fun htmlToReadableText(html: String): String {
            var s = SCRIPT_STYLE_REGEX.replace(html, " ")
            s = COMMENT_REGEX.replace(s, " ")
            s = BLOCK_BREAK_REGEX.replace(s, "\n")
            s = TAG_REGEX.replace(s, " ")
            s = decodeEntities(s)
            s = MULTISPACE_REGEX.replace(s, " ")
            s = s.lines().joinToString("\n") { it.trim() }
            s = MULTINEWLINE_REGEX.replace(s, "\n\n").trim()
            return s.take(MAX_EXTRACTED_CHARS)
        }

        fun extractLinks(html: String, baseUrl: String, limit: Int = 18): List<Pair<String, String>> {
            val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
            val seen = linkedSetOf<String>()
            val links = mutableListOf<Pair<String, String>>()
            for (match in LINK_REGEX.findAll(html)) {
                if (links.size >= limit) break
                val rawHref = match.groupValues[1].trim()
                if (rawHref.startsWith("javascript:", ignoreCase = true) ||
                    rawHref.startsWith("mailto:", ignoreCase = true) ||
                    rawHref.startsWith("data:", ignoreCase = true) ||
                    rawHref.startsWith("#")
                ) {
                    continue
                }
                val resolved = runCatching { baseUri.resolve(rawHref).toString() }.getOrNull() ?: continue
                if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) continue
                if (!seen.add(resolved)) continue
                val label = decodeEntities(TAG_REGEX.replace(match.groupValues[2], ""))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(80)
                    .ifBlank { resolved }
                links.add(label to resolved)
            }
            return links
        }

        private fun decodeEntities(input: String): String = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
    }
}

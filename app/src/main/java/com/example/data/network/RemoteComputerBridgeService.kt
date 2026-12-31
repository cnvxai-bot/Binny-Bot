package com.example.data.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.domain.model.RemoteComputerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RemoteHostHealth(
    val hostname: String,
    val osName: String,
    val agentSummary: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val latencyMs: Long
)

data class RemoteScreenFrame(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val latencyMs: Long,
    val capturedAt: Long = System.currentTimeMillis()
)

data class RemoteShellResult(
    val output: String,
    val exitCode: Int,
    val latencyMs: Long
)

class RemoteComputerBridgeService(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(
        hostUrl: String,
        allowInsecureLan: Boolean,
        bearerToken: String?
    ): RemoteHostHealth = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl(hostUrl, allowInsecureLan)
        val startNs = System.nanoTime()
        val req = requestBuilder("$base/health", bearerToken).get().build()
        baseClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Remote host returned HTTP ${resp.code}: ${resp.message}".trim())
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            parseHealthJson(body, elapsedMs)
        }
    }

    suspend fun fetchScreenFrame(
        hostUrl: String,
        allowInsecureLan: Boolean,
        bearerToken: String?
    ): RemoteScreenFrame = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl(hostUrl, allowInsecureLan)
        val startNs = System.nanoTime()
        val req = requestBuilder("$base/screen", bearerToken)
            .header("Accept", "image/png, image/jpeg, image/webp")
            .get()
            .build()
        baseClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Screen stream failed (HTTP ${resp.code})")
            }
            val bytes = resp.body?.bytes() ?: throw IOException("Empty screen frame")
            if (bytes.size > MAX_FRAME_BYTES) {
                throw IOException("Remote frame exceeds 8 MB safety limit")
            }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: throw IOException("Unsupported remote screen image format")
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            RemoteScreenFrame(
                bitmap = bitmap,
                width = bitmap.width,
                height = bitmap.height,
                latencyMs = elapsedMs
            )
        }
    }

    suspend fun sendPointerEvent(
        hostUrl: String,
        allowInsecureLan: Boolean,
        bearerToken: String?,
        action: String,
        normalizedX: Float,
        normalizedY: Float
    ) = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl(hostUrl, allowInsecureLan)
        val payload = JSONObject().apply {
            put("action", action)
            put("x", normalizedX.coerceIn(0f, 1f).toDouble())
            put("y", normalizedY.coerceIn(0f, 1f).toDouble())
        }
        val req = requestBuilder("$base/input/pointer", bearerToken)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        baseClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Pointer command rejected (HTTP ${resp.code})")
            }
        }
    }

    suspend fun sendKeyOrText(
        hostUrl: String,
        allowInsecureLan: Boolean,
        bearerToken: String?,
        key: String? = null,
        text: String? = null
    ) = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl(hostUrl, allowInsecureLan)
        val payload = JSONObject().apply {
            if (!key.isNullOrBlank()) put("key", key.trim())
            if (!text.isNullOrEmpty()) put("text", text)
        }
        val req = requestBuilder("$base/input/key", bearerToken)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        baseClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Key input rejected (HTTP ${resp.code})")
            }
        }
    }

    suspend fun runRemoteShell(
        hostUrl: String,
        allowInsecureLan: Boolean,
        bearerToken: String?,
        command: String
    ): RemoteShellResult = withContext(Dispatchers.IO) {
        val base = validatedBaseUrl(hostUrl, allowInsecureLan)
        val startNs = System.nanoTime()
        val payload = JSONObject().apply {
            put("command", command)
        }
        val req = requestBuilder("$base/shell", bearerToken)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        baseClient.newCall(req).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Remote command failed (HTTP ${resp.code})")
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            parseShellJson(bodyText, elapsedMs)
        }
    }

    private fun validatedBaseUrl(hostUrl: String, allowInsecureLan: Boolean): String {
        val check = RemoteComputerConfig.validateHostUrl(hostUrl, allowInsecureLan)
        if (!check.isValid) {
            throw SecurityException(check.message)
        }
        return check.normalizedUrl
    }

    private fun requestBuilder(url: String, bearerToken: String?): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenCodeBot-RemoteControl/1.0")
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }
        return builder
    }

    companion object {
        private const val MAX_FRAME_BYTES = 8 * 1024 * 1024

        internal fun parseHealthJson(rawJson: String, latencyMs: Long): RemoteHostHealth {
            val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: JSONObject()
            return RemoteHostHealth(
                hostname = obj.optString("hostname", "Workstation").ifBlank { "Workstation" },
                osName = obj.optString("os", "Desktop Bridge").ifBlank { "Desktop Bridge" },
                agentSummary = obj.optString("agents", "OpenCode • Claude Code • Shell").ifBlank { "Ready" },
                screenWidth = obj.optInt("width", 1920).coerceAtLeast(1),
                screenHeight = obj.optInt("height", 1080).coerceAtLeast(1),
                latencyMs = latencyMs
            )
        }

        internal fun parseShellJson(rawJson: String, latencyMs: Long): RemoteShellResult {
            val obj = runCatching { JSONObject(rawJson) }.getOrNull()
            return if (obj != null) {
                RemoteShellResult(
                    output = obj.optString("output", rawJson),
                    exitCode = obj.optInt("exitCode", 0),
                    latencyMs = latencyMs
                )
            } else {
                RemoteShellResult(output = rawJson, exitCode = 0, latencyMs = latencyMs)
            }
        }
    }
}

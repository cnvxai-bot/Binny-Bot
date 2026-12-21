package com.example.data.network

import com.example.data.ai.OpenAiCompatibleService
import com.example.domain.validation.EndpointValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class EndpointProbeResult(
    val isReachable: Boolean,
    val statusText: String,
    val latencyMs: Long,
    val discoveredModels: List<String> = emptyList()
)

class EndpointProbeService(
    private val baseClient: OkHttpClient = OkHttpClient()
) {
    suspend fun probeEndpoint(
        url: String,
        timeoutMs: Int,
        headerKey: String
    ): EndpointProbeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()

        val requestBuilder = Request.Builder()
            .url(url)
            .head()

        if (headerKey.isNotBlank()) {
            requestBuilder.header(headerKey, "binnylab-health-probe")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val code = response.code
                if (code == 405) {
                    val getReq = Request.Builder().url(url).get().build()
                    client.newCall(getReq).execute().use { getResp ->
                        val getElapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                        val ok = getResp.code in 200..399
                        EndpointProbeResult(
                            isReachable = ok,
                            statusText = "HTTP ${getResp.code} ${getResp.message}".trim(),
                            latencyMs = getElapsedMs
                        )
                    }
                } else {
                    val ok = code in 200..399
                    EndpointProbeResult(
                        isReachable = ok,
                        statusText = "HTTP $code ${response.message}".trim(),
                        latencyMs = elapsedMs
                    )
                }
            }
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            EndpointProbeResult(
                isReachable = false,
                statusText = e.localizedMessage ?: "Connection failed",
                latencyMs = elapsedMs
            )
        }
    }

    suspend fun probeOpenAiEndpoint(
        baseUrl: String,
        timeoutMs: Int,
        headerKey: String,
        apiKey: String?
    ): EndpointProbeResult = withContext(Dispatchers.IO) {
        val modelsUrl = EndpointValidator.resolveOpenAiModelsUrl(baseUrl)
        val startNs = System.nanoTime()
        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()

        val requestBuilder = Request.Builder()
            .url(modelsUrl)
            .get()

        if (!apiKey.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        if (headerKey.isNotBlank() && !headerKey.equals("Authorization", ignoreCase = true)) {
            requestBuilder.header(headerKey.trim(), "binnylab-health-probe")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val bodyText = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val models = runCatching {
                        OpenAiCompatibleService.parseModelsResponse(bodyText)
                    }.getOrDefault(emptyList())
                    val status = if (models.isNotEmpty()) {
                        "HTTP ${response.code} • ${models.size} model${if (models.size == 1) "" else "s"} ready"
                    } else {
                        "HTTP ${response.code} ${response.message}".trim()
                    }
                    EndpointProbeResult(
                        isReachable = true,
                        statusText = status,
                        latencyMs = elapsedMs,
                        discoveredModels = models
                    )
                } else {
                    EndpointProbeResult(
                        isReachable = false,
                        statusText = OpenAiCompatibleService.extractErrorMessage(
                            response.code,
                            response.message,
                            bodyText
                        ),
                        latencyMs = elapsedMs
                    )
                }
            }
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            EndpointProbeResult(
                isReachable = false,
                statusText = e.localizedMessage ?: "Connection failed",
                latencyMs = elapsedMs
            )
        }
    }
}

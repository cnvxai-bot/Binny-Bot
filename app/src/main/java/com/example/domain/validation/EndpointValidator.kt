package com.example.domain.validation

import com.example.domain.model.EndpointType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class EndpointValidationResult(
    val isValid: Boolean,
    val nameError: String? = null,
    val urlError: String? = null,
    val timeoutError: String? = null,
    val headerError: String? = null,
    val modelError: String? = null,
    val normalizedUrl: String = "",
    val parsedTimeoutMs: Int = 10_000
)

object EndpointValidator {
    private val HEADER_NAME_REGEX = Regex("^[A-Za-z0-9-]+$")
    private val MODEL_NAME_REGEX = Regex("^[A-Za-z0-9._:/-]+$")
    private val VERSION_PATH_REGEX = Regex(".*/v\\d+(?:beta\\d*|alpha\\d*)?(/openai)?$", RegexOption.IGNORE_CASE)
    private const val MIN_TIMEOUT_MS = 1_000
    private const val MAX_TIMEOUT_MS = 120_000
    private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2", "::1")

    fun validate(
        name: String,
        rawUrl: String,
        timeoutMsText: String,
        headerKey: String,
        endpointType: EndpointType = EndpointType.BRIDGE,
        modelName: String = ""
    ): EndpointValidationResult {
        val trimmedName = name.trim()
        val trimmedUrl = rawUrl.trim()
        val trimmedTimeout = timeoutMsText.trim()
        val trimmedHeader = headerKey.trim()
        val trimmedModel = modelName.trim()

        val nameError = when {
            trimmedName.isEmpty() -> "Endpoint name is required."
            trimmedName.length < 2 -> "Name must be at least 2 characters."
            trimmedName.length > 48 -> "Name must be 48 characters or fewer."
            else -> null
        }

        val parsedHttpUrl = trimmedUrl.toHttpUrlOrNull()
        val isLocalHost = parsedHttpUrl?.host?.lowercase() in LOCAL_HOSTS
        val urlError = when {
            trimmedUrl.isEmpty() -> "Endpoint URL is required."
            !trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://") ->
                "URL must start with http:// or https://"
            parsedHttpUrl == null -> "Enter a valid URL with host (e.g. https://api.openai.com/v1)."
            parsedHttpUrl.host.isBlank() -> "URL host cannot be empty."
            parsedHttpUrl.scheme == "http" && !isLocalHost && endpointType == EndpointType.OPENAI_COMPATIBLE ->
                "Remote OpenAI endpoints require https:// (http:// allowed for localhost, 127.0.0.1, or 10.0.2.2)."
            else -> null
        }

        val parsedTimeout = trimmedTimeout.toIntOrNull()
        val timeoutError = when {
            trimmedTimeout.isEmpty() -> "Timeout (ms) is required."
            parsedTimeout == null -> "Timeout must be a valid integer."
            parsedTimeout < MIN_TIMEOUT_MS || parsedTimeout > MAX_TIMEOUT_MS ->
                "Timeout must be between $MIN_TIMEOUT_MS and $MAX_TIMEOUT_MS ms."
            else -> null
        }

        val headerError = when {
            trimmedHeader.isNotEmpty() && !HEADER_NAME_REGEX.matches(trimmedHeader) ->
                "Header key may only contain letters, digits, and hyphens."
            trimmedHeader.equals("Authorization", ignoreCase = true) ->
                "Use the API Key field for Bearer Authorization."
            else -> null
        }

        val modelError = when {
            endpointType != EndpointType.OPENAI_COMPATIBLE -> null
            trimmedModel.isEmpty() -> "Model name is required (e.g. gpt-4o-mini or llama3.2)."
            trimmedModel.length > 128 -> "Model name must be 128 characters or fewer."
            !MODEL_NAME_REGEX.matches(trimmedModel) ->
                "Model name cannot contain spaces or unsupported symbols."
            else -> null
        }

        val isValid = nameError == null &&
            urlError == null &&
            timeoutError == null &&
            headerError == null &&
            modelError == null

        return EndpointValidationResult(
            isValid = isValid,
            nameError = nameError,
            urlError = urlError,
            timeoutError = timeoutError,
            headerError = headerError,
            modelError = modelError,
            normalizedUrl = normalizeBaseUrl(parsedHttpUrl?.toString() ?: trimmedUrl),
            parsedTimeoutMs = parsedTimeout ?: 30_000
        )
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/chat/completions", ignoreCase = true) ->
                trimmed.dropLast("/chat/completions".length).trimEnd('/')
            trimmed.endsWith("/models", ignoreCase = true) ->
                trimmed.dropLast("/models".length).trimEnd('/')
            else -> trimmed
        }
    }

    fun resolveOpenAiChatCompletionsUrl(baseUrl: String): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val parsed = normalized.toHttpUrlOrNull() ?: return "$normalized/v1/chat/completions"
        val path = parsed.encodedPath.trimEnd('/')
        return when {
            path.endsWith("/chat/completions", ignoreCase = true) -> normalized
            VERSION_PATH_REGEX.matches(path) || path.endsWith("/openai", ignoreCase = true) ->
                "$normalized/chat/completions"
            path.isEmpty() -> "$normalized/v1/chat/completions"
            else -> "$normalized/chat/completions"
        }
    }

    fun resolveOpenAiModelsUrl(baseUrl: String): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val parsed = normalized.toHttpUrlOrNull() ?: return "$normalized/v1/models"
        val path = parsed.encodedPath.trimEnd('/')
        return when {
            path.endsWith("/models", ignoreCase = true) -> normalized
            VERSION_PATH_REGEX.matches(path) || path.endsWith("/openai", ignoreCase = true) ->
                "$normalized/models"
            path.isEmpty() -> "$normalized/v1/models"
            else -> "$normalized/models"
        }
    }
}

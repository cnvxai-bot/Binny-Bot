package com.example

import com.example.domain.model.EndpointType
import com.example.domain.validation.EndpointValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointValidatorTest {

    @Test
    fun validate_whenValidHttpsUrl_returnsValid() {
        val result = EndpointValidator.validate(
            name = "Frida Bridge",
            rawUrl = "https://symbols.example.com/api/",
            timeoutMsText = "8000",
            headerKey = "X-Binny-Auth"
        )

        assertTrue(result.isValid)
        assertNull(result.nameError)
        assertNull(result.urlError)
        assertNull(result.timeoutError)
        assertNull(result.headerError)
        assertEquals("https://symbols.example.com/api", result.normalizedUrl)
        assertEquals(8000, result.parsedTimeoutMs)
    }

    @Test
    fun validate_whenInvalidScheme_returnsUrlError() {
        val result = EndpointValidator.validate(
            name = "FTP Server",
            rawUrl = "ftp://files.example.com",
            timeoutMsText = "5000",
            headerKey = ""
        )

        assertFalse(result.isValid)
        assertNotNull(result.urlError)
    }

    @Test
    fun validate_whenTimeoutOutOfBounds_returnsTimeoutError() {
        val result = EndpointValidator.validate(
            name = "Local Bridge",
            rawUrl = "http://127.0.0.1:27042",
            timeoutMsText = "250",
            headerKey = ""
        )

        assertFalse(result.isValid)
        assertNotNull(result.timeoutError)
    }

    @Test
    fun validate_whenHeaderContainsInvalidCharacters_returnsHeaderError() {
        val result = EndpointValidator.validate(
            name = "Local Bridge",
            rawUrl = "http://127.0.0.1:27042",
            timeoutMsText = "5000",
            headerKey = "Bad Header!"
        )

        assertFalse(result.isValid)
        assertNotNull(result.headerError)
    }

    @Test
    fun validate_whenOpenAiLocalHttp_returnsValid() {
        val result = EndpointValidator.validate(
            name = "Local Ollama",
            rawUrl = "http://127.0.0.1:11434/v1/chat/completions",
            timeoutMsText = "30000",
            headerKey = "",
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = "qwen2.5-coder:7b"
        )

        assertTrue(result.isValid)
        assertEquals("http://127.0.0.1:11434/v1", result.normalizedUrl)
        assertNull(result.modelError)
    }

    @Test
    fun validate_whenOpenAiRemoteHttp_rejectsCleartext() {
        val result = EndpointValidator.validate(
            name = "Remote LLM",
            rawUrl = "http://api.example.com/v1",
            timeoutMsText = "30000",
            headerKey = "",
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = "gpt-4o-mini"
        )

        assertFalse(result.isValid)
        assertNotNull(result.urlError)
    }

    @Test
    fun validate_whenOpenAiMissingModel_returnsModelError() {
        val result = EndpointValidator.validate(
            name = "OpenRouter",
            rawUrl = "https://openrouter.ai/api/v1",
            timeoutMsText = "30000",
            headerKey = "",
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = "   "
        )

        assertFalse(result.isValid)
        assertNotNull(result.modelError)
    }

    @Test
    fun validate_whenAuthorizationCustomHeader_returnsHeaderError() {
        val result = EndpointValidator.validate(
            name = "OpenAI",
            rawUrl = "https://api.openai.com/v1",
            timeoutMsText = "30000",
            headerKey = "Authorization",
            endpointType = EndpointType.OPENAI_COMPATIBLE,
            modelName = "gpt-4o-mini"
        )

        assertFalse(result.isValid)
        assertNotNull(result.headerError)
    }

    @Test
    fun resolveOpenAiUrls_handlesMultipleBaseFormats() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            EndpointValidator.resolveOpenAiChatCompletionsUrl("https://api.openai.com")
        )
        assertEquals(
            "https://api.openai.com/v1/models",
            EndpointValidator.resolveOpenAiModelsUrl("https://api.openai.com")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            EndpointValidator.resolveOpenAiChatCompletionsUrl("https://openrouter.ai/api/v1/")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/models",
            EndpointValidator.resolveOpenAiModelsUrl("https://api.groq.com/openai/v1/chat/completions")
        )
    }
}

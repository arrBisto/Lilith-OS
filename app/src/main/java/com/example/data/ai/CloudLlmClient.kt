package com.example.data.ai

import com.example.data.local.KeystoreVaultManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Direct HTTPS Cloud LLM streaming/chat client using encrypted keys stored in [KeystoreVaultManager].
 * Supports OpenRouter, Google Gemini, OpenAI, Anthropic Claude, Groq, and DeepSeek.
 */
class CloudLlmClient(
    private val vault: KeystoreVaultManager,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    sealed interface Resolution {
        data class Ready(val provider: OnlineProvider, val apiKey: String, val resolvedModelId: String) : Resolution
        data class MissingKey(val requiredAlias: String, val providerName: String) : Resolution
    }

    suspend fun resolveProviderAndKey(modelId: String): Resolution {
        val raw = modelId.trim()
        val lower = raw.lowercase(Locale.US)
        val primaryProvider = when {
            lower.startsWith("openrouter:") -> OnlineProvider.OPENROUTER
            lower.startsWith("gemini") -> OnlineProvider.GEMINI
            lower.startsWith("claude") || lower.startsWith("anthropic:") -> OnlineProvider.ANTHROPIC
            lower.startsWith("groq:") -> OnlineProvider.GROQ
            lower.startsWith("deepseek") -> OnlineProvider.DEEPSEEK
            lower.startsWith("gpt-") || lower.startsWith("openai:") ||
                lower.startsWith("o1") || lower.startsWith("o3") || lower.startsWith("o4") -> OnlineProvider.OPENAI
            else -> OnlineProvider.OPENROUTER
        }

        val primaryKey = vault.decryptSecret(primaryProvider.alias)?.trim().orEmpty()
        if (primaryKey.isNotBlank()) {
            return Resolution.Ready(
                provider = primaryProvider,
                apiKey = primaryKey,
                resolvedModelId = normalizeModelId(primaryProvider, raw)
            )
        }

        // Fallback: if the user stored OPENROUTER_API_KEY, route non-local cloud models via OpenRouter automatically
        if (primaryProvider != OnlineProvider.OPENROUTER) {
            val openRouterKey = vault.decryptSecret(OnlineProvider.OPENROUTER.alias)?.trim().orEmpty()
            if (openRouterKey.isNotBlank()) {
                return Resolution.Ready(
                    provider = OnlineProvider.OPENROUTER,
                    apiKey = openRouterKey,
                    resolvedModelId = toOpenRouterModelSlug(raw)
                )
            }
        }

        return Resolution.MissingKey(primaryProvider.alias, primaryProvider.displayName)
    }

    fun streamChat(
        context: AiRequestContext,
        resolution: Resolution.Ready
    ): Flow<String> = flow {
        val systemPrompt = buildSystemPrompt(context)
        val userPrompt = buildUserPrompt(context)

        when (resolution.provider) {
            OnlineProvider.OPENROUTER,
            OnlineProvider.OPENAI,
            OnlineProvider.GROQ,
            OnlineProvider.DEEPSEEK -> {
                val url = when (resolution.provider) {
                    OnlineProvider.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
                    OnlineProvider.OPENAI -> "https://api.openai.com/v1/chat/completions"
                    OnlineProvider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
                    OnlineProvider.DEEPSEEK -> "https://api.deepseek.com/chat/completions"
                    else -> error("Unsupported OpenAI-compatible provider")
                }
                val messages = JSONArray().apply {
                    if (systemPrompt.isNotBlank()) {
                        put(JSONObject().put("role", "system").put("content", systemPrompt))
                    }
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
                val payload = JSONObject().apply {
                    put("model", resolution.resolvedModelId)
                    put("messages", messages)
                    put("stream", true)
                }
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer ${resolution.apiKey}")
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                if (resolution.provider == OnlineProvider.OPENROUTER) {
                    reqBuilder
                        .header("HTTP-Referer", "https://github.com/arrBisto/Lilith-OS")
                        .header("X-Title", "Lilith-OS")
                }
                val req = reqBuilder
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                executeOpenAiCompatibleStream(req).collect { emit(it) }
            }

            OnlineProvider.ANTHROPIC -> {
                val payload = JSONObject().apply {
                    put("model", resolution.resolvedModelId)
                    put("max_tokens", 2048)
                    if (systemPrompt.isNotBlank()) {
                        put("system", systemPrompt)
                    }
                    put(
                        "messages",
                        JSONArray().put(
                            JSONObject().put("role", "user").put("content", userPrompt)
                        )
                    )
                }
                val req = Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .header("x-api-key", resolution.apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("Anthropic HTTP ${resp.code}: ${extractApiError(bodyStr)}")
                    }
                    val obj = JSONObject(bodyStr)
                    val arr = obj.optJSONArray("content")
                    val text = buildString {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val block = arr.optJSONObject(i) ?: continue
                                if (block.optString("type") == "text") {
                                    append(block.optString("text"))
                                }
                            }
                        }
                    }.trim()
                    if (text.isBlank()) throw IOException("Empty response from Anthropic")
                    emit(text)
                }
            }

            OnlineProvider.GEMINI -> {
                val modelName = resolution.resolvedModelId.removePrefix("models/")
                val payload = JSONObject().apply {
                    if (systemPrompt.isNotBlank()) {
                        put(
                            "systemInstruction",
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", systemPrompt))
                            )
                        )
                    }
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                        )
                    )
                }
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=${resolution.apiKey}")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("Gemini HTTP ${resp.code}: ${extractApiError(bodyStr)}")
                    }
                    val obj = JSONObject(bodyStr)
                    val candidates = obj.optJSONArray("candidates")
                    val parts = candidates?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                    val text = buildString {
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                append(parts.optJSONObject(i)?.optString("text").orEmpty())
                            }
                        }
                    }.trim()
                    if (text.isBlank()) throw IOException("Empty response from Gemini")
                    emit(text)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun executeOpenAiCompatibleStream(req: Request): Flow<String> = flow {
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IOException("HTTP ${resp.code}: ${extractApiError(errBody)}")
            }
            val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
            val body = resp.body ?: throw IOException("Empty HTTP response body")

            if (!contentType.contains("text/event-stream")) {
                val raw = body.string()
                val text = extractNonStreamOpenAiText(raw)
                if (text.isBlank()) {
                    throw IOException("Empty completion payload from cloud provider")
                }
                emit(text)
                return@flow
            }

            val accumulated = StringBuilder()
            body.source().use { source ->
                while (currentCoroutineContext().isActive) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break

                    val chunkJson = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    val errorObj = chunkJson.optJSONObject("error")
                    if (errorObj != null) {
                        throw IOException(errorObj.optString("message", "Provider streaming error"))
                    }
                    val choices = chunkJson.optJSONArray("choices") ?: continue
                    val firstChoice = choices.optJSONObject(0) ?: continue
                    val deltaObj = firstChoice.optJSONObject("delta")
                    val piece = deltaObj?.optString("content").orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    } else {
                        val fullMsg = firstChoice.optJSONObject("message")?.optString("content").orEmpty()
                        if (fullMsg.isNotEmpty() && accumulated.isEmpty()) {
                            accumulated.append(fullMsg)
                            emit(accumulated.toString())
                        }
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IOException("Cloud stream ended without response tokens")
            }
        }
    }

    private fun extractNonStreamOpenAiText(raw: String): String {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
        val first = obj.optJSONArray("choices")?.optJSONObject(0) ?: return ""
        return first.optJSONObject("message")?.optString("content")
            ?.ifBlank { first.optString("text") }
            .orEmpty()
            .trim()
    }

    private fun extractApiError(body: String): String {
        val parsed = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        return parsed?.take(180) ?: body.take(160).ifBlank { "Request rejected" }
    }

    private fun normalizeModelId(provider: OnlineProvider, rawModelId: String): String {
        val trimmed = rawModelId.trim()
        return when (provider) {
            OnlineProvider.OPENROUTER -> {
                val stripped = trimmed.removePrefix("openrouter:").removePrefix("OPENROUTER:")
                if (stripped.equals("auto", ignoreCase = true) || stripped.isBlank()) {
                    "openrouter/auto"
                } else {
                    stripped
                }
            }
            OnlineProvider.OPENAI -> trimmed.removePrefix("openai:")
            OnlineProvider.ANTHROPIC -> trimmed.removePrefix("anthropic:")
            OnlineProvider.GROQ -> trimmed.removePrefix("groq:")
            OnlineProvider.GEMINI -> trimmed.removePrefix("gemini:")
            OnlineProvider.DEEPSEEK -> trimmed.removePrefix("deepseek:")
        }
    }

    private fun toOpenRouterModelSlug(rawModelId: String): String {
        val lower = rawModelId.trim().lowercase(Locale.US)
        return when {
            lower == "openrouter:auto" -> "openrouter/auto"
            lower.startsWith("openrouter:") -> rawModelId.trim().substringAfter(':')
            lower.startsWith("gemini-") -> "google/$lower"
            lower.startsWith("gpt-") || lower.startsWith("o1") || lower.startsWith("o3") || lower.startsWith("o4") ->
                "openai/${lower.removePrefix("openai:")}"
            lower.startsWith("claude-") -> "anthropic/${lower.removePrefix("anthropic:")}"
            lower.startsWith("deepseek-") -> "deepseek/$lower"
            else -> "openrouter/auto"
        }
    }

    private fun buildSystemPrompt(context: AiRequestContext): String {
        return buildString {
            val botName = context.activeBot?.name ?: "Lilith"
            append("You are $botName")
            val personaPrompt = context.activeBot?.systemPrompt.orEmpty().trim()
            if (personaPrompt.isNotBlank()) {
                append(". ").append(personaPrompt)
            }
            if (context.harnessTab == "avatar_chat") {
                append("\nYou are speaking aloud through an interactive 3D avatar (soulPreset=${context.soulPreset}, wit=${context.witMode}). Keep replies natural, expressive, and conversational without markdown code fences unless requested.")
            } else {
                append("\nMode: ${context.mode} | Reasoning: ${context.reasoningMode}.")
            }
            if (context.activeDirectives.isNotEmpty()) {
                append("\nActive Directives:\n")
                context.activeDirectives.take(6).forEach {
                    append("- ${it.name}: ${it.ruleText}\n")
                }
            }
            if (context.includeRag && context.ragDocs.isNotEmpty()) {
                append("\nKnowledge Context:\n")
                context.ragDocs.take(4).forEach {
                    append("- [${it.title}] ${it.contentPreview}\n")
                }
            }
        }.trim()
    }

    private fun buildUserPrompt(context: AiRequestContext): String {
        if (context.attachments.isEmpty()) return context.prompt
        return buildString {
            appendLine(context.prompt)
            appendLine("\nAttached files:")
            context.attachments.forEach { att ->
                append("- ${att.displayName} (${att.sizeBytes} bytes)")
                if (att.textSnippet.isNotBlank()) {
                    append(":\n${att.textSnippet.take(800)}")
                }
                appendLine()
            }
        }.trim()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

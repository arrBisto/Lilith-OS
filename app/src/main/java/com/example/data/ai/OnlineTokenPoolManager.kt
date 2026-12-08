package com.example.data.ai

import com.example.data.local.KeystoreVaultManager
import com.example.data.local.ModelConfigEntity
import com.example.data.local.VaultSecretEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class OnlineProvider(
    val alias: String,
    val displayName: String,
    val shortName: String,
    val defaultContextTokens: Long,
    val keyHint: String
) {
    GEMINI(
        alias = "GEMINI_API_KEY",
        displayName = "Google Gemini",
        shortName = "Gemini",
        defaultContextTokens = 1_048_576L,
        keyHint = "AIza..."
    ),
    OPENAI(
        alias = "OPENAI_API_KEY",
        displayName = "OpenAI",
        shortName = "OpenAI",
        defaultContextTokens = 128_000L,
        keyHint = "sk-..."
    ),
    ANTHROPIC(
        alias = "ANTHROPIC_API_KEY",
        displayName = "Anthropic Claude",
        shortName = "Claude",
        defaultContextTokens = 200_000L,
        keyHint = "sk-ant-..."
    ),
    GROQ(
        alias = "GROQ_API_KEY",
        displayName = "Groq Cloud",
        shortName = "Groq",
        defaultContextTokens = 131_072L,
        keyHint = "gsk_..."
    ),
    OPENROUTER(
        alias = "OPENROUTER_API_KEY",
        displayName = "OpenRouter",
        shortName = "OpenRouter",
        defaultContextTokens = 128_000L,
        keyHint = "sk-or-..."
    ),
    DEEPSEEK(
        alias = "DEEPSEEK_API_KEY",
        displayName = "DeepSeek",
        shortName = "DeepSeek",
        defaultContextTokens = 64_000L,
        keyHint = "sk-..."
    )
}

data class ProviderLiveProbe(
    val provider: OnlineProvider,
    val verified: Boolean? = null,
    val liveRemainingTokens: Long? = null,
    val liveTokenLimit: Long? = null,
    val liveCreditsUsd: Double? = null,
    val liveModelCount: Int? = null,
    val modelContextOverrides: Map<String, Long> = emptyMap(),
    val statusNote: String = "Key saved • tap Check Quotas",
    val checkedAtMs: Long = 0L
)

data class ProviderQuotaSummary(
    val provider: OnlineProvider,
    val hasKey: Boolean,
    val maskedKey: String,
    val unlockedModelCount: Int,
    val totalCatalogModels: Int,
    val unlockedContextTokens: Long,
    val verified: Boolean?,
    val liveRemainingTokens: Long?,
    val liveTokenLimit: Long?,
    val liveCreditsUsd: Double?,
    val statusNote: String
)

data class OnlineTokenPoolSummary(
    val configuredProvidersCount: Int = 0,
    val totalProvidersCount: Int = OnlineProvider.entries.size,
    val unlockedOnlineModelsCount: Int = 0,
    val totalOnlineModelsCount: Int = 0,
    val totalUnlockedContextTokens: Long = 0L,
    val totalCatalogContextTokens: Long = 0L,
    val totalLiveRemainingRateTokens: Long? = null,
    val totalLiveRateTokenLimit: Long? = null,
    val totalLiveCreditsUsd: Double? = null,
    val isRefreshing: Boolean = false,
    val lastCheckedMs: Long = 0L,
    val providers: List<ProviderQuotaSummary> = emptyList(),
    val modelContextById: Map<String, Long> = emptyMap()
)

class OnlineTokenPoolManager(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    suspend fun refreshLiveQuotas(
        vault: KeystoreVaultManager
    ): Map<OnlineProvider, ProviderLiveProbe> = withContext(Dispatchers.IO) {
        coroutineScope {
            OnlineProvider.entries.map { provider ->
                async {
                    val apiKey = vault.decryptSecret(provider.alias)?.trim().orEmpty()
                    val probe = if (apiKey.isBlank()) {
                        ProviderLiveProbe(
                            provider = provider,
                            verified = null,
                            statusNote = "No API key stored",
                            checkedAtMs = System.currentTimeMillis()
                        )
                    } else {
                        runCatching { queryProvider(provider, apiKey) }.getOrElse { err ->
                            ProviderLiveProbe(
                                provider = provider,
                                verified = false,
                                statusNote = "Check failed: ${err.message?.take(48) ?: "Network error"}",
                                checkedAtMs = System.currentTimeMillis()
                            )
                        }
                    }
                    provider to probe
                }
            }.awaitAll().toMap()
        }
    }

    private fun queryProvider(provider: OnlineProvider, apiKey: String): ProviderLiveProbe {
        val now = System.currentTimeMillis()
        return when (provider) {
            OnlineProvider.GEMINI -> {
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val obj = runCatching { JSONObject(bodyStr) }.getOrNull()
                    val arr = obj?.optJSONArray("models")
                    val ctxOverrides = mutableMapOf<String, Long>()
                    var count = 0
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val rawName = item.optString("name").removePrefix("models/")
                            val inputLimit = item.optLong("inputTokenLimit", 0L)
                            if (rawName.isNotBlank() && inputLimit > 0L) {
                                ctxOverrides[rawName.lowercase(Locale.US)] = inputLimit
                            }
                            count++
                        }
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveModelCount = count,
                        modelContextOverrides = ctxOverrides,
                        statusNote = "Verified • $count Gemini models",
                        checkedAtMs = now
                    )
                }
            }

            OnlineProvider.OPENROUTER -> {
                val authReq = Request.Builder()
                    .url("https://openrouter.ai/api/v1/auth/key")
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                client.newCall(authReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val data = runCatching { JSONObject(bodyStr).optJSONObject("data") }.getOrNull()
                    val remaining = data?.optDouble("limit_remaining", Double.NaN)
                        ?.takeIf { !it.isNaN() }
                    val limit = data?.optDouble("limit", Double.NaN)?.takeIf { !it.isNaN() }
                    val usage = data?.optDouble("usage", Double.NaN)?.takeIf { !it.isNaN() }
                    val note = when {
                        remaining != null -> String.format(Locale.US, "Verified • $%.2f credits left", remaining)
                        limit != null && usage != null -> String.format(Locale.US, "Verified • $%.2f / $%.2f used", usage, limit)
                        usage != null -> String.format(Locale.US, "Verified • $%.2f used (unlimited)", usage)
                        else -> "Verified • OpenRouter key active"
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveCreditsUsd = remaining,
                        statusNote = note,
                        checkedAtMs = now
                    )
                }
            }

            OnlineProvider.DEEPSEEK -> {
                val req = Request.Builder()
                    .url("https://api.deepseek.com/user/balance")
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val obj = runCatching { JSONObject(bodyStr) }.getOrNull()
                    val infos = obj?.optJSONArray("balance_infos")
                    val first = infos?.optJSONObject(0)
                    val totalBal = first?.optString("total_balance")?.toDoubleOrNull()
                    val currency = first?.optString("currency").orEmpty().ifBlank { "USD" }
                    val usdCredit = if (currency.equals("USD", ignoreCase = true)) totalBal else null
                    val note = if (totalBal != null) {
                        String.format(Locale.US, "Verified • %.2f %s balance", totalBal, currency)
                    } else {
                        "Verified • DeepSeek balance checked"
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveCreditsUsd = usdCredit,
                        statusNote = note,
                        checkedAtMs = now
                    )
                }
            }

            OnlineProvider.GROQ -> {
                val req = Request.Builder()
                    .url("https://api.groq.com/openai/v1/models")
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val remTok = resp.header("x-ratelimit-remaining-tokens")?.toLongOrNull()
                    val limTok = resp.header("x-ratelimit-limit-tokens")?.toLongOrNull()
                    val arr = runCatching { JSONObject(bodyStr).optJSONArray("data") }.getOrNull()
                    val ctxOverrides = mutableMapOf<String, Long>()
                    var count = 0
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val id = item.optString("id")
                            val ctx = item.optLong("context_window", 0L)
                            if (id.isNotBlank() && ctx > 0L) {
                                ctxOverrides["groq:${id.lowercase(Locale.US)}"] = ctx
                            }
                            count++
                        }
                    }
                    val note = buildString {
                        append("Verified • $count Groq models")
                        if (remTok != null) append(" • ${formatCompactTokens(remTok)} rem")
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveRemainingTokens = remTok,
                        liveTokenLimit = limTok,
                        liveModelCount = count,
                        modelContextOverrides = ctxOverrides,
                        statusNote = note,
                        checkedAtMs = now
                    )
                }
            }

            OnlineProvider.OPENAI -> {
                val req = Request.Builder()
                    .url("https://api.openai.com/v1/models")
                    .header("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val remTok = resp.header("x-ratelimit-remaining-tokens")?.toLongOrNull()
                    val limTok = resp.header("x-ratelimit-limit-tokens")?.toLongOrNull()
                    val count = runCatching { JSONObject(bodyStr).optJSONArray("data")?.length() }.getOrNull() ?: 0
                    val note = buildString {
                        append("Verified • $count OpenAI models")
                        if (remTok != null) append(" • ${formatCompactTokens(remTok)} rem")
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveRemainingTokens = remTok,
                        liveTokenLimit = limTok,
                        liveModelCount = count,
                        statusNote = note,
                        checkedAtMs = now
                    )
                }
            }

            OnlineProvider.ANTHROPIC -> {
                val req = Request.Builder()
                    .url("https://api.anthropic.com/v1/models")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return ProviderLiveProbe(
                            provider = provider,
                            verified = false,
                            statusNote = "HTTP ${resp.code} (${parseErrorHint(bodyStr)})",
                            checkedAtMs = now
                        )
                    }
                    val remTok = resp.header("anthropic-ratelimit-tokens-remaining")?.toLongOrNull()
                    val limTok = resp.header("anthropic-ratelimit-tokens-limit")?.toLongOrNull()
                    val count = runCatching { JSONObject(bodyStr).optJSONArray("data")?.length() }.getOrNull() ?: 0
                    val note = buildString {
                        append("Verified • $count Claude models")
                        if (remTok != null) append(" • ${formatCompactTokens(remTok)} rem")
                    }
                    ProviderLiveProbe(
                        provider = provider,
                        verified = true,
                        liveRemainingTokens = remTok,
                        liveTokenLimit = limTok,
                        liveModelCount = count,
                        statusNote = note,
                        checkedAtMs = now
                    )
                }
            }
        }
    }

    private fun parseErrorHint(body: String): String {
        val msg = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        return msg?.take(42) ?: "Check API key"
    }

    companion object {
        fun providerForModel(model: ModelConfigEntity): OnlineProvider? {
            if (!model.provider.equals("Online API", ignoreCase = true)) return null
            val id = model.id.trim().lowercase(Locale.US)
            return when {
                id.startsWith("gemini") -> OnlineProvider.GEMINI
                id.startsWith("gpt-") || id.startsWith("openai:") ||
                    id.startsWith("o1") || id.startsWith("o3") || id.startsWith("o4") -> OnlineProvider.OPENAI
                id.startsWith("claude") || id.startsWith("anthropic:") -> OnlineProvider.ANTHROPIC
                id.startsWith("groq:") -> OnlineProvider.GROQ
                id.startsWith("openrouter:") -> OnlineProvider.OPENROUTER
                id.startsWith("deepseek") -> OnlineProvider.DEEPSEEK
                else -> OnlineProvider.OPENROUTER
            }
        }

        fun contextTokensForModel(
            model: ModelConfigEntity,
            liveOverrides: Map<String, Long> = emptyMap()
        ): Long {
            val id = model.id.trim().lowercase(Locale.US)
            liveOverrides[id]?.let { if (it > 0L) return it }
            liveOverrides[id.substringAfter(':')]?.let { if (it > 0L) return it }

            return when {
                id.startsWith("gemini") -> 1_048_576L
                id.startsWith("claude") || id.startsWith("anthropic:") -> 200_000L
                id.startsWith("gpt-4o") || id.startsWith("gpt-4-turbo") || id.startsWith("openai:gpt-4") -> 128_000L
                id.startsWith("openai:gpt-5") || id.startsWith("gpt-5") -> 400_000L
                id.startsWith("gpt-") || id.startsWith("openai:") || id.startsWith("o1") || id.startsWith("o3") || id.startsWith("o4") -> 128_000L
                id.startsWith("groq:") -> {
                    Regex("""(\d{4,6})$""").find(id)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 131_072L
                }
                id.startsWith("openrouter:") -> 128_000L
                id.startsWith("deepseek") -> 64_000L
                else -> 128_000L
            }
        }

        fun buildSummary(
            models: List<ModelConfigEntity>,
            vaultEntries: List<VaultSecretEntry>,
            probes: Map<OnlineProvider, ProviderLiveProbe>,
            isRefreshing: Boolean = false
        ): OnlineTokenPoolSummary {
            val vaultByAlias = vaultEntries.associateBy { it.alias.trim().uppercase(Locale.US) }
            val onlineModels = models.filter { it.provider.equals("Online API", ignoreCase = true) }

            val mergedOverrides = mutableMapOf<String, Long>()
            probes.values.forEach { mergedOverrides.putAll(it.modelContextOverrides) }

            val modelContextById = mutableMapOf<String, Long>()
            var unlockedModelsCount = 0
            var totalUnlockedTokens = 0L
            var totalCatalogTokens = 0L

            val modelsByProvider = onlineModels.groupBy { providerForModel(it) ?: OnlineProvider.OPENROUTER }
            onlineModels.forEach { model ->
                val ctx = contextTokensForModel(model, mergedOverrides)
                modelContextById[model.id] = ctx
                totalCatalogTokens += ctx
                val prov = providerForModel(model)
                val hasKey = prov != null && vaultByAlias.containsKey(prov.alias)
                if (hasKey) {
                    unlockedModelsCount++
                    totalUnlockedTokens += ctx
                }
            }

            val providerSummaries = OnlineProvider.entries.map { provider ->
                val vaultEntry = vaultByAlias[provider.alias]
                val hasKey = vaultEntry != null
                val catalogForProv = modelsByProvider[provider].orEmpty()
                val unlockedCtx = if (hasKey) {
                    catalogForProv.sumOf { modelContextById[it.id] ?: provider.defaultContextTokens }
                } else 0L
                val probe = probes[provider]
                val note = when {
                    !hasKey -> "Add ${provider.alias} to unlock"
                    probe != null -> probe.statusNote
                    else -> "Key saved • tap Check Quotas"
                }
                ProviderQuotaSummary(
                    provider = provider,
                    hasKey = hasKey,
                    maskedKey = vaultEntry?.maskedPreview.orEmpty(),
                    unlockedModelCount = if (hasKey) catalogForProv.size else 0,
                    totalCatalogModels = catalogForProv.size,
                    unlockedContextTokens = unlockedCtx,
                    verified = if (hasKey) probe?.verified else null,
                    liveRemainingTokens = if (hasKey) probe?.liveRemainingTokens else null,
                    liveTokenLimit = if (hasKey) probe?.liveTokenLimit else null,
                    liveCreditsUsd = if (hasKey) probe?.liveCreditsUsd else null,
                    statusNote = note
                )
            }

            val remainingRateTokens = providerSummaries.mapNotNull { it.liveRemainingTokens }
                .takeIf { it.isNotEmpty() }?.sum()
            val rateTokenLimit = providerSummaries.mapNotNull { it.liveTokenLimit }
                .takeIf { it.isNotEmpty() }?.sum()
            val liveCredits = providerSummaries.mapNotNull { it.liveCreditsUsd }
                .takeIf { it.isNotEmpty() }?.sum()
            val lastChecked = probes.values.maxOfOrNull { it.checkedAtMs } ?: 0L

            return OnlineTokenPoolSummary(
                configuredProvidersCount = providerSummaries.count { it.hasKey },
                unlockedOnlineModelsCount = unlockedModelsCount,
                totalOnlineModelsCount = onlineModels.size,
                totalUnlockedContextTokens = totalUnlockedTokens,
                totalCatalogContextTokens = totalCatalogTokens,
                totalLiveRemainingRateTokens = remainingRateTokens,
                totalLiveRateTokenLimit = rateTokenLimit,
                totalLiveCreditsUsd = liveCredits,
                isRefreshing = isRefreshing,
                lastCheckedMs = lastChecked,
                providers = providerSummaries,
                modelContextById = modelContextById
            )
        }

        fun formatCompactTokens(tokens: Long): String {
            return when {
                tokens >= 1_000_000L -> String.format(Locale.US, "%.2fM", tokens / 1_000_000.0)
                tokens >= 1_000L -> String.format(Locale.US, "%,dK", (tokens / 1_000L))
                else -> String.format(Locale.US, "%,d", tokens)
            }
        }
    }
}

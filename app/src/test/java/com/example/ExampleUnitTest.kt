package com.example

import com.example.data.ai.AvatarVoiceCatalog
import com.example.data.ai.BrainInferRequestEnvelope
import com.example.data.ai.BrainVoicePrewarmOutbound
import com.example.data.ai.OnlineProvider
import com.example.data.ai.OnlineTokenPoolManager
import com.example.data.ai.ProviderLiveProbe
import com.example.data.local.ModelConfigEntity
import com.example.data.local.VaultSecretEntry
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `avatar voice catalog resolves all 0 to 10 speakers and defaults to female 0`() {
        assertEquals(11, AvatarVoiceCatalog.options.size)

        val defaultOpt = AvatarVoiceCatalog.resolve(null)
        assertEquals("female", defaultOpt.voiceGender)
        assertEquals(0, defaultOpt.speakerId)
        assertEquals("af", defaultOpt.codeLabel)

        val bella = AvatarVoiceCatalog.resolve("af_bella")
        assertEquals(1, bella.speakerId)

        val maleDefault = AvatarVoiceCatalog.resolve("am_adam")
        assertEquals("male", maleDefault.voiceGender)
        assertEquals(7, maleDefault.speakerId)

        val lewis = AvatarVoiceCatalog.resolve("bm_lewis")
        assertEquals(10, lewis.speakerId)
        assertTrue(lewis.isMale)
    }

    @Test
    fun `infer request and voice prewarm serialize expected json fields`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val inferAdapter = moshi.adapter(BrainInferRequestEnvelope::class.java)
        val prewarmAdapter = moshi.adapter(BrainVoicePrewarmOutbound::class.java)

        val envelope = BrainInferRequestEnvelope(
            requestId = "req_test_1",
            prompt = "/compact",
            mode = "Standard",
            reasoningMode = "Fast",
            modelId = "Qwen3.5-4B",
            swarmMode = "Hybrid",
            soulBanterEnabled = true,
            thermalThrottled = false,
            harnessTab = "avatar_chat",
            soulPreset = "sassy-diva",
            witMode = "Sassy",
            voiceGender = "bf_emma",
            ttsSpeakerId = 5,
            activeBotName = "Lilith Core",
            activeBotPrompt = "",
            activeDirectives = emptyList(),
            activeSkills = emptyList(),
            ragSnippets = emptyList(),
            gotchas = emptyList(),
            attachments = emptyList(),
            scratchpad = ""
        )
        val inferJson = inferAdapter.toJson(envelope)
        assertTrue(inferJson.contains("\"voiceGender\":\"bf_emma\""))
        assertTrue(inferJson.contains("\"ttsSpeakerId\":5"))
        assertTrue(inferJson.contains("\"soulPreset\":\"sassy-diva\""))
        assertTrue(inferJson.contains("\"witMode\":\"Sassy\""))

        val prewarmJson = prewarmAdapter.toJson(
            BrainVoicePrewarmOutbound(
                botName = "Lilith Core",
                modelId = "Qwen3.5-4B",
                thermalThrottled = false
            )
        )
        assertTrue(prewarmJson.contains("\"type\":\"VOICE_PREWARM\""))
        assertTrue(prewarmJson.contains("\"botName\":\"Lilith Core\""))
        assertTrue(prewarmJson.contains("\"modelId\":\"Qwen3.5-4B\""))
        assertTrue(prewarmJson.contains("\"thermalThrottled\":false"))
    }

    @Test
    fun `online token pool aggregates context tokens across unlocked online providers and live probes`() {
        val sampleModels = listOf(
            ModelConfigEntity("Qwen3.5-4B", "Qwen 3.5", "GGUF Offline", "4B", "Q4", true, true, 2800),
            ModelConfigEntity("gemini-3.8-flash", "Gemini 3.8 Flash", "Online API", "Cloud", "API", false, true, 0),
            ModelConfigEntity("gemini-2.5-pro", "Gemini 2.5 Pro", "Online API", "Cloud", "API", false, true, 0),
            ModelConfigEntity("claude-sonnet-4-5", "Claude 4.5", "Online API", "Cloud", "API", false, true, 0),
            ModelConfigEntity("gpt-4o", "GPT-4o", "Online API", "Cloud", "API", false, true, 0),
            ModelConfigEntity("deepseek-chat", "DeepSeek V3", "Online API", "Cloud", "API", false, true, 0)
        )

        val lockedSummary = OnlineTokenPoolManager.buildSummary(
            models = sampleModels,
            vaultEntries = emptyList(),
            probes = emptyMap()
        )
        assertEquals(0, lockedSummary.configuredProvidersCount)
        assertEquals(0, lockedSummary.unlockedOnlineModelsCount)
        assertEquals(5, lockedSummary.totalOnlineModelsCount)
        assertEquals(0L, lockedSummary.totalUnlockedContextTokens)
        assertEquals(2_489_152L, lockedSummary.totalCatalogContextTokens)

        val entries = listOf(
            VaultSecretEntry("GEMINI_API_KEY", "AIza••••1234", 1L),
            VaultSecretEntry("ANTHROPIC_API_KEY", "sk-ant-••••9999", 2L),
            VaultSecretEntry("OPENAI_API_KEY", "sk-••••abcd", 3L)
        )
        val probes = mapOf(
            OnlineProvider.OPENAI to ProviderLiveProbe(
                provider = OnlineProvider.OPENAI,
                verified = true,
                liveRemainingTokens = 450_000L,
                liveTokenLimit = 500_000L
            ),
            OnlineProvider.OPENROUTER to ProviderLiveProbe(
                provider = OnlineProvider.OPENROUTER,
                verified = true,
                liveCreditsUsd = 14.50
            )
        )

        val unlockedSummary = OnlineTokenPoolManager.buildSummary(
            models = sampleModels,
            vaultEntries = entries,
            probes = probes
        )
        assertEquals(3, unlockedSummary.configuredProvidersCount)
        assertEquals(4, unlockedSummary.unlockedOnlineModelsCount)
        assertEquals(2L * 1_048_576L + 200_000L + 128_000L, unlockedSummary.totalUnlockedContextTokens)
        assertEquals(450_000L, unlockedSummary.totalLiveRemainingRateTokens)
        assertEquals(null, unlockedSummary.totalLiveCreditsUsd)
        assertEquals("2.43M", OnlineTokenPoolManager.formatCompactTokens(unlockedSummary.totalUnlockedContextTokens))
    }
}

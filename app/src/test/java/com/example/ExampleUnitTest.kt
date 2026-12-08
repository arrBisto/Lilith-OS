package com.example

import com.example.data.ai.AvatarVoiceCatalog
import com.example.data.ai.BrainInferRequestEnvelope
import com.example.data.ai.BrainVoicePrewarmOutbound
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
}

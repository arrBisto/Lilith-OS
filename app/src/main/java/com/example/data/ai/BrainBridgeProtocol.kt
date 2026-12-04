package com.example.data.ai

import com.squareup.moshi.JsonClass

enum class BrainLinkStatus {
    STANDBY,
    CONNECTED,
    STREAMING,
    FAILED
}

data class BrainConnectionState(
    val status: BrainLinkStatus = BrainLinkStatus.STANDBY,
    val transport: String = "UDS (@lilith_brain_uds)",
    val engineBanner: String = "Waiting for C++ Brain UDS daemon (using sample engine)",
    val lastHeartbeatMs: Long = 0L,
    val lastSignal: String = "IDLE"
)

@JsonClass(generateAdapter = true)
data class BrainSkillPayload(
    val name: String,
    val triggerCommand: String,
    val category: String
)

@JsonClass(generateAdapter = true)
data class BrainGotchaPayload(
    val id: Long,
    val title: String,
    val errorSignature: String,
    val mitigationRule: String
)

@JsonClass(generateAdapter = true)
data class BrainAttachmentPayload(
    val displayName: String,
    val isImage: Boolean,
    val sizeBytes: Long,
    val textSnippet: String
)

@JsonClass(generateAdapter = true)
data class BrainInferRequestEnvelope(
    val type: String = "INFER_REQUEST",
    val requestId: String,
    val prompt: String,
    val mode: String,
    val reasoningMode: String,
    val modelId: String,
    val swarmMode: String,
    val soulBanterEnabled: Boolean,
    val thermalThrottled: Boolean,
    val allowDeviceActions: Boolean = false,
    val harnessTab: String = "agent_chat",
    val soulPreset: String = "velvet-vixen",
    val witMode: String = "Dark Humor",
    val activeProjectName: String = "",
    val workspaceRoot: String = "",
    val loopBreakerMaxAttempts: Int = 3,
    val activeBotName: String,
    val activeBotPrompt: String,
    val activeDirectives: List<String>,
    val activeSkills: List<BrainSkillPayload>,
    val ragSnippets: List<String>,
    val gotchas: List<BrainGotchaPayload>,
    val attachments: List<BrainAttachmentPayload>,
    val scratchpad: String
)

@JsonClass(generateAdapter = true)
data class BrainSimpleOutbound(
    val type: String,
    val requestId: String? = null,
    val alias: String? = null,
    val secret: String? = null,
    val found: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class BrainActionResponseOutbound(
    val type: String = "ACTION_RESPONSE",
    val requestId: String,
    val actionId: String,
    val actionType: String,
    val approved: Boolean,
    val ok: Boolean,
    val observation: String,
    val screenshotPath: String = ""
)

@JsonClass(generateAdapter = true)
data class BrainVoicePrewarmOutbound(
    val type: String = "VOICE_PREWARM",
    val botName: String,
    val modelId: String,
    val thermalThrottled: Boolean
)

@JsonClass(generateAdapter = true)
data class BrainHarnessActivityOutbound(
    val type: String = "HARNESS_ACTIVITY",
    val building: Boolean,
    val charging: Boolean
)

data class BrainActionRequest(
    val requestId: String,
    val actionId: String,
    val actionType: String, // screen_dump | screen_tap | web_click | web_fetch
    val target: String,
    val textOrUrl: String,
    val x: Int = -1,
    val y: Int = -1
)

data class BrainGeneratedImageEvent(
    val requestId: String,
    val modelPath: String,
    val imagePath: String,
    val width: Int,
    val height: Int,
    val prompt: String
)

data class TtsClauseEvent(
    val id: Long,
    val pitch: Float,
    val tempo: Float,
    val pauseMs: Long,
    val text: String
)

@JsonClass(generateAdapter = true)
data class BrainInboundEvent(
    val type: String = "",
    val requestId: String? = null,
    val engine: String? = null,
    val version: String? = null,
    val detail: String? = null,
    val delta: String? = null,
    val alias: String? = null,
    val title: String? = null,
    val schemaJson: String? = null,
    val text: String? = null,
    val errorSignature: String? = null,
    val rootCause: String? = null,
    val mitigationRule: String? = null,
    val severity: String? = null,
    val error: String? = null,
    // ACTION_REQUEST fields
    val actionId: String? = null,
    val actionType: String? = null,
    val target: String? = null,
    val textOrUrl: String? = null,
    val x: Int? = null,
    val y: Int? = null,
    // IMAGE_GENERATED fields
    val modelPath: String? = null,
    val imagePath: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val prompt: String? = null,
    // WORKSPACE_WRITE fields
    val path: String? = null,
    val content: String? = null
)

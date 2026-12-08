package com.example.data.ai

import com.example.data.local.BotPersonaEntity
import com.example.data.local.DirectiveRuleEntity
import com.example.data.local.GotchaEntity
import com.example.data.local.RagDocumentEntity
import com.example.data.local.SkillEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class ChatAttachment(
    val id: String,
    val displayName: String,
    val isImage: Boolean,
    val uriString: String,
    val sizeBytes: Long,
    val textSnippet: String = "",
    val localPath: String = ""
)

data class AiRequestContext(
    val prompt: String,
    val mode: String, // "Standard", "REA", "Craft"
    val reasoningMode: String = "Fast", // "Fast", "Deep Think", "Agentic"
    val includeRag: Boolean = true,
    val attachments: List<ChatAttachment> = emptyList(),
    val activeBot: BotPersonaEntity?,
    val activeDirectives: List<DirectiveRuleEntity>,
    val activeSkills: List<SkillEntity> = emptyList(),
    val ragDocs: List<RagDocumentEntity>,
    val gotchas: List<GotchaEntity>,
    val modelId: String,
    val thermalThrottled: Boolean,
    val scratchpad: String = "",
    val swarmMode: String = "Hybrid",
    val aiFailoverEnabled: Boolean = true,
    val soulBanterEnabled: Boolean = false,
    val allowDeviceActions: Boolean = false,
    val harnessTab: String = "agent_chat",
    val soulPreset: String = "velvet-vixen",
    val witMode: String = "Dark Humor",
    val voiceGender: String = "female",
    val ttsSpeakerId: Int = 0,
    val lilithNsfw: Boolean = false,
    val activeProjectName: String = "",
    val workspaceRoot: String = "",
    val udsBridgeEnabled: Boolean = true,
    val udsSocketName: String = "lilith_brain_uds",
    val requestId: String? = null
)

interface AiRepository {
    val isFirebaseConnected: Boolean
    fun streamReply(context: AiRequestContext): Flow<String>
    suspend fun generateDynamicTabSchema(description: String): String
}

/**
 * Primary Harness Brain Router:
 * Attempts the live C++ Brain Unix Domain Socket entry point first when enabled,
 * and falls back cleanly to OfflineSampleAiRepository if no C++ daemon is listening yet.
 */
class HybridBrainAiRepository(
    private val udsClient: UnixDomainBrainClient,
    private val hooksProvider: () -> BrainHarnessHooks,
    private val fallbackSampleRepo: OfflineSampleAiRepository = OfflineSampleAiRepository()
) : AiRepository {
    override val isFirebaseConnected: Boolean = false

    override fun streamReply(context: AiRequestContext): Flow<String> = flow {
        if (context.udsBridgeEnabled) {
            val isCloudModel = isCloudModelId(context.modelId)
            val resolvedSwarmMode = when {
                context.swarmMode == "Failover" || context.swarmMode == "Hybrid" -> context.swarmMode
                isCloudModel && context.aiFailoverEnabled -> "Failover"
                else -> context.swarmMode
            }
            val requestEnvelope = BrainInferRequestEnvelope(
                requestId = context.requestId?.ifBlank { null } ?: "req_${System.nanoTime()}",
                prompt = context.prompt,
                mode = context.mode,
                reasoningMode = context.reasoningMode,
                modelId = context.modelId,
                swarmMode = resolvedSwarmMode,
                soulBanterEnabled = context.soulBanterEnabled || context.lilithNsfw,
                thermalThrottled = context.thermalThrottled,
                allowDeviceActions = context.allowDeviceActions,
                harnessTab = context.harnessTab,
                soulPreset = context.soulPreset,
                witMode = context.witMode,
                voiceGender = context.voiceGender,
                ttsSpeakerId = context.ttsSpeakerId,
                lilithNsfw = context.lilithNsfw,
                unrestrictedMode = context.lilithNsfw || context.harnessTab == "avatar_chat",
                activeProjectName = context.activeProjectName,
                workspaceRoot = context.workspaceRoot,
                activeBotName = context.activeBot?.name ?: "Lilith Core",
                activeBotPrompt = context.activeBot?.systemPrompt.orEmpty(),
                activeDirectives = context.activeDirectives.map { "${it.name}: ${it.ruleText}" },
                activeSkills = context.activeSkills.map {
                    BrainSkillPayload(it.name, it.triggerCommand, it.category)
                },
                ragSnippets = if (context.includeRag) {
                    context.ragDocs.take(4).map { "[${it.title}] ${it.contentPreview}" }
                } else emptyList(),
                gotchas = context.gotchas.take(5).map {
                    BrainGotchaPayload(it.id, it.title, it.errorSignature, it.mitigationRule)
                },
                attachments = context.attachments.map {
                    val forwardedName = if (it.localPath.isNotBlank()) it.localPath else it.displayName
                    BrainAttachmentPayload(forwardedName, it.isImage, it.sizeBytes, it.textSnippet)
                },
                scratchpad = context.scratchpad
            )

            var streamedFromCppBrain = false
            try {
                udsClient.streamInference(
                    socketName = context.udsSocketName,
                    envelope = requestEnvelope,
                    hooks = hooksProvider()
                ).collect { chunk ->
                    streamedFromCppBrain = true
                    emit(chunk)
                }
                if (streamedFromCppBrain) return@flow
            } catch (_: BrainUdsUnavailableException) {
                // No external C++ Brain UDS listener yet -> fall through cleanly to sample engine
            }
        }

        fallbackSampleRepo.streamReply(context).collect { emit(it) }
    }

    override suspend fun generateDynamicTabSchema(description: String): String {
        return fallbackSampleRepo.generateDynamicTabSchema(description)
    }

    private fun isCloudModelId(modelId: String): Boolean {
        val normalized = modelId.trim().lowercase()
        if (normalized.endsWith(".gguf")) return false
        return normalized.startsWith("gemini-") ||
            normalized.startsWith("gpt-") ||
            normalized.startsWith("claude-") ||
            normalized.startsWith("deepseek-") ||
            normalized.startsWith("openai:") ||
            normalized.startsWith("anthropic:") ||
            normalized.startsWith("groq:") ||
            normalized.startsWith("openrouter:")
    }
}

/**
 * Sample offline implementation used when Firebase AI Logic and external C++ Brain UDS are not connected.
 * Clearly labels every output as a sample response and surfaces the connection notice.
 */
class OfflineSampleAiRepository : AiRepository {
    override val isFirebaseConnected: Boolean = false

    override fun streamReply(context: AiRequestContext): Flow<String> = flow {
        val ragMatches = if (context.includeRag) {
            findRelevantRagSnippets(context.prompt, context.ragDocs)
        } else ""
        val botName = context.activeBot?.name ?: "Lilith Core"
        val directiveSummary = if (context.activeDirectives.isEmpty()) {
            "None active"
        } else {
            context.activeDirectives.joinToString(", ") { it.name }
        }
        val thermalNote = if (context.thermalThrottled) {
            "\n[THERMAL GUARD] Device temperature elevated — context capped at 2048 tokens."
        } else ""

        val attachmentSummary = if (context.attachments.isNotEmpty()) {
            buildString {
                append("\nAttached Context (${context.attachments.size}):\n")
                context.attachments.forEach { att ->
                    val kind = if (att.isImage) "IMAGE" else "FILE"
                    append("• [$kind] ${att.displayName} (${att.sizeBytes} B)")
                    if (att.textSnippet.isNotBlank()) {
                        append("\n  Snippet: ${att.textSnippet.take(140).replace("\n", " ")}")
                    }
                    append("\n")
                }
            }
        } else ""

        val thinkingHeader = when (context.reasoningMode) {
            "Deep Think" -> "Reasoning: Deep Think (multi-step verification active)\n"
            "Agentic" -> "Reasoning: Agentic Harness Mode (tool & workspace planning active)\n"
            else -> ""
        }

        val skillsSummary = if (context.activeSkills.isEmpty()) {
            "None active"
        } else {
            "${context.activeSkills.size} enabled (${context.activeSkills.take(3).joinToString(", ") { it.triggerCommand }})"
        }

        val modeBody = when (context.mode) {
            "REA" -> """
                [SAMPLE RESPONSE — Firebase AI Logic not connected]
                Mode: REA (Reverse Engineer Anything via rea_wrapper.lua)
                Bot Persona: $botName | Model: ${context.modelId}
                ${thinkingHeader}Active Directives: $directiveSummary | Skills: $skillsSummary$thermalNote$attachmentSummary
                
                Sandbox Pipeline Preview:
                1. Dispatched to Proot Kali (`no-net`, `libseccomp` active)
                2. Command: `node /opt/rea/dist/cli.js --mode=inspect "${context.prompt.take(64)}"`
                3. Sample Findings:
                   - Entry symbols & CFG branches cataloged
                   - Guard against Gotcha #${context.gotchas.firstOrNull()?.id ?: 1}: ${context.gotchas.firstOrNull()?.title ?: "Nominal"}
                
                Note: Live Gemini reasoning over REA stdout/stderr requires enabling Firebase AI Logic in AI Studio.
            """.trimIndent()

            "Craft" -> """
                [SAMPLE RESPONSE — Firebase AI Logic not connected]
                Mode: Craft Anything (linux-aarch64 binary via craft_anything.lua)
                Bot Persona: $botName | Model: ${context.modelId}
                ${thinkingHeader}Active Directives: $directiveSummary | Skills: $skillsSummary$thermalNote$attachmentSummary
                
                Blueprint Synthesis Preview:
                ```json
                {
                  "target": "aarch64-unknown-linux-gnu",
                  "artifact": "${context.prompt.take(40).replace("\"", "'")}",
                  "sandbox": "proot-kali-ephemeral",
                  "status": "SAMPLE_BLUEPRINT"
                }
                ```
                
                Note: Live Gemini synthesis requires enabling Firebase AI Logic in AI Studio.
            """.trimIndent()

            else -> """
                [SAMPLE RESPONSE — Firebase AI Logic not connected]
                Persona: $botName (${context.modelId}) | Directives: $directiveSummary | Skills: $skillsSummary
                ${thinkingHeader.trimEnd()}$thermalNote$attachmentSummary
                
                Request received: "${context.prompt}"
                ${if (ragMatches.isNotEmpty()) "\nLocal RAG Matches (${ragMatches.lines().size}):\n$ragMatches\n" else ""}
                ```kotlin
                // Sample harness dispatch stub (${context.modelId})
                harness.dispatch(mode = "${context.reasoningMode}", attachments = ${context.attachments.size})
                ```
                
                Note: Enable Firebase in AI Studio to connect this prompt pipeline directly to Gemini via Firebase AI Logic.
            """.trimIndent()
        }

        val words = modeBody.split(" ")
        val builder = StringBuilder()
        for ((index, word) in words.withIndex()) {
            if (index > 0) builder.append(" ")
            builder.append(word)
            emit(builder.toString())
            delay(18L)
        }
    }

    override suspend fun generateDynamicTabSchema(description: String): String {
        delay(250L)
        val safeTitle = description.trim().ifBlank { "Custom Telemetry Panel" }.take(32).replace("\"", "'")
        return """
            {
              "title": "$safeTitle",
              "subtitle": "Sample Schema (Enable Firebase for AI-generated layouts)",
              "components": [
                { "type": "metric", "label": "Pipeline State", "value": "READY", "accent": true },
                { "type": "card", "title": "Generated Specification", "body": "Target layout for: $safeTitle" },
                { "type": "progress", "label": "Sandbox Readiness", "progress": 0.72 },
                { "type": "list", "title": "Bound Modules", "items": ["Proot Kali Shell", "AndroidKeyStore Vault", "Watchdog Heartbeat"] },
                { "type": "button", "label": "Execute Sample Action", "action": "RUN_SAMPLE" }
              ]
            }
        """.trimIndent()
    }

    private fun findRelevantRagSnippets(query: String, docs: List<RagDocumentEntity>): String {
        if (docs.isEmpty()) return ""
        val tokens = query.lowercase().split(Regex("\\W+")).filter { it.length >= 3 }.toSet()
        val matched = docs.mapNotNull { doc ->
            val hits = tokens.count { doc.fullText.lowercase().contains(it) || doc.title.lowercase().contains(it) }
            if (hits > 0 || tokens.isEmpty()) "• [${doc.title}] ${doc.contentPreview.take(120)}" else null
        }.take(3)
        return matched.joinToString("\n")
    }
}

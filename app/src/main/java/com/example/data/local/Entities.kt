package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val mode: String, // "Standard", "REA", "Craft"
    val botName: String = "Lilith Core",
    val isQueued: Boolean = false,
    val attachmentsSummary: String = "",
    val imagePath: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "gotcha_entries")
data class GotchaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val errorSignature: String,
    val rootCause: String,
    val mitigationRule: String,
    val sourceTab: String,
    val severity: String = "HIGH",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "rag_documents")
data class RagDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileType: String,
    val uriString: String,
    val chunkCount: Int,
    val sizeBytes: Long,
    val contentPreview: String,
    val fullText: String,
    val indexedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bot_personas")
data class BotPersonaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val roleTitle: String,
    val systemPrompt: String,
    val modelId: String,
    val allowedPluginsCsv: String,
    val isActive: Boolean = false
)

@Entity(tableName = "plugins")
data class PluginEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val version: String,
    val description: String,
    val luaScript: String,
    val isEnabled: Boolean = true,
    val approvalStatus: String = "APPROVED", // APPROVED, PENDING, REJECTED
    val diffRemoved: String = "",
    val diffAdded: String = ""
)

@Entity(tableName = "directive_rules")
data class DirectiveRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // Master Coder, Security Auditor, App Builder, Custom
    val scopeTab: String, // Global, Projects, Terminal, Agent
    val ruleText: String,
    val isEnabled: Boolean = true
)

@Entity(tableName = "dynamic_tabs")
data class DynamicTabEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val iconName: String,
    val jsonSchema: String,
    val createdBy: String = "User",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_profiles")
data class SavedProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val accentHue: Float,
    val accentSaturation: Float,
    val accentValue: Float,
    val avatarStyle: String,
    val startupTab: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "model_configs")
data class ModelConfigEntity(
    @PrimaryKey val id: String,
    val name: String,
    val provider: String, // GGUF Offline, Online API
    val parameterSize: String,
    val quantization: String,
    val isDownloaded: Boolean,
    val isSelected: Boolean,
    val vramEstimateMb: Int
)

@Entity(tableName = "agent_skills")
data class SkillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val description: String,
    val triggerCommand: String,
    val isEnabled: Boolean = true
)

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HarnessDao {
    // Chat Messages
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(msg: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET isQueued = 0 WHERE id = :id")
    suspend fun markMessageDispatched(id: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChat()

    // Gotcha List
    @Query("SELECT * FROM gotcha_entries ORDER BY timestamp DESC")
    fun observeGotchas(): Flow<List<GotchaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGotcha(entry: GotchaEntity): Long

    @Update
    suspend fun updateGotcha(entry: GotchaEntity)

    @Query("DELETE FROM gotcha_entries WHERE id = :id")
    suspend fun deleteGotcha(id: Long)

    // RAG Documents
    @Query("SELECT * FROM rag_documents ORDER BY indexedAt DESC")
    fun observeRagDocuments(): Flow<List<RagDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRagDocument(doc: RagDocumentEntity): Long

    @Query("DELETE FROM rag_documents WHERE id = :id")
    suspend fun deleteRagDocument(id: Long)

    // Bots / Personas
    @Query("SELECT * FROM bot_personas ORDER BY id ASC")
    fun observeBots(): Flow<List<BotPersonaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBot(bot: BotPersonaEntity): Long

    @Query("UPDATE bot_personas SET isActive = (id = :botId)")
    suspend fun setActiveBot(botId: Long)

    @Query("DELETE FROM bot_personas WHERE id = :id")
    suspend fun deleteBot(id: Long)

    // Plugins
    @Query("SELECT * FROM plugins ORDER BY id ASC")
    fun observePlugins(): Flow<List<PluginEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlugin(plugin: PluginEntity): Long

    @Query("UPDATE plugins SET isEnabled = :enabled WHERE id = :id")
    suspend fun setPluginEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE plugins SET approvalStatus = :status, isEnabled = :enabled WHERE id = :id")
    suspend fun updatePluginApproval(id: Long, status: String, enabled: Boolean)

    @Query("DELETE FROM plugins WHERE id = :id")
    suspend fun deletePlugin(id: Long)

    // Directives & Rules
    @Query("SELECT * FROM directive_rules ORDER BY id ASC")
    fun observeDirectives(): Flow<List<DirectiveRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDirective(rule: DirectiveRuleEntity): Long

    @Query("UPDATE directive_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setDirectiveEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM directive_rules WHERE id = :id")
    suspend fun deleteDirective(id: Long)

    // Dynamic Tabs
    @Query("SELECT * FROM dynamic_tabs ORDER BY updatedAt DESC")
    fun observeDynamicTabs(): Flow<List<DynamicTabEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDynamicTab(tab: DynamicTabEntity): Long

    @Query("DELETE FROM dynamic_tabs WHERE id = :id")
    suspend fun deleteDynamicTab(id: Long)

    // Saved Profiles
    @Query("SELECT * FROM saved_profiles ORDER BY createdAt DESC")
    fun observeProfiles(): Flow<List<SavedProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: SavedProfileEntity): Long

    @Query("DELETE FROM saved_profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    // Models
    @Query("SELECT * FROM model_configs ORDER BY provider ASC, name ASC")
    fun observeModels(): Flow<List<ModelConfigEntity>>

    @Query("SELECT id FROM model_configs")
    suspend fun getAllModelIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModel(model: ModelConfigEntity)

    @Query("UPDATE model_configs SET isSelected = (id = :modelId)")
    suspend fun selectModel(modelId: String)

    @Query("UPDATE model_configs SET isDownloaded = :downloaded WHERE id = :modelId")
    suspend fun setModelDownloaded(modelId: String, downloaded: Boolean)

    // Agent Skills
    @Query("SELECT * FROM agent_skills ORDER BY category ASC, id ASC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT COUNT(*) FROM agent_skills")
    suspend fun countSkills(): Int

    @Query("DELETE FROM agent_skills WHERE id NOT IN (SELECT MIN(id) FROM agent_skills GROUP BY name)")
    suspend fun deduplicateSkillsByName()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkill(skill: SkillEntity): Long

    @Query("UPDATE agent_skills SET isEnabled = :enabled WHERE id = :id")
    suspend fun setSkillEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE agent_skills SET isEnabled = :enabled")
    suspend fun setAllSkillsEnabled(enabled: Boolean)

    @Query("DELETE FROM agent_skills WHERE id = :id")
    suspend fun deleteSkill(id: Long)
}

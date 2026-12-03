package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ChatMessageEntity::class,
        GotchaEntity::class,
        RagDocumentEntity::class,
        BotPersonaEntity::class,
        PluginEntity::class,
        DirectiveRuleEntity::class,
        DynamicTabEntity::class,
        SavedProfileEntity::class,
        ModelConfigEntity::class,
        SkillEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class LilithDatabase : RoomDatabase() {
    abstract fun harnessDao(): HarnessDao

    companion object {
        @Volatile
        private var INSTANCE: LilithDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN attachmentsSummary TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_skills` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `triggerCommand` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN imagePath TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): LilithDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LilithDatabase::class.java,
                    "lilith_os_harness.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { seedInitialData(it.harnessDao()) }
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private suspend fun seedInitialData(dao: HarnessDao) {
            dao.insertBot(
                BotPersonaEntity(
                    name = "Lilith Core",
                    roleTitle = "Primary OS Orchestrator",
                    systemPrompt = "You are Lilith-OS, a precision cyberpunk systems agent operating inside a sandboxed Proot Kali harness.",
                    modelId = "gemini-3.8-flash",
                    allowedPluginsCsv = "rea_wrapper.lua,craft_anything.lua,git_autopilot.lua",
                    isActive = true
                )
            )
            dao.insertBot(
                BotPersonaEntity(
                    name = "Viper Sec",
                    roleTitle = "Binary & Seccomp Auditor",
                    systemPrompt = "Perform strict static analysis, ELF symbol inspection, and seccomp sandbox verification using REA CLI.",
                    modelId = "qwen2.5-coder-7b-q4",
                    allowedPluginsCsv = "rea_wrapper.lua,seccomp_guard.lua",
                    isActive = false
                )
            )
            dao.insertBot(
                BotPersonaEntity(
                    name = "Forge Architect",
                    roleTitle = "Craft Anything Synthesizer",
                    systemPrompt = "Scaffold clean, modular Rust, Kotlin, and TypeScript artifacts via Craft Anything inside the ephemeral sandbox.",
                    modelId = "gemini-3.8-flash",
                    allowedPluginsCsv = "craft_anything.lua,git_autopilot.lua",
                    isActive = false
                )
            )

            // Pre-configured Lua wrapper plugins (REA & Craft Anything + Cordis + Pending AI proposal)
            dao.insertPlugin(
                PluginEntity(
                    name = "rea_wrapper.lua",
                    category = "REA (Reverse Engineer Anything)",
                    version = "1.4.0",
                    description = "Sandboxed Proot CLI bridge to github.com/morluto/rea (Node.js/TS). Captures stdout/stderr AST & disassembly summaries.",
                    luaScript = """
                        -- Cordis-style Lua Wrapper for REA inside Proot Kali
                        local proot = require("lilith.proot")
                        function run_rea(target_path, mode)
                          local cmd = string.format("proot-distro login kali -- node /opt/rea/dist/cli.js --mode=%s %q", mode or "inspect", target_path)
                          local stdout, stderr, code = proot.exec_sandboxed(cmd, { net = false, timeout_ms = 15000 })
                          return { exit = code, output = stdout, err = stderr }
                        end
                    """.trimIndent(),
                    isEnabled = true,
                    approvalStatus = "APPROVED"
                )
            )
            dao.insertPlugin(
                PluginEntity(
                    name = "craft_anything.lua",
                    category = "Craft Anything",
                    version = "0.9.2",
                    description = "Executes pre-compiled linux-aarch64 Craft Anything binary (github.com/storytold/craft-anything) inside Proot.",
                    luaScript = """
                        -- Cordis-style Lua Wrapper for Craft Anything (aarch64 binary)
                        local proot = require("lilith.proot")
                        function craft_blueprint(spec_json)
                          local cmd = string.format("proot-distro login kali -- /usr/local/bin/craft-anything --spec %q", spec_json)
                          return proot.exec_sandboxed(cmd, { net = false, mem_mb = 512 })
                        end
                    """.trimIndent(),
                    isEnabled = true,
                    approvalStatus = "APPROVED"
                )
            )
            dao.insertPlugin(
                PluginEntity(
                    name = "inotify_git_sync.lua",
                    category = "Zero-Copy & Git",
                    version = "1.1.0",
                    description = "Watches workspace changes and stages non-destructive Git commits.",
                    luaScript = """
                        local fs = require("lilith.inotify")
                        fs.watch("/workspace", function(event, path)
                          if event == "CLOSE_WRITE" then git.stage(path) end
                        end)
                    """.trimIndent(),
                    isEnabled = true,
                    approvalStatus = "PENDING",
                    diffRemoved = "timeout_ms = 5000\nauto_push = false",
                    diffAdded = "timeout_ms = 12000\nauto_push = true\nbranch = \"lilith/autogen\""
                )
            )

            // Directives & Rules presets
            dao.insertDirective(
                DirectiveRuleEntity(
                    name = "Master Coder",
                    category = "Master Coder",
                    scopeTab = "Global",
                    ruleText = "Enforce modular clean architecture, explicit error propagation, zero silent catches, and deterministic state transitions.",
                    isEnabled = true
                )
            )
            dao.insertDirective(
                DirectiveRuleEntity(
                    name = "Security Auditor",
                    category = "Security Auditor",
                    scopeTab = "Terminal",
                    ruleText = "Block untrusted network egress inside Proot sandbox; enforce libseccomp syscall allowlist and Android Keystore secret isolation.",
                    isEnabled = true
                )
            )
            dao.insertDirective(
                DirectiveRuleEntity(
                    name = "App Builder (C++/Kotlin Strict)",
                    category = "App Builder",
                    scopeTab = "Projects",
                    ruleText = "When editing in Projects tab, prefer RAII/coroutines, avoid blocking UI threads, and auto-generate CI/CD verification steps.",
                    isEnabled = false
                )
            )

            // Initial Gotcha List entries
            dao.insertGotcha(
                GotchaEntity(
                    title = "Proot DNS Resolv.conf Drift",
                    errorSignature = "EAI_AGAIN / Temporary failure in name resolution inside Kali rootfs",
                    rootCause = "Android private DNS resets /etc/resolv.conf when switching cellular/Wi-Fi.",
                    mitigationRule = "Bind-mount generated resolv.conf (1.1.1.1 / 8.8.8.8) on proot session boot.",
                    sourceTab = "Terminal",
                    severity = "MEDIUM"
                )
            )
            dao.insertGotcha(
                GotchaEntity(
                    title = "Thermal Throttling Context Overflow",
                    errorSignature = "THERMAL_STATUS_SEVERE during 8K context GGUF inference",
                    rootCause = "Sustained FP16/Q4_K_M matrix load pushed SoC skin temp above threshold.",
                    mitigationRule = "Downclock max context from 8192 to 2048 tokens and yield 150ms between chunks.",
                    sourceTab = "Watchdog",
                    severity = "HIGH"
                )
            )

            // Initial Dynamic Tab JSON Schema
            dao.insertDynamicTab(
                DynamicTabEntity(
                    title = "Swarm Telemetry HUD",
                    iconName = "hub",
                    createdBy = "Lilith Core",
                    jsonSchema = """
                        {
                          "title": "Swarm Telemetry HUD",
                          "subtitle": "Declarative JSON UI Schema v1",
                          "components": [
                            { "type": "metric", "label": "Sandbox Isolation", "value": "SECCOMP + NO_NET", "accent": true },
                            { "type": "progress", "label": "RAG Vector Index Readiness", "progress": 0.84 },
                            { "type": "card", "title": "Active Bridge Topology", "body": "Unix Domain Socket + SCM_RIGHTS zero-copy descriptor channel standing by." },
                            { "type": "list", "title": "Loaded Toolchain Hooks", "items": ["rea_wrapper.lua -> /opt/rea", "craft_anything.lua -> /usr/local/bin/craft-anything", "gotcha_guard -> SQLite"] },
                            { "type": "button", "label": "Trigger Sandbox Health Check", "action": "RUN_HEALTH_CHECK" }
                          ]
                        }
                    """.trimIndent()
                )
            )

            // Initial Model Catalog
            dao.insertModel(
                ModelConfigEntity(
                    id = "gemini-3.8-flash",
                    name = "Gemini 3.8 Flash (Firebase AI Logic)",
                    provider = "Online API",
                    parameterSize = "Cloud Frontier",
                    quantization = "App Check Attested",
                    isDownloaded = true,
                    isSelected = true,
                    vramEstimateMb = 0
                )
            )
            dao.insertModel(
                ModelConfigEntity(
                    id = "qwen2.5-coder-7b-q4",
                    name = "Qwen 2.5 Coder 7B Instruct",
                    provider = "GGUF Offline",
                    parameterSize = "7.6B",
                    quantization = "Q4_K_M",
                    isDownloaded = true,
                    isSelected = false,
                    vramEstimateMb = 4450
                )
            )
            dao.insertModel(
                ModelConfigEntity(
                    id = "llama-3.2-3b-q4",
                    name = "Llama 3.2 3B Mobile",
                    provider = "GGUF Offline",
                    parameterSize = "3.2B",
                    quantization = "Q4_K_S",
                    isDownloaded = false,
                    isSelected = false,
                    vramEstimateMb = 1950
                )
            )
            dao.insertModel(
                ModelConfigEntity(
                    id = "deepseek-r1-distill-1.5b",
                    name = "DeepSeek R1 Distill 1.5B",
                    provider = "GGUF Offline",
                    parameterSize = "1.5B",
                    quantization = "Q5_K_M",
                    isDownloaded = false,
                    isSelected = false,
                    vramEstimateMb = 1280
                )
            )
        }
    }
}

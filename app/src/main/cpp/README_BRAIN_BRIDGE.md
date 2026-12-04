# Lilith-OS Brain Entry Point Contract

This Android Harness exposes a dedicated entry point for your external **C++17/20 Lilith-OS Brain** repository.

## 1. Live Unix Domain Socket (UDS) Bridge (Active Now)
`UnixDomainBrainClient` connects over Android `LocalSocket` to:
- **Abstract namespace:** `@lilith_brain_uds` (default, configurable in *Settings -> AI & Brain*)
- **Filesystem fallback:** `<app_files_dir>/lilith_brain.sock`

Messages use newline-delimited JSON (**NDJSON**):

### Harness -> Brain
- `{"type":"PING"}`
- `{"type":"INFER_REQUEST","requestId":"...","prompt":"...","mode":"Standard|REA|Craft","reasoningMode":"Fast|Deep Think|Agentic","modelId":"gemini-2.5-flash|gpt-4o|claude-sonnet-4-5|groq:...|openrouter:...|deepseek-chat|*.gguf","swarmMode":"Relay|Parallel|Hybrid|Failover","soulBanterEnabled":false,"thermalThrottled":false,"allowDeviceActions":false,"harnessTab":"avatar_chat|agent_chat|coding|projects","soulPreset":"velvet-vixen","witMode":"Dark Humor","activeProjectName":"...","workspaceRoot":"/path/to/active/project","loopBreakerMaxAttempts":3,"activeBotName":"...","activeDirectives":[...],"activeSkills":[...],"ragSnippets":[...],"gotchas":[...],"attachments":[{"displayName":"/local/path/for/libmtmd.jpg","isImage":true,...}],"scratchpad":"..."}`
- `{"type":"VAULT_SECRET_RESPONSE","alias":"GEMINI_API_KEY|OPENAI_API_KEY|ANTHROPIC_API_KEY|GROQ_API_KEY|OPENROUTER_API_KEY|DEEPSEEK_API_KEY|GITHUB_PAT","secret":"...","found":true}`
- `{"type":"ACTION_RESPONSE","requestId":"...","actionId":"...","actionType":"...","approved":true,"ok":true,"observation":"...","screenshotPath":"/tmp/lilith_os/screen_capture.png"}`
- `{"type":"VOICE_PREWARM","botName":"...","modelId":"...","thermalThrottled":false}`
- `{"type":"HARNESS_ACTIVITY","building":true,"charging":false}`
- `{"type":"CANCEL_TASK","requestId":"..."}`

### Brain -> Harness
- `{"type":"PONG","engine":"lilith-cpp-brain","version":"1.0"}`
- `{"type":"TASK_STARTED","detail":"llama.cpp mmap context loaded"}`
- `{"type":"TASK_HEARTBEAT","detail":"TTS_CLAUSE_READY[pitch=1.08,tempo=1.02,pauseMs=120]: Hey there."}` (or KV cache status)
- `{"type":"TOKEN_DELTA","delta":"partial text..."}`
- `{"type":"VAULT_SECRET_REQUEST","alias":"GEMINI_API_KEY"}` (blind Keystore lookup; returns `found:false` immediately if unset)
- `{"type":"ACTION_REQUEST","requestId":"...","actionId":"...","actionType":"screen_dump|screen_tap|web_click|web_fetch","target":"...","textOrUrl":"...","x":-1,"y":-1}`
- `{"type":"IMAGE_GENERATED","requestId":"...","modelPath":"...","imagePath":"/tmp/lilith_os/generated/<id>.png","width":512,"height":512,"prompt":"..."}`
- `{"type":"WORKSPACE_WRITE","path":"src/main.cpp","content":"..."}` (write file directly into active `workspaceRoot`)
- `{"type":"WORKSPACE_REFRESH"}` (reload tree after Brain writes files directly to `workspaceRoot`)
- `{"type":"DYNAMIC_TAB_SCHEMA","title":"...","schemaJson":"{...}"}` (`ctx.tab`)
- `{"type":"SCRATCHPAD_UPDATE","text":"..."}` (Shared Blackboard sync)
- `{"type":"GOTCHA_RECORD","title":"...","errorSignature":"...","rootCause":"...","mitigationRule":"...","severity":"HIGH"}`
- `{"type":"TASK_COMPLETED","detail":"done"}`
- `{"type":"TASK_FAILED","error":"Loop Breaker halted after 3 attempts"}`

## 2. Optional Compile-Time NDK/JNI Submodule (Android Studio)
When building locally with Android NDK + CMake installed:
1. Add your separate Brain repo as a Git submodule at `app/src/main/cpp/brain`.
2. Implement `lilith_brain_abi.h` in your Brain repo.
3. Add `externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }` in `app/build.gradle.kts` to compile the Brain directly into the APK at build time (Play Policy compliant—avoid downloading `.so` binaries at runtime).

# Lilith-OS Brain Entry Point Contract

This Android Harness exposes a dedicated entry point for your external **C++17/20 Lilith-OS Brain** repository.

## 1. Live Unix Domain Socket (UDS) Bridge (Active Now)
`UnixDomainBrainClient` connects over Android `LocalSocket` to:
- **Abstract namespace:** `@lilith_brain_uds` (default, configurable in *Settings -> AI & Brain*)
- **Filesystem fallback:** `<app_files_dir>/lilith_brain.sock`

Messages use newline-delimited JSON (**NDJSON**):

### Harness -> Brain
- `{"type":"PING"}`
- `{"type":"INFER_REQUEST","requestId":"...","prompt":"...","mode":"Standard|REA|Craft","reasoningMode":"Fast|Deep Think|Agentic","modelId":"...","swarmMode":"Relay|Parallel|Hybrid|Failover","soulBanterEnabled":false,"thermalThrottled":false,"allowDeviceActions":false,"activeProjectName":"...","workspaceRoot":"/path/to/active/project","loopBreakerMaxAttempts":3,"activeBotName":"...","activeDirectives":[...],"activeSkills":[...],"ragSnippets":[...],"gotchas":[...],"attachments":[...],"scratchpad":"..."}`
- `{"type":"VAULT_SECRET_RESPONSE","alias":"GITHUB_PAT","secret":"...","found":true}`
- `{"type":"ACTION_RESPONSE","requestId":"...","actionId":"...","actionType":"...","approved":true,"ok":true,"observation":"...","screenshotPath":"/tmp/lilith_os/screen_capture.png"}`
- `{"type":"VOICE_PREWARM","botName":"...","modelId":"...","thermalThrottled":false}`
- `{"type":"HARNESS_ACTIVITY","building":true,"charging":false}`
- `{"type":"CANCEL_TASK","requestId":"..."}`

### Brain -> Harness
- `{"type":"PONG","engine":"lilith-cpp-brain","version":"1.0"}`
- `{"type":"TASK_STARTED","detail":"llama.cpp mmap context loaded"}`
- `{"type":"TASK_HEARTBEAT","detail":"KV cache eval 42 t/s"}`
- `{"type":"TOKEN_DELTA","delta":"partial text..."}`
- `{"type":"VAULT_SECRET_REQUEST","alias":"ANTHROPIC_KEY"}` (blind Keystore lookup)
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

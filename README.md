# Lilith-OS (Android Harness)

**Lilith-OS** is a native Kotlin + Jetpack Compose cyberpunk AI agent harness for Android (`arm64-v8a`). It pairs an OLED-optimized, Material 3 mobile interface—featuring a 3D radial dashboard, Filament 3D avatar stage, full-duplex voice mode, encrypted API vault, local RAG/Gotcha memory, and multi-project workspace tools—with the companion native C++ daemon (**[Lilith-OS-Brain-](https://github.com/arrBisto/Lilith-OS-Brain-)**) and direct HTTPS cloud LLM streaming.

---

## Architecture Overview

Lilith-OS is split into two repositories that package together into **one installable APK** during CI:

1. **Android Harness (this repo — `arrBisto/Lilith-OS`)**
   - Handles all UI, audio/speech I/O, 3D Filament rendering, Room database persistence, DataStore settings, `AndroidKeyStore` AES-256-GCM secrets vault, SAF/Photo Picker access, GitHub sync, and direct cloud LLM streaming.
2. **Native C++ Brain (`arrBisto/Lilith-OS-Brain-`)**
   - Distributed as prebuilt ARM64 release assets:
     - `liblilith_brain.so` → packaged into `app/src/main/jniLibs/arm64-v8a/`
     - `setup_wizard_proot.sh` → packaged into `app/src/main/assets/` and automatically extracted/chmodded into app `filesDir` (`setup_wizard_proot.sh` and `scripts/setup_wizard_proot.sh`) on startup.
   - Communicates with the Android harness over a newline-delimited JSON (NDJSON) Unix Domain Socket (`@lilith_brain_uds`, with `filesDir/lilith_brain_uds.sock` fallback).

Keeping the C++ Brain separate avoids slow NDK rebuilds on every UI or Kotlin change while still shipping a single ready-to-install APK.

---

## Inference Routing Order

Every prompt from **AI Chat**, **Agent / Workspace**, **Voice Mode**, and **Avatar Mode** flows through `HybridBrainAiRepository`:

1. **Local C++ Brain UDS (when enabled)**
   - Before sending a local model prompt, the harness pings `@lilith_brain_uds` and automatically attempts to start `liblilith_brain.so` if `autoLaunchBrainOnStartup` is enabled.
   - Streams `TOKEN_DELTA` events and processes live hooks (`TASK_STARTED`, `TASK_HEARTBEAT`, `TTS_CLAUSE_READY`, `TTS_AUDIO_FRAME`, `VAULT_SECRET_REQUEST`, `DYNAMIC_TAB_SCHEMA`, `SCRATCHPAD_UPDATE`, `GOTCHA_RECORD`, `ACTION_REQUEST`, `IMAGE_GENERATED`, `WORKSPACE_WRITE`, `SKILLS_CATALOG`, `APK_OK`, `TASK_COMPLETED`, `TASK_FAILED`).
2. **Direct Cloud HTTPS Streaming (`CloudLlmClient`)**
   - Used immediately for Online API models or when local Brain UDS is offline and **API-to-GGUF Offline Failover** is enabled.
   - Reads keys directly from the encrypted `AndroidKeyStore` Vault (case-insensitive alias lookup).
   - Supports SSE (`text/event-stream`) streaming with non-streaming JSON fallback and surfaces real HTTP/API error messages instead of silent mock text.
   - **Automatic OpenRouter Fallback:** If a specific provider key is absent (e.g., `GEMINI_API_KEY`, `ANTHROPIC_API_KEY`, `OPENAI_API_KEY`, `DEEPSEEK_API_KEY`) but `OPENROUTER_API_KEY` is saved, the harness automatically maps and routes the request through OpenRouter (`openrouter:auto` → `openrouter/auto`, `gemini-2.5-flash` → `google/gemini-2.5-flash`, etc.).
3. **Standby Sample Fallback (`OfflineSampleAiRepository`)**
   - Only triggered when neither C++ Brain UDS nor any matching Vault API key is available. Clearly labels output as `[SAMPLE RESPONSE — Brain UDS & Cloud API Offline]` and prints Brain diagnostic output + setup instructions.

---

## App Modules & Screens

The app boots through a short **Splash Screen** and **First-Run Setup Wizard**, then opens the customizable **3D Radial Dashboard** with two orbital rings linking 14 modules:

| Tab | Ring (Default) | Description |
| --- | --- | --- |
| **AI Chat** | Inner | Offline GGUF / Online Cloud toggle, model dropdown, reasoning mode (`Fast`, `Deep Think`, `Agentic`), `@RAG` context toggle, device-actions toggle, zero-permission Photo Picker & SAF document attachments, speech dictation, TTS playback, export/copy/regenerate/stop controls, and dynamic Brain/Cloud status banners. |
| **Agent / Workspace** | Inner | Shared scratchpad / active notes, command palette (swipe down), mode switcher (`Standard`, `REA`, `Craft`), memory `/compact`, queued prompt handling during Brain tasks, and swarm trigger. |
| **Voice Mode** | Inner | Full-duplex voice interface with `SpeechRecognizer` RMS-driven equalizer canvas, Android `TextToSpeech` + `WavAudioQueuePlayer` clause/frame playback, barge-in cancellation, optional keep-screen-on, and quick jump to 3D Avatar mode. |
| **Avatar Mode** | Inner | Interactive **Filament 1.68.5** 3D stage supporting `.glb`, `.gltf` (with external resource resolution), and `.vrm` models. Includes pinch-to-zoom, two-finger pan, lip-sync & morph-target animation, push-to-talk and open voice chat, emotion/soul presets, wit modes, voice catalog (11 voices), optional NSFW toggle, and a clean Settings overlay. |
| **Projects & Git** | Inner | Multi-project workspace manager, file browser/editor with inotify event feed, CI/CD YAML generator, and GitHub sync (browse repos, clone, pull, push, create remote repos, commit/workflow feed). |
| **Proot Terminal** | Inner | Console UI for the isolated Kali Linux (`aarch64`) Proot sandbox. Supports built-in local commands (`help`, `ls`, `cat <path>`, `brain-logs`, `seccomp-status`, `clear`) and forwards shell commands over Brain UDS when connected. |
| **Lua Plugins** | Inner | Manage, toggle, approve, and add Lua plugin bridges. |
| **Agent Skills** | Inner | Enable/disable built-in skills (`/rea`, `/craft`, `/proot`, `seccomp`, `/git`, `/audit`, `@rag`, `@gotcha`, `@vault`, `+attach`, `@tts`, `/swarm`, `/ui`), add custom skills, and sync/run remote skill catalogs from the Brain. |
| **Models** | Outer | Manage seeded Offline GGUF and Online Cloud models, scan local `.gguf` files, add custom model IDs, and inspect the **Online Token Pool** with live provider quota/balance verification and inline Vault API key entry. |
| **Gotcha List** | Outer | Captures Brain crash/exit signatures, loop-breaker warnings, root causes, and mitigation rules injected into future agent prompts. |
| **Knowledge Base (RAG)** | Outer | Import documents or add manual notes for local retrieval-augmented context injection. |
| **Bots / Agents** | Outer | Create, switch, and delete specialized agent personas with custom system prompts, models, and allowed plugin lists. |
| **Dynamic Tabs** | Outer | Declarative JSON UI panels generated via presets or Brain `DYNAMIC_TAB_SCHEMA` events (metrics, cards, SVG graphs, progress bars, lists, buttons, and APK install hooks). |
| **Settings** | Outer | Searchable hub for language, startup tab, haptics, HSV neon accent theming, profiles, directives, GitHub Device Flow / PAT sign-in, AI & Brain UDS config (socket name, auto-launch, manual launch/stop, failover, swarm defaults), encrypted Vault & Security, dashboard orbital ring customization, folder mapping, and foreground Wake Management. |

---

## Supported Cloud API Keys (Vault Aliases)

Add any of the following aliases in **Settings → Vault & Security** (or inline in **Models → Online Token Pool**). Secrets are encrypted at rest with **AndroidKeyStore AES-256-GCM** and never hardcoded into the APK.

| Vault Alias | Provider | Notes |
| --- | --- | --- |
| `OPENROUTER_API_KEY` | OpenRouter | Also acts as automatic fallback for other cloud model IDs when provider-specific keys aren't set. |
| `GEMINI_API_KEY` | Google Gemini | Direct `generativelanguage.googleapis.com` API + live model context probe. |
| `OPENAI_API_KEY` | OpenAI | OpenAI-compatible SSE streaming. |
| `ANTHROPIC_API_KEY` | Anthropic Claude | Direct Messages API. |
| `GROQ_API_KEY` | Groq Cloud | Ultra-fast OpenAI-compatible SSE streaming. |
| `DEEPSEEK_API_KEY` | DeepSeek | Direct streaming + balance probe. |
| `GITHUB_PAT` | GitHub | Used by **Projects & Git** and account status sync (also configurable via Device Flow sign-in). |

---

## Local Models & 3D Avatar Storage

Default scanned directories (configurable via SAF folder mapping in **Setup Wizard** or **Settings**):

- **Offline GGUF Models:** `/storage/emulated/0/Download/Ai offline models`
  - Supported extension: `.gguf`
  - Tap **Scan Local Models** in the **Models** tab after adding new files (requires **All Files Access** on Android 11+).
- **3D Avatars:** `/storage/emulated/0/Download/vrm models`
  - Supported extensions: `.glb`, `.gltf` (including subfolder texture/bin resolution), `.vrm`
  - **Safeguards:**
    - Deduplicates Android case-insensitive FUSE storage aliases (`vrm models` vs. `VRM Models`) via lowercased canonical paths.
    - Disambiguates duplicate filenames across subfolders (e.g., `CyberGirl/scene.gltf`).
    - Loads models in a single `LaunchedEffect` using direct native buffers and `android:largeHeap="true"` to prevent Compose recomposition crash loops and OOMs on large `.vrm` morph-target rigs.
    - Uses a pending-load crash guard (`avatarLoadPending`): if the app closes unexpectedly while loading an avatar, the next launch skips that model and restores the Hologram Rig safely.

---

## Tech Stack & Key Dependencies

Defined in `gradle/libs.versions.toml` and `app/build.gradle.kts`:

- **Language & Build:** Kotlin `2.4.21`, AGP `9.1.1`, KSP `2.3.14`, Gradle Kotlin DSL, Java `11` (JDK `21` in CI)
- **SDK Levels:** `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`, `applicationId = com.aistudio.lilithos.k7m2vx`
- **UI:** Jetpack Compose (`compose-bom 2024.09.00`), Material 3, Navigation Compose `2.8.9`, Coil `2.7.0`, edge-to-edge OLED theme
- **3D Rendering:** Google Filament `1.68.5` (`filament-android`, `filament-utils-android`, `gltfio-android`)
- **State & Storage:** Lifecycle ViewModel/Compose `2.8.7`, Room `2.7.0`, DataStore Preferences `1.1.7`
- **Networking & Serialization:** OkHttp `4.10.0`, Retrofit `2.12.0`, Moshi `1.15.2` (with codegen)
- **Concurrency:** Kotlinx Coroutines `1.10.2`
- **Testing:** JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test (no emulator required)
- **Native Packaging:** `packaging.jniLibs.useLegacyPackaging = true` and `android:extractNativeLibs="true"` so `liblilith_brain.so` is directly executable from `nativeLibraryDir`.

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:

- `INTERNET`, `ACCESS_NETWORK_STATE` — Cloud LLM APIs, GitHub sync, and quota checks.
- `RECORD_AUDIO` — Runtime permission requested only when starting Voice Mode / Avatar speech capture.
- `POST_NOTIFICATIONS` — Foreground service notifications for long-running Brain/Swarm/Proot tasks.
- `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` — Haptics and wake-lock management.
- `MANAGE_EXTERNAL_STORAGE` — Optional all-files access for reading user-managed `.gguf` and `.vrm`/`.glb`/`.gltf` folders in Downloads (personal sideloaded builds).
- `REQUEST_INSTALL_PACKAGES` — Optional APK install prompt for locally compiled artifacts.
- **Photo & File Attachments** use Android's zero-permission Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument`).
- **Accessibility Service (`LilithAccessibilityService`)** is optional and off by default; any C++ Brain `ACTION_REQUEST` (`screen_dump`, `screen_tap`, `web_click`, `web_fetch`) shows a user confirmation dialog (`Approve Action` / `Deny`) before executing.

---

## Project Structure

```text
.
├── .github/workflows/
│   └── build-release-apk.yml     # Pulls prebuilt Brain assets, runs tests, builds & publishes APKs
├── app/src/main/
│   ├── AndroidManifest.xml       # Permissions, services, FileProvider, largeHeap
│   ├── assets/                   # setup_wizard_proot.sh (downloaded in CI)
│   ├── jniLibs/arm64-v8a/        # liblilith_brain.so (downloaded in CI)
│   └── java/com/example/
│       ├── MainActivity.kt       # Compose entry point, navigation & action approval dialog
│       ├── data/
│       │   ├── ai/               # BrainProcessManager, UnixDomainBrainClient, BrainBridgeProtocol,
│       │   │                     # CloudLlmClient, OnlineTokenPoolManager, AiRepository
│       │   ├── github/           # GitHub REST API service
│       │   ├── local/            # Room DB, DAO, Entities, DataStore prefs, KeystoreVaultManager
│       │   └── workspace/        # ProotWorkspaceManager, SafPathResolver
│       ├── service/              # HarnessKeepAwakeService, LilithAccessibilityService,
│       │                         # SystemTelemetryMonitor, WavAudioQueuePlayer, WebActionExecutor, ApkInstaller
│       └── ui/
│           ├── HarnessViewModel.kt
│           ├── GitHubSyncCoordinator.kt
│           ├── components/       # CyberChrome, FilamentAvatarStage, OnlineApiKeysAndTokensCard
│           ├── model/            # HarnessRoutes
│           ├── screens/          # Splash, Setup, Dashboard, Chat, Core, Avatar, Engineering, Knowledge, Skills, Settings
│           └── theme/            # OLED cyberpunk Material 3 theme
└── app/src/test/java/com/example/
    └── ExampleRobolectricTest.kt # UI, SAF resolver, asset staging & CloudLlmClient tests
```

---

## Automated Build & Release (GitHub Actions)

Every push to `main`/`master`, tag matching `v*`, pull request, or manual `workflow_dispatch` runs `.github/workflows/build-release-apk.yml`:

1. Downloads prebuilt `liblilith_brain.so` and `setup_wizard_proot.sh` from `arrBisto/Lilith-OS-Brain-` latest release, marks them executable, and validates `liblilith_brain.so` is an `ELF 64-bit aarch64` binary.
2. Sets up JDK 21 and Gradle cache.
3. Decodes `debug.keystore` from `debug.keystore.base64` (for consistent in-place debug APK upgrades) and optionally decodes `my-upload-key.jks` if release signing secrets are configured.
4. Runs `./gradlew :app:testDebugUnitTest`.
5. Builds `Lilith-OS-debug.apk` (and `Lilith-OS-release.apk` when signing secrets exist) plus `SHA256SUMS.txt`.
6. Uploads workflow artifacts (30-day retention) and publishes to GitHub Releases (`latest` tag on branch pushes, or matching `v*` tag).

### Optional Repository Secrets (Signed Release APK)

To also generate `Lilith-OS-release.apk` in GitHub Actions, add:

- `RELEASE_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

### Local Development Commands

```bash
# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest --no-daemon --console=plain

# Build debug APK
./gradlew :app:assembleDebug --no-daemon --console=plain
```

> **Note:** To run the native C++ Brain locally when building outside GitHub Actions, place `liblilith_brain.so` in `app/src/main/jniLibs/arm64-v8a/` and `setup_wizard_proot.sh` in `app/src/main/assets/`. Without them, the harness still compiles and runs cleanly using direct Cloud Vault API keys or standby sample mode.

---

## Troubleshooting

- **Offline `.gguf` model shows standby/sample reply (or fails over to OpenRouter):**
  1. Open **Proot Terminal** and run `brain-logs` to inspect native `liblilith_brain.so` stdout/stderr.
  2. Run `seccomp-status` to check daemon running state and UDS link status (`STANDBY`, `CONNECTED`, `STREAMING`, `FAILED`).
  3. Confirm **All Files Access** is granted and your `.gguf` file is inside `/storage/emulated/0/Download/Ai offline models`.
  4. Check **Settings → AI & Brain** to verify the socket name (`lilith_brain_uds`), enable auto-launch, or tap launch manually.
- **Online Cloud model asks for a key or returns an API error:**
  - Verify `OPENROUTER_API_KEY` (or the provider's exact alias) is saved in **Settings → Vault & Security**.
  - Open **Models → Online Token Pool** and tap **Check Quotas** to test key validity live.
- **3D avatar closes the app or renders incorrectly:**
  - Reopening the app after a crash automatically clears the pending avatar and restores the Hologram Rig.
  - Use a two-finger pinch to zoom and a two-finger drag to pan the avatar vertically/horizontally.

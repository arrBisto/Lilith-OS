package com.example

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LilithDatabase
import com.example.data.workspace.SafPathResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  private fun advanceTimeAndWait(ms: Long) {
    composeRule.mainClock.advanceTimeBy(ms)
    shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    Thread.sleep(minOf(ms, 250L))
    composeRule.waitForIdle()
  }

  @Test
  fun `app name matches Lilith-OS`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Lilith-OS", appName)
  }

  @Test
  fun `splash advances to wizard and dashboard and core tabs render cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Skip splash by tapping and draining IO/DataStore
    composeRule.onNodeWithText("TAP TO SKIP BOOT SEQUENCE").assertIsDisplayed().performClick()
    for (i in 1..6) {
      advanceTimeAndWait(200L)
      if (composeRule.onAllNodesWithTag("grant_permissions_button").fetchSemanticsNodes().isNotEmpty() ||
        composeRule.onAllNodesWithTag("dashboard_center_hub").fetchSemanticsNodes().isNotEmpty()
      ) {
        break
      }
    }

    if (composeRule.onAllNodesWithTag("grant_permissions_button").fetchSemanticsNodes().isNotEmpty()) {
      composeRule.onNodeWithTag("wizard_list").performScrollToNode(hasTestTag("wizard_launch_button"))
      composeRule.onNodeWithTag("wizard_launch_button").assertIsDisplayed().performClick()
      for (i in 1..15) {
        advanceTimeAndWait(350L)
        if (composeRule.onAllNodesWithTag("dashboard_center_hub").fetchSemanticsNodes().isNotEmpty()) {
          break
        }
      }
    }

    // Dashboard centerpiece and live UDS status badge are live and responsive
    composeRule.onNodeWithTag("dashboard_center_hub").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_uds_badge").assertIsDisplayed()

    // Verify skills didn't duplicate on startup & new Cloud + SD/Draft/Failover GGUF models are seeded
    val (skillCount, seededModels) = runBlocking {
      val dao = LilithDatabase.getInstance(context).harnessDao()
      dao.countSkills() to dao.getAllModelIds().toSet()
    }
    assertEquals(13, skillCount)
    assertEquals(true, seededModels.contains("anything-v5.q4_1.gguf"))
    assertEquals(true, seededModels.contains("gemini-2.5-flash"))
    assertEquals(true, seededModels.contains("claude-sonnet-4-5"))
    assertEquals(true, seededModels.contains("Dolphin3.0-Qwen2.5-3b-Q4_K_M.gguf"))
    assertEquals(true, seededModels.contains("qwen2.5-0.5b-Q8_0.gguf"))

    // Skills tab
    composeRule.onNodeWithTag("orbital_node_skills").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("skills_enable_all_button").assertIsDisplayed()
    composeRule.onNodeWithTag("refresh_remote_skills_button").assertIsDisplayed()
    composeRule.onNodeWithTag("filter_blender_remote_skills_chip").assertIsDisplayed()

    // Back to Dashboard -> Dynamic Tabs (Inline SVG & Brain tool presets)
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_dynamictabs").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dynamic_tab_presets_row").assertIsDisplayed()
    composeRule.onNodeWithText("Maths Graph & Solver").performClick()
    for (i in 1..15) {
      advanceTimeAndWait(200L)
      if (composeRule.onAllNodesWithTag("dynamic_svg_card").fetchSemanticsNodes().isNotEmpty()) {
        break
      }
    }
    composeRule.onNodeWithTag("dynamic_tabs_list").performScrollToNode(hasTestTag("dynamic_svg_card"))
    composeRule.onNodeWithTag("dynamic_svg_card").assertIsDisplayed()
    composeRule.onNodeWithTag("dynamic_tabs_list").performScrollToNode(hasTestTag("dynamic_btn_solveBtn"))
    composeRule.onNodeWithTag("dynamic_btn_solveBtn").assertIsDisplayed()

    // Back to Dashboard -> Chat tab
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_center_hub").assertIsDisplayed()
    composeRule.onNodeWithTag("orbital_node_chat").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chatbox_send_button").assertIsDisplayed()
    composeRule.onNodeWithText("Actions: OFF").assertIsDisplayed()
    composeRule.onNodeWithTag("chat_compact_memory_chip").performScrollTo().assertIsDisplayed()

    // Back to Dashboard -> Avatar tab (verifies clean stage, talk button, Settings button below Home, and Settings overlay)
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_avatar").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("avatar_stage_container").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_renderer_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_push_to_talk_button").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_quick_voice_action").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_settings_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("avatar_settings_overlay").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_3d_model_dropdown").assertIsDisplayed()
    composeRule.onNodeWithTag("reset_avatar_zoom_button").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_ai_model_dropdown").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_soul_preset_strip").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_voice_dropdown").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_lilith_nsfw_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Lilith NSFW").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_lilith_nsfw_option").performClick()
    for (i in 1..15) {
      advanceTimeAndWait(150L)
      if (composeRule.onAllNodesWithText("LILITH NSFW • ALL 40 EMOTIONS & PERSONALITIES").fetchSemanticsNodes().isNotEmpty()) {
        break
      }
    }
    composeRule.onNodeWithText("LILITH NSFW • ALL 40 EMOTIONS & PERSONALITIES").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_open_voice_chat_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("close_avatar_settings_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    // Back to Dashboard -> Models tab (Online Token Pool & Inline API Key addition)
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_models").performClick()
    for (i in 1..15) {
      advanceTimeAndWait(150L)
      if (composeRule.onAllNodesWithText("0/11 models active").fetchSemanticsNodes().isNotEmpty()) {
        break
      }
    }
    composeRule.onNodeWithTag("scan_local_models_button").assertIsDisplayed()
    composeRule.onNodeWithTag("add_custom_model_button").assertIsDisplayed()
    composeRule.onNodeWithTag("online_token_pool_card").assertIsDisplayed()
    composeRule.onNodeWithTag("total_online_tokens_readout").assertIsDisplayed()
    composeRule.onNodeWithTag("refresh_online_quotas_button").assertIsDisplayed()
    composeRule.onNodeWithTag("provider_key_row_GEMINI_API_KEY")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("provider_api_key_input")
      .performScrollTo()
      .assertIsDisplayed()
      .performTextInput("AIzaTestKeyForTokenPool123456")
    composeRule.onNodeWithTag("confirm_save_provider_key_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    for (i in 1..15) {
      advanceTimeAndWait(200L)
      if (composeRule.onAllNodesWithText("5/11 models active").fetchSemanticsNodes().isNotEmpty()) {
        break
      }
    }
    composeRule.onNodeWithTag("total_online_tokens_readout").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("5/11 models active").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("5.24M tokens").performScrollTo().assertIsDisplayed()

    // Back to Dashboard -> Projects tab (Multi-project & GitHub Sync)
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_projects").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("project_selector_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("github_browse_repos_button").assertIsDisplayed()
    composeRule.onNodeWithTag("new_project_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("new_project_name_input").performTextInput("BrainTestRepo")
    composeRule.onNodeWithTag("confirm_create_project_button").performClick()
    advanceTimeAndWait(250L)
    composeRule.onNodeWithText("BrainTestRepo").assertIsDisplayed()

    // Back to Dashboard -> Settings tab -> verify GitHub Sign-In dialog & Vault & Security
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_search_input").assertIsDisplayed().performTextReplacement("GitHub")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("github_signin_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("github_browser_token_button").assertIsDisplayed()
    composeRule.onNodeWithTag("github_signin_token_input").assertIsDisplayed()
    composeRule.onNodeWithTag("github_signin_verify_button").assertIsDisplayed()
    composeRule.onNodeWithText("Close").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("settings_search_input").performTextReplacement("Vault")
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_online_token_pool_card").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_refresh_quotas_button").assertIsDisplayed()
    composeRule.onNodeWithTag("vault_provider_aliases_row").assertIsDisplayed()
    composeRule.onNodeWithText("LILITH_KEYSTORE").assertExists()

    // Back to Dashboard -> Voice Mode -> verify unified full-duplex UI & 3D Avatar jump button
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_voice").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("voice_mic_button").assertIsDisplayed()
    composeRule.onNodeWithTag("voice_open_avatar_button").assertIsDisplayed()
  }

  @Test
  fun `saf path resolver maps tree URIs and prunes stale uploads`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val primaryTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2FAi%20offline%20models")
    val resolvedPrimary = SafPathResolver.resolveTreeUriToPath(context, primaryTree)
    assertEquals(true, resolvedPrimary.endsWith("/Download/Ai offline models"))

    val rawTree = Uri.parse("content://com.android.externalstorage.documents/tree/raw%3A%2Fsdcard%2Fcustom_models")
    assertEquals("/sdcard/custom_models", SafPathResolver.resolveTreeUriToPath(context, rawTree))

    val tempDir = File(context.cacheDir, "prune_test_${System.nanoTime()}").apply { mkdirs() }
    val staleTime = System.currentTimeMillis() - (72L * 60L * 60L * 1000L)
    repeat(20) { idx ->
      val f = File(tempDir, "upload_$idx.bin").apply { writeText("data") }
      f.setLastModified(if (idx < 4) staleTime else System.currentTimeMillis() - idx * 1000L)
    }
    val removed = SafPathResolver.pruneDirectory(tempDir, keepNewestCount = 16)
    assertEquals(4, removed)
    assertEquals(16, tempDir.listFiles()?.size ?: 0)
    tempDir.deleteRecursively()
  }

  @Test
  fun `brain process manager stages bundled scripts idempotently and skips missing assets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val mgr = com.example.data.ai.BrainProcessManager(
      context = context,
      scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
    )

    val hasBundledScript = runCatching {
      context.assets.open("setup_wizard_proot.sh").use { }
      true
    }.getOrDefault(false)

    val firstStage = mgr.stageBundledAssetsIfPresent()
    if (hasBundledScript) {
      assertEquals(true, firstStage.isEmpty() || firstStage == listOf("setup_wizard_proot.sh"))
      assertEquals(true, File(context.filesDir, "setup_wizard_proot.sh").canExecute())
      assertEquals(true, File(context.filesDir, "scripts/setup_wizard_proot.sh").canExecute())
      // Second pass is always idempotent and skips unchanged bytes
      assertEquals(emptyList<String>(), mgr.stageBundledAssetsIfPresent())
    } else {
      // Missing bundled asset in local test build does not throw
      assertEquals(emptyList<String>(), firstStage)
    }

    val tempDir = File(context.cacheDir, "stage_test_${System.nanoTime()}").apply { mkdirs() }
    val dest = File(tempDir, "scripts/setup_wizard_proot.sh")
    val scriptV1 = "#!/system/bin/sh\necho v1\n".toByteArray()
    val scriptV2 = "#!/system/bin/sh\necho v2\n".toByteArray()

    assertEquals(true, mgr.stageBytesIfChanged(scriptV1, dest, executable = true))
    assertEquals(true, dest.exists())
    assertEquals(true, dest.canExecute())
    assertEquals("#!/system/bin/sh\necho v1\n", dest.readText())

    // Identical bytes are skipped cleanly
    assertEquals(false, mgr.stageBytesIfChanged(scriptV1, dest, executable = true))

    // Updated APK asset bytes overwrite cleanly
    assertEquals(true, mgr.stageBytesIfChanged(scriptV2, dest, executable = true))
    assertEquals("#!/system/bin/sh\necho v2\n", dest.readText())
    tempDir.deleteRecursively()
  }

  @Test
  fun `cloud llm client resolves openrouter key case-insensitively and falls back for cloud models`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = com.example.data.local.KeystoreVaultManager(context)
    vault.deleteSecret("OPENROUTER_API_KEY")
    vault.deleteSecret("GEMINI_API_KEY")

    val client = com.example.data.ai.CloudLlmClient(vault)
    val missing = client.resolveProviderAndKey("openrouter:auto")
    assertEquals(true, missing is com.example.data.ai.CloudLlmClient.Resolution.MissingKey)

    vault.saveSecret("openrouter_api_key", "sk-or-v1-test-token-1234")
    assertEquals("sk-or-v1-test-token-1234", vault.decryptSecret("OPENROUTER_API_KEY"))

    val openRouterReady = client.resolveProviderAndKey("openrouter:auto")
        as com.example.data.ai.CloudLlmClient.Resolution.Ready
    assertEquals(com.example.data.ai.OnlineProvider.OPENROUTER, openRouterReady.provider)
    assertEquals("openrouter/auto", openRouterReady.resolvedModelId)

    val geminiViaOpenRouter = client.resolveProviderAndKey("gemini-2.5-flash")
        as com.example.data.ai.CloudLlmClient.Resolution.Ready
    assertEquals(com.example.data.ai.OnlineProvider.OPENROUTER, geminiViaOpenRouter.provider)
    assertEquals("google/gemini-2.5-flash", geminiViaOpenRouter.resolvedModelId)

    vault.deleteSecret("openrouter_api_key")
  }
}

package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LilithDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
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

    // Dashboard centerpiece is live and responsive
    composeRule.onNodeWithTag("dashboard_center_hub").assertIsDisplayed()

    // Verify skills didn't duplicate on startup & new SD/Vision models are seeded
    val (skillCount, hasAnythingV5) = runBlocking {
      val dao = LilithDatabase.getInstance(context).harnessDao()
      dao.countSkills() to dao.getAllModelIds().contains("anything-v5.q4_1.gguf")
    }
    assertEquals(13, skillCount)
    assertEquals(true, hasAnythingV5)

    // Skills tab
    composeRule.onNodeWithTag("orbital_node_skills").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("skills_enable_all_button").assertIsDisplayed()

    // Back to Dashboard -> Chat tab
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_center_hub").assertIsDisplayed()
    composeRule.onNodeWithTag("orbital_node_chat").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chatbox_send_button").assertIsDisplayed()
    composeRule.onNodeWithText("Actions: OFF").assertIsDisplayed()

    // Back to Dashboard -> Avatar tab (verifies safe Hologram Fallback in JVM/Robolectric)
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_avatar").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("avatar_open_voice_chat_button").assertIsDisplayed()
    composeRule.onNodeWithTag("avatar_renderer_badge").assertIsDisplayed()

    // Back to Dashboard -> Models tab
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_models").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("scan_local_models_button").assertIsDisplayed()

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

    // Back to Dashboard -> Settings tab
    composeRule.onNodeWithTag("home_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("orbital_node_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_search_input").assertIsDisplayed()
  }
}

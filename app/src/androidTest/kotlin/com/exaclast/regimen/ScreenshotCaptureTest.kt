package com.exaclast.regimen

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.model.AppSettings
import com.exaclast.regimen.model.ThemeMode
import com.exaclast.regimen.model.TimeOfDayBucket
import com.exaclast.regimen.notifications.DoseAlarmActivity
import java.time.LocalDate
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Captures scaled WebP screenshots across key screens in both Light and Dark mode into
 * `Pictures/RegimenScreenshots` on the device. Skipped during normal `connectedDebugAndroidTest`
 * runs unless invoked with `-Pandroid.testInstrumentationRunnerArguments.captureScreenshots=true`
 * (typically via `scripts/capture-screenshots.sh`).
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotCaptureTest {

  @get:Rule
  val composeRule = createEmptyComposeRule()

  private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
  private val context get() = instrumentation.targetContext

  private fun str(id: Int): String = context.getString(id)

  @After
  fun tearDown() {
    val enabled = InstrumentationRegistry.getArguments().getString("captureScreenshots") == "true"
    if (!enabled) return
    val repo = RegimenRepository.getInstance(context)
    // Ensure demo alarms don't stay armed on the device after capture finishes.
    repo.saveSettings(
      repo.snapshot.value.settings.copy(
        notificationsEnabled = false,
        alarmsEnabled = false,
      ),
    )
  }

  @Test
  fun captureAllScreenshots() {
    assumeTrue(
      "Run via scripts/capture-screenshots.sh",
      InstrumentationRegistry.getArguments().getString("captureScreenshots") == "true",
    )
    grantReminderPermissions()
    captureTheme(ThemeMode.DARK, "dark")
    captureTheme(ThemeMode.LIGHT, "light")
  }

  private fun grantReminderPermissions() {
    val pkg = context.packageName
    val ui = instrumentation.uiAutomation
    ui.grantRuntimePermission(pkg, Manifest.permission.POST_NOTIFICATIONS)
    ui.executeShellCommand("appops set $pkg SCHEDULE_EXACT_ALARM allow").close()
    ui.executeShellCommand("appops set $pkg USE_FULL_SCREEN_INTENT allow").close()
  }

  private fun captureTheme(theme: ThemeMode, suffix: String) {
    val repo = RegimenRepository.getInstance(context)
    repo.resetToSampleData()
    repo.saveSettings(
      repo.snapshot.value.settings.copy(
        themeMode = theme,
        dynamicColor = false,
        notificationsEnabled = true,
        alarmsEnabled = true,
        permissionsPromptDismissedVersion = AppSettings.CURRENT_PERMISSIONS_VERSION,
      ),
    )

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Morning", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("today-$suffix")

      // Health summary
      composeRule.onNodeWithContentDescription(str(R.string.summary_title)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Sulfamethoxazole", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("summary-$suffix")
      composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

      // Medications list
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.medications_title)).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.medications_title)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Augmentin", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("medications-$suffix")

      // Medication detail (Lantus: volume + rotating sites)
      composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Lantus", substring = true))
      composeRule.onAllNodesWithText("Lantus", substring = true, useUnmergedTree = true).onFirst().performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("100 units/mL (U-100)", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("med-detail-$suffix")

      // Medication editor
      composeRule.onNodeWithContentDescription(str(R.string.med_edit)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.editor_formula_name), substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("med-editor-$suffix")
      composeRule.onNodeWithContentDescription(str(R.string.action_close)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("100 units/mL (U-100)", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

      // Supplements tab
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.supplements_title)).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.supplements_title)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Vitamin C", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("supplements-$suffix")

      // Care tab (Indications | Providers)
      composeRule.onNodeWithText(str(R.string.care_title)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Acute Bacterial Sinusitis", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("care-$suffix")
    }

    // End-of-window alarm screen (silent ACTION_SHOW mode)
    val alarmIntent = Intent(context, DoseAlarmActivity::class.java).apply {
      action = DoseAlarmActivity.ACTION_SHOW
      putExtra(DoseAlarmActivity.EXTRA_BUCKET_ID, TimeOfDayBucket.BUCKET_BEDTIME)
      putExtra(DoseAlarmActivity.EXTRA_DATE_ISO, LocalDate.now().toString())
    }
    ActivityScenario.launch<DoseAlarmActivity>(alarmIntent).use {
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Lantus", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      saveScreenshot("alarm-$suffix")
    }
  }

  private fun saveScreenshot(name: String) {
    composeRule.waitForIdle()
    SystemClock.sleep(400)
    val raw = instrumentation.uiAutomation.takeScreenshot()
      ?: error("takeScreenshot() returned null for $name")
    val targetWidth = 640
    val targetHeight = (raw.height * (targetWidth.toFloat() / raw.width)).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(raw, targetWidth, targetHeight, true)
    if (scaled !== raw) raw.recycle()

    val resolver = context.contentResolver
    val fileName = "$name.webp"
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    resolver.delete(
      collection,
      "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
      arrayOf(fileName),
    )
    val values = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
      put(MediaStore.MediaColumns.MIME_TYPE, "image/webp")
      put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RegimenScreenshots")
      put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values)
      ?: error("MediaStore insert failed for $fileName")
    try {
      resolver.openOutputStream(uri)?.use { out ->
        check(scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, out)) {
          "WEBP compression failed for $fileName"
        }
      } ?: error("Failed to open output stream for $fileName")
      values.clear()
      values.put(MediaStore.MediaColumns.IS_PENDING, 0)
      resolver.update(uri, values, null, null)
    } finally {
      scaled.recycle()
    }
  }
}

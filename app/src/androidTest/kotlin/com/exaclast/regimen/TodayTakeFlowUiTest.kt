package com.exaclast.regimen

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.model.DoseStatus
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.Supplement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TodayTakeFlowUiTest {

  @get:Rule
  val composeRule = createEmptyComposeRule()

  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var repository: RegimenRepository

  private fun str(id: Int): String = context.getString(id)

  @Before
  fun setUp() {
    repository = TestHarness.resetForTest(context)
  }

  @Test
  fun takeScheduledDoseAndUndo() {
    TestHarness.seedAllDayMedication(
      repository = repository,
      formulaName = "Metformin",
      strength = "500 mg",
    )

    ActivityScenario.launch(MainActivity::class.java).use {
      // DoseCard sets clearAndSetSemantics on the Surface, so inner labels/buttons live in the unmerged tree.
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Metformin", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithText(str(R.string.take), useUnmergedTree = true).performClick()
      composeRule.waitUntil(5_000) {
        repository.snapshot.value.doseLogs.count { it.status == DoseStatus.TAKEN } == 1
      }

      composeRule.onNodeWithText(str(R.string.action_undo)).assertIsDisplayed().performClick()
      composeRule.waitUntil(5_000) {
        repository.snapshot.value.doseLogs.none { it.status == DoseStatus.TAKEN }
      }
      composeRule.onNodeWithText(str(R.string.take), useUnmergedTree = true).assertIsDisplayed()
    }
  }

  @Test
  fun skipScheduledDoseWithReasonAndUndo() {
    TestHarness.seedAllDayMedication(
      repository = repository,
      formulaName = "Lisinopril",
      strength = "10 mg",
    )

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Lisinopril", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithText(str(R.string.action_skip), useUnmergedTree = true).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithText(str(R.string.field_skip_reason_optional)).performTextInput("Nausea")
      composeRule.onNodeWithText(str(R.string.action_skip)).performClick()

      composeRule.waitUntil(5_000) {
        repository.snapshot.value.doseLogs.count { it.status == DoseStatus.SKIPPED } == 1
      }
      val skippedLog = repository.snapshot.value.doseLogs.first { it.status == DoseStatus.SKIPPED }
      assertEquals("Nausea", skippedLog.notes)

      composeRule.onNodeWithText(str(R.string.action_undo)).assertIsDisplayed().performClick()
      composeRule.waitUntil(5_000) {
        repository.snapshot.value.doseLogs.none { it.status == DoseStatus.SKIPPED }
      }
    }
  }

  @Test
  fun addMedicationAndSupplementFromTabs() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitForIdle()

      // Add a medication (ExtendedFloatingActionButton label sits in unmerged tree in M3 1.5.0-rc01)
      composeRule.onNodeWithText(str(R.string.medications_title)).performClick()
      composeRule.onNodeWithText(str(R.string.medications_add), useUnmergedTree = true).performClick()

      composeRule.onNodeWithText(str(R.string.editor_formula_name)).performTextInput("Ibuprofen")
      composeRule.onNodeWithText(str(R.string.editor_strength)).performTextInput("200 mg")
      composeRule.onNodeWithText(str(R.string.action_save)).performClick()

      // Dismiss "Add schedule" prompt as "As needed", then return to list
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.providers_as_needed)).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.providers_as_needed)).performClick()
      composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Ibuprofen").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(repository.snapshot.value.medications.any { it is Medication && it.formulaName == "Ibuprofen" })

      // Switch to Supplements and add a supplement
      composeRule.onNodeWithText(str(R.string.supplements_title)).performClick()
      composeRule.onNodeWithText(str(R.string.supplements_add), useUnmergedTree = true).performClick()

      composeRule.onNodeWithText(str(R.string.editor_supplement_name)).performTextInput("Magnesium")
      composeRule.onNodeWithText(str(R.string.action_save)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.providers_as_needed)).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.providers_as_needed)).performClick()
      composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Magnesium").fetchSemanticsNodes().isNotEmpty()
      }
      assertTrue(repository.snapshot.value.medications.any { it is Supplement && it.name == "Magnesium" })
      composeRule.onAllNodesWithText("Magnesium").onFirst().assertIsDisplayed()
    }
  }
}

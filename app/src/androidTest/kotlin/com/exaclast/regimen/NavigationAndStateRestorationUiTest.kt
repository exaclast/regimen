package com.exaclast.regimen

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.model.Indication
import com.exaclast.regimen.model.IndicationKind
import com.exaclast.regimen.model.IndicationStatus
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.Provider
import java.io.File
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationAndStateRestorationUiTest {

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
  fun editorInputSurvivesActivityRecreation() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      composeRule.waitForIdle()
      composeRule.onNodeWithText(str(R.string.medications_title)).performClick()
      composeRule.onNodeWithText(str(R.string.medications_add), useUnmergedTree = true).performClick()

      composeRule.onNodeWithText(str(R.string.editor_formula_name)).performTextInput("Gabapentin")
      composeRule.onNodeWithText(str(R.string.editor_strength)).performTextInput("300 mg")
      composeRule.waitForIdle()

      scenario.recreate()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText("Gabapentin").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNodeWithText("Gabapentin").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithText("300 mg").performScrollTo().assertIsDisplayed()
    }
  }

  @Test
  fun deleteFromDetailPopsOnceToList() {
    val med = Medication(
      id = UUID.randomUUID().toString(),
      formulaName = "DeleteMe Med",
      strength = "25 mg",
    )
    val indication = Indication(
      id = UUID.randomUUID().toString(),
      name = "DeleteMe Indication",
      kind = IndicationKind.CHRONIC,
      status = IndicationStatus.ACTIVE,
    )
    // Keep a second indication & provider so Care keeps both sub-tabs visible after deletion.
    val keepIndication = Indication(
      id = UUID.randomUUID().toString(),
      name = "Keep Indication",
      kind = IndicationKind.CHRONIC,
      status = IndicationStatus.ACTIVE,
    )
    val provider = Provider(
      id = UUID.randomUUID().toString(),
      name = "Dr. DeleteMe",
      isPcp = true,
      seenRegularly = true,
    )
    val keepProvider = Provider(
      id = UUID.randomUUID().toString(),
      name = "Dr. Keep",
      isPcp = true,
      seenRegularly = true,
    )
    repository.saveMedication(med)
    repository.saveIndication(indication)
    repository.saveIndication(keepIndication)
    repository.saveProvider(provider)
    repository.saveProvider(keepProvider)

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitForIdle()

      // 1. Delete medication from detail -> lands cleanly on Medications list
      composeRule.onNodeWithText(str(R.string.medications_title)).performClick()
      composeRule.onNodeWithText("DeleteMe Med").performClick()
      composeRule.onNodeWithContentDescription(str(R.string.action_more)).performClick()
      composeRule.onNodeWithText(str(R.string.med_delete)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.action_delete)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.medications_add), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.medications_add), useUnmergedTree = true).assertIsDisplayed()
      assertTrue(repository.snapshot.value.medications.none { it.id == med.id })

      // 2. Delete indication from detail -> lands cleanly on Care / Indications list
      composeRule.onNodeWithText(str(R.string.care_title)).performClick()
      composeRule.onNodeWithText("DeleteMe Indication").performClick()
      composeRule.onNodeWithContentDescription(str(R.string.action_more)).performClick()
      composeRule.onNodeWithText(str(R.string.indication_delete)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.action_delete)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.indications_add), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.indications_add), useUnmergedTree = true).assertIsDisplayed()
      assertTrue(repository.snapshot.value.indications.none { it.id == indication.id })

      // 3. Delete provider from detail -> lands cleanly on Care / Providers list
      composeRule.onNodeWithText(str(R.string.providers_title)).performClick()
      composeRule.onNodeWithText("Dr. DeleteMe").performClick()
      composeRule.onNodeWithContentDescription(str(R.string.action_more)).performClick()
      composeRule.onNodeWithText(str(R.string.provider_delete)).performClick()
      composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.action_delete)).performClick()

      composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(str(R.string.providers_add), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText(str(R.string.providers_add), useUnmergedTree = true).assertIsDisplayed()
      assertTrue(repository.snapshot.value.providers.none { it.id == provider.id })
    }
  }

  @Test
  fun freshLaunchClearsStaleLabelScanPhotos() {
    val scanDir = File(context.cacheDir, "label_scans").apply { mkdirs() }
    val staleFile = File(scanDir, "stale.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    assertTrue(staleFile.exists())

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitForIdle()
      assertFalse(scanDir.exists())
    }
  }
}

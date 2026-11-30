package com.exaclast.regimen

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.exaclast.regimen.data.BackupManager
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.sync.BundleCrypto
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupAndCryptoInstrumentedTest {

  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var repository: RegimenRepository
  private lateinit var backupManager: BackupManager
  private val tempFiles = mutableListOf<File>()

  @Before
  fun setUp() {
    repository = TestHarness.resetForTest(context)
    backupManager = BackupManager.getInstance(context)
  }

  @After
  fun tearDown() {
    tempFiles.forEach { it.delete() }
    tempFiles.clear()
    backupManager.keys.clear()
  }

  @Test
  fun encryptedBackupReplaceRestoreAndUndoWithRealKeystore() {
    repository.resetToSampleData()
    // Keep notifications off even after sample reset.
    repository.saveSettings(
      repository.snapshot.value.settings.copy(
        notificationsEnabled = false,
        alarmsEnabled = false,
      ),
    )

    val originalMedIds = repository.snapshot.value.medications.map { it.id }.toSet()
    val originalProviderIds = repository.snapshot.value.providers.map { it.id }.toSet()
    val originalIndicationIds = repository.snapshot.value.indications.map { it.id }.toSet()
    assertTrue(originalMedIds.isNotEmpty())

    val recoveryCode = backupManager.setUpEncryption("correct-horse-battery".toCharArray())
    assertTrue(backupManager.isEncryptionConfigured)
    val cachedKey = backupManager.keys.dataKey()
    assertNotNull(cachedKey)
    cachedKey?.fill(0)

    val exportFile = File(context.cacheDir, "test_backup.regimen").also { tempFiles += it }
    exportFile.writeBytes(backupManager.exportEncryptedBytes())
    val uri = Uri.fromFile(exportFile)

    // Replace current state with an unrelated medication
    repository.clearAllUserData()
    val localOnly = Medication(
      id = UUID.randomUUID().toString(),
      formulaName = "Only On Device",
      strength = "1 mg",
    )
    repository.saveMedication(localOnly)

    val ready = backupManager.open(uri) as BackupManager.OpenResult.Ready
    assertTrue(ready.wasEncrypted)
    val outcome = backupManager.restore(ready.bundle, replace = true, ready = ready)
    assertEquals(originalMedIds, repository.snapshot.value.medications.map { it.id }.toSet())
    assertEquals(originalProviderIds, repository.snapshot.value.providers.map { it.id }.toSet())
    assertEquals(originalIndicationIds, repository.snapshot.value.indications.map { it.id }.toSet())
    assertTrue(repository.snapshot.value.medications.none { it.id == localOnly.id })

    // Undo restores the pre-restore device state
    backupManager.undoRestore(outcome.previous)
    assertEquals(listOf(localOnly.id), repository.snapshot.value.medications.map { it.id })

    // Clear device keystore key -> file requires unlock; recovery code unlock defers adoption
    backupManager.keys.clear()
    assertFalse(backupManager.isEncryptionConfigured)
    val locked = backupManager.open(uri) as BackupManager.OpenResult.NeedsUnlock
    backupManager.unlock(locked, recoveryCode, isRecoveryCode = true)
    assertFalse(backupManager.isEncryptionConfigured)

    // Unlocking with passphrase + confirming restore adopts key onto this device
    val unlockedWithPass = backupManager.unlock(locked, "correct-horse-battery", isRecoveryCode = false)
    backupManager.restore(unlockedWithPass.bundle, replace = true, ready = unlockedWithPass)
    assertTrue(backupManager.isEncryptionConfigured)
    assertEquals(originalMedIds, repository.snapshot.value.medications.map { it.id }.toSet())
  }

  @Test
  fun pbkdf2DefaultIterationsTiming() {
    val dataKey = BundleCrypto.newDataKey()
    val startNs = System.nanoTime()
    val envelope = BundleCrypto.wrapWithPassphrase(
      dataKey = dataKey,
      passphrase = "timing-check-passphrase".toCharArray(),
      iterations = BundleCrypto.DEFAULT_ITERATIONS,
    )
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
    Log.i("RegimenPerf", "PBKDF2 600k took ${elapsedMs} ms")

    val unwrapped = BundleCrypto.unwrapWithPassphrase(envelope, "timing-check-passphrase".toCharArray())
    assertTrue(dataKey.contentEquals(unwrapped))
    assertTrue("Expected PBKDF2 600k under 5000 ms, took ${elapsedMs} ms", elapsedMs < 5_000L)
  }
}

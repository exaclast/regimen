package com.exaclast.regimen

import android.content.Context
import com.exaclast.regimen.data.BackupManager
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.model.AppSettings
import com.exaclast.regimen.model.DoseUnit
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.MedicationForm
import com.exaclast.regimen.model.MedicationSchedule
import com.exaclast.regimen.model.ScheduleFrequencyType
import com.exaclast.regimen.model.SiteMode
import com.exaclast.regimen.model.TimeOfDayBucket
import java.time.LocalTime
import java.util.UUID

/** Shared setup helpers for instrumentation tests running against the real debug app. */
object TestHarness {

  const val ALL_DAY_BUCKET_ID = "test_all_day_bucket"

  fun resetForTest(context: Context): RegimenRepository {
    val appContext = context.applicationContext
    val repository = RegimenRepository.getInstance(appContext)
    repository.clearAllUserData()
    BackupManager.getInstance(appContext).keys.clear()
    repository.saveSettings(
      AppSettings(
        notificationsEnabled = false,
        alarmsEnabled = false,
        confirmBeforeTake = false,
        permissionsPromptDismissedVersion = AppSettings.CURRENT_PERMISSIONS_VERSION,
        trackProviders = null,
        trackIndications = null,
      ),
    )
    return repository
  }

  /** Returns a window covering [now] so scheduled doses render with the active "Take" action. */
  fun allDayBucket(now: LocalTime = LocalTime.now()): TimeOfDayBucket {
    val nearMidnight = now.hour == 23 && now.minute >= 55
    return if (nearMidnight) {
      TimeOfDayBucket(
        id = ALL_DAY_BUCKET_ID,
        name = "All day",
        hour = 23,
        minute = 0,
        endHour = 1,
        endMinute = 0,
        notificationsEnabled = false,
        alarmAtWindowEnd = false,
      )
    } else {
      TimeOfDayBucket(
        id = ALL_DAY_BUCKET_ID,
        name = "All day",
        hour = 0,
        minute = 0,
        endHour = 23,
        endMinute = 59,
        notificationsEnabled = false,
        alarmAtWindowEnd = false,
      )
    }
  }

  fun seedAllDayMedication(
    repository: RegimenRepository,
    formulaName: String,
    strength: String,
    form: MedicationForm = MedicationForm.TABLET,
    unit: DoseUnit = DoseUnit.TABLET,
  ): Medication {
    val bucket = allDayBucket()
    repository.saveBucket(bucket)
    val med = Medication(
      id = UUID.randomUUID().toString(),
      formulaName = formulaName,
      strength = strength,
      form = form,
      defaultDoseAmount = 1.0,
      defaultDoseUnit = unit,
      siteMode = SiteMode.OFF,
    )
    val schedule = MedicationSchedule(
      id = UUID.randomUUID().toString(),
      medicationId = med.id,
      frequencyType = ScheduleFrequencyType.DAILY,
      bucketIds = listOf(bucket.id),
      doseAmount = 1.0,
      doseUnit = unit,
    )
    repository.saveMedication(med, listOf(schedule))
    return med
  }
}

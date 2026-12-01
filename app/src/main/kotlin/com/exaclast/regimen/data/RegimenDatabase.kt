package com.exaclast.regimen.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.exaclast.regimen.model.Indication
import com.exaclast.regimen.model.DoseLog
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.MedicationSchedule
import com.exaclast.regimen.model.Provider
import com.exaclast.regimen.model.RegimenItem
import com.exaclast.regimen.model.RegimenItemSerializer
import com.exaclast.regimen.model.Supplement
import com.exaclast.regimen.model.TimeOfDayBucket
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RegimenDatabase(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE medications (
        id TEXT PRIMARY KEY NOT NULL,
        formula_name TEXT NOT NULL,
        ndc11 TEXT,
        updated_at INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE providers (
        id TEXT PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        updated_at INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE indications (
        id TEXT PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        updated_at INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE time_buckets (
        id TEXT PRIMARY KEY NOT NULL,
        sort_order INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE schedules (
        id TEXT PRIMARY KEY NOT NULL,
        medication_id TEXT NOT NULL,
        updated_at INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE dose_logs (
        id TEXT PRIMARY KEY NOT NULL,
        medication_id TEXT NOT NULL,
        scheduled_date_iso TEXT NOT NULL,
        action_timestamp INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        deleted_at INTEGER,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_schedules_med ON schedules(medication_id)")
    db.execSQL("CREATE INDEX idx_logs_med ON dose_logs(medication_id)")
    db.execSQL("CREATE INDEX idx_logs_date ON dose_logs(scheduled_date_iso)")
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    // v6 is the v1.0.0 baseline; future schema changes start at v7.
  }

  /** Runs [block] in one transaction: much faster for bulk writes, and all-or-nothing. */
  fun <T> inTransaction(block: () -> T): T {
    val db = writableDatabase
    db.beginTransaction()
    try {
      val result = block()
      db.setTransactionSuccessful()
      return result
    } finally {
      db.endTransaction()
    }
  }

  /** Soft-deleted rows are tombstones: hidden from the app, but kept so deletions can sync. */
  private fun liveOnly(includeDeleted: Boolean) = if (includeDeleted) "" else "WHERE deleted_at IS NULL"

  fun getAllMedications(includeDeleted: Boolean = false): List<RegimenItem> {
    val result = mutableListOf<RegimenItem>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM medications ${liveOnly(includeDeleted)} ORDER BY formula_name COLLATE NOCASE ASC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString(RegimenItemSerializer, payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable medication row (id=$id): ${e.message}", e)
        }
      }
    }
    return result
  }

  fun upsertMedication(item: RegimenItem) {
    val payload = when (item) {
      is Medication -> json.encodeToString(Medication.serializer(), item)
      is Supplement -> json.encodeToString(Supplement.serializer(), item)
    }
    val values = ContentValues().apply {
      put("id", item.id)
      put("formula_name", if (item is Medication) item.formulaName else item.primaryName)
      put("ndc11", item.ndc11OrNull)
      put("updated_at", item.updatedAtEpochMillis)
      put("deleted_at", item.deletedAtEpochMillis)
      put("payload_json", payload)
    }
    writableDatabase.insertWithOnConflict("medications", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getAllProviders(includeDeleted: Boolean = false): List<Provider> {
    val result = mutableListOf<Provider>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM providers ${liveOnly(includeDeleted)} ORDER BY name COLLATE NOCASE ASC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString<Provider>(payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable provider row (id=$id): ${e.message}", e)
        }
      }
    }
    return result.sortedWith(
      compareByDescending<Provider> { it.isPcp }.thenByDescending { it.isRegular }.thenBy { it.name.lowercase() }
    )
  }

  fun upsertProvider(provider: Provider) {
    val values = ContentValues().apply {
      put("id", provider.id)
      put("name", provider.name)
      put("updated_at", provider.updatedAtEpochMillis)
      put("deleted_at", provider.deletedAtEpochMillis)
      put("payload_json", json.encodeToString(provider))
    }
    writableDatabase.insertWithOnConflict("providers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getAllIndications(includeDeleted: Boolean = false): List<Indication> {
    val result = mutableListOf<Indication>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM indications ${liveOnly(includeDeleted)} ORDER BY name COLLATE NOCASE ASC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString<Indication>(payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable indication row (id=$id): ${e.message}", e)
        }
      }
    }
    return result
  }

  fun upsertIndication(indication: Indication) {
    val values = ContentValues().apply {
      put("id", indication.id)
      put("name", indication.name)
      put("updated_at", indication.updatedAtEpochMillis)
      put("deleted_at", indication.deletedAtEpochMillis)
      put("payload_json", json.encodeToString(indication))
    }
    writableDatabase.insertWithOnConflict("indications", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getAllBuckets(includeDeleted: Boolean = false): List<TimeOfDayBucket> {
    val result = mutableListOf<TimeOfDayBucket>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM time_buckets ${liveOnly(includeDeleted)} ORDER BY sort_order ASC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString<TimeOfDayBucket>(payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable time_bucket row (id=$id): ${e.message}", e)
        }
      }
    }
    return result
  }

  fun upsertBucket(bucket: TimeOfDayBucket) {
    val values = ContentValues().apply {
      put("id", bucket.id)
      put("sort_order", bucket.sortOrder)
      put("deleted_at", bucket.deletedAtEpochMillis)
      put("payload_json", json.encodeToString(bucket))
    }
    writableDatabase.insertWithOnConflict("time_buckets", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun deleteBucket(bucketId: String) {
    writableDatabase.delete("time_buckets", "id = ?", arrayOf(bucketId))
  }

  fun getAllSchedules(includeDeleted: Boolean = false): List<MedicationSchedule> {
    val result = mutableListOf<MedicationSchedule>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM schedules ${liveOnly(includeDeleted)}",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString<MedicationSchedule>(payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable schedule row (id=$id): ${e.message}", e)
        }
      }
    }
    return result
  }

  fun upsertSchedule(schedule: MedicationSchedule) {
    val values = ContentValues().apply {
      put("id", schedule.id)
      put("medication_id", schedule.medicationId)
      put("updated_at", schedule.updatedAtEpochMillis)
      put("deleted_at", schedule.deletedAtEpochMillis)
      put("payload_json", json.encodeToString(schedule))
    }
    writableDatabase.insertWithOnConflict("schedules", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getAllDoseLogs(includeDeleted: Boolean = false): List<DoseLog> {
    val result = mutableListOf<DoseLog>()
    readableDatabase.rawQuery(
      "SELECT id, payload_json FROM dose_logs ${liveOnly(includeDeleted)} ORDER BY action_timestamp DESC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val id = cursor.getString(0)
        val payload = cursor.getString(1)
        try {
          result.add(json.decodeFromString<DoseLog>(payload))
        } catch (e: Exception) {
          Log.e(TAG, "Undecodable dose_log row (id=$id): ${e.message}", e)
        }
      }
    }
    return result
  }

  /**
   * Scans all records across every table to count any rows whose JSON payload cannot be decoded.
   * Used before backups and sync to prevent exporting incomplete data that would drop corrupted rows.
   */
  fun undecodableRowCount(): Int {
    var count = 0
    fun countTable(table: String, decode: (String) -> Unit) {
      readableDatabase.rawQuery("SELECT id, payload_json FROM $table", null).use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getString(0)
          val payload = cursor.getString(1)
          try {
            decode(payload)
          } catch (e: Exception) {
            Log.e(TAG, "Undecodable row in $table (id=$id): ${e.message}", e)
            count++
          }
        }
      }
    }
    countTable("medications") { json.decodeFromString(RegimenItemSerializer, it) }
    countTable("providers") { json.decodeFromString<Provider>(it) }
    countTable("indications") { json.decodeFromString<Indication>(it) }
    countTable("time_buckets") { json.decodeFromString<TimeOfDayBucket>(it) }
    countTable("schedules") { json.decodeFromString<MedicationSchedule>(it) }
    countTable("dose_logs") { json.decodeFromString<DoseLog>(it) }
    return count
  }

  fun upsertDoseLog(log: DoseLog) {
    val values = ContentValues().apply {
      put("id", log.id)
      put("medication_id", log.medicationId)
      put("scheduled_date_iso", log.scheduledDateIso)
      put("action_timestamp", log.actionTimestampMillis)
      put("updated_at", log.updatedAtEpochMillis)
      put("deleted_at", log.deletedAtEpochMillis)
      put("payload_json", json.encodeToString(log))
    }
    writableDatabase.insertWithOnConflict("dose_logs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun clearUserRecords(includeBuckets: Boolean = false) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("dose_logs", null, null)
      db.delete("schedules", null, null)
      db.delete("medications", null, null)
      db.delete("providers", null, null)
      db.delete("indications", null, null)
      if (includeBuckets) db.delete("time_buckets", null, null)
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  companion object {
    private const val TAG = "RegimenDatabase"
    private const val DB_NAME = "regimen_store.db"
    private const val DB_VERSION = 6
  }
}


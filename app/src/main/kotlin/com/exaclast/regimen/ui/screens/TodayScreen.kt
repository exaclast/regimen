@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.exaclast.regimen.ui.screens

import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exaclast.regimen.R
import com.exaclast.regimen.domain.Adjustments
import com.exaclast.regimen.domain.BucketDoseGroup
import com.exaclast.regimen.domain.DoseEngine
import com.exaclast.regimen.domain.DoseTimeline
import com.exaclast.regimen.domain.PacingEvaluation
import com.exaclast.regimen.domain.PrnDoseItem
import com.exaclast.regimen.domain.ScheduledDoseItem
import com.exaclast.regimen.domain.WindowPhase
import com.exaclast.regimen.model.AppSettings
import com.exaclast.regimen.model.DoseLog
import com.exaclast.regimen.model.DoseStatus
import com.exaclast.regimen.model.Labeled
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.RegimenItem
import com.exaclast.regimen.model.Supplement
import com.exaclast.regimen.model.TimeOfDayBucket
import com.exaclast.regimen.model.formatNum
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.exaclast.regimen.notifications.DoseAlarmTiming
import com.exaclast.regimen.notifications.DoseNotificationManager
import com.exaclast.regimen.ui.RegimenUiState
import com.exaclast.regimen.ui.components.AdaptiveLargeTopAppBar
import com.exaclast.regimen.ui.components.AdaptiveSingleChoiceRow
import com.exaclast.regimen.ui.components.AppSnackbarHost
import com.exaclast.regimen.ui.components.CenteredContentBox
import com.exaclast.regimen.ui.components.ConfirmDialog
import com.exaclast.regimen.ui.components.GroupItem
import com.exaclast.regimen.ui.components.GroupedColumn
import com.exaclast.regimen.ui.components.LogTimeDialog
import com.exaclast.regimen.ui.components.SectionHeader
import com.exaclast.regimen.model.texts
import com.exaclast.regimen.ui.components.UiFormat
import com.exaclast.regimen.ui.components.addHorizontal
import com.exaclast.regimen.ui.components.doseText
import com.exaclast.regimen.ui.components.isLargeFontScale
import com.exaclast.regimen.ui.components.label
import com.exaclast.regimen.ui.components.tabContentInsets
import com.exaclast.regimen.ui.components.warning
import com.exaclast.regimen.ui.components.groupListItemColors
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun TodayScreen(
  uiState: RegimenUiState,
  onPreviousDay: () -> Unit,
  onNextDay: () -> Unit,
  onGoToToday: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenSummary: () -> Unit,
  onTake: (item: ScheduledDoseItem, site: String?, takenAtMillis: Long?, note: String?) -> Unit,
  onSkip: (item: ScheduledDoseItem, reason: String?) -> Unit,
  onSnooze: (ScheduledDoseItem) -> Unit,
  onClearLog: (ScheduledDoseItem) -> Unit,
  onTakeAll: (List<ScheduledDoseItem>) -> Unit,
  onLogPrn: (item: PrnDoseItem, site: String?, takenAtMillis: Long?, note: String?) -> Unit,
  onEditLog: (DoseLog) -> Unit,
  onOpenMedication: (String) -> Unit,
  onOpenWindow: (String) -> Unit,
  onAddMedication: () -> Unit,
  onReviewYesterday: () -> Unit,
  onLoadDemoData: (() -> Unit)? = null,
  onRestoreBackup: ((Uri) -> Unit)? = null,
) {
  val board = uiState.dailyBoard
  val settings = uiState.snapshot.settings
  val now = uiState.nowMillis
  val selectedDate = runCatching { LocalDate.parse(uiState.selectedDateIso) }.getOrDefault(LocalDate.now())
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  // What the system blocks (permissions, channels), checked again each time the app comes back from Settings.
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var reminderProblem by remember { mutableStateOf(DoseNotificationManager.reminderProblem(context)) }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) reminderProblem = DoseNotificationManager.reminderProblem(context)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // A list keeps its place by item key, so a notice or card added above the current position would
  // stay out of sight. Go to the top when they change, but not when returning from another screen.
  val listState = rememberLazyListState()
  val topOfList = listOf(
    uiState.selectedDateIso,
    uiState.carriedOver.map { it.bucket.id },
    uiState.yesterdayMissedCount > 0,
    uiState.medicationsWithoutWindow.isNotEmpty(),
    settings.notificationsEnabled,
    reminderProblem,
  ).toString()
  var scrolledForTop by rememberSaveable { mutableStateOf(topOfList) }
  LaunchedEffect(topOfList) {
    if (topOfList != scrolledForTop) {
      scrolledForTop = topOfList
      listState.scrollToItem(0)
    }
  }

  // Take flow: early warning → pacing gate → optional confirmation / site choice → log.
  var earlyPromptJson by rememberSaveable { mutableStateOf<String?>(null) }
  var pacingPromptJson by rememberSaveable { mutableStateOf<String?>(null) }
  var confirmPromptJson by rememberSaveable { mutableStateOf<String?>(null) }
  var sitePromptJson by rememberSaveable { mutableStateOf<String?>(null) }
  var takeAllPromptKeys by rememberSaveable { mutableStateOf<List<String>?>(null) }
  var pickingExtraDose by rememberSaveable { mutableStateOf(false) }
  var timePromptKey by rememberSaveable { mutableStateOf<String?>(null) }
  var skipPromptKey by rememberSaveable { mutableStateOf<String?>(null) }
  val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

  fun extraDoseItem(medication: RegimenItem): PrnDoseItem {
    val snapshot = uiState.snapshot
    val adjusted = Adjustments.asOf(medication, LocalDate.parse(uiState.selectedDateIso))
    return PrnDoseItem(
      medication = adjusted,
      schedule = null,
      suggestedSite = DoseEngine.suggestSite(adjusted, snapshot.doseLogs),
      pacing = DoseEngine.evaluatePacing(adjusted, snapshot.doseLogs, now, uiState.selectedDateIso, snapshot.buckets),
      indications = emptyList(),
    )
  }

  fun encodePrompt(request: TakeRequest): String {
    val saved = when (request) {
      is TakeRequest.Scheduled -> SavedTakePrompt(
        kind = "sched",
        targetKey = request.item.key,
        takenAtMillis = request.takenAtMillis,
        note = request.note,
        chooseSite = request.chooseSite,
      )
      is TakeRequest.Prn -> SavedTakePrompt(
        kind = if (request.item.schedule != null) "prn" else "extra",
        targetKey = if (request.item.schedule != null) {
          "${request.item.medication.id}|${request.item.schedule.id}"
        } else {
          request.item.medication.id
        },
        takenAtMillis = request.takenAtMillis,
        note = request.note,
      )
    }
    return kotlinx.serialization.json.Json.encodeToString(SavedTakePrompt.serializer(), saved)
  }

  fun decodePrompt(raw: String?): TakeRequest? {
    val saved = raw?.let { runCatching { kotlinx.serialization.json.Json.decodeFromString(SavedTakePrompt.serializer(), it) }.getOrNull() }
      ?: return null
    val snapshot = uiState.snapshot
    val allGroups = board.bucketGroups + if (uiState.isToday) uiState.carriedOver else emptyList()
    fun evalPacing(med: RegimenItem, original: PacingEvaluation): PacingEvaluation {
      val at = saved.takenAtMillis ?: return original
      val day = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toString()
      return DoseEngine.evaluatePacing(med, snapshot.doseLogs, at, day, snapshot.buckets, backdated = true)
    }
    return when (saved.kind) {
      "sched" -> allGroups.asSequence().flatMap { it.items }.firstOrNull { it.key == saved.targetKey }?.let { item ->
        TakeRequest.Scheduled(
          item = item.copy(pacing = evalPacing(item.medication, item.pacing)),
          takenAtMillis = saved.takenAtMillis,
          note = saved.note,
          chooseSite = saved.chooseSite,
        )
      }
      "prn" -> {
        val parts = saved.targetKey.split('|')
        val medId = parts.getOrNull(0)
        val schedId = parts.getOrNull(1)
        board.prnItems.firstOrNull { it.medication.id == medId && (it.schedule?.id ?: "") == schedId }?.let { item ->
          TakeRequest.Prn(
            item = item.copy(pacing = evalPacing(item.medication, item.pacing)),
            takenAtMillis = saved.takenAtMillis,
            note = saved.note,
          )
        }
      }
      "extra" -> snapshot.medications.firstOrNull { it.id == saved.targetKey }?.let { med ->
        val item = extraDoseItem(med)
        TakeRequest.Prn(
          item = item.copy(pacing = evalPacing(item.medication, item.pacing)),
          takenAtMillis = saved.takenAtMillis,
          note = saved.note,
        )
      }
      else -> null
    }
  }

  val earlyPrompt = decodePrompt(earlyPromptJson) as? TakeRequest.Scheduled
  val pacingPrompt = decodePrompt(pacingPromptJson)
  val confirmPrompt = decodePrompt(confirmPromptJson)
  val sitePrompt = decodePrompt(sitePromptJson)
  val takeAllPrompt = takeAllPromptKeys?.let { keys ->
    val allGroups = board.bucketGroups + if (uiState.isToday) uiState.carriedOver else emptyList()
    val byKey = allGroups.asSequence().flatMap { it.items }.associateBy { it.key }
    keys.mapNotNull { byKey[it] }.takeIf { it.isNotEmpty() }
  }

  fun commit(request: TakeRequest, site: String?) {
    when (request) {
      is TakeRequest.Scheduled -> onTake(request.item, site, request.takenAtMillis, request.note)
      is TakeRequest.Prn -> onLogPrn(request.item, site, request.takenAtMillis, request.note)
    }
  }

  fun afterPacing(request: TakeRequest, alreadyConfirmed: Boolean) {
    val med = request.medication
    val needsSite = med.activeSites.size > 1
    when {
      request is TakeRequest.Scheduled && request.chooseSite -> sitePromptJson = encodePrompt(request)
      request is TakeRequest.Prn && needsSite -> sitePromptJson = encodePrompt(request)
      request is TakeRequest.Scheduled && settings.confirmBeforeTake && !alreadyConfirmed ->
        if (needsSite) sitePromptJson = encodePrompt(request) else confirmPromptJson = encodePrompt(request)
      else -> commit(request, request.suggestedSite)
    }
  }

  fun requestTake(request: TakeRequest, confirmedEarly: Boolean = false) {
    if (!confirmedEarly && request is TakeRequest.Scheduled) {
      val start = DoseAlarmTiming.windowStartMillis(request.item.bucket, request.item.dateIso)
      if (start != null && (start - now) >= 60 * 60 * 1000L) {
        earlyPromptJson = encodePrompt(request)
        return
      }
    }
    if (!request.pacing.canTakeNow) pacingPromptJson = encodePrompt(request) else afterPacing(request, alreadyConfirmed = false)
  }

  // Pacing for a dose logged at another time is judged at that time, not now.
  fun requestPrnDose(item: PrnDoseItem, takenAtMillis: Long?, note: String?) {
    if (takenAtMillis == null) {
      requestTake(TakeRequest.Prn(item, note = note))
      return
    }
    val snapshot = uiState.snapshot
    val day = java.time.Instant.ofEpochMilli(takenAtMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    val pacing = DoseEngine.evaluatePacing(
      item.medication, snapshot.doseLogs, takenAtMillis, day, snapshot.buckets, backdated = true,
    )
    requestTake(TakeRequest.Prn(item.copy(pacing = pacing), takenAtMillis, note))
  }

  fun requestScheduledAtTime(item: ScheduledDoseItem, takenAtMillis: Long?, note: String?) {
    if (takenAtMillis == null) {
      requestTake(TakeRequest.Scheduled(item, note = note))
      return
    }
    val snapshot = uiState.snapshot
    val day = java.time.Instant.ofEpochMilli(takenAtMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    val pacing = DoseEngine.evaluatePacing(
      item.medication, snapshot.doseLogs, takenAtMillis, day, snapshot.buckets, backdated = true,
    )
    requestTake(TakeRequest.Scheduled(item.copy(pacing = pacing), takenAtMillis = takenAtMillis, note = note), confirmedEarly = true)
  }

  val title = if (uiState.isToday) stringResource(R.string.today_title) else UiFormat.date(selectedDate)
  val progress = when {
    board.totalScheduledCount == 0 -> stringResource(R.string.today_nothing_scheduled)
    else -> pluralStringResource(R.plurals.today_progress, board.totalTakenCount, board.totalTakenCount, board.totalScheduledCount)
  }
  val subtitle = if (uiState.isToday) stringResource(R.string.today_subtitle, UiFormat.date(selectedDate), progress) else progress

  @Composable
  fun DoseWindow(group: BucketDoseGroup, dateIso: String, occurrenceLabel: String? = null) {
    WindowSection(
      group = group,
      dateIso = dateIso,
      phase = DoseTimeline.windowPhase(group, dateIso, now),
      isFutureDate = uiState.isFuture,
      nowMillis = now,
      settings = settings,
      occurrenceLabel = occurrenceLabel,
      onTake = { requestTake(TakeRequest.Scheduled(it)) },
      // Recording a missed dose that was really taken in its window: no "too soon" pacing
      // gate (that compares against now), but the site / confirmation prompts still apply.
      onTakenOnTime = { item ->
        val windowEnd = DoseAlarmTiming.windowEndMillis(item.bucket, item.dateIso)
        if (windowEnd != null) {
          val snapshot = uiState.snapshot
          val day = java.time.Instant.ofEpochMilli(windowEnd).atZone(ZoneId.systemDefault()).toLocalDate().toString()
          val pacing = DoseEngine.evaluatePacing(
            item.medication, snapshot.doseLogs, windowEnd, day, snapshot.buckets, backdated = true,
          )
          requestTake(TakeRequest.Scheduled(item.copy(pacing = pacing), takenAtMillis = windowEnd), confirmedEarly = true)
        } else {
          requestTake(TakeRequest.Scheduled(item), confirmedEarly = true)
        }
      },
      onTakeAtOtherTime = { timePromptKey = "sched|${it.key}" },
      onSnooze = onSnooze,
      onSkip = { skipPromptKey = it.key },
      onClearLog = onClearLog,
      onChangeSite = { requestTake(TakeRequest.Scheduled(it, chooseSite = true)) },
      onTakeAll = { pending ->
        if (pending.any { !it.pacing.canTakeNow }) takeAllPromptKeys = pending.map { it.key } else onTakeAll(pending)
      },
      onOpenMedication = onOpenMedication,
      onOpenWindow = { onOpenWindow(group.bucket.id) },
    )
  }

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    contentWindowInsets = tabContentInsets(),
    topBar = {
      AdaptiveLargeTopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        subtitle = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
          IconButton(onClick = onPreviousDay) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.today_previous_day))
          }
          IconButton(onClick = onNextDay) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.today_next_day))
          }
          if (!uiState.isToday) {
            IconButton(onClick = onGoToToday) {
              Icon(Icons.Default.Today, contentDescription = stringResource(R.string.today_go_to_today))
            }
          }
          IconButton(onClick = onOpenSummary) { Icon(Icons.Default.Description, contentDescription = stringResource(R.string.summary_title)) }
          IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_title)) }
        },
        scrollBehavior = scrollBehavior,
      )
    },
    floatingActionButton = {
      if (!uiState.isFuture && uiState.snapshot.medications.isNotEmpty()) {
        val addLabel = stringResource(R.string.today_log_extra_dose)
        ExtendedFloatingActionButton(
          onClick = { pickingExtraDose = true },
          expanded = fabExpanded,
          icon = { Icon(Icons.Default.Add, contentDescription = if (fabExpanded) null else addLabel) },
          text = { Text(addLabel) },
        )
      }
    },
    snackbarHost = { AppSnackbarHost() },
  ) { padding ->
    CenteredContentBox(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
    ) { extra ->
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // Bottom room so the last card can scroll clear of the button.
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 4.dp,
          bottom = if (!uiState.isFuture && uiState.snapshot.medications.isNotEmpty()) 112.dp else 16.dp,
        ).addHorizontal(extra),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
      if (!settings.notificationsEnabled) {
        item(key = "reminders-off") {
          NoticeCard(
            text = stringResource(R.string.today_reminders_off),
            actionLabel = stringResource(R.string.settings_title),
            onAction = onOpenSettings,
          )
        }
      }

      reminderProblem?.takeIf { settings.notificationsEnabled }?.let { problem ->
        item(key = "reminders-blocked") {
          NoticeCard(
            icon = Icons.Default.Warning,
            text = stringResource(problem.messageRes),
            actionLabel = stringResource(R.string.action_fix),
            onAction = { DoseNotificationManager.openSettingsFor(context, problem) },
          )
        }
      }

      uiState.medicationsWithoutWindow.firstOrNull()?.let { first ->
        item(key = "no-window") {
          val count = uiState.medicationsWithoutWindow.size
          NoticeCard(
            icon = Icons.Default.Warning,
            text = if (count == 1) {
              stringResource(R.string.today_no_window_one, first.primaryName)
            } else {
              pluralStringResource(R.plurals.today_no_window_many, count, count)
            },
            actionLabel = stringResource(R.string.action_fix),
            onAction = { onOpenMedication(first.id) },
          )
        }
      }

      if (uiState.isToday && uiState.yesterdayMissedCount > 0) {
        item(key = "yesterday-missed") {
          val count = uiState.yesterdayMissedCount
          NoticeCard(
            icon = Icons.Default.Warning,
            text = pluralStringResource(R.plurals.today_yesterday_missed, count, count),
            actionLabel = stringResource(R.string.action_review),
            onAction = onReviewYesterday,
          )
        }
      }

      if (uiState.isToday) {
        items(uiState.carriedOver, key = { "carried-${it.bucket.id}" }) { group ->
          DoseWindow(group, uiState.yesterdayIso, occurrenceLabel = stringResource(R.string.today_from_last_night))
        }
      }

      if (board.bucketGroups.isEmpty() && board.prnItems.isEmpty() && (!uiState.isToday || uiState.carriedOver.isEmpty())) {
        item(key = "empty") {
          EmptyDayCard(
            hasAnyMedications = uiState.snapshot.medications.isNotEmpty(),
            hasAnySchedules = uiState.snapshot.schedules.any { it.enabled },
            isToday = uiState.isToday,
            onAddMedication = onAddMedication,
            onLoadDemoData = onLoadDemoData,
            onRestoreBackup = onRestoreBackup,
          )
        }
      }

      items(board.bucketGroups, key = { "window-${it.bucket.id}" }) { group ->
        DoseWindow(group, uiState.selectedDateIso)
      }

      val prnMeds = board.prnItems.filter { !it.medication.isSupplement }
      val prnSupplements = board.prnItems.filter { it.medication.isSupplement }
      val prnCard: @Composable (PrnDoseItem) -> Unit = { prn ->
        PrnCard(
          item = prn,
          isToday = uiState.isToday,
          enabled = !uiState.isFuture,
          onLog = {
            if (uiState.isToday) {
              requestTake(TakeRequest.Prn(prn))
            } else {
              timePromptKey = "prn|${prn.medication.id}|${prn.schedule?.id ?: ""}|true"
            }
          },
          onLogAtOtherTime = { timePromptKey = "prn|${prn.medication.id}|${prn.schedule?.id ?: ""}|true" },
          onOpenMedication = { onOpenMedication(prn.medication.id) },
        )
      }
      if (prnMeds.isNotEmpty()) {
        item(key = "prn-meds-header") { SectionHeader(stringResource(R.string.today_as_needed_medications)) }
        items(prnMeds, key = { "prn-${it.medication.id}" }) { prn -> prnCard(prn) }
      }
      if (prnSupplements.isNotEmpty()) {
        item(key = "prn-supps-header") { SectionHeader(stringResource(R.string.today_as_needed_supplements)) }
        items(prnSupplements, key = { "prn-${it.medication.id}" }) { prn -> prnCard(prn) }
      }

      val dayLogs = uiState.snapshot.doseLogs
        .filter { it.scheduledDateIso == uiState.selectedDateIso && it.status != DoseStatus.SNOOZED }
        .sortedByDescending { it.actionTimestampMillis }
      if (dayLogs.isNotEmpty()) {
        item(key = "log-header") { SectionHeader(stringResource(if (uiState.isToday) R.string.today_logged_today else R.string.today_logged_this_day)) }
        item(key = "log-list") {
          DayLogList(
            logs = dayLogs,
            medications = uiState.snapshot.allMedications,
            onEdit = onEditLog,
          )
        }
      }
    }
    }
  }

  if (pickingExtraDose) {
    val selectedDate = remember(uiState.selectedDateIso) { LocalDate.parse(uiState.selectedDateIso) }
    val adjustedMeds = remember(uiState.snapshot.medications, selectedDate) {
      uiState.snapshot.medications.map { Adjustments.asOf(it, selectedDate) }
    }
    ExtraDosePickerDialog(
      medications = adjustedMeds,
      onDismiss = { pickingExtraDose = false },
      onPick = {
        pickingExtraDose = false
        timePromptKey = "extra|${it.id}|${!uiState.isToday}"
      },
    )
  }

  val timePrompt: LogTimeRequest? = timePromptKey?.let { key ->
    val parts = key.split('|')
    when (parts.getOrNull(0)) {
      "prn" -> {
        val medId = parts.getOrNull(1)
        val schedId = parts.getOrNull(2)
        val startOther = parts.getOrNull(3)?.toBooleanStrictOrNull() ?: true
        board.prnItems.firstOrNull { it.medication.id == medId && (it.schedule?.id ?: "") == schedId }
          ?.let { LogTimeRequest.Prn(it, startWithOtherTime = startOther) }
      }
      "extra" -> {
        val medId = parts.getOrNull(1)
        val startOther = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: false
        uiState.snapshot.medications.firstOrNull { it.id == medId }
          ?.let { LogTimeRequest.Prn(extraDoseItem(it), startWithOtherTime = startOther) }
      }
      "sched" -> {
        val itemKey = key.removePrefix("sched|")
        val allGroups = board.bucketGroups + if (uiState.isToday) uiState.carriedOver else emptyList()
        allGroups.asSequence().flatMap { it.items }.firstOrNull { it.key == itemKey }
          ?.let { LogTimeRequest.Scheduled(it) }
      }
      else -> null
    }
  }

  val skipPrompt = skipPromptKey?.let { key ->
    val allGroups = board.bucketGroups + if (uiState.isToday) uiState.carriedOver else emptyList()
    allGroups.asSequence().flatMap { it.items }.firstOrNull { it.key == key }
  }

  skipPrompt?.let { item ->
    SkipReasonDialog(
      item = item,
      onDismiss = { skipPromptKey = null },
      onConfirm = { reason ->
        skipPromptKey = null
        onSkip(item, reason)
      },
    )
  }

  timePrompt?.let { request ->
    val doseLabel = when (request) {
      is LogTimeRequest.Prn -> "${formatNum(request.item.doseAmount)} ${request.item.doseUnit.symbol}"
      is LogTimeRequest.Scheduled -> request.item.doseText()
    }
    val defaultDateIso = when (request) {
      is LogTimeRequest.Prn -> uiState.selectedDateIso
      is LogTimeRequest.Scheduled -> request.item.dateIso
    }
    LogTimeDialog(
      title = stringResource(R.string.today_log_named, request.medication.primaryName),
      doseLabel = doseLabel,
      defaultDateIso = defaultDateIso,
      startWithOtherTime = request.startWithOtherTime,
      onDismiss = { timePromptKey = null },
      onConfirm = { takenAtMillis, note ->
        timePromptKey = null
        when (request) {
          is LogTimeRequest.Prn -> requestPrnDose(request.item, takenAtMillis, note)
          is LogTimeRequest.Scheduled -> requestScheduledAtTime(request.item, takenAtMillis, note)
        }
      },
    )
  }

  earlyPrompt?.let { request ->
    val item = request.item
    AlertDialog(
      onDismissRequest = { earlyPromptJson = null },
      icon = { Icon(Icons.Default.Warning, contentDescription = null) },
      title = { Text(stringResource(R.string.today_take_early_title, request.medication.primaryName)) },
      text = {
        Text(
          stringResource(
            R.string.today_take_early_text,
            item.bucket.name,
            item.bucket.formattedStartTime(),
          )
        )
      },
      confirmButton = {
        Button(onClick = {
          earlyPromptJson = null
          requestTake(request, confirmedEarly = true)
        }) { Text(stringResource(R.string.take_early)) }
      },
      dismissButton = { TextButton(onClick = { earlyPromptJson = null }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }

  pacingPrompt?.let { request ->
    AlertDialog(
      onDismissRequest = { pacingPromptJson = null },
      icon = { Icon(Icons.Default.Warning, contentDescription = null) },
      title = { Text(stringResource(R.string.today_take_anyway_title, request.medication.primaryName)) },
      text = { Text(pacingExplanation(LocalResources.current, request.pacing, request.medication)) },
      confirmButton = {
        Button(onClick = {
          pacingPromptJson = null
          afterPacing(request, alreadyConfirmed = true)
        }) { Text(stringResource(R.string.today_take_anyway)) }
      },
      dismissButton = { TextButton(onClick = { pacingPromptJson = null }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }

  confirmPrompt?.let { request ->
    val item = (request as TakeRequest.Scheduled).item
    val timeLabel = request.takenAtMillis?.let { UiFormat.dateTime(LocalResources.current, it) }
    AlertDialog(
      onDismissRequest = { confirmPromptJson = null },
      title = { Text(stringResource(R.string.today_log_named_question, item.medication.primaryName)) },
      text = { Text(listOfNotNull(item.doseText(), item.bucket.name, timeLabel).joinToString(" · ")) },
      confirmButton = {
        Button(onClick = {
          confirmPromptJson = null
          commit(request, item.suggestedSite)
        }) { Text(stringResource(R.string.action_log_dose)) }
      },
      dismissButton = { TextButton(onClick = { confirmPromptJson = null }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }

  sitePrompt?.let { request ->
    SiteSelectionDialog(
      medication = request.medication,
      suggestedSite = request.suggestedSite,
      lastSiteUsed = request.pacing.lastSiteUsed,
      onDismiss = { sitePromptJson = null },
      onConfirm = { site ->
        sitePromptJson = null
        commit(request, site)
      },
    )
  }

  takeAllPrompt?.let { pending ->
    val ready = pending.filter { it.pacing.canTakeNow }
    val limitedItems = pending.filter { !it.pacing.canTakeNow }
    val limited = limitedItems.joinToString { it.medication.primaryName }
    AlertDialog(
      onDismissRequest = { takeAllPromptKeys = null },
      icon = { Icon(Icons.Default.Warning, contentDescription = null) },
      title = { Text(pluralStringResource(R.plurals.today_take_all_anyway_title, pending.size, pending.size)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(stringResource(R.string.today_pacing_limits_apply, limited))
          limitedItems.forEach { item ->
            item.pacing.warning()?.let { warning ->
              Text(
                text = stringResource(R.string.notif_limit_line, item.medication.primaryName, warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      },
      confirmButton = {
        if (ready.isNotEmpty()) {
          Button(onClick = {
            takeAllPromptKeys = null
            onTakeAll(ready)
          }) { Text(pluralStringResource(R.plurals.today_take_ready, ready.size, ready.size)) }
        } else {
          Button(onClick = {
            takeAllPromptKeys = null
            onTakeAll(pending)
          }) { Text(stringResource(R.string.today_take_all)) }
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = { takeAllPromptKeys = null }) { Text(stringResource(R.string.action_cancel)) }
          if (ready.isNotEmpty()) {
            TextButton(onClick = {
              takeAllPromptKeys = null
              onTakeAll(pending)
            }) { Text(stringResource(R.string.today_take_all)) }
          }
        }
      },
    )
  }
}

/** Prompts for an optional reason when skipping a scheduled dose. */
@Composable
private fun SkipReasonDialog(
  item: ScheduledDoseItem,
  onDismiss: () -> Unit,
  onConfirm: (reason: String?) -> Unit,
) {
  var reason by rememberSaveable(item.key) { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.today_skip_named_question, item.medication.primaryName)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${item.doseText()} · ${item.bucket.name}", style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text(stringResource(R.string.field_skip_reason_optional)) },
          placeholder = { Text(stringResource(R.string.skip_reason_hint)) },
          maxLines = 3,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(reason.trim().takeIf { it.isNotEmpty() }) }) {
        Text(stringResource(R.string.action_skip))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
    },
  )
}

private enum class ExtraDoseTab(override val labelRes: Int) : Labeled {
  MEDICATIONS(R.string.medications_title),
  SUPPLEMENTS(R.string.supplements_title),
}

/** Pick any medication or supplement to log an extra dose of; splits tabs when both exist. */
@Composable
private fun ExtraDosePickerDialog(
  medications: List<RegimenItem>,
  onDismiss: () -> Unit,
  onPick: (RegimenItem) -> Unit,
) {
  val meds = remember(medications) { medications.filterIsInstance<Medication>() }
  val supplements = remember(medications) { medications.filterIsInstance<Supplement>() }
  val showTabs = meds.isNotEmpty() && supplements.isNotEmpty()
  var selectedTab by rememberSaveable {
    mutableStateOf(if (meds.isNotEmpty()) ExtraDoseTab.MEDICATIONS else ExtraDoseTab.SUPPLEMENTS)
  }
  val activeTab = when {
    meds.isEmpty() -> ExtraDoseTab.SUPPLEMENTS
    supplements.isEmpty() -> ExtraDoseTab.MEDICATIONS
    else -> selectedTab
  }
  val activeItems = if (activeTab == ExtraDoseTab.SUPPLEMENTS) supplements else meds
  var query by rememberSaveable { mutableStateOf("") }
  val matches = remember(activeItems, query) {
    val q = query.trim().lowercase()
    activeItems
      .filter {
        q.isEmpty() ||
          it.primaryName.lowercase().contains(q) ||
          it.secondaryName?.lowercase()?.contains(q) == true ||
          it.manufacturer?.lowercase()?.contains(q) == true ||
          it.ingredientsOrEmpty.any { ing -> ing.name.lowercase().contains(q) }
      }
      .sortedBy { it.primaryName.lowercase() }
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.today_log_extra_dose)) },
    text = {
      Column {
        if (showTabs) {
          AdaptiveSingleChoiceRow(
            options = ExtraDoseTab.entries,
            selected = activeTab,
            onSelect = {
              selectedTab = it
              query = ""
            },
            label = { it.label() },
            modifier = Modifier.padding(bottom = 8.dp),
          )
        }
        if (activeItems.size > 6 || query.isNotEmpty()) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = {
              Text(
                stringResource(
                  if (activeTab == ExtraDoseTab.SUPPLEMENTS) R.string.supplements_search else R.string.medications_search,
                ),
              )
            },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 8.dp),
          )
        }
        if (matches.isEmpty()) {
          Text(stringResource(R.string.list_no_matches, query), modifier = Modifier.padding(vertical = 8.dp))
        }
        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
          items(matches, key = { it.id }) { med ->
            val supporting = listOfNotNull(
              med.secondaryName,
              med.strength.takeIf { it.isNotBlank() },
              (med as? Supplement)?.manufacturer?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            ListItem(
              leadingContent = { FormIcon(med.form) },
              supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { line ->
                {
                  Text(
                    line,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              },
              colors = ListItemDefaults.colors(containerColor = Color.Transparent),
              modifier = Modifier.clickable { onPick(med) },
            ) { Text(med.primaryName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
  )
}

/** A scheduled, as-needed, or extra dose waiting for the user to say when it was taken. */
private sealed interface LogTimeRequest {
  val medication: RegimenItem
  val startWithOtherTime: Boolean

  data class Prn(val item: PrnDoseItem, override val startWithOtherTime: Boolean) : LogTimeRequest {
    override val medication get() = item.medication
  }

  data class Scheduled(val item: ScheduledDoseItem, override val startWithOtherTime: Boolean = true) : LogTimeRequest {
    override val medication get() = item.medication
  }
}

/** A pending "take" through the pacing/confirmation flow. */
private sealed interface TakeRequest {
  val medication: RegimenItem
  val pacing: PacingEvaluation
  val suggestedSite: String?

  /** [takenAtMillis] back-dates the log (null = now). [chooseSite] asks for the site before logging. */
  data class Scheduled(
    val item: ScheduledDoseItem,
    val takenAtMillis: Long? = null,
    val chooseSite: Boolean = false,
    val note: String? = null,
  ) : TakeRequest {
    override val medication get() = item.medication
    override val pacing get() = item.pacing
    override val suggestedSite get() = item.suggestedSite
  }

  /** [takenAtMillis] logs the dose at that time instead of now. [note] is saved with the log. */
  data class Prn(val item: PrnDoseItem, val takenAtMillis: Long? = null, val note: String? = null) : TakeRequest {
    override val medication get() = item.medication
    override val pacing get() = item.pacing
    override val suggestedSite get() = item.suggestedSite
  }
}

private fun pacingExplanation(res: Resources, pacing: PacingEvaluation, medication: RegimenItem): String {
  val parts = mutableListOf<String>()
  pacing.nextAllowedText(res.texts())?.let { parts.add(res.getString(R.string.pacing_next_dose, it)) }
  val doseLimitReached = pacing.isDailyDoseLimitReached ||
    (pacing.isDailyLimitReached && !pacing.isDailyAmountLimitReached && pacing.maxDailyDoses != null)
  val amountLimitReached = pacing.isDailyAmountLimitReached ||
    (pacing.isDailyLimitReached && !doseLimitReached)
  if (doseLimitReached && pacing.maxDailyDoses != null) {
    parts.add(res.getString(R.string.pacing_daily_limit, pacing.dosesTakenToday, formatNum(pacing.maxDailyDoses)))
  }
  if (amountLimitReached) {
    parts.add(res.getString(R.string.pacing_daily_amount_limit, medication.primaryName))
  }
  parts.add(res.getString(R.string.pacing_from_settings))
  return parts.joinToString(" ")
}

@Composable
private fun WindowSection(
  group: BucketDoseGroup,
  dateIso: String,
  phase: WindowPhase,
  isFutureDate: Boolean,
  nowMillis: Long,
  settings: AppSettings,
  occurrenceLabel: String? = null,
  onTake: (ScheduledDoseItem) -> Unit,
  onTakenOnTime: (ScheduledDoseItem) -> Unit,
  onTakeAtOtherTime: (ScheduledDoseItem) -> Unit,
  onSnooze: (ScheduledDoseItem) -> Unit,
  onSkip: (ScheduledDoseItem) -> Unit,
  onClearLog: (ScheduledDoseItem) -> Unit,
  onChangeSite: (ScheduledDoseItem) -> Unit,
  onTakeAll: (List<ScheduledDoseItem>) -> Unit,
  onOpenMedication: (String) -> Unit,
  onOpenWindow: () -> Unit,
) {
  val bucket = group.bucket
  val res = LocalResources.current
  var expanded by rememberSaveable(bucket.id, dateIso) { mutableStateOf(false) }
  val pending = group.items.filter { !it.isCompleted }
  val allSnoozed = phase == WindowPhase.MISSED &&
    pending.isNotEmpty() &&
    pending.all { DoseTimeline.activeSnoozeUntil(it, nowMillis) != null }
  val colors = MaterialTheme.colorScheme
  val (container, onContainer) = when {
    isFutureDate -> colors.surfaceContainerLow to colors.onSurface
    phase == WindowPhase.NOW -> colors.primaryContainer to colors.onPrimaryContainer
    allSnoozed -> colors.secondaryContainer to colors.onSecondaryContainer
    phase == WindowPhase.MISSED -> colors.errorContainer to colors.onErrorContainer
    else -> colors.surfaceContainerLow to colors.onSurface
  }
  val showItems = phase != WindowPhase.DONE || expanded
  val doneToggleLabel = stringResource(if (expanded) R.string.today_hide_doses else R.string.today_show_doses)

  Surface(
    color = container,
    contentColor = onContainer,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = Modifier
      .fillMaxWidth()
      .animateContentSize(),
  ) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (phase == WindowPhase.DONE) {
          Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = doneToggleLabel) { expanded = !expanded }
        } else {
          Modifier.fillMaxWidth()
        },
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = bucket.name,
              style = if (phase == WindowPhase.NOW && !isFutureDate) {
                MaterialTheme.typography.titleLarge
              } else {
                MaterialTheme.typography.titleMedium
              },
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .weight(1f, fill = false)
                .semantics { heading() },
            )
            Spacer(Modifier.width(8.dp))
            PhaseLabel(phase = phase, isFutureDate = isFutureDate, allSnoozed = allSnoozed)
          }
          Text(
            text = listOfNotNull(occurrenceLabel, windowTimeLabel(res, bucket)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = onContainer.copy(alpha = 0.8f),
          )
        }
        ReminderStatusButton(bucket = bucket, settings = settings, onClick = onOpenWindow)
        if (phase == WindowPhase.DONE) {
          Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = doneToggleLabel,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      if (phase == WindowPhase.DONE && !expanded) {
        Text(
          text = doneSummary(res, group),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = doneToggleLabel) { expanded = true }
            .padding(top = 4.dp, end = 12.dp),
        )
      }

      if (showItems) {
        Spacer(Modifier.height(8.dp))
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(end = 12.dp),
        ) {
          group.items.forEach { item ->
            DoseCard(
              item = item,
              phase = phase,
              isFutureDate = isFutureDate,
              nowMillis = nowMillis,
              snoozeMinutes = settings.snoozeMinutes,
              onTake = { onTake(item) },
              onTakenOnTime = { onTakenOnTime(item) },
              onTakeAtOtherTime = { onTakeAtOtherTime(item) },
              onSnooze = { onSnooze(item) },
              onSkip = { onSkip(item) },
              onClearLog = { onClearLog(item) },
              onChangeSite = { onChangeSite(item) },
              onOpenMedication = { onOpenMedication(item.medication.id) },
            )
          }
        }
        if (pending.size > 1 && !isFutureDate && (phase == WindowPhase.NOW || phase == WindowPhase.MISSED)) {
          TextButton(
            onClick = { onTakeAll(pending) },
            colors = ButtonDefaults.textButtonColors(contentColor = onContainer),
            modifier = Modifier.align(Alignment.End),
          ) {
            Text(stringResource(R.string.today_take_all_n, pending.size))
          }
        }
      }
    }
  }
}

private fun windowTimeLabel(res: Resources, bucket: TimeOfDayBucket): String =
  if (bucket.crossesMidnight) res.getString(R.string.today_window_overnight, bucket.formattedTime()) else bucket.formattedTime()

private fun doneSummary(res: Resources, group: BucketDoseGroup): String {
  val taken = group.takenCount
  val skipped = group.items.count { it.isSkipped }
  val last = group.items.mapNotNull { it.existingLog?.actionTimestampMillis }.maxOrNull()
  val parts = buildList {
    if (taken > 0) add(res.getQuantityString(R.plurals.today_done_taken, taken, taken))
    if (skipped > 0) add(res.getQuantityString(R.plurals.today_done_skipped, skipped, skipped))
    last?.let { add(res.getString(R.string.today_done_last_at, UiFormat.time(it))) }
  }
  return parts.joinToString(" · ")
}

@Composable
private fun PhaseLabel(phase: WindowPhase, isFutureDate: Boolean, allSnoozed: Boolean = false) {
  val text = when {
    isFutureDate -> stringResource(R.string.phase_scheduled)
    phase == WindowPhase.NOW -> stringResource(R.string.phase_now)
    phase == WindowPhase.UPCOMING -> stringResource(R.string.phase_upcoming)
    allSnoozed -> stringResource(R.string.enum_dose_snoozed)
    phase == WindowPhase.MISSED -> stringResource(R.string.phase_missed)
    else -> stringResource(R.string.phase_done)
  }
  val colors = MaterialTheme.colorScheme
  val (bg, fg) = when {
    isFutureDate -> colors.surfaceContainerHighest to colors.onSurfaceVariant
    phase == WindowPhase.NOW -> colors.primary to colors.onPrimary
    allSnoozed -> colors.secondary to colors.onSecondary
    phase == WindowPhase.MISSED -> colors.error to colors.onError
    phase == WindowPhase.DONE -> colors.secondaryContainer to colors.onSecondaryContainer
    else -> colors.surfaceContainerHighest to colors.onSurfaceVariant
  }
  Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.small) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
    )
  }
}

@Composable
private fun ReminderStatusButton(bucket: TimeOfDayBucket, settings: AppSettings, onClick: () -> Unit) {
  val remindersOn = settings.notificationsEnabled && bucket.notificationsEnabled
  val alarmOn = remindersOn && settings.alarmsEnabled && bucket.alarmAtWindowEnd
  val (icon, description) = when {
    !remindersOn -> Icons.Default.NotificationsOff to stringResource(R.string.reminder_off, bucket.name)
    alarmOn -> Icons.Default.Alarm to stringResource(
      R.string.reminder_and_alarm, bucket.name, bucket.formattedStartTime(), bucket.formattedEndTime(),
    )
    else -> Icons.Default.Notifications to stringResource(R.string.reminder_at, bucket.name, bucket.formattedStartTime())
  }
  IconButton(onClick = onClick) { Icon(icon, contentDescription = description) }
}

@Composable
private fun DoseCard(
  item: ScheduledDoseItem,
  phase: WindowPhase,
  isFutureDate: Boolean,
  nowMillis: Long,
  snoozeMinutes: Int,
  onTake: () -> Unit,
  onTakenOnTime: () -> Unit,
  onTakeAtOtherTime: () -> Unit,
  onSnooze: () -> Unit,
  onSkip: () -> Unit,
  onClearLog: () -> Unit,
  onChangeSite: () -> Unit,
  onOpenMedication: () -> Unit,
) {
  val med = item.medication
  val missed = DoseTimeline.isMissed(item, nowMillis)
  val snoozedUntil = DoseTimeline.activeSnoozeUntil(item, nowMillis)
  val warning = if (!item.isCompleted) item.pacing.warning() else null
  val canAct = !item.isCompleted && !isFutureDate
  val canSnooze = canAct && !missed && phase == WindowPhase.NOW
  val tracksSites = med.tracksSites
  var menuOpen by remember { mutableStateOf(false) }

  val statusText = when {
    item.isTaken -> stringResource(R.string.status_taken_at, UiFormat.time(item.existingLog!!.actionTimestampMillis)) +
      (item.existingLog.siteUsed?.let { " · $it" } ?: "")
    item.isSkipped -> stringResource(R.string.status_skipped) +
      (item.existingLog?.notes?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
    snoozedUntil != null -> stringResource(R.string.status_snoozed_until, UiFormat.time(snoozedUntil))
    missed -> stringResource(R.string.phase_missed)
    else -> null
  }
  val takeLabel = when {
    !item.pacing.canTakeNow -> stringResource(R.string.take_anyway_ellipsis)
    missed -> stringResource(R.string.take_now)
    phase == WindowPhase.UPCOMING -> stringResource(R.string.take_early)
    else -> stringResource(R.string.take)
  }
  // Overdue: either taking it late (now) or it was taken on time and just not logged, which is
  // recorded at the window's end.
  val windowEnd = if (missed) DoseAlarmTiming.windowEndMillis(item.bucket, item.dateIso) else null
  val canLogOnTime = canAct && windowEnd != null
  // Flipping a logged dose between taken and skipped directly; take and skip overwrite the
  // existing log (with Undo), so there's no need to clear it first.
  val canMarkTaken = item.isSkipped && !isFutureDate
  val canMarkSkipped = item.isTaken && !isFutureDate
  val markTakenOnTimeAt = if (canMarkTaken) {
    DoseAlarmTiming.windowEndMillis(item.bucket, item.dateIso)?.takeIf { it <= nowMillis }
  } else null

  val clearLabelRes = when (item.existingLog?.status) {
    DoseStatus.SKIPPED -> R.string.action_undo_skip
    DoseStatus.SNOOZED -> R.string.action_cancel_snooze
    else -> R.string.mark_not_taken
  }

  val a11yActions = buildList {
    if (canAct) add(CustomAccessibilityAction(takeLabel.removeSuffix("…")) { onTake(); true })
    if (canLogOnTime) {
      add(CustomAccessibilityAction(stringResource(R.string.a11y_taken_on_time, UiFormat.time(windowEnd))) { onTakenOnTime(); true })
    }
    if (canAct) add(CustomAccessibilityAction(stringResource(R.string.a11y_taken_at_other_time)) { onTakeAtOtherTime(); true })
    if (canSnooze) add(CustomAccessibilityAction(pluralStringResource(R.plurals.a11y_snooze_minutes, snoozeMinutes, snoozeMinutes)) { onSnooze(); true })
    if (canAct && med.activeSites.size > 1) {
      add(CustomAccessibilityAction(stringResource(R.string.take_different_site)) { onChangeSite(); true })
    }
    if (canAct) add(CustomAccessibilityAction(stringResource(R.string.action_skip)) { onSkip(); true })
    if (canMarkTaken) {
      if (markTakenOnTimeAt != null) {
        add(CustomAccessibilityAction(stringResource(R.string.a11y_mark_taken_on_time, UiFormat.time(markTakenOnTimeAt))) { onTakenOnTime(); true })
        add(CustomAccessibilityAction(stringResource(R.string.mark_taken_now)) { onTake(); true })
      } else {
        add(CustomAccessibilityAction(stringResource(R.string.mark_taken)) { onTake(); true })
      }
      add(CustomAccessibilityAction(stringResource(R.string.a11y_mark_taken_at_other_time)) { onTakeAtOtherTime(); true })
    }
    if (canMarkSkipped) add(CustomAccessibilityAction(stringResource(R.string.mark_skipped)) { onSkip(); true })
    if (item.existingLog != null) add(CustomAccessibilityAction(stringResource(clearLabelRes)) { onClearLog(); true })
  }
  val subtitle = med.todaySubtitle()
  val openMedicationLabel = stringResource(if (med.isSupplement) R.string.a11y_open_supplement else R.string.a11y_open_medication)
  val a11yDescription = listOfNotNull(
    med.primaryName,
    subtitle.takeIf { it.isNotEmpty() },
    item.doseText(),
    if (item.isNewDose && !item.isCompleted) stringResource(R.string.dose_new_from_today) else null,
    statusText,
    warning,
    if (tracksSites && !item.isCompleted) item.suggestedSite?.let { stringResource(R.string.dose_site, it) } else null,
  ).joinToString(", ")

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier
      .fillMaxWidth()
      .clearAndSetSemantics {
        contentDescription = a11yDescription
        customActions = a11yActions
        onClick(label = openMedicationLabel) { onOpenMedication(); true }
      },
    onClick = onOpenMedication,
  ) {
    Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
      Row(verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
          Text(
            text = med.primaryName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (subtitle.isNotEmpty()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = item.doseText(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
          )
        }
        Box {
          IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more)) }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (canLogOnTime) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.mark_taken_on_time, UiFormat.time(windowEnd))) },
                leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                onClick = { menuOpen = false; onTakenOnTime() },
              )
            }
            if (canAct) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.taken_at_other_time)) },
                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                onClick = { menuOpen = false; onTakeAtOtherTime() },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.action_skip)) },
                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                onClick = { menuOpen = false; onSkip() },
              )
            }
            if (canAct && med.activeSites.size > 1) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.take_different_site)) },
                leadingIcon = { Icon(Icons.Default.Autorenew, contentDescription = null) },
                onClick = { menuOpen = false; onChangeSite() },
              )
            }
            if (canMarkTaken) {
              if (markTakenOnTimeAt != null) {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.mark_taken_on_time, UiFormat.time(markTakenOnTimeAt))) },
                  leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                  onClick = { menuOpen = false; onTakenOnTime() },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.mark_taken_now)) },
                  leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                  onClick = { menuOpen = false; onTake() },
                )
              } else {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.mark_taken)) },
                  leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                  onClick = { menuOpen = false; onTake() },
                )
              }
              DropdownMenuItem(
                text = { Text(stringResource(R.string.mark_taken_at_other_time)) },
                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                onClick = { menuOpen = false; onTakeAtOtherTime() },
              )
            }
            if (canMarkSkipped) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.mark_skipped)) },
                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                onClick = { menuOpen = false; onSkip() },
              )
            }
            if (item.existingLog != null) {
              DropdownMenuItem(
                text = { Text(stringResource(clearLabelRes)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
                onClick = { menuOpen = false; onClearLog() },
              )
            }
            DropdownMenuItem(
              text = { Text(stringResource(if (med.isSupplement) R.string.view_supplement else R.string.view_medication)) },
              leadingIcon = { Icon(Icons.Default.Medication, contentDescription = null) },
              onClick = { menuOpen = false; onOpenMedication() },
            )
          }
        }
      }

      Column(modifier = Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A titration step starts today: worth a second look before taking the usual amount.
        if (item.isNewDose && !item.isCompleted) {
          StatusLine(icon = Icons.Default.Info, text = stringResource(R.string.dose_new_from_today), color = MaterialTheme.colorScheme.primary)
        }
        if (tracksSites && !item.isCompleted && item.suggestedSite != null) {
          StatusLine(
            icon = if (med.rotatesSites) Icons.Default.Autorenew else Icons.Default.Place,
            text = stringResource(R.string.dose_site_line, item.suggestedSite),
          )
        }
        statusText?.let { text ->
          val icon = when {
            item.isTaken -> Icons.Default.Check
            item.isSkipped -> Icons.Default.Close
            snoozedUntil != null -> Icons.Default.Snooze
            else -> Icons.Default.Warning
          }
          StatusLine(
            icon = icon,
            text = text,
            color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        warning?.let { StatusLine(icon = Icons.Default.Warning, text = it, color = MaterialTheme.colorScheme.error) }

        if (canAct) {
          Spacer(Modifier.height(4.dp))
          val snoozeLabel = stringResource(R.string.action_snooze)
          val skipLabel = stringResource(R.string.action_skip)
          val stackButtons = isLargeFontScale() || (canSnooze && LocalDensity.current.fontScale >= 1.15f)
          if (stackButtons) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (!item.pacing.canTakeNow || phase == WindowPhase.UPCOMING) {
                OutlinedButton(onClick = onTake, modifier = Modifier.fillMaxWidth()) { Text(takeLabel, textAlign = TextAlign.Center) }
              } else {
                Button(onClick = onTake, modifier = Modifier.fillMaxWidth()) {
                  Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(takeLabel, textAlign = TextAlign.Center)
                }
              }
              if (canSnooze) {
                FilledTonalButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth()) {
                  Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(snoozeLabel, textAlign = TextAlign.Center)
                }
              }
              OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(skipLabel, textAlign = TextAlign.Center)
              }
            }
          } else {
            val compactPadding = if (canSnooze) PaddingValues(horizontal = 10.dp, vertical = 8.dp) else ButtonDefaults.ContentPadding
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              if (!item.pacing.canTakeNow || phase == WindowPhase.UPCOMING) {
                OutlinedButton(
                  onClick = onTake,
                  modifier = Modifier.weight(1f),
                  contentPadding = compactPadding,
                ) { Text(takeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
              } else {
                Button(
                  onClick = onTake,
                  modifier = Modifier.weight(1f),
                  contentPadding = compactPadding,
                ) {
                  Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(takeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
              }
              if (canSnooze) {
                FilledTonalButton(onClick = onSnooze, contentPadding = compactPadding) {
                  Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(snoozeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              OutlinedButton(
                onClick = onSkip,
                modifier = if (canSnooze) Modifier else Modifier.weight(1f),
                contentPadding = compactPadding,
              ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(skipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatusLine(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  text: String,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
  }
}

@Composable
private fun PrnCard(
  item: PrnDoseItem,
  isToday: Boolean,
  enabled: Boolean,
  onLog: () -> Unit,
  onLogAtOtherTime: () -> Unit,
  onOpenMedication: () -> Unit,
) {
  val med = item.medication
  val warning = item.pacing.warning()
  val dailyNote = item.pacing.maxDailyDoses?.let {
    stringResource(
      if (isToday) R.string.prn_daily_note_today else R.string.prn_daily_note_that_day,
      item.pacing.dosesTakenToday,
      formatNum(it),
    )
  }
  val logLabel = stringResource(R.string.prn_log_label, formatNum(item.doseAmount), item.doseUnit.symbol)
  val logOtherTimeLabel = stringResource(R.string.prn_log_other_time_label, logLabel)
  val subtitle = med.todaySubtitle()
  val readyLabel = stringResource(R.string.status_ready)
  val openMedicationLabel = stringResource(if (med.isSupplement) R.string.a11y_open_supplement else R.string.a11y_open_medication)
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.extraLarge,
    onClick = onOpenMedication,
    modifier = Modifier
      .fillMaxWidth()
      .clearAndSetSemantics {
        contentDescription = listOfNotNull(med.primaryName, subtitle.takeIf { it.isNotEmpty() }, warning ?: readyLabel, dailyNote)
          .joinToString(", ")
        onClick(label = openMedicationLabel) { onOpenMedication(); true }
        if (enabled) {
          customActions = listOf(
            CustomAccessibilityAction(logLabel) { onLog(); true },
            CustomAccessibilityAction(logOtherTimeLabel) { onLogAtOtherTime(); true },
          )
        }
      },
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = med.primaryName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotEmpty()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (warning != null) {
        StatusLine(icon = Icons.Default.Warning, text = warning, color = MaterialTheme.colorScheme.error)
      } else {
        StatusLine(icon = Icons.Default.Check, text = listOfNotNull(readyLabel, dailyNote).joinToString(" · "))
      }
      if (enabled) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          TextButton(onClick = onLogAtOtherTime) { Text(stringResource(R.string.log_time_other)) }
          if (warning != null) {
            OutlinedButton(onClick = onLog) { Text(stringResource(R.string.prn_log_anyway, logLabel), textAlign = TextAlign.Center) }
          } else {
            FilledTonalButton(onClick = onLog) { Text(logLabel, textAlign = TextAlign.Center) }
          }
        }
      }
    }
  }
}

@Composable
private fun DayLogList(
  logs: List<DoseLog>,
  medications: List<RegimenItem>,
  onEdit: (DoseLog) -> Unit,
) {
  val medMap = remember(medications) { medications.associateBy { it.id } }
  GroupedColumn {
    logs.forEachIndexed { index, log ->
      val med = medMap[log.medicationId]
      val name = med?.primaryName ?: stringResource(R.string.label_medication)
      val loggedAt = stringResource(
        if (log.status == DoseStatus.SKIPPED) R.string.log_skipped_at else R.string.log_taken_at,
        UiFormat.time(log.actionTimestampMillis),
      )
      // The editor needs the medication; if the record is truly missing, the row stays read-only.
      GroupItem(index = index, count = logs.size, onClick = if (med != null) ({ onEdit(log) }) else null) {
        ListItem(
          supportingContent = {
            Text(
              listOfNotNull(
                loggedAt,
                log.siteUsed,
                log.notes?.takeIf { it.isNotBlank() },
              ).joinToString(" · "),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          },
          trailingContent = if (med != null) {
            { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
          } else {
            null
          },
          colors = groupListItemColors(),
        ) {
          val headline = if (log.status == DoseStatus.SKIPPED) {
            "$name · ${log.status.label()}"
          } else {
            "$name · ${formatNum(log.amountTaken)} ${log.amountUnit.symbol}"
          }
          Text(headline)
        }
      }
    }
  }
}

@Composable
private fun NoticeCard(
  text: String,
  actionLabel: String,
  onAction: () -> Unit,
  icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.NotificationsOff,
) {
  val onContainer = MaterialTheme.colorScheme.onTertiaryContainer
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = onContainer,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(icon, contentDescription = null)
      Spacer(Modifier.width(12.dp))
      Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
      TextButton(
        onClick = onAction,
        colors = ButtonDefaults.textButtonColors(contentColor = onContainer),
      ) { Text(actionLabel) }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyDayCard(
  hasAnyMedications: Boolean,
  hasAnySchedules: Boolean,
  isToday: Boolean,
  onAddMedication: () -> Unit,
  onLoadDemoData: (() -> Unit)?,
  onRestoreBackup: ((Uri) -> Unit)?,
) {
  var confirmDemo by rememberSaveable { mutableStateOf(false) }
  val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) onRestoreBackup?.invoke(uri)
  }
  val isFirstRun = !hasAnyMedications
  val isRestDay = hasAnyMedications && hasAnySchedules

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(if (hasAnyMedications) R.string.today_nothing_scheduled else R.string.today_no_medications),
        style = MaterialTheme.typography.titleMedium,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = stringResource(
          when {
            isFirstRun -> R.string.today_empty_first_run
            isRestDay -> if (isToday) R.string.today_rest_day_today else R.string.today_rest_day_other
            else -> R.string.today_empty_with_meds
          },
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (!isRestDay) {
        Spacer(Modifier.height(16.dp))
        // Wraps onto a second line on narrow screens instead of squeezing the buttons.
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(onClick = onAddMedication) { Text(stringResource(R.string.medications_add)) }
          if (isFirstRun && onRestoreBackup != null) {
            OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.backup_restore_title)) }
          }
          if (isFirstRun && onLoadDemoData != null) {
            OutlinedButton(onClick = { confirmDemo = true }) { Text(stringResource(R.string.demo_load)) }
          }
        }
      }
    }
  }

  if (confirmDemo && onLoadDemoData != null) {
    ConfirmDialog(
      title = stringResource(R.string.demo_load_title),
      text = stringResource(R.string.demo_load_text),
      confirmLabel = stringResource(R.string.demo_load),
      onConfirm = {
        confirmDemo = false
        onLoadDemoData()
      },
      onDismiss = { confirmDemo = false },
    )
  }
}

@Composable
fun SiteSelectionDialog(
  medication: RegimenItem,
  suggestedSite: String?,
  lastSiteUsed: String?,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var selected by remember(suggestedSite, medication.id) {
    mutableStateOf(suggestedSite ?: medication.activeSites.firstOrNull().orEmpty())
  }
  val suggestionLabel = stringResource(if (medication.rotatesSites) R.string.site_next_in_rotation else R.string.site_same_as_last)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.site_choose)) },
    text = {
      // Scrolls: a long site list would otherwise push the buttons off a short window.
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        lastSiteUsed?.takeIf { it.isNotBlank() }?.let {
          Text(
            stringResource(R.string.site_last_used, it),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
          )
        }
        medication.activeSites.forEach { site ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .selectable(selected = selected == site, role = Role.RadioButton, onClick = { selected = site })
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = selected == site, onClick = null)
            Spacer(Modifier.width(12.dp))
            Column {
              Text(site, style = MaterialTheme.typography.bodyLarge)
              if (site == suggestedSite) {
                Text(
                  suggestionLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(selected) }, enabled = selected.isNotBlank()) { Text(stringResource(R.string.action_log_dose)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
  )
}

@kotlinx.serialization.Serializable
private data class SavedTakePrompt(
  val kind: String,
  val targetKey: String,
  val takenAtMillis: Long? = null,
  val note: String? = null,
  val chooseSite: Boolean = false,
)

private fun RegimenItem.todaySubtitle(): String = listOfNotNull(
  secondaryName?.takeIf { it.isNotBlank() },
  strength.takeIf { it.isNotBlank() },
  (this as? Supplement)?.manufacturer?.takeIf { it.isNotBlank() },
).distinct().joinToString(" · ")

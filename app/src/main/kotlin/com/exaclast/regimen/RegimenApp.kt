package com.exaclast.regimen

import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.exaclast.regimen.domain.Adjustments
import com.exaclast.regimen.domain.IndicationTimeline
import com.exaclast.regimen.domain.DoseEngine
import com.exaclast.regimen.domain.DoseTimeline
import com.exaclast.regimen.domain.ScheduleVersioning
import com.exaclast.regimen.model.AppSettings
import com.exaclast.regimen.model.Medication
import com.exaclast.regimen.model.MedicationSchedule
import com.exaclast.regimen.model.Supplement
import com.exaclast.regimen.model.ThemeMode
import com.exaclast.regimen.notifications.DoseNotificationStage
import com.exaclast.regimen.ui.RegimenViewModel
import com.exaclast.regimen.ui.components.ChangeOrFixDialog
import com.exaclast.regimen.ui.components.LocalBottomBarShown
import com.exaclast.regimen.ui.components.LocalSnackbarHostState
import com.exaclast.regimen.ui.navigation.BackupEncryptionMode
import com.exaclast.regimen.ui.navigation.Navigator
import com.exaclast.regimen.ui.navigation.Route
import com.exaclast.regimen.ui.navigation.TopLevel
import com.exaclast.regimen.ui.navigation.isFullScreenTask
import com.exaclast.regimen.ui.screens.AdjustmentEditorScreen
import com.exaclast.regimen.ui.screens.BackupEncryptionScreen
import com.exaclast.regimen.ui.screens.BackupRestoreScreen
import com.exaclast.regimen.ui.screens.CareScreen
import com.exaclast.regimen.ui.screens.CareSummaryScreen
import com.exaclast.regimen.ui.screens.IndicationDetailScreen
import com.exaclast.regimen.ui.screens.IndicationEditorScreen
import com.exaclast.regimen.ui.screens.IndicationListScreen
import com.exaclast.regimen.ui.screens.DiagnosticsTarget
import com.exaclast.regimen.ui.screens.DoseLogEditorScreen
import com.exaclast.regimen.ui.screens.DoseWindowEditorScreen
import com.exaclast.regimen.ui.screens.MedicationDetailScreen
import com.exaclast.regimen.ui.screens.MedicationEditorScreen
import com.exaclast.regimen.ui.screens.MedicationListScreen
import com.exaclast.regimen.ui.screens.ProviderDetailScreen
import com.exaclast.regimen.ui.screens.ProviderEditorScreen
import com.exaclast.regimen.ui.screens.ProviderListScreen
import com.exaclast.regimen.ui.screens.ScheduleEditorScreen
import com.exaclast.regimen.ui.screens.SettingsScreen
import com.exaclast.regimen.ui.screens.SettingsRemindersScreen
import com.exaclast.regimen.ui.screens.SettingsMedicationsScreen
import com.exaclast.regimen.ui.screens.SettingsBackupScreen
import com.exaclast.regimen.ui.screens.SettingsAppearanceScreen
import com.exaclast.regimen.ui.screens.SettingsScanningScreen
import com.exaclast.regimen.ui.screens.SettingsDiagnosticsScreen
import com.exaclast.regimen.ui.screens.StartupPermissionsDialog
import com.exaclast.regimen.ui.screens.SupplementEditorScreen
import com.exaclast.regimen.ui.screens.TodayScreen
import com.exaclast.regimen.ui.theme.RegimenTheme
import kotlinx.coroutines.flow.collectLatest

@Composable
fun RegimenApp(
  /** Rises each time the launcher shortcut asks for the health summary. */
  openSummaryRequest: Int = 0,
  viewModel: RegimenViewModel = viewModel(),
) {
  val context = LocalContext.current
  val resources = LocalResources.current
  val isDebugBuild = remember(context) {
    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 || context.packageName.endsWith(".dev")
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snapshot = uiState.snapshot
  val backupEncryptionConfigured by viewModel.backupEncryptionConfigured.collectAsStateWithLifecycle()
  val backupKeyLost by viewModel.backupKeyLost.collectAsStateWithLifecycle()
  val pendingExport by viewModel.pendingExport.collectAsStateWithLifecycle()
  val autoBackupStatus by viewModel.autoBackupStatus.collectAsStateWithLifecycle()
  val autoBackupBusy by viewModel.autoBackupBusy.collectAsStateWithLifecycle()
  val pendingAutoBackupSetup by viewModel.pendingAutoBackupSetup.collectAsStateWithLifecycle()
  val settings = snapshot.settings
  val backStack = rememberNavBackStack(Route.Today)
  val navigator = remember(backStack) { Navigator(backStack) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(openSummaryRequest) {
    if (openSummaryRequest > 0 && navigator.current !is Route.CareSummary) navigator.navigate(Route.CareSummary)
  }

  // One message at a time; a newer message replaces the one on screen.
  LaunchedEffect(viewModel) {
    viewModel.messages.collectLatest { message ->
      val result = snackbarHostState.showSnackbar(
        message = message.text,
        actionLabel = if (message.undo != null) resources.getString(R.string.action_undo) else null,
        withDismissAction = message.undo != null,
        // Undo needs time to read and reach; Long also honors the system accessibility timeout.
        duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
      )
      if (result == SnackbarResult.ActionPerformed) message.undo?.let(viewModel::undo)
    }
  }

  val useDarkTheme = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val current = navigator.current ?: Route.Today
  val visibleTabs = TopLevel.entries.filter { tab ->
    when (tab) {
      TopLevel.CARE -> snapshot.tracksProviders || snapshot.tracksIndications
      else -> true
    }
  }
  // Tracking switched off while that tab's screens were underneath (e.g. from Settings): once
  // back on them, return to Today rather than leave the user on a hidden section.
  val hiddenTabShowing = navigator.currentTab !in visibleTabs && current !is Route.Settings
  LaunchedEffect(hiddenTabShowing) {
    if (hiddenTabShowing) navigator.selectTab(TopLevel.TODAY)
  }
  val layoutType = if (current.isFullScreenTask) {
    NavigationSuiteType.None
  } else {
    NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
  }

  RegimenTheme(darkTheme = useDarkTheme, dynamicColor = settings.dynamicColor) {
    CompositionLocalProvider(
      LocalSnackbarHostState provides snackbarHostState,
      LocalBottomBarShown provides (
        layoutType == NavigationSuiteType.NavigationBar ||
          layoutType == NavigationSuiteType.ShortNavigationBarCompact ||
          layoutType == NavigationSuiteType.ShortNavigationBarMedium
      ),
    ) {
      NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
          visibleTabs.forEach { tab ->
            item(
              selected = navigator.currentTab == tab,
              onClick = {
                if (tab == TopLevel.TODAY) viewModel.goToToday()
                navigator.selectTab(tab)
              },
              icon = {
                if (tab == TopLevel.TODAY && uiState.todayPendingCount > 0) {
                  BadgedBox(badge = { Badge { Text(uiState.todayPendingCount.toString()) } }) {
                    Icon(tab.icon, contentDescription = null)
                  }
                } else {
                  Icon(tab.icon, contentDescription = null)
                }
              },
              label = { Text(stringResource(tab.labelRes)) },
            )
          }
        },
      ) {
        NavDisplay(
          backStack = backStack,
          onBack = { navigator.back() },
          entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
          entryProvider = entryProvider {
            entry<Route.Today> {
              TodayScreen(
                uiState = uiState,
                onPreviousDay = { viewModel.shiftDateByDays(-1) },
                onNextDay = { viewModel.shiftDateByDays(1) },
                onGoToToday = viewModel::goToToday,
                onOpenSettings = { navigator.navigate(Route.Settings) },
                onOpenSummary = { navigator.navigate(Route.CareSummary) },
                onTake = viewModel::takeScheduledDose,
                onSkip = viewModel::skipScheduledDose,
                onSnooze = { viewModel.snoozeScheduledDose(it) },
                onClearLog = viewModel::clearScheduledDoseLog,
                onTakeAll = viewModel::takeAllPending,
                onLogPrn = { item, site, takenAtMillis, note ->
                  viewModel.logPrnOrCustomDose(
                    item.medication,
                    item.doseAmount,
                    item.doseUnit,
                    site,
                    uiState.selectedDateIso,
                    takenAtMillis,
                    note,
                  )
                },
                onEditLog = { navigator.navigate(Route.DoseLogEditor(it.id)) },
                onOpenMedication = { navigator.navigate(Route.MedicationDetail(it)) },
                onOpenWindow = { navigator.navigate(Route.DoseWindowEditor(it)) },
                onAddMedication = { navigator.navigate(Route.MedicationEditor()) },
                onReviewYesterday = { viewModel.selectDate(uiState.yesterdayIso) },
                onLoadDemoData = if (isDebugBuild) viewModel::resetToSampleData else null,
                onRestoreBackup = { uri ->
                  viewModel.openBackup(uri)
                  navigator.navigate(Route.BackupRestore)
                },
              )
            }

            entry<Route.Medications> {
              MedicationListScreen(
                snapshot = snapshot,
                grouping = settings.medicationGrouping,
                onGroupingChange = { viewModel.saveSettings(settings.copy(medicationGrouping = it)) },
                onOpenMedication = { navigator.navigate(Route.MedicationDetail(it)) },
                onAddMedication = { navigator.navigate(Route.MedicationEditor()) },
                isSupplements = false,
              )
            }

            entry<Route.Supplements> {
              MedicationListScreen(
                snapshot = snapshot,
                grouping = settings.medicationGrouping,
                onGroupingChange = { viewModel.saveSettings(settings.copy(medicationGrouping = it)) },
                onOpenMedication = { navigator.navigate(Route.MedicationDetail(it)) },
                onAddMedication = { navigator.navigate(Route.SupplementEditor()) },
                isSupplements = true,
              )
            }

            entry<Route.Care> {
              CareScreen(
                snapshot = snapshot,
                onOpenIndication = { navigator.navigate(Route.IndicationDetail(it)) },
                onAddIndication = { navigator.navigate(Route.IndicationEditor()) },
                onOpenProvider = { navigator.navigate(Route.ProviderDetail(it)) },
                onAddProvider = { navigator.navigate(Route.ProviderEditor()) },
                onOpenSummary = { navigator.navigate(Route.CareSummary) },
              )
            }

            entry<Route.MedicationDetail> { key ->
              MedicationDetailScreen(
                medicationId = key.id,
                snapshot = snapshot,
                nowMillis = uiState.nowMillis,
                todayIso = uiState.todayIso,
                promptForSchedule = key.promptForSchedule,
                dueDose = DoseTimeline.nextDoseFor(key.id, uiState.carriedOver, uiState.todayBoard),
                onTakeDose = { item, site, takenAtMillis, note ->
                  viewModel.takeScheduledDose(item, site, takenAtMillis, note)
                },
                // Also used when the medication is deleted, so it must not pop the screen beneath.
                onBack = { navigator.backFrom(key) },
                onEdit = {
                  val isSupp = snapshot.medications.find { it.id == key.id } is Supplement
                  navigator.navigate(if (isSupp) Route.SupplementEditor(key.id) else Route.MedicationEditor(key.id))
                },
                onDelete = {
                  viewModel.deleteMedication(key.id)
                  navigator.back()
                },
                onAddSchedule = { navigator.navigate(Route.ScheduleEditor(key.id)) },
                onEditSchedule = { navigator.navigate(Route.ScheduleEditor(key.id, it.id)) },
                onDeleteSchedule = viewModel::deleteSchedule,
                onLogDose = { med, site, takenAtMillis, note ->
                  viewModel.logPrnOrCustomDose(med, siteUsed = site, takenAtMillis = takenAtMillis, note = note)
                },
                onEditLog = { navigator.navigate(Route.DoseLogEditor(it.id)) },
                onOpenProvider = { navigator.navigate(Route.ProviderDetail(it)) },
                onOpenIndication = { navigator.navigate(Route.IndicationDetail(it)) },
                onPlanChange = { navigator.navigate(Route.AdjustmentEditor(key.id)) },
                onOpenChange = { navigator.navigate(Route.AdjustmentEditor(key.id, it)) },
              )
            }

            entry<Route.AdjustmentEditor> { key ->
              val medication = snapshot.medications.find { it.id == key.medicationId }
              val existing = key.adjustmentId?.let { id -> medication?.adjustments?.find { it.id == id } }
              if (medication == null || (key.adjustmentId != null && existing == null)) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                val today = java.time.LocalDate.now()
                AdjustmentEditorScreen(
                  medication = medication,
                  schedules = snapshot.schedules.filter { s ->
                    s.medicationId == medication.id &&
                      s.deletedAtEpochMillis == null &&
                      (!s.hasEndedBefore(today) || existing?.scheduleDoses?.any { it.scheduleId == s.id } == true)
                  },
                  buckets = snapshot.buckets,
                  initial = existing,
                  onClose = navigator::back,
                  onSave = {
                    viewModel.saveAdjustment(medication.id, it)
                    navigator.back()
                  },
                  onDelete = existing?.let { adjustment ->
                    {
                      navigator.back()
                      viewModel.deleteAdjustment(medication.id, adjustment.id)
                    }
                  },
                )
              }
            }

            entry<Route.MedicationEditor> { key ->
              val existing = key.id?.let { id -> snapshot.medications.find { it.id == id } as? Medication }
              if (key.id != null && existing == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                // Past indications and providers are only offered if this medication already uses them.
                val today = java.time.LocalDate.now()
                // An edit to a dose, strength or injection details that doses were logged with asks first.
                var pendingEdit by remember { mutableStateOf<Medication?>(null) }
                fun finish(saved: com.exaclast.regimen.model.RegimenItem) {
                  viewModel.saveMedication(saved)
                  if (existing == null) {
                    navigator.replace(Route.MedicationDetail(saved.id, promptForSchedule = true))
                  } else {
                    navigator.back()
                  }
                }
                pendingEdit?.let { edited ->
                  val current = Adjustments.asOf(existing!!, today)
                  val parts = Adjustments.askParts(current, edited)
                  ChangeOrFixDialog(
                    what = android.icu.text.ListFormatter.getInstance(LocalConfiguration.current.locales[0])
                      .format(parts.map { stringResource(it.labelRes) }),
                    clearsNdc = Adjustments.clearsNdc(current, edited),
                    onDismiss = { pendingEdit = null },
                    onConfirm = { mode ->
                      pendingEdit = null
                      finish(Adjustments.applyMedicationEdit(existing, edited, mode, today))
                    },
                  )
                }
                MedicationEditorScreen(
                  // Editors show today's values; adjustments are kept by applyMedicationEdit.
                  initialMedication = existing?.let { Adjustments.asOf(it, today) as Medication },
                  indications = snapshot.indications.filter {
                    !snapshot.isArchived(it, today) || it.id in existing?.indicationIds.orEmpty()
                  },
                  providers = snapshot.providers.filter {
                    !IndicationTimeline.isPast(it, today) || it.id == existing?.prescriberId
                  },
                  showIndications = snapshot.tracksIndications,
                  showProviders = snapshot.tracksProviders,
                  configuredPatientName = settings.patientName,
                  allowFdaLookup = settings.allowFdaLookup,
                  onDismiss = navigator::back,
                  onSave = { med ->
                    when {
                      existing == null -> finish(med)
                      Adjustments.shouldAskForMedication(existing, med, snapshot.doseLogs, today) -> pendingEdit = med
                      else -> finish(Adjustments.applyMedicationEdit(existing, med, Adjustments.EditMode.Fix, today))
                    }
                  },
                )
              }
            }

            entry<Route.SupplementEditor> { key ->
              val existing = key.id?.let { id -> snapshot.medications.find { it.id == id } as? Supplement }
              if (key.id != null && existing == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                val today = java.time.LocalDate.now()
                var pendingEdit by remember { mutableStateOf<Supplement?>(null) }
                fun finish(saved: com.exaclast.regimen.model.RegimenItem) {
                  viewModel.saveMedication(saved)
                  if (existing == null) {
                    navigator.replace(Route.MedicationDetail(saved.id, promptForSchedule = true))
                  } else {
                    navigator.back()
                  }
                }
                pendingEdit?.let { edited ->
                  val current = Adjustments.asOf(existing!!, today)
                  val parts = Adjustments.askParts(current, edited)
                  ChangeOrFixDialog(
                    what = android.icu.text.ListFormatter.getInstance(LocalConfiguration.current.locales[0])
                      .format(parts.map { stringResource(it.labelRes) }),
                    clearsNdc = false,
                    onDismiss = { pendingEdit = null },
                    onConfirm = { mode ->
                      pendingEdit = null
                      finish(Adjustments.applyMedicationEdit(existing, edited, mode, today))
                    },
                  )
                }
                SupplementEditorScreen(
                  initialSupplement = existing?.let { Adjustments.asOf(it, today) as Supplement },
                  indications = snapshot.indications.filter {
                    !snapshot.isArchived(it, today) || it.id in existing?.indicationIds.orEmpty()
                  },
                  providers = snapshot.providers.filter {
                    !IndicationTimeline.isPast(it, today) || it.id == existing?.prescriberId
                  },
                  showIndications = snapshot.tracksIndications,
                  showProviders = snapshot.tracksProviders,
                  onDismiss = navigator::back,
                  onSave = { supp ->
                    when {
                      existing == null -> finish(supp)
                      Adjustments.shouldAskForMedication(existing, supp, snapshot.doseLogs, today) -> pendingEdit = supp
                      else -> finish(Adjustments.applyMedicationEdit(existing, supp, Adjustments.EditMode.Fix, today))
                    }
                  },
                )
              }
            }

            entry<Route.ScheduleEditor> { key ->
              val medication = snapshot.medications.find { it.id == key.medicationId }
              val schedule = key.scheduleId?.let { id -> snapshot.schedules.find { it.id == id } }
              if (medication == null || (key.scheduleId != null && schedule == null)) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                val today = java.time.LocalDate.now()
                var pendingEdit by remember { mutableStateOf<MedicationSchedule?>(null) }
                fun finish(edited: MedicationSchedule, mode: Adjustments.EditMode) {
                  if (schedule == null) {
                    viewModel.saveSchedule(edited)
                  } else {
                    val result = ScheduleVersioning.apply(
                      medication = medication,
                      original = schedule,
                      edited = edited,
                      mode = mode,
                      today = today,
                      buckets = snapshot.buckets,
                    )
                    viewModel.saveScheduleEdit(result.updatedMedication, result.schedulesToSave)
                  }
                  navigator.back()
                }
                pendingEdit?.let { edited ->
                  val parts = ScheduleVersioning.changedParts(medication, schedule!!, edited, today)
                  ChangeOrFixDialog(
                    what = android.icu.text.ListFormatter.getInstance(LocalConfiguration.current.locales[0])
                      .format(parts.map { stringResource(it.labelRes) }),
                    showNote = ScheduleVersioning.Part.DOSE in parts,
                    onDismiss = { pendingEdit = null },
                    onConfirm = { mode ->
                      pendingEdit = null
                      finish(edited, mode)
                    },
                  )
                }
                ScheduleEditorScreen(
                  medication = Adjustments.asOf(medication, today),
                  // Shows today's dose; a titration step keeps its own history.
                  initialSchedule = schedule?.let { Adjustments.scheduleOn(medication, it, today) },
                  buckets = snapshot.buckets,
                  onDismiss = navigator::back,
                  onSave = { edited ->
                    if (ScheduleVersioning.shouldAsk(medication, schedule, edited, snapshot.doseLogs, today)) {
                      pendingEdit = edited
                    } else {
                      finish(edited, Adjustments.EditMode.Fix)
                    }
                  },
                )
              }
            }

            entry<Route.Providers> {
              ProviderListScreen(
                snapshot = snapshot,
                onOpenProvider = { navigator.navigate(Route.ProviderDetail(it)) },
                onAddProvider = { navigator.navigate(Route.ProviderEditor()) },
              )
            }

            entry<Route.DoseLogEditor> { key ->
              val log = snapshot.doseLogs.find { it.id == key.id }
              val medication = log?.let { l -> snapshot.medication(l.medicationId) }
              if (log == null || medication == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                DoseLogEditorScreen(
                  log = log,
                  medication = medication,
                  onClose = navigator::back,
                  onSave = { updated ->
                    viewModel.saveDoseLog(updated)
                    navigator.back()
                  },
                  onDelete = {
                    viewModel.deleteDoseLog(log)
                    navigator.back()
                  },
                )
              }
            }

            entry<Route.ProviderDetail> { key ->
              ProviderDetailScreen(
                providerId = key.id,
                snapshot = snapshot,
                onBack = { navigator.backFrom(key) },
                onEdit = { navigator.navigate(Route.ProviderEditor(key.id)) },
                onDelete = {
                  viewModel.deleteProvider(key.id)
                  navigator.back()
                },
                onOpenMedication = { navigator.navigate(Route.MedicationDetail(it)) },
                onOpenIndication = { navigator.navigate(Route.IndicationDetail(it)) },
                onSetIndications = { ids -> viewModel.setProviderIndications(key.id, ids) },
                onSetMedications = { ids -> viewModel.setProviderMedications(key.id, ids) },
              )
            }

            entry<Route.ProviderEditor> { key ->
              val existing = key.id?.let { id -> snapshot.providers.find { it.id == id } }
              if (key.id != null && existing == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                ProviderEditorScreen(
                  initialProvider = existing,
                  onClose = navigator::back,
                  onSave = { saved ->
                    viewModel.saveProvider(saved)
                    if (existing == null) navigator.replace(Route.ProviderDetail(saved.id)) else navigator.back()
                  },
                )
              }
            }

            entry<Route.Indications> {
              IndicationListScreen(
                snapshot = snapshot,
                onOpenIndication = { navigator.navigate(Route.IndicationDetail(it)) },
                onAddIndication = { navigator.navigate(Route.IndicationEditor()) },
              )
            }

            entry<Route.IndicationDetail> { key ->
              IndicationDetailScreen(
                indicationId = key.id,
                snapshot = snapshot,
                onBack = { navigator.backFrom(key) },
                onEdit = { navigator.navigate(Route.IndicationEditor(key.id)) },
                onDelete = {
                  viewModel.deleteIndication(key.id)
                  navigator.back()
                },
                onOpenMedication = { navigator.navigate(Route.MedicationDetail(it)) },
                onOpenProvider = { navigator.navigate(Route.ProviderDetail(it)) },
                onOpenIndication = { navigator.navigate(Route.IndicationDetail(it)) },
                onSetMedications = { ids -> viewModel.setIndicationMedications(key.id, ids) },
                onSetProviders = { ids -> viewModel.setIndicationProviders(key.id, ids) },
                onHadAgain = { navigator.navigate(Route.IndicationEditor(copyFromId = key.id)) },
              )
            }

            entry<Route.IndicationEditor> { key ->
              val existing = key.id?.let { id -> snapshot.indications.find { it.id == id } }
              if (key.id != null && existing == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                val template = remember(key.copyFromId) {
                  key.copyFromId
                    ?.let { id -> snapshot.indications.find { it.id == id } }
                    ?.let { IndicationTimeline.recurrence(it, java.time.LocalDate.now()) }
                }
                IndicationEditorScreen(
                  initialIndication = existing,
                  template = template,
                  snapshot = snapshot,
                  onClose = navigator::back,
                  onSave = { saved ->
                    viewModel.saveIndication(saved)
                    if (existing == null) navigator.replace(Route.IndicationDetail(saved.id)) else navigator.back()
                  },
                )
              }
            }

            entry<Route.CareSummary> {
              CareSummaryScreen(snapshot = snapshot, onBack = navigator::back)
            }

            entry<Route.Settings> {
              SettingsScreen(
                settings = settings,
                backupKeyLost = backupKeyLost,
                autoBackupStatus = autoBackupStatus,
                showDiagnostics = isDebugBuild,
                onNavigateReminders = { navigator.navigate(Route.SettingsReminders) },
                onNavigateMedications = { navigator.navigate(Route.SettingsMedications) },
                onNavigateBackup = { navigator.navigate(Route.SettingsBackup) },
                onNavigateAppearance = { navigator.navigate(Route.SettingsAppearance) },
                onNavigateScanning = { navigator.navigate(Route.SettingsScanning) },
                onNavigateDiagnostics = { navigator.navigate(Route.SettingsDiagnostics) },
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsReminders> {
              SettingsRemindersScreen(
                settings = settings,
                buckets = snapshot.buckets,
                onSaveSettings = viewModel::saveSettings,
                onOpenWindow = { navigator.navigate(Route.DoseWindowEditor(it)) },
                onResetWindows = viewModel::resetBucketsToDefault,
                onPermissionsChanged = viewModel::refreshPermissionsAndAlarms,
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsMedications> {
              SettingsMedicationsScreen(
                settings = settings,
                tracksProviders = snapshot.tracksProviders,
                tracksIndications = snapshot.tracksIndications,
                onSaveSettings = viewModel::saveSettings,
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsBackup> {
              SettingsBackupScreen(
                backupEncryptionConfigured = backupEncryptionConfigured,
                backupKeyLost = backupKeyLost,
                pendingExport = pendingExport,
                onConsumePendingExport = viewModel::consumePendingExport,
                suggestedBackupFileName = viewModel::suggestedBackupFileName,
                onExportBackup = viewModel::exportBackup,
                onRestoreFilePicked = { uri ->
                  viewModel.openBackup(uri)
                  navigator.navigate(Route.BackupRestore)
                },
                onOpenBackupEncryption = { mode -> navigator.navigate(Route.BackupEncryption(mode)) },
                onRequestExportAfterSetup = viewModel::requestExportAfterSetup,
                autoBackupStatus = autoBackupStatus,
                autoBackupBusy = autoBackupBusy,
                pendingAutoBackupSetup = pendingAutoBackupSetup,
                onConsumePendingAutoBackupSetup = viewModel::consumePendingAutoBackupSetup,
                onRequestAutoBackupAfterSetup = viewModel::requestAutoBackupAfterSetup,
                onEnableAutoBackupWithFolder = viewModel::enableAutoBackupWithFolder,
                onSetAutoBackupFolder = viewModel::setAutoBackupFolder,
                onSetAutoBackupEnabled = viewModel::setAutoBackupEnabled,
                onSetAutoBackupFrequency = viewModel::setAutoBackupFrequency,
                onSetAutoBackupKeepCount = viewModel::setAutoBackupKeepCount,
                onBackUpNow = viewModel::backUpNow,
                onClearAllData = viewModel::clearAllUserData,
                onResetSampleData = viewModel::resetToSampleData,
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsAppearance> {
              SettingsAppearanceScreen(
                settings = settings,
                onSaveSettings = viewModel::saveSettings,
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsScanning> {
              SettingsScanningScreen(
                settings = settings,
                onSaveSettings = viewModel::saveSettings,
                onBack = navigator::back,
              )
            }

            entry<Route.SettingsDiagnostics> {
              val testItem = remember(snapshot, uiState.todayIso) {
                DoseEngine.buildDailyBoard(
                  dateIso = uiState.todayIso,
                  medications = snapshot.medications,
                  schedules = snapshot.schedules,
                  buckets = snapshot.buckets,
                  logs = snapshot.doseLogs,
                  indications = snapshot.indications,
                  providers = snapshot.providers,
                ).bucketGroups.flatMap { it.items }.let { items -> items.firstOrNull { !it.isCompleted } ?: items.firstOrNull() }
              }
              SettingsDiagnosticsScreen(
                settings = settings,
                diagnosticsTarget = testItem?.let {
                  DiagnosticsTarget("${it.medication.primaryName} (${it.bucket.name})")
                },
                onTestNotification = { stage ->
                  val targetLabel = testItem?.let { "${it.medication.primaryName} (${it.bucket.name})" }
                  val posted = viewModel.sendTestReminder(stage, targetLabel)
                  val text = when {
                    !posted -> resources.getString(R.string.settings_test_allow_notif)
                    stage == DoseNotificationStage.WINDOW_END_ALARM -> resources.getString(R.string.settings_test_alarm_sent)
                    else -> resources.getString(R.string.settings_test_reminder_sent)
                  }
                  Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                },
                onBack = navigator::back,
              )
            }

            entry<Route.BackupEncryption> { key ->
              val recoveryCode by viewModel.transientRecoveryCode.collectAsStateWithLifecycle()
              BackupEncryptionScreen(
                mode = key.mode,
                recoveryCode = recoveryCode,
                onRecoveryCodeChange = viewModel::setTransientRecoveryCode,
                onSetUp = viewModel::setUpBackupEncryption,
                onChange = viewModel::changeBackupPassphrase,
                onReveal = viewModel::revealRecoveryCode,
                onUnlockDevice = viewModel::unlockDeviceBackupKey,
                onReset = {
                  viewModel.clearTransientRecoveryCode()
                  navigator.backFrom(key)
                  navigator.navigate(Route.BackupEncryption(BackupEncryptionMode.RESET))
                },
                onDone = { changed ->
                  viewModel.clearTransientRecoveryCode()
                  if (changed && key.mode == BackupEncryptionMode.CHANGE) {
                    viewModel.postMessage(R.string.backup_passphrase_changed)
                  } else if (changed && key.mode == BackupEncryptionMode.UNLOCK_DEVICE) {
                    viewModel.postMessage(R.string.backup_key_unlocked)
                  }
                  navigator.backFrom(key)
                },
                onClose = {
                  viewModel.clearTransientRecoveryCode()
                  // Leaving setup without a passphrase cancels a pending export or auto-backup enable.
                  if (!backupEncryptionConfigured) {
                    viewModel.consumePendingExport()
                    viewModel.consumePendingAutoBackupSetup()
                  }
                  navigator.backFrom(key)
                },
              )
            }

            entry<Route.BackupRestore> {
              val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
              BackupRestoreScreen(
                state = restoreState,
                onUnlock = viewModel::unlockBackup,
                onApply = viewModel::applyRestore,
                onSetPassphrase = viewModel::setPassphraseAfterRecovery,
                onSkipPassphrase = viewModel::skipPassphraseAfterRecovery,
                onClearError = viewModel::clearRestoreError,
                onClose = {
                  viewModel.resetRestore()
                  if (navigator.current is Route.BackupRestore) navigator.backFrom(Route.BackupRestore)
                },
              )
            }

            entry<Route.DoseWindowEditor> { key ->
              val existing = key.id?.let { id -> snapshot.buckets.find { it.id == id } }
              if (key.id != null && existing == null) {
                LaunchedEffect(key) { navigator.backFrom(key) }
              } else {
                DoseWindowEditorScreen(
                  initialBucket = existing,
                  canDelete = snapshot.buckets.size > 1,
                  allWindows = snapshot.buckets,
                  schedules = snapshot.schedules,
                  medications = snapshot.medications,
                  globalNotificationsEnabled = settings.notificationsEnabled,
                  globalAlarmsEnabled = settings.alarmsEnabled,
                  onClose = navigator::back,
                  onSave = {
                    viewModel.saveBucket(it)
                    navigator.back()
                  },
                  onDelete = { moveToId ->
                    existing?.let { viewModel.deleteBucket(it.id, moveToId) }
                    navigator.back()
                  },
                )
              }
            }
          },
        )
      }

      val needsStartupPermissions = settings.permissionsPromptDismissedVersion < AppSettings.CURRENT_PERMISSIONS_VERSION
      if (needsStartupPermissions && current !is Route.Settings) {
        StartupPermissionsDialog(
          settings = settings,
          tracksProviders = snapshot.tracksProviders,
          tracksIndications = snapshot.tracksIndications,
          onSaveSettings = viewModel::saveSettings,
          // The dialog saves its own "seen" flag together with the name typed into it; saving
          // here too (from an older settings copy) would overwrite that name.
          onDismiss = {},
          onPermissionsChanged = viewModel::refreshPermissionsAndAlarms,
        )
      }
    }
  }
}

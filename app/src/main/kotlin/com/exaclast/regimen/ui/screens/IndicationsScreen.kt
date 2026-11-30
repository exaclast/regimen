@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.exaclast.regimen.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exaclast.regimen.R
import com.exaclast.regimen.data.RegimenSnapshot
import com.exaclast.regimen.ui.NumberInput
import com.exaclast.regimen.domain.IndicationTimeline
import com.exaclast.regimen.model.Indication
import com.exaclast.regimen.model.AllergenType
import com.exaclast.regimen.model.Severity
import com.exaclast.regimen.model.IndicationKind
import com.exaclast.regimen.model.IndicationStatus
import com.exaclast.regimen.model.texts
import com.exaclast.regimen.ui.components.LocalSnackbarHostState
import kotlinx.coroutines.launch
import com.exaclast.regimen.ui.components.AdaptiveMediumTopAppBar
import com.exaclast.regimen.ui.components.AdaptiveSingleChoiceRow
import com.exaclast.regimen.ui.components.AppSnackbarHost
import com.exaclast.regimen.ui.components.CenteredContentBox
import com.exaclast.regimen.ui.components.ConfirmDialog
import com.exaclast.regimen.ui.components.DatePickerField
import com.exaclast.regimen.ui.components.EditorScaffold
import com.exaclast.regimen.ui.components.GroupItem
import com.exaclast.regimen.ui.components.GroupedColumn
import com.exaclast.regimen.ui.components.InfoRow
import com.exaclast.regimen.ui.components.ListContentPadding
import com.exaclast.regimen.ui.components.SectionHeader
import com.exaclast.regimen.ui.components.SwitchRow
import com.exaclast.regimen.ui.components.UiFormat
import com.exaclast.regimen.ui.components.addHorizontal
import com.exaclast.regimen.ui.components.groupListItemColors
import com.exaclast.regimen.ui.components.label
import com.exaclast.regimen.ui.components.tabContentInsets
import java.time.LocalDate

/** Short labels that fit a four-way segmented button on a 360 dp phone. */
private fun IndicationKind.shortStatusLabel(res: Resources, status: IndicationStatus): String = when (status) {
  IndicationStatus.MANAGED -> res.getString(R.string.status_managed_short)
  IndicationStatus.REMISSION -> res.getString(R.string.status_remission_short)
  else -> res.getString(statusLabelRes(status))
}

private fun Indication.matches(query: String): Boolean =
  query.isBlank() || name.contains(query.trim(), ignoreCase = true) ||
    icd10?.contains(query.trim(), ignoreCase = true) == true ||
    details?.contains(query.trim(), ignoreCase = true) == true ||
    reaction?.contains(query.trim(), ignoreCase = true) == true

/** "Acute", or "Allergy · Drug" / "Intolerance · Food". */
private fun Indication.typeLabel(res: Resources): String =
  if (kind.isReaction) {
    listOf(res.label(kind), res.label(allergenType ?: AllergenType.DRUG)).joinToString(" · ")
  } else {
    res.label(kind)
  }

/**
 * One line under an indication: "Acute · Until Nov 15 · 1 medication" / "Acute · Ended Jun 3, 2026".
 * [showKind] is off under a heading that already names the kind.
 */
internal fun indicationSummary(
  res: Resources,
  indication: Indication,
  snapshot: RegimenSnapshot,
  archived: Boolean,
  showKind: Boolean = true,
  showSuspected: Boolean = true,
): String {
  val end = snapshot.indicationEnd(indication)
  val medCount = snapshot.medications.count { indication.id in it.indicationIds && it.deletedAtEpochMillis == null }
  return if (archived) {
    listOfNotNull(
      res.getString(R.string.indication_suspected).takeIf { indication.suspected },
      indication.typeLabel(res),
      end?.let { res.getString(R.string.indication_ended_on, UiFormat.date(it.date, withWeekday = false)) } ?: res.getString(indication.kind.statusLabelRes(indication.status)),
    ).joinToString(" · ")
  } else {
    listOfNotNull(
      res.getString(R.string.indication_suspected).takeIf { indication.suspected && showKind && showSuspected },
      indication.typeLabel(res).takeIf { showKind },
      // Allergies and intolerances share a heading, so each says which it is.
      res.label(indication.kind).takeIf { !showKind && indication.kind.isReaction },
      indication.severity?.let { res.getString(it.labelRes) },
      IndicationTimeline.primariesOf(indication, snapshot.indications).takeIf { it.isNotEmpty() }
        ?.let { res.getString(R.string.indication_secondary_to_names, it.joinToString { p -> p.name }) },
      indication.reaction?.takeIf { indication.kind.isReaction && it.isNotBlank() },
      res.label(indication.status).takeIf { indication.kind == IndicationKind.CHRONIC },
      end?.let { res.getString(R.string.indication_until, UiFormat.date(it.date, withWeekday = false)) },
      medicationCount(res, medCount),
    ).joinToString(" · ")
  }
}

@Composable
fun IndicationListScreen(
  snapshot: RegimenSnapshot,
  onOpenIndication: (String) -> Unit,
  onAddIndication: () -> Unit,
  onOpenSummary: (() -> Unit)? = null,
) {
  val listState = rememberLazyListState()
  val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
  Scaffold(
    contentWindowInsets = tabContentInsets(),
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.indications_title)) },
        actions = {
          if (onOpenSummary != null) {
            IconButton(onClick = onOpenSummary) {
              Icon(Icons.Default.Description, contentDescription = stringResource(R.string.summary_title))
            }
          }
        },
      )
    },
    floatingActionButton = {
      val addLabel = stringResource(R.string.indications_add)
      ExtendedFloatingActionButton(
        onClick = onAddIndication,
        expanded = fabExpanded,
        icon = { Icon(Icons.Default.Add, contentDescription = if (fabExpanded) null else addLabel) },
        text = { Text(addLabel) },
      )
    },
    snackbarHost = { AppSnackbarHost() },
  ) { padding ->
    IndicationListBody(
      snapshot = snapshot,
      listState = listState,
      onOpenIndication = onOpenIndication,
      modifier = Modifier.padding(padding),
    )
  }
}

@Composable
internal fun IndicationListBody(
  snapshot: RegimenSnapshot,
  listState: LazyListState,
  onOpenIndication: (String) -> Unit,
  modifier: Modifier = Modifier,
  query: String? = null,
  onQueryChange: ((String) -> Unit)? = null,
  showPast: Boolean? = null,
  onShowPastChange: ((Boolean) -> Unit)? = null,
) {
  val today = LocalDate.now()
  val res = LocalResources.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  var localQuery by rememberSaveable { mutableStateOf("") }
  var localShowPast by rememberSaveable { mutableStateOf(false) }
  val activeQuery = query ?: localQuery
  val setQuery: (String) -> Unit = onQueryChange ?: { localQuery = it }
  val activeShowPast = showPast ?: localShowPast
  val setShowPast: (Boolean) -> Unit = onShowPastChange ?: { localShowPast = it }

  val (pastAll, currentAll) = snapshot.indications.partition { snapshot.isArchived(it, today) }
  val current = currentAll.filter { it.matches(activeQuery) }
  // Suspected ones (not formally diagnosed) get a section of their own after the diagnosed ones.
  val currentGroups = IndicationTimeline.sections(current.filter { !it.suspected })
  val suspectedCurrent = current.filter { it.suspected }.sortedBy { it.name.lowercase() }
  val past = pastAll.filter { it.matches(activeQuery) }
    .sortedByDescending { snapshot.indicationEnd(it)?.date ?: LocalDate.MIN }
  // Searching looks through past indications too.
  val pastExpanded = activeShowPast || activeQuery.isNotBlank()

  if (snapshot.indications.isEmpty()) {
    EmptyListMessage(stringResource(R.string.indications_empty), modifier)
    return
  }
  CenteredContentBox(
    modifier = modifier.fillMaxSize(),
  ) { extra ->
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = ListContentPadding.addHorizontal(extra),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (pastAll.isNotEmpty() || snapshot.indications.size > 6) {
        item(key = "search") {
          OutlinedTextField(
            value = activeQuery,
            onValueChange = setQuery,
            placeholder = { Text(stringResource(R.string.indications_search)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (activeQuery.isNotEmpty()) {
              { IconButton(onClick = { setQuery("") }) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear)) } }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
              onSearch = {
                keyboardController?.hide()
                focusManager.clearFocus()
              },
            ),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp),
          )
        }
      }
      if (current.isEmpty() && activeQuery.isBlank()) {
        item(key = "no-current") {
          Text(
            stringResource(R.string.indications_none_current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
          )
        }
      }
      currentGroups.forEach { (title, group) ->
        item(key = "header-$title") { SectionHeader(stringResource(title)) }
        itemsIndexed(group, key = { _, c -> c.id }) { index, indication ->
          GroupItem(index = index, count = group.size, onClick = { onOpenIndication(indication.id) }) {
            ListItem(
              supportingContent = { Text(indicationSummary(res, indication, snapshot, archived = false, showKind = false)) },
              colors = groupListItemColors(),
            ) { Text(indication.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
          }
        }
      }
      if (suspectedCurrent.isNotEmpty()) {
        item(key = "header-suspected") { SectionHeader(stringResource(R.string.indication_suspected)) }
        itemsIndexed(suspectedCurrent, key = { _, c -> c.id }) { index, indication ->
          GroupItem(index = index, count = suspectedCurrent.size, onClick = { onOpenIndication(indication.id) }) {
            ListItem(
              supportingContent = { Text(indicationSummary(res, indication, snapshot, archived = false, showSuspected = false)) },
              colors = groupListItemColors(),
            ) { Text(indication.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
          }
        }
      }
      if (pastAll.isNotEmpty()) {
        item(key = "past-header") {
          SectionHeader(
            title = stringResource(R.string.indications_past, if (activeQuery.isBlank()) pastAll.size else past.size),
            action = if (activeQuery.isBlank()) {
              {
                TextButton(onClick = { setShowPast(!activeShowPast) }) { Text(stringResource(if (activeShowPast) R.string.action_hide else R.string.action_show)) }
              }
            } else null,
          )
        }
        if (pastExpanded) {
          itemsIndexed(past, key = { _, c -> c.id }) { index, indication ->
            GroupItem(index = index, count = past.size, onClick = { onOpenIndication(indication.id) }) {
              ListItem(
                supportingContent = { Text(indicationSummary(res, indication, snapshot, archived = true)) },
                colors = groupListItemColors(),
              ) { Text(indication.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
          }
        }
      }
      if (activeQuery.isNotBlank() && current.isEmpty() && past.isEmpty()) {
        item(key = "no-results") {
          Text(
            stringResource(R.string.indications_no_match, activeQuery.trim()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}

@Composable
fun IndicationDetailScreen(
  indicationId: String,
  snapshot: RegimenSnapshot,
  onBack: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onOpenMedication: (String) -> Unit,
  onOpenProvider: (String) -> Unit,
  onOpenIndication: (String) -> Unit,
  onSetMedications: (Set<String>) -> Unit,
  onSetProviders: (Set<String>) -> Unit,
  onHadAgain: () -> Unit,
) {
  val indication = snapshot.indications.find { it.id == indicationId }
  if (indication == null) {
    LaunchedEffect(indicationId) { onBack() }
    return
  }
  val context = LocalContext.current
  val resources = LocalResources.current
  val snackbarHostState = LocalSnackbarHostState.current
  val scope = rememberCoroutineScope()
  val linkedMeds = snapshot.medications.filter { indication.id in it.indicationIds && it.deletedAtEpochMillis == null }
  val linkedProviders = snapshot.providers.filter { it.id in indication.providerIds }
  val archived = snapshot.isArchived(indication)
  val end = snapshot.indicationEnd(indication)
  val primaries = IndicationTimeline.primariesOf(indication, snapshot.indications)
  val secondaries = IndicationTimeline.secondariesOf(indication, snapshot.indications)
  // Past providers stay listed only if already linked.
  val providerOptions = snapshot.providers
    .filter { !IndicationTimeline.isPast(it, LocalDate.now()) || it.id in indication.providerIds }
  var editMedications by rememberSaveable { mutableStateOf(false) }
  var editProviders by rememberSaveable { mutableStateOf(false) }
  var menuOpen by remember { mutableStateOf(false) }
  var confirmDelete by remember { mutableStateOf(false) }
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  fun copyValue(label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    val msg = resources.getString(R.string.copied_value, label)
    scope.launch { snackbarHostState.showSnackbar(msg) }
  }

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      AdaptiveMediumTopAppBar(
        title = { Text(indication.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        subtitle = {
          Text(
            listOfNotNull(
              stringResource(R.string.indication_suspected).takeIf { indication.suspected },
              indication.typeLabel(LocalResources.current),
              if (archived) stringResource(R.string.label_past) else stringResource(indication.kind.statusLabelRes(indication.status)),
            ).joinToString(" · "),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
        },
        actions = {
          IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.indication_edit)) }
          OverflowDeleteMenu(
            expanded = menuOpen,
            onExpandedChange = { menuOpen = it },
            label = stringResource(R.string.indication_delete),
            onDelete = { confirmDelete = true },
          )
        },
        scrollBehavior = scrollBehavior,
      )
    },
    snackbarHost = { AppSnackbarHost() },
  ) { padding ->
    CenteredContentBox(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
    ) { extra ->
      val endLabel = stringResource(
        if (end != null && !end.date.isAfter(LocalDate.now()) || archived) R.string.field_ended else R.string.field_ends,
      )
      val endValue = when {
        end == null -> stringResource(if (indication.kind == IndicationKind.ACUTE) R.string.indication_ends_with_course else R.string.value_ongoing)
        end.fromCourse -> stringResource(R.string.indication_end_from_course, UiFormat.date(end.date, withWeekday = false))
        else -> UiFormat.date(end.date, withWeekday = false)
      }
      val icd10Label = stringResource(R.string.field_icd10)
      val detailRows = buildList<Triple<String, String, (() -> Unit)?>> {
        indication.icd10?.takeIf { indication.kind.hasIcd10 && it.isNotBlank() }?.let { code ->
          add(Triple(icd10Label, code, null))
        }
        indication.severity?.let { add(Triple(stringResource(R.string.field_severity), stringResource(it.labelRes), null)) }
        primaries.forEach { primary ->
          add(Triple(stringResource(R.string.indication_secondary_to), primary.name) { onOpenIndication(primary.id) })
        }
        secondaries.forEach { secondary ->
          add(Triple(stringResource(R.string.indication_has_secondary), secondary.name) { onOpenIndication(secondary.id) })
        }
        indication.reaction?.takeIf { it.isNotBlank() }?.let { add(Triple(stringResource(R.string.field_reaction), it, null)) }
        UiFormat.dateIso(indication.diagnosedDateIso)?.let {
          add(Triple(stringResource(R.string.field_started), it, null))
        }
        if (!indication.kind.isReaction || end != null) {
          add(Triple(endLabel, endValue, null))
        }
        indication.details?.takeIf { it.isNotBlank() }?.let { add(Triple(stringResource(R.string.field_notes), it, null)) }
      }
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp + extra, end = 16.dp + extra, bottom = 32.dp),
      ) {
      if (archived && indication.kind.endsWithCourse) {
        item(key = "again") {
          FilledTonalButton(onClick = onHadAgain, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.indication_had_again), modifier = Modifier.padding(start = 8.dp))
          }
        }
      }
      if (detailRows.isNotEmpty()) {
        item(key = "details") {
          SectionHeader(stringResource(R.string.indication_details))
          GroupedColumn {
            detailRows.forEachIndexed { i, (label, value, click) ->
              GroupItem(index = i, count = detailRows.size, onClick = click) {
                InfoRow(
                  label = label,
                  value = value,
                  trailingContent = when {
                    label == icd10Label -> ({
                      IconButton(onClick = { copyValue(icd10Label, value) }) {
                        Icon(
                          Icons.Default.ContentCopy,
                          contentDescription = stringResource(R.string.action_copy_named, icd10Label),
                        )
                      }
                    })
                    click != null -> ({
                      Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    })
                    else -> null
                  },
                )
              }
            }
          }
        }
      }
      if (snapshot.tracksProviders) {
        item(key = "providers") {
          SectionHeader(
            title = stringResource(R.string.providers_title),
            action = if (providerOptions.isNotEmpty()) {
              { TextButton(onClick = { editProviders = true }) { Text(stringResource(R.string.action_edit)) } }
            } else null,
          )
          GroupedColumn {
            if (linkedProviders.isEmpty()) {
              GroupItem(0, 1) { ListItem(colors = groupListItemColors()) { Text(stringResource(R.string.indication_no_providers)) } }
            }
            linkedProviders.forEachIndexed { i, provider ->
              GroupItem(index = i, count = linkedProviders.size, onClick = { onOpenProvider(provider.id) }) {
                ListItem(
                  supportingContent = provider.specialty?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                  colors = groupListItemColors(),
                ) { Text(provider.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
              }
            }
          }
        }
      }
      item(key = "meds") {
        SectionHeader(
          title = stringResource(R.string.indication_medications),
          action = if (snapshot.medications.any { it.deletedAtEpochMillis == null }) {
            { TextButton(onClick = { editMedications = true }) { Text(stringResource(R.string.action_edit)) } }
          } else null,
        )
        LinkedMedicationGroup(linkedMeds, emptyText = stringResource(R.string.provider_no_medications), onOpenMedication = onOpenMedication)
      }
    }
    }
  }

  if (editProviders) {
    IndicationLinksDialog(
      title = stringResource(R.string.indication_providers_dialog),
      options = providerOptions
        .sortedBy { it.name.lowercase() }
        .map { LinkOption(it.id, it.name, it.specialty?.takeIf { s -> s.isNotBlank() }) },
      initialSelection = linkedProviders.mapTo(HashSet()) { it.id },
      onConfirm = {
        editProviders = false
        onSetProviders(it)
      },
      onDismiss = { editProviders = false },
    )
  }

  if (editMedications) {
    IndicationLinksDialog(
      title = stringResource(R.string.indication_medications),
      options = snapshot.medications
        .filter { it.deletedAtEpochMillis == null }
        .sortedBy { it.primaryName.lowercase() }
        .map { LinkOption(it.id, it.primaryName, listOfNotNull(it.secondaryName, it.strength).joinToString(" · ")) },
      initialSelection = linkedMeds.mapTo(HashSet()) { it.id },
      onConfirm = {
        editMedications = false
        onSetMedications(it)
      },
      onDismiss = { editMedications = false },
    )
  }

  if (confirmDelete) {
    ConfirmDialog(
      title = stringResource(R.string.provider_delete_title, indication.name),
      text = if (linkedMeds.isEmpty()) {
        stringResource(R.string.indication_delete_text)
      } else {
        stringResource(R.string.indication_delete_text_linked, medicationCount(LocalResources.current, linkedMeds.size))
      },
      confirmLabel = stringResource(R.string.action_delete),
      destructive = true,
      onConfirm = {
        confirmDelete = false
        onDelete()
      },
      onDismiss = { confirmDelete = false },
    )
  }
}

internal class LinkOption(val id: String, val title: String, val subtitle: String?)

/** Pick the medications, providers, or indications linked to a record. */
@Composable
internal fun IndicationLinksDialog(
  title: String,
  options: List<LinkOption>,
  initialSelection: Set<String>,
  onConfirm: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectionList by rememberSaveable { mutableStateOf(initialSelection.toList()) }
  val selection = selectionList.toSet()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        options.forEach { option ->
          val checked = option.id in selection
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = {
                  selectionList = if (it) (selection + option.id).toList() else (selection - option.id).toList()
                },
              )
              .padding(vertical = 4.dp),
          ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column(modifier = Modifier.padding(start = 12.dp)) {
              Text(option.title, style = MaterialTheme.typography.bodyLarge)
              option.subtitle?.let {
                Text(
                  it,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = { onConfirm(selection) }) { Text(stringResource(R.string.action_save)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
  )
}

/**
 * Add or edit an indication. [template] pre-fills a new one (a new episode of a past indication).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IndicationEditorScreen(
  initialIndication: Indication?,
  template: Indication?,
  snapshot: RegimenSnapshot,
  onClose: () -> Unit,
  onSave: (Indication) -> Unit,
) {
  val source = initialIndication ?: template
  var name by rememberSaveable { mutableStateOf(source?.name.orEmpty()) }
  var icd10 by rememberSaveable { mutableStateOf(source?.icd10.orEmpty()) }
  var details by rememberSaveable { mutableStateOf(source?.details.orEmpty()) }
  var kind by rememberSaveable { mutableStateOf(source?.kind ?: IndicationKind.CHRONIC) }
  var status by rememberSaveable { mutableStateOf(source?.status ?: IndicationStatus.ACTIVE) }
  var suspected by rememberSaveable { mutableStateOf(source?.suspected ?: false) }
  var allergenType by rememberSaveable { mutableStateOf(source?.allergenType ?: AllergenType.DRUG) }
  var severity by rememberSaveable { mutableStateOf(source?.severity) }
  var reaction by rememberSaveable { mutableStateOf(source?.reaction.orEmpty()) }
  val isAllergy = kind.isReaction
  var startDateIso by rememberSaveable { mutableStateOf(source?.diagnosedDateIso.orEmpty()) }
  var endDateIso by rememberSaveable { mutableStateOf(source?.endDateIso.orEmpty()) }
  var providerIds by rememberSaveable { mutableStateOf(source?.providerIds.orEmpty()) }
  var primaryIds by rememberSaveable { mutableStateOf(source?.primaryIds.orEmpty()) }

  val today = LocalDate.now()
  // What this could be secondary to: not itself, not something already secondary to it, and past ones
  // only if already linked.
  val primaryOptions = snapshot.indications
    .filter { it.id != initialIndication?.id && initialIndication?.id !in it.primaryIds }
    .filter { !snapshot.isArchived(it, today) || it.id in primaryIds }
    .sortedBy { it.name.lowercase() }
  // Past providers stay listed only if already linked.
  val providerOptions = snapshot.providers.filter { !IndicationTimeline.isPast(it, today) || it.id in providerIds }
  val courseEnd = initialIndication?.let { IndicationTimeline.courseEnd(it, snapshot.medications, snapshot.schedules) }
  val endBeforeStart = !isAllergy && startDateIso.isNotBlank() && endDateIso.isNotBlank() && endDateIso < startDateIso
  val hasUnsavedChanges = name != source?.name.orEmpty() ||
    icd10 != source?.icd10.orEmpty() ||
    details != source?.details.orEmpty() ||
    kind != (source?.kind ?: IndicationKind.CHRONIC) ||
    status != (source?.status ?: IndicationStatus.ACTIVE) ||
    suspected != (source?.suspected ?: false) ||
    allergenType != (source?.allergenType ?: AllergenType.DRUG) ||
    severity != source?.severity ||
    reaction != source?.reaction.orEmpty() ||
    startDateIso != source?.diagnosedDateIso.orEmpty() ||
    endDateIso != source?.endDateIso.orEmpty() ||
    providerIds != source?.providerIds.orEmpty() ||
    primaryIds != source?.primaryIds.orEmpty()

  EditorScaffold(
    title = when {
      initialIndication != null -> stringResource(R.string.indication_edit)
      template != null -> stringResource(R.string.indication_new_episode)
      else -> stringResource(R.string.indications_add)
    },
    onClose = onClose,
    saveEnabled = name.isNotBlank() && !endBeforeStart,
    hasUnsavedChanges = hasUnsavedChanges,
    onSave = {
      onSave(
        Indication(
          id = initialIndication?.id ?: java.util.UUID.randomUUID().toString(),
          name = name.trim(),
          icd10 = icd10.trim().trimEnd('.').takeIf { kind.hasIcd10 && it.isNotEmpty() },
          details = details.trim().takeIf { it.isNotBlank() },
          kind = kind,
          status = status,
          suspected = suspected && kind.canBeSuspected,
          // Only drug intolerances are recorded, so there's nothing to choose for one.
          allergenType = (if (kind == IndicationKind.INTOLERANCE) AllergenType.DRUG else allergenType).takeIf { isAllergy },
          severity = severity.takeIf { kind.hasSeverity },
          reaction = reaction.trim().takeIf { isAllergy && it.isNotEmpty() },
          diagnosedDateIso = startDateIso.takeIf { it.isNotBlank() },
          endDateIso = endDateIso.takeIf { !isAllergy && it.isNotBlank() },
          providerIds = providerIds.filter { id -> snapshot.providers.any { it.id == id } },
          primaryIds = if (kind.canBeSecondary) primaryIds.filter { id -> snapshot.indications.any { it.id == id } } else emptyList(),
          createdAtEpochMillis = initialIndication?.createdAtEpochMillis ?: System.currentTimeMillis(),
        )
      )
    },
  ) {
    OutlinedTextField(
      value = name,
      onValueChange = { name = it },
      label = {
        Text(
          when (kind) {
            IndicationKind.ALLERGY -> stringResource(R.string.indication_allergen_required)
            IndicationKind.INTOLERANCE -> stringResource(R.string.indication_trigger_required)
            else -> stringResource(R.string.field_name_required)
          },
        )
      },
      placeholder = {
        Text(
          when (kind) {
            IndicationKind.ACUTE -> stringResource(R.string.indication_hint_acute)
            IndicationKind.CHRONIC -> stringResource(R.string.indication_hint_chronic)
            IndicationKind.PREVENTIVE -> stringResource(R.string.indication_hint_preventive)
            IndicationKind.ALLERGY -> when (allergenType) {
              AllergenType.DRUG -> stringResource(R.string.indication_hint_drug_allergy)
              AllergenType.FOOD -> stringResource(R.string.indication_hint_food_allergy)
              AllergenType.ENVIRONMENTAL -> stringResource(R.string.indication_hint_environmental_allergy)
            }
            IndicationKind.INTOLERANCE -> stringResource(R.string.indication_hint_intolerance)
          },
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Next,
      ),
      modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.field_type), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      IndicationKind.entries.forEach { k ->
        FilterChip(
          selected = kind == k,
          onClick = {
            kind = k
            if (status !in k.statuses) status = IndicationStatus.ACTIVE
            if (k.isReaction) endDateIso = ""
          },
          label = { Text(k.label()) },
        )
      }
    }
    Text(
      when (kind) {
        IndicationKind.ACUTE -> stringResource(R.string.indication_kind_acute_help)
        IndicationKind.CHRONIC -> stringResource(R.string.indication_kind_chronic_help)
        IndicationKind.PREVENTIVE -> stringResource(R.string.indication_kind_preventive_help)
        IndicationKind.ALLERGY -> stringResource(R.string.indication_kind_allergy_help)
        IndicationKind.INTOLERANCE -> stringResource(R.string.indication_kind_intolerance_help)
      },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (kind.hasIcd10) {
      val icd10Hint = NumberInput.icd10ValidationHint(icd10)?.resolve(LocalResources.current.texts())
      OutlinedTextField(
        value = icd10,
        onValueChange = { icd10 = NumberInput.filterIcd10(it) },
        label = { Text(stringResource(R.string.field_icd10_optional)) },
        placeholder = { Text(stringResource(R.string.field_icd10_hint)) },
        isError = icd10Hint != null,
        supportingText = icd10Hint?.let { msg -> { Text(msg) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
          capitalization = KeyboardCapitalization.Characters,
          imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
    }
    if (isAllergy) {
      if (kind == IndicationKind.ALLERGY) {
        Text(stringResource(R.string.indication_allergic_to), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        AdaptiveSingleChoiceRow(
          options = AllergenType.entries,
          selected = allergenType,
          onSelect = { allergenType = it },
          label = { it.label() },
        )
      }
      OutlinedTextField(
        value = reaction,
        onValueChange = { reaction = it },
        label = { Text(stringResource(R.string.field_reaction)) },
        placeholder = { Text(stringResource(R.string.indication_reaction_hint)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
      )
    }
    if (kind.hasSeverity) {
      val scale = Severity.scale
      val onScale = severity in scale
      val severityLabel = stringResource(R.string.field_severity)
      val currentSeverityText = severity?.label() ?: stringResource(R.string.value_not_set)
      Text(
        "$severityLabel: $currentSeverityText",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { heading() },
      )
      val sliderState = remember {
        SliderState(
          value = scale.indexOf(severity).coerceAtLeast(0).toFloat(),
          steps = scale.size - 2,
          trackRange = 0f..(scale.size - 1).toFloat(),
        )
      }
      LaunchedEffect(severity) {
        val target = if (severity in scale) scale.indexOf(severity).toFloat() else 0f
        if (sliderState.value != target) sliderState.value = target
      }
      // Greyed until a level is chosen, so an unset or unsure severity doesn't look like "Mild".
      Slider(
        state = sliderState,
        onValueChange = { v ->
          sliderState.value = v
          severity = scale[v.roundToInt().coerceIn(scale.indices)]
        },
        modifier = Modifier
          .fillMaxWidth()
          .alpha(if (onScale) 1f else 0.5f)
          .semantics {
            contentDescription = severityLabel
            stateDescription = currentSeverityText
          },
      )
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .clearAndSetSemantics {},
      ) {
        Text(
          Severity.MILD.label(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          Severity.LIFE_THREATENING.label(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
          selected = severity == Severity.UNSURE,
          onClick = { severity = if (severity == Severity.UNSURE) null else Severity.UNSURE },
          label = { Text(Severity.UNSURE.label()) },
        )
        if (severity != null) {
          FilterChip(
            selected = false,
            onClick = { severity = null },
            label = { Text(stringResource(R.string.action_clear)) },
          )
        }
      }
    }
    Text(stringResource(R.string.field_status), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    val statuses = kind.statuses
    val res = LocalResources.current
    AdaptiveSingleChoiceRow(
      options = statuses,
      selected = status,
      onSelect = { s ->
        if (status == IndicationStatus.RESOLVED && s != IndicationStatus.RESOLVED) {
          endDateIso = ""
        }
        status = s
      },
      label = { kind.shortStatusLabel(res, it) },
    )
    if (kind.canBeSuspected) SwitchRow(
      title = stringResource(R.string.indication_suspected),
      subtitle = stringResource(R.string.indication_suspected_help),
      checked = suspected,
      onCheckedChange = { suspected = it },
    )
    if (kind.canBeSecondary && primaryOptions.isNotEmpty()) {
      Text(stringResource(R.string.indication_secondary_to), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
      Text(
        stringResource(R.string.indication_secondary_to_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        primaryOptions.forEach { option ->
          val selected = option.id in primaryIds
          FilterChip(
            selected = selected,
            onClick = { primaryIds = if (selected) primaryIds - option.id else primaryIds + option.id },
            label = { Text(option.name) },
          )
        }
      }
    }
    DatePickerField(
      label = when {
        isAllergy -> stringResource(R.string.indication_first_reaction)
        kind == IndicationKind.CHRONIC && !suspected -> stringResource(R.string.indication_diagnosed)
        else -> stringResource(R.string.field_started)
      },
      valueIso = startDateIso,
      onValueChange = { startDateIso = it },
    )
    if (!isAllergy) DatePickerField(
      label = stringResource(R.string.indication_end_date),
      valueIso = endDateIso,
      onValueChange = { endDateIso = it },
      isError = endBeforeStart,
      supportingText = when {
        endBeforeStart -> stringResource(R.string.indication_ends_before_start)
        endDateIso.isNotBlank() -> null
        kind.endsWithCourse && courseEnd != null ->
          stringResource(R.string.indication_end_blank_course_date, UiFormat.date(courseEnd, withWeekday = false))
        kind == IndicationKind.ACUTE -> stringResource(R.string.indication_end_blank_acute)
        kind == IndicationKind.PREVENTIVE -> stringResource(R.string.indication_end_blank_preventive)
        else -> stringResource(R.string.indication_end_blank_ongoing)
      },
    )
    if (snapshot.tracksProviders && providerOptions.isNotEmpty()) {
      Text(stringResource(R.string.indication_providers_dialog), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        providerOptions.forEach { provider ->
          val selected = provider.id in providerIds
          FilterChip(
            selected = selected,
            onClick = { providerIds = if (selected) providerIds - provider.id else providerIds + provider.id },
            label = { Text(provider.name) },
            leadingIcon = if (selected) {
              { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else null,
          )
        }
      }
    }
    OutlinedTextField(
      value = details,
      onValueChange = { details = it },
      label = { Text(stringResource(R.string.field_notes)) },
      minLines = 2,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

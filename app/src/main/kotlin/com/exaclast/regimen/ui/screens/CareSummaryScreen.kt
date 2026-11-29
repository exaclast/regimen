@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.exaclast.regimen.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exaclast.regimen.R
import com.exaclast.regimen.data.RegimenSnapshot
import com.exaclast.regimen.domain.CareSummary
import com.exaclast.regimen.model.texts
import com.exaclast.regimen.ui.components.AdaptiveMediumTopAppBar
import com.exaclast.regimen.ui.components.AppSnackbarHost
import com.exaclast.regimen.ui.components.CenteredContentBox
import com.exaclast.regimen.ui.components.GroupItem
import com.exaclast.regimen.ui.components.LocalSnackbarHostState
import com.exaclast.regimen.ui.components.SectionHeader
import com.exaclast.regimen.ui.components.UiFormat
import com.exaclast.regimen.ui.components.addHorizontal
import com.exaclast.regimen.ui.components.groupListItemColors
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * What a provider or first responder would want at a glance, with a share button that sends the same
 * content as plain text. Recomputed whenever the data changes.
 */
@Composable
fun CareSummaryScreen(snapshot: RegimenSnapshot, onBack: () -> Unit) {
  val context = LocalContext.current
  val resources = LocalResources.current
  val snackbarHostState = LocalSnackbarHostState.current
  val scope = rememberCoroutineScope()
  val summary = remember(snapshot, resources) {
    CareSummary.build(
      resources.texts(),
      snapshot,
      formatTaken = { UiFormat.dateTime(resources, it) },
      formatDate = { UiFormat.date(it, withWeekday = false) },
    )
  }
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  val subject = stringResource(R.string.summary_title)
  val chooserTitle = stringResource(R.string.summary_share_chooser)
  val copiedMessage = stringResource(R.string.summary_copied)
  val todayText = UiFormat.date(LocalDate.now(), withWeekday = false)
  val subtitleText = if (summary.patientName.isNotEmpty()) {
    stringResource(R.string.summary_patient_as_of, summary.patientName, todayText)
  } else {
    stringResource(R.string.summary_as_of_date, todayText)
  }

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    snackbarHost = { AppSnackbarHost() },
    topBar = {
      AdaptiveMediumTopAppBar(
        title = { Text(subject, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        subtitle = { Text(subtitleText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
          IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
        },
        actions = {
          IconButton(
            onClick = {
              val text = CareSummary.toText(resources.texts(), summary, asOf = todayText)
              val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText(subject, text))
              scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
            },
            enabled = !summary.isEmpty,
          ) { Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_copy)) }
          IconButton(
            onClick = {
              val text = CareSummary.toText(resources.texts(), summary, asOf = todayText)
              val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
              }
              context.startActivityOrIgnore(Intent.createChooser(send, chooserTitle))
            },
            enabled = !summary.isEmpty,
          ) { Icon(Icons.Default.Share, contentDescription = stringResource(R.string.summary_share)) }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    if (summary.isEmpty) {
      EmptyListMessage(stringResource(R.string.summary_empty), Modifier.padding(padding))
      return@Scaffold
    }
    CenteredContentBox(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
    ) { extra ->
      SelectionContainer {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp).addHorizontal(extra),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          summary.sections.forEach { section ->
            item(key = "header-${section.title}") {
              if (section.isAlert) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                  )
                }
              } else {
                SectionHeader(section.title)
              }
            }
            itemsIndexed(section.lines, key = { index, _ -> "${section.title}-$index" }) { index, line ->
              val containerColor = if (section.isAlert) {
                MaterialTheme.colorScheme.errorContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainerLow
              }
              val itemColors = if (section.isAlert) {
                ListItemDefaults.colors(
                  containerColor = containerColor,
                  headlineColor = MaterialTheme.colorScheme.onErrorContainer,
                  supportingColor = MaterialTheme.colorScheme.onErrorContainer,
                )
              } else {
                groupListItemColors()
              }
              GroupItem(index = index, count = section.lines.size, containerColor = containerColor) {
                ListItem(
                  colors = itemColors,
                  supportingContent = if (line.secondary != null || line.bullets.isNotEmpty()) {
                    {
                      Column {
                        line.secondary?.let { Text(it) }
                        line.bullets.forEach { bullet ->
                          Text("• $bullet")
                        }
                      }
                    }
                  } else null,
                ) { Text(line.primary) }
              }
            }
          }
        }
      }
    }
  }
}

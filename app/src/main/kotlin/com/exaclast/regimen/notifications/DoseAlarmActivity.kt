package com.exaclast.regimen.notifications

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.exaclast.regimen.ui.components.doseText
import com.exaclast.regimen.ui.components.warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exaclast.regimen.R
import com.exaclast.regimen.data.RegimenRepository
import com.exaclast.regimen.domain.DoseEngine
import com.exaclast.regimen.domain.ScheduledDoseItem
import com.exaclast.regimen.model.ClockPreferences
import com.exaclast.regimen.model.DoseStatus
import com.exaclast.regimen.model.ThemeMode
import com.exaclast.regimen.ui.components.ContentMaxWidth
import com.exaclast.regimen.ui.components.UiFormat
import com.exaclast.regimen.ui.components.isCompactWindowHeight
import com.exaclast.regimen.ui.components.isLargeFontScale
import com.exaclast.regimen.ui.theme.RegimenTheme
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen end-of-window alarm. Launched by the alarm notification's full-screen intent
 * ([ACTION_RING], rings) or by tapping that notification later ([ACTION_SHOW], silent).
 */
class DoseAlarmActivity : ComponentActivity() {

  private data class AlarmTarget(val bucketId: String?, val dateIso: String)

  private var target by mutableStateOf(AlarmTarget(null, LocalDate.now().toString()))
  private var isDeviceLocked by mutableStateOf(false)
  private var isRinging by mutableStateOf(false)
  private val ringTimeoutHandler = Handler(Looper.getMainLooper())
  private val stopRinging = Runnable {
    isRinging = false
    AlarmRingtonePlayer.stop()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    ClockPreferences.use24Hour = DateFormat.is24HourFormat(this)

    // Wake the screen and show over the lock screen (also declared in the manifest).
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    val keyguard = getSystemService(KeyguardManager::class.java)
    isDeviceLocked = keyguard?.isKeyguardLocked == true

    // Acting on a dose from the lock screen is the point of an alarm, so don't force an unlock —
    // unless the user asked to keep medication details off the lock screen.
    val repo = RegimenRepository.getInstance(applicationContext)
    if (repo.snapshot.value.settings.discreetNotifications && isDeviceLocked) {
      requestUnlock()
    }

    // Recreated after a configuration change: the alarm is already ringing (or was silenced).
    handleLaunch(intent, startRinging = savedInstanceState == null)

    setContent {
      val snapshot by repo.snapshot.collectAsState()
      val settings = snapshot.settings
      val useDarkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
      }
      RegimenTheme(darkTheme = useDarkTheme, dynamicColor = settings.dynamicColor) {
        DoseAlarmScreen(
          bucketId = target.bucketId,
          dateIso = target.dateIso,
          isDeviceLocked = isDeviceLocked,
          isRinging = isRinging,
          onRequestUnlock = { requestUnlock() },
          onTake = { items, finishAfter ->
            logAll(items, DoseStatus.TAKEN)
            if (finishAfter) finish()
          },
          onSnooze = { items, snoozeMinutes, finishAfter ->
            logAll(items, DoseStatus.SNOOZED, snoozeUntil = System.currentTimeMillis() + snoozeMinutes * 60_000L)
            if (finishAfter) finish()
          },
          onSkip = { items, finishAfter ->
            logAll(items, DoseStatus.SKIPPED)
            if (finishAfter) finish()
          },
          onNothingPending = ::silence,
          onSilence = ::silence,
          onDismiss = {
            silence()
            finish()
          },
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    val keyguard = getSystemService(KeyguardManager::class.java)
    isDeviceLocked = keyguard?.isKeyguardLocked == true
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    val keyguard = getSystemService(KeyguardManager::class.java)
    isDeviceLocked = keyguard?.isKeyguardLocked == true
  }

  private fun requestUnlock(onSuccess: () -> Unit = {}) {
    val keyguard = getSystemService(KeyguardManager::class.java)
    if (keyguard?.isKeyguardLocked == true) {
      keyguard.requestDismissKeyguard(
        this,
        object : KeyguardManager.KeyguardDismissCallback() {
          override fun onDismissSucceeded() {
            isDeviceLocked = false
            onSuccess()
          }
        },
      )
    } else {
      isDeviceLocked = false
      onSuccess()
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleLaunch(intent, startRinging = true)
  }

  private fun handleLaunch(intent: Intent, startRinging: Boolean) {
    val bucketId = intent.getStringExtra(EXTRA_BUCKET_ID)
    val dateIso = intent.getStringExtra(EXTRA_DATE_ISO) ?: LocalDate.now().toString()
    target = AlarmTarget(bucketId, dateIso)

    // Stop the notification's insistent copy on any launch (ACTION_RING or ACTION_SHOW)
    // so tapping the notification silences its sound, and the screen owns any ringing audio.
    if (bucketId != null) {
      val snapshot = RegimenRepository.getInstance(applicationContext).snapshot.value
      DoseNotificationManager.silenceAlarmNotifications(applicationContext, snapshot, bucketId, dateIso)
    }

    if (startRinging && intent.action == ACTION_RING) {
      isRinging = true
      AlarmRingtonePlayer.play(this)
      ringTimeoutHandler.removeCallbacks(stopRinging)
      ringTimeoutHandler.postDelayed(stopRinging, RING_TIMEOUT_MILLIS)
    }
  }

  /** Logging reconciles alarms and notifications (no manual cancelling needed here). */
  private fun logAll(items: List<ScheduledDoseItem>, status: DoseStatus, snoozeUntil: Long? = null) {
    silence()
    val repo = RegimenRepository.getInstance(applicationContext)
    val requests = items.map { item ->
      RegimenRepository.DoseLogRequest(
        medicationId = item.medication.id,
        scheduleId = item.schedule.id,
        bucketId = item.bucket.id,
        scheduledDateIso = item.dateIso,
        status = status,
        amountTaken = item.schedule.doseAmount,
        amountUnit = item.schedule.doseUnit,
        siteUsed = if (status == DoseStatus.TAKEN) item.suggestedSite else null,
        snoozedUntilMillis = snoozeUntil,
        existingLogId = item.existingLog?.id,
      )
    }
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      repo.logDoses(requests)
    }
  }

  private fun silence() {
    isRinging = false
    ringTimeoutHandler.removeCallbacks(stopRinging)
    AlarmRingtonePlayer.stop()
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    // Volume keys silence the alarm without closing the screen.
    if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
      if (AlarmRingtonePlayer.isPlaying) {
        silence()
        return true
      }
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onStop() {
    super.onStop()
    // Pressing Home, switching apps, or turning off the screen silences the ringing alarm.
    if (!isChangingConfigurations) silence()
  }

  override fun onDestroy() {
    super.onDestroy()
    if (!isChangingConfigurations) silence()
  }

  companion object {
    const val ACTION_RING = "com.exaclast.regimen.action.RING_DOSE_ALARM"
    const val ACTION_SHOW = "com.exaclast.regimen.action.SHOW_DOSE_ALARM"
    const val EXTRA_BUCKET_ID = "extra_bucket_id"
    const val EXTRA_DATE_ISO = "extra_date_iso"

    /** Like a clock alarm, stop ringing eventually; the notification stays until acted on. */
    private const val RING_TIMEOUT_MILLIS = 10 * 60_000L
  }
}

@Composable
fun DoseAlarmScreen(
  bucketId: String?,
  dateIso: String,
  isDeviceLocked: Boolean = false,
  isRinging: Boolean = false,
  onRequestUnlock: () -> Unit = {},
  onTake: (List<ScheduledDoseItem>, Boolean) -> Unit,
  onSnooze: (List<ScheduledDoseItem>, Int, Boolean) -> Unit,
  onSkip: (List<ScheduledDoseItem>, Boolean) -> Unit,
  onNothingPending: () -> Unit,
  onSilence: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  val repo = RegimenRepository.getInstance(androidx.compose.ui.platform.LocalContext.current)
  val snapshot by repo.snapshot.collectAsState()
  val isDiscreetLocked = isDeviceLocked && snapshot.settings.discreetNotifications

  val board = remember(snapshot, dateIso) {
    DoseEngine.buildDailyBoard(
      dateIso = dateIso,
      medications = snapshot.medications,
      schedules = snapshot.schedules,
      buckets = snapshot.buckets,
      logs = snapshot.doseLogs,
      indications = snapshot.indications,
      providers = snapshot.providers,
    )
  }

  // Everything in this window still needing the user; doses snoozed past now have their own alarm.
  val activeItems = remember(board, bucketId) {
    val itemsInBucket = if (bucketId != null) {
      board.bucketGroups.find { it.bucket.id == bucketId }?.items.orEmpty()
    } else {
      board.bucketGroups.flatMap { it.items }
    }
    val nowMillis = System.currentTimeMillis()
    itemsInBucket.filter { DoseNotificationManager.isActionable(it, nowMillis) }
  }

  // Logged from the notification or the app while this screen was up: stop ringing.
  val nothingPending = activeItems.isEmpty()
  LaunchedEffect(nothingPending) {
    if (nothingPending) onNothingPending()
  }

  val bucket = remember(snapshot, bucketId, activeItems) {
    snapshot.buckets.find { it.id == bucketId } ?: activeItems.firstOrNull()?.bucket
  }

  var currentTimeText by remember { mutableStateOf(UiFormat.time(System.currentTimeMillis())) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(1000)
      currentTimeText = UiFormat.time(System.currentTimeMillis())
    }
  }

  val shouldPulse = isRinging && activeItems.isNotEmpty()
  val pulseScale = if (shouldPulse) {
    val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 1.14f,
      animationSpec = infiniteRepeatable(
        animation = tween(900, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "pulse_scale",
    ).value
  } else {
    1f
  }

  val compactHeight = isCompactWindowHeight()
  val largeFontScale = isLargeFontScale()
  var confirmTakeAnywayKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  val confirmTakeAnywayItems = remember(activeItems, confirmTakeAnywayKeys) {
    activeItems.filter { it.key in confirmTakeAnywayKeys }
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = ContentMaxWidth)
          .fillMaxSize()
          .padding(horizontal = 24.dp, vertical = if (compactHeight) 8.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (!compactHeight) {
          Spacer(Modifier.height(16.dp))
        }

        // Urgent animated pulsing bell when ringing, or calm neutral badge when silenced / all recorded.
        val allRecorded = activeItems.isEmpty()
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(if (compactHeight) 56.dp else 96.dp),
        ) {
          if (shouldPulse) {
            Box(
              modifier = Modifier
                .size(if (compactHeight) 52.dp else 88.dp)
                .scale(pulseScale)
                .background(
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                  shape = CircleShape,
                )
            )
          }
          Box(
            modifier = Modifier
              .size(if (compactHeight) 44.dp else 72.dp)
              .background(
                color = if (allRecorded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                shape = CircleShape,
              ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = when {
                allRecorded -> Icons.Default.CheckCircle
                isRinging -> Icons.Default.NotificationsActive
                else -> Icons.Default.Alarm
              },
              contentDescription = null,
              tint = if (allRecorded) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(if (compactHeight) 24.dp else 36.dp),
            )
          }
        }

        Spacer(Modifier.height(if (compactHeight) 8.dp else 16.dp))

        // Current Time
        Text(
          text = currentTimeText,
          style = (if (compactHeight) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium).copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
          ),
          color = MaterialTheme.colorScheme.onSurface,
        )

        val bucketTitle = bucket?.name ?: stringResource(R.string.alarm_dose_window)
        Text(
          text = if (allRecorded) bucketTitle else stringResource(R.string.alarm_window_ended, bucketTitle),
          style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
          ),
          color = if (allRecorded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .padding(top = 4.dp)
            .semantics { heading() },
        )

        if (isRinging && !allRecorded) {
          Spacer(Modifier.height(8.dp))
          FilledTonalButton(
            onClick = onSilence,
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
          ) {
            Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.alarm_silence))
          }
        }

        Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))

      if (activeItems.isEmpty()) {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        ) {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.alarm_all_recorded),
              style = MaterialTheme.typography.bodyLarge,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(24.dp),
            )
          }
        }
        Spacer(Modifier.height(16.dp))
        Button(
          onClick = onDismiss,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
          shape = RoundedCornerShape(16.dp),
        ) {
          Text(stringResource(R.string.action_dismiss))
        }
      } else if (isDiscreetLocked) {
        val count = activeItems.size
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(16.dp))
            val dosesCountText = pluralStringResource(R.plurals.notif_doses_due, count, count)
            Text(
              text = stringResource(R.string.alarm_discreet_summary, bucketTitle, dosesCountText),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
              textAlign = TextAlign.Center,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(24.dp))
            Button(
              onClick = onRequestUnlock,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
              shape = RoundedCornerShape(16.dp),
            ) {
              Text(
                text = stringResource(R.string.alarm_discreet_unlock),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        Spacer(Modifier.height(16.dp))

        AlarmSecondaryActions(
          largeFontScale = largeFontScale,
          snoozeMinutes = snapshot.settings.snoozeMinutes,
          dismissLabel = stringResource(R.string.action_dismiss),
          onSnooze = { minutes -> onSnooze(activeItems, minutes, true) },
          onSilence = onSilence,
          onSecondary = onDismiss,
        )
      } else {
        // Items list; when more than one dose is due, each card offers individual actions
        // while the bottom "all" buttons apply to whichever doses remain.
        val showItemActions = activeItems.size > 1
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(activeItems, key = { it.key }) { item ->
            AlarmItemCard(
              item = item,
              showActions = showItemActions,
              largeFontScale = largeFontScale,
              onTake = {
                if (item.pacing.canTakeNow) {
                  onTake(listOf(item), activeItems.size <= 1)
                } else {
                  onSilence()
                  confirmTakeAnywayKeys = listOf(item.key)
                }
              },
              onSnooze = { onSnooze(listOf(item), snapshot.settings.snoozeMinutes, activeItems.size <= 1) },
              onSkip = { onSkip(listOf(item), activeItems.size <= 1) },
            )
          }
        }

        Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))

        // Action Buttons
        val count = activeItems.size
        // Doses over a pacing limit skip single-tap Take, offering confirmation ("Take anyway…").
        val readyItems = activeItems.filter { it.pacing.canTakeNow }
        val takeLabel = when {
          readyItems.isEmpty() -> stringResource(
            if (count == 1) R.string.take_anyway_ellipsis else R.string.alarm_take_all_anyway_ellipsis,
          )
          readyItems.size < count -> pluralStringResource(R.plurals.alarm_take_ready, readyItems.size, readyItems.size)
          count == 1 -> stringResource(R.string.alarm_take_dose)
          else -> stringResource(R.string.alarm_take_all, count)
        }
        val skipLabel = stringResource(if (count == 1) R.string.alarm_skip_dose else R.string.alarm_skip_all)

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              if (readyItems.isEmpty()) {
                onSilence()
                confirmTakeAnywayKeys = activeItems.map { it.key }
              } else {
                onTake(readyItems, readyItems.size == count)
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              takeLabel,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              textAlign = TextAlign.Center,
            )
          }

          AlarmSecondaryActions(
            largeFontScale = largeFontScale,
            snoozeMinutes = snapshot.settings.snoozeMinutes,
            dismissLabel = skipLabel,
            onSnooze = { minutes -> onSnooze(activeItems, minutes, true) },
            onSilence = onSilence,
            onSecondary = { onSkip(activeItems, true) },
          )
        }
      }
      }
    }
  }

  if (confirmTakeAnywayItems.isNotEmpty()) {
    AlertDialog(
      onDismissRequest = { confirmTakeAnywayKeys = emptyList() },
      icon = { Icon(Icons.Default.Warning, contentDescription = null) },
      title = {
        Text(
          if (confirmTakeAnywayItems.size == 1) {
            stringResource(R.string.today_take_anyway_title, confirmTakeAnywayItems.single().medication.primaryName)
          } else {
            pluralStringResource(R.plurals.today_take_all_anyway_title, confirmTakeAnywayItems.size, confirmTakeAnywayItems.size)
          },
        )
      },
      text = {
        if (confirmTakeAnywayItems.size == 1) {
          val single = confirmTakeAnywayItems.single()
          Text(
            listOfNotNull(
              single.pacing.warning(),
              stringResource(if (single.medication.isSupplement) R.string.pacing_from_supplement_settings else R.string.pacing_from_settings),
            ).joinToString(" "),
          )
        } else {
          val limited = confirmTakeAnywayItems.joinToString { it.medication.primaryName }
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.today_pacing_limits_apply, limited))
            confirmTakeAnywayItems.forEach { item ->
              item.pacing.warning()?.let { warning ->
                Text(
                  text = stringResource(R.string.notif_limit_line, item.medication.primaryName, warning),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val chosen = confirmTakeAnywayItems
            confirmTakeAnywayKeys = emptyList()
            onTake(chosen, chosen.size >= activeItems.size)
          },
        ) {
          Text(
            stringResource(if (confirmTakeAnywayItems.size == 1) R.string.today_take_anyway else R.string.today_take_all),
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmTakeAnywayKeys = emptyList() }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun AlarmSecondaryActions(
  largeFontScale: Boolean,
  snoozeMinutes: Int,
  dismissLabel: String,
  onSnooze: (Int) -> Unit,
  onSilence: () -> Unit,
  onSecondary: () -> Unit,
) {
  if (largeFontScale) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SnoozeSplitButton(
        snoozeMinutes = snoozeMinutes,
        onSnooze = onSnooze,
        onSilence = onSilence,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedButton(
        onClick = onSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(dismissLabel, textAlign = TextAlign.Center)
      }
    }
  } else {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SnoozeSplitButton(
        snoozeMinutes = snoozeMinutes,
        onSnooze = onSnooze,
        onSilence = onSilence,
        modifier = Modifier.weight(1.15f),
      )

      OutlinedButton(
        onClick = onSecondary,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(dismissLabel, maxLines = 2, textAlign = TextAlign.Center)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SnoozeSplitButton(
  snoozeMinutes: Int,
  onSnooze: (Int) -> Unit,
  onSilence: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val chevronRotation by animateFloatAsState(
    targetValue = if (menuExpanded) 180f else 0f,
    label = "snooze_chevron_rotation",
  )

  Box(modifier = modifier) {
    SplitButtonLayout(
      modifier = Modifier.fillMaxWidth(),
      leadingButton = {
        SplitButtonDefaults.TonalLeadingButton(
          onClick = { onSnooze(snoozeMinutes) },
          modifier = Modifier.heightIn(min = 50.dp),
        ) {
          Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.alarm_snooze, snoozeMinutes),
            maxLines = 2,
            textAlign = TextAlign.Center,
          )
        }
      },
      trailingButton = {
        SplitButtonDefaults.TonalTrailingButton(
          checked = menuExpanded,
          onCheckedChange = { expanded ->
            if (expanded) onSilence()
            menuExpanded = expanded
          },
          modifier = Modifier.heightIn(min = 50.dp),
        ) {
          Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(R.string.alarm_snooze_more_options),
            modifier = Modifier
              .size(20.dp)
              .rotate(chevronRotation),
          )
        }
      },
    )

    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
    ) {
      val baseMillis = remember(menuExpanded) { System.currentTimeMillis() }
      snoozeMultiples(snoozeMinutes).forEach { minutes ->
        DropdownMenuItem(
          leadingIcon = {
            Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
          },
          text = {
            Text(
              stringResource(
                R.string.alarm_snooze_option,
                formatSnoozeDuration(minutes),
                UiFormat.time(baseMillis + minutes * 60_000L),
              )
            )
          },
          onClick = {
            menuExpanded = false
            onSnooze(minutes)
          },
        )
      }
    }
  }
}

@Composable
private fun formatSnoozeDuration(minutes: Int): String {
  val hours = minutes / 60
  val mins = minutes % 60
  return when {
    hours > 0 && mins > 0 -> stringResource(R.string.duration_hours_minutes, hours, mins)
    hours > 0 -> stringResource(R.string.duration_hours, hours)
    else -> stringResource(R.string.duration_minutes, mins)
  }
}

internal fun snoozeMultiples(baseMinutes: Int): List<Int> {
  val safeBase = baseMinutes.coerceAtLeast(1)
  return listOf(2, 3, 4).map { safeBase * it }
}

@Composable
private fun AlarmItemCard(
  item: ScheduledDoseItem,
  showActions: Boolean,
  largeFontScale: Boolean,
  onTake: () -> Unit,
  onSnooze: () -> Unit,
  onSkip: () -> Unit,
) {
  val med = item.medication
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      // Name and strength stack: a long strength beside the name would squeeze the name into a sliver.
      Text(
        text = med.primaryName,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
      )
      med.secondaryName?.takeIf { it.isNotBlank() }?.let { secondary ->
        Text(
          text = secondary,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (med.strength.isNotBlank()) {
        Text(
          text = med.strength,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Spacer(Modifier.height(6.dp))

      Text(
        text = stringResource(R.string.alarm_dose, item.doseText()),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      item.pacing.warning()?.let { warning ->
        Spacer(Modifier.height(6.dp))
        Text(
          text = warning,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.error,
        )
      }

      if (!item.suggestedSite.isNullOrBlank()) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          val lastInfo = item.lastSiteUsed?.let { " " + stringResource(R.string.alarm_site_last, it) } ?: ""
          Text(
            text = stringResource(R.string.dose_site_line, item.suggestedSite) + lastInfo,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      med.injectableOrNull?.let { inj ->
        val draw = inj.formattedDrawNeedle()?.takeUnless { med.form.isPrefilledInjector }?.let { stringResource(R.string.alarm_draw, it) }
        val inject = inj.formattedInjectNeedle()?.let { stringResource(R.string.alarm_inject, it) }
        val needles = listOfNotNull(draw, inject).joinToString(" · ")
        if (needles.isNotEmpty()) {
          Spacer(Modifier.height(4.dp))
          Text(
            text = needles,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
          )
        }
      }

      if (showActions) {
        Spacer(Modifier.height(12.dp))
        val takeLabel = stringResource(if (item.pacing.canTakeNow) R.string.take else R.string.take_anyway_ellipsis)
        val snoozeLabel = stringResource(R.string.action_snooze)
        val skipLabel = stringResource(R.string.action_skip)
        if (largeFontScale) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = onTake,
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(takeLabel, textAlign = TextAlign.Center)
            }
            OutlinedButton(
              onClick = onSnooze,
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(snoozeLabel, textAlign = TextAlign.Center)
            }
            OutlinedButton(
              onClick = onSkip,
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(skipLabel, textAlign = TextAlign.Center)
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = onTake,
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
              Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(takeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onSnooze,
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
              Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(snoozeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onSkip,
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
              Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(skipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}


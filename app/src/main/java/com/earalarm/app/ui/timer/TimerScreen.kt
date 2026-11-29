package com.earalarm.app.ui.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.earalarm.app.appContainer
import com.earalarm.app.data.model.AlarmSettings
import com.earalarm.app.data.settings.MAX_TIMER_MINUTES
import com.earalarm.app.ui.components.clockText
import com.earalarm.app.ui.theme.AppIcons
import com.earalarm.app.ui.theme.EarAlarmColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId


@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TimerScreen(settings: AlarmSettings, visible: Boolean, run: (suspend () -> Unit) -> Unit) {
    val context = LocalContext.current
    val app = context.appContainer
    val scheduler = app.scheduler
    val haptic = LocalHapticFeedback.current
    var draftMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    val minutes = draftMinutes ?: settings.timerMinutes
    var typing by rememberSaveable { mutableStateOf(false) }
    val timer by scheduler.timerChanges.collectAsStateWithLifecycle(remember(scheduler) { scheduler.timerState() })
    val running = timer.running
    val active = running || timer.remaining > 0
    var now by remember { mutableStateOf(Instant.now()) }
    var elapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var clockRevision by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(context) {
        val changes = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { clockRevision++ }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, changes, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(changes) }
    }
    val deadline = timer.deadlineElapsedRealtime
    val finish = remember(deadline, clockRevision, visible) {
        deadline?.let { finishInstant(Instant.now(), SystemClock.elapsedRealtime(), it) }
    }
    LaunchedEffect(timer, visible, owner, clockRevision, minutes) {
        if (!visible) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                elapsed = SystemClock.elapsedRealtime()
                now = Instant.now()
                val remaining = timer.remainingAt(elapsed)
                // Change the display on the next visible second (or finish-time minute).
                val wait = if (running) {
                    if (remaining > 0) (remaining - 1) % 1000 + 1 else 1000
                } else {
                    val end = now.toEpochMilli() + if (active) remaining else minutes * 60_000L
                    60_000 - Math.floorMod(end, 60_000L)
                }
                delay(wait)
            }
        }
    }
    val remaining = timer.remainingAt(elapsed)
    val end = finish ?: now.plusMillis(if (active) remaining else minutes * 60_000L)
    val endTime = clockText(end.atZone(ZoneId.systemDefault()).toLocalTime(), settings.use24Hour, seconds = running)
    fun adjust(delta: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (active) run { scheduler.adjustTimer(delta * 60_000L) }
        else draftMinutes = (minutes + delta).coerceIn(0, MAX_TIMER_MINUTES)
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val diameter = min(min(maxWidth - 56.dp, maxHeight - 174.dp), 366.dp).coerceAtLeast(180.dp)
        val viewportHeight = maxHeight
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            TimerRing(diameter, if (active && timer.total > 0) remaining.toFloat() / timer.total else 1f,
                dimTrack = active, onClick = if (active) null else ({ typing = true })) {
                TimerReadout(diameter, active, running, remaining, minutes, endTime)
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(12.dp))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(-1, 1, 5, 10).forEach { delta ->
                    val enabled = if (active) timer.canAdjust(remaining, delta * 60_000L)
                        else if (delta < 0) minutes > 0 else minutes < MAX_TIMER_MINUTES
                    val label = if (delta < 0) "1분 빼기" else "${delta}분 더하기"
                    val longPress = delta > 0 && (if (active) timer.canAdjust(remaining, -delta * 60_000L) else minutes > 0)
                    Surface(shape = RoundedCornerShape(14.dp), color = EarAlarmColors.Sheet) {
                        Box(Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp).combinedClickable(
                            enabled = enabled || longPress, role = Role.Button, onClickLabel = label,
                            onLongClickLabel = if (longPress) "${delta}분 빼기" else null,
                            onLongClick = if (longPress) ({ adjust(-delta) }) else null,
                            onClick = { if (enabled) adjust(delta) },
                        ).padding(horizontal = 10.dp).semantics { contentDescription = label },
                            contentAlignment = Alignment.Center) {
                            Text(if (delta < 0) "−1분" else "+${delta}분",
                                color = if (enabled) EarAlarmColors.Text else EarAlarmColors.TextMuted.copy(alpha = .6f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.widthIn(max = 350.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { if (active) run { scheduler.resetTimer() } else draftMinutes = 0 },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp), enabled = active || minutes > 0) {
                    Text(if (active) "타이머 취소" else "초기화")
                }
                Button(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    run {
                        when {
                            running -> scheduler.pauseTimer()
                            active -> scheduler.resumeTimer()
                            else -> { scheduler.startTimer(minutes * 60_000L); app.settingsRepository.setTimerMinutes(minutes) }
                        }
                    }
                }, modifier = Modifier.weight(1.35f).heightIn(min = 52.dp), enabled = (active && remaining > 0) || (!active && minutes > 0)) {
                    Icon(if (running) AppIcons.Pause else AppIcons.Play, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(when { running -> "일시정지"; active -> "계속하기"; else -> "시작" })
                }
            }
        }
    }
    if (typing && !active) MinutesDialog(minutes, onDismiss = { typing = false }) { draftMinutes = it; typing = false }
}

@Composable
private fun TimerReadout(diameter: Dp, active: Boolean, running: Boolean, remaining: Long, minutes: Int, endTime: String) {
    val unit = with(LocalDensity.current) { diameter.toSp() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(when { running -> "남은 시간"; active -> "일시정지"; else -> "눌러서 시간 입력" },
            color = EarAlarmColors.TealBright, style = MaterialTheme.typography.labelLarge)
        val seconds = (remaining + 999) / 1000
        val digits = when {
            !active -> minutes.toString()
            seconds >= 3600 -> "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
            else -> "%d:%02d".format(seconds / 60, seconds % 60)
        }
        val size = unit * when { digits.length >= 7 -> 0.145f; digits.length >= 4 -> 0.19f; else -> 0.24f }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(digits, Modifier.alignByBaseline(), fontSize = size, lineHeight = size * 1.12f,
                fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
            if (!active) Text("분", Modifier.alignByBaseline().padding(start = 4.dp), fontSize = unit * 0.075f)
        }
        if (active || minutes > 0) {
            Text(if (active && !running) "재개 시 $endTime 종료" else "$endTime 종료",
                color = EarAlarmColors.TextMuted, fontSize = maxOf(12f, unit.value * 0.049f).sp)
        }
    }
}

@Composable
private fun TimerRing(diameter: Dp, progress: Float, dimTrack: Boolean, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    Box(Modifier.size(diameter).clip(CircleShape).background(EarAlarmColors.Sheet.copy(alpha = 0.62f))
        .then(if (onClick != null) Modifier.clickable(onClickLabel = "시간 직접 입력", role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            if (dimTrack) drawArc(EarAlarmColors.Field, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            drawArc(EarAlarmColors.TealBright, -90f, 360f * progress.coerceIn(0f, 1f), false,
                Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinutesDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val start = if (initial > 0) initial.toString() else ""
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val value = text.text.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EarAlarmColors.Sheet,
        title = { Text("타이머 시간") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.text.length <= 3 && it.text.all(Char::isDigit)) text = it },
                    suffix = { Text("분") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (value > 0) onConfirm(value) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 60).forEach { preset ->
                        SuggestionChip(onClick = { onConfirm(preset) }, label = { Text("${preset}분") })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }, enabled = value > 0) { Text("적용") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소", color = EarAlarmColors.TextMuted) } },
    )
}


/** Convert the scheduled elapsed-time deadline to wall time without rounding the remaining duration. */
internal fun finishInstant(now: Instant, elapsedRealtime: Long, deadline: Long): Instant =
    now.plusMillis(deadline - elapsedRealtime)

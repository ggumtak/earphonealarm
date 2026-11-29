package com.earalarm.app.ui.alarm

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earalarm.app.alarm.scheduledOccurrence
import com.earalarm.app.data.local.AlarmEntity
import com.earalarm.app.data.local.repeatDays
import com.earalarm.app.data.model.AlarmSettings
import com.earalarm.app.data.model.summary
import com.earalarm.app.ui.components.appSwitchColors
import com.earalarm.app.ui.components.formatDuration
import com.earalarm.app.ui.components.clockText
import com.earalarm.app.ui.theme.AppIcons
import com.earalarm.app.ui.theme.EarAlarmColors
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** "다음 알람 · 내일 오전 6:00 (13시간 18분 후)" */
private fun nextAlarmTime(alarm: AlarmEntity, now: ZonedDateTime, use24Hour: Boolean): String {
    val at = alarm.scheduledOccurrence(now)
    val day = when (ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())) {
        0L -> "오늘"
        1L -> "내일"
        else -> if (alarm.onceAtMillis != null) at.format(DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN))
            else at.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)
    }
    return "$day ${clockText(at.toLocalTime(), use24Hour)}"
}

/** 다음 울림까지 남은 시간. 스낵바와 목록에서 같이 쓴다. */
fun timeUntil(alarm: AlarmEntity, now: ZonedDateTime = ZonedDateTime.now()): Duration =
    Duration.between(now, alarm.scheduledOccurrence(now)).coerceAtLeast(Duration.ZERO)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlarmListScreen(
    alarms: List<AlarmEntity>,
    settings: AlarmSettings,
    visible: Boolean,
    onAdd: () -> Unit,
    onEdit: (AlarmEntity) -> Unit,
    onToggle: (AlarmEntity, Boolean) -> Unit,
    onDelete: (AlarmEntity) -> Unit,
    onToggleSort: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val owner = LocalLifecycleOwner.current
    val now by produceState(ZonedDateTime.now(), owner, visible) {
        if (!visible) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { value = ZonedDateTime.now(); delay(15_000) }
        }
    }
    val sorted = remember(alarms, settings.sortAlarmsByTime, now.zone) {
        if (settings.sortAlarmsByTime) alarms.sortedBy { it.displayTime(now) } else alarms
    }
    val next = alarms.asSequence()
        .filter { it.enabled && (it.onceAtMillis == null || it.onceAtMillis > now.toInstant().toEpochMilli()) }
        .minByOrNull { it.scheduledOccurrence(now).toInstant() }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (sorted.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Icon(AppIcons.Alarm, null, Modifier.size(48.dp), tint = EarAlarmColors.TealBright)
                Spacer(Modifier.height(12.dp))
                Text("등록된 알람이 없어요", style = MaterialTheme.typography.titleMedium)
            }
        } else LazyColumn(Modifier.weight(1f).widthIn(max = 600.dp).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "next-alarm") {
                Surface(color = EarAlarmColors.ConnectedContainer, shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("다음 알람", color = EarAlarmColors.TealBright, style = MaterialTheme.typography.labelLarge)
                        Text(next?.let { nextAlarmTime(it, now, settings.use24Hour) } ?: "켜진 알람이 없어요",
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                        if (next != null) Text("${formatDuration(timeUntil(next, now))} 후",
                            color = EarAlarmColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (sorted.size > 1) item(key = "sort") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onToggleSort) {
                        Icon(AppIcons.Sort, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (settings.sortAlarmsByTime) "시간순" else "추가한 순서")
                    }
                }
            }
            items(sorted, key = { it.id }) { alarm ->
                var menu by remember { mutableStateOf(false) }
                Surface(color = EarAlarmColors.Sheet, shape = RoundedCornerShape(16.dp)) {
                    Box {
                        AlarmRow(alarm, settings.use24Hour, now,
                            modifier = Modifier.combinedClickable(
                                onClickLabel = "알람 수정",
                                onLongClickLabel = "메뉴",
                                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true },
                                onClick = { onEdit(alarm) },
                            ),
                            onToggle = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle(alarm, it) })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, offset = DpOffset(20.dp, 0.dp)) {
                            DropdownMenuItem(text = { Text("수정") }, onClick = { menu = false; onEdit(alarm) })
                            DropdownMenuItem(text = { Text(if (alarm.enabled) "끄기" else "켜기") }, onClick = { menu = false; onToggle(alarm, !alarm.enabled) })
                            DropdownMenuItem(text = { Text("삭제") }, leadingIcon = { Icon(AppIcons.Delete, null) }, onClick = { menu = false; onDelete(alarm) })
                        }
                    }
                }
            }
        }
        Button(onClick = onAdd, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 52.dp)) {
            Icon(AppIcons.Plus, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("알람 추가")
        }
    }
}

private fun AlarmEntity.displayTime(now: ZonedDateTime): LocalTime =
    onceAtMillis?.let { Instant.ofEpochMilli(it).atZone(now.zone).toLocalTime() } ?: LocalTime.of(hour, minute)

@Composable
private fun AlarmRow(alarm: AlarmEntity, use24Hour: Boolean, now: ZonedDateTime, modifier: Modifier, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scheduledTime = alarm.onceAtMillis?.let { Instant.ofEpochMilli(it).atZone(now.zone) }
    val time = clockText(alarm.displayTime(now), use24Hour)
    val color = if (alarm.enabled) EarAlarmColors.Text else EarAlarmColors.TextMuted
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(time, fontSize = 32.sp, lineHeight = 38.sp, color = color, fontWeight = FontWeight.Medium)
            val frequency = scheduledTime?.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN))
                ?: alarm.repeatDays.summary(context.resources)
            val detail = listOfNotNull(alarm.label.takeIf { it.isNotBlank() }, frequency).joinToString(" · ")
            Text(detail, color = EarAlarmColors.TextMuted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Switch(checked = alarm.enabled, onCheckedChange = onToggle, colors = appSwitchColors(), modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = "${alarm.label.ifBlank { time }} 알람 사용" })
    }
}

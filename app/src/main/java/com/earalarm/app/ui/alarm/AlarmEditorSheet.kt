package com.earalarm.app.ui.alarm

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earalarm.app.alarm.AlarmPhrase
import com.earalarm.app.alarm.onceAt
import com.earalarm.app.alarm.parseAlarmPhrase
import com.earalarm.app.appContainer
import com.earalarm.app.ui.settings.openExactAlarmSettings
import com.earalarm.app.data.local.AlarmEntity
import com.earalarm.app.data.local.CustomSoundEntity
import com.earalarm.app.data.local.repeatDays
import com.earalarm.app.data.model.AlarmSettings
import com.earalarm.app.data.model.RepeatDays
import com.earalarm.app.data.model.SoundRef
import com.earalarm.app.data.model.shortKoreanName
import com.earalarm.app.data.model.summary
import com.earalarm.app.ui.components.SoundChoiceRow
import com.earalarm.app.ui.components.ToggleRow
import com.earalarm.app.ui.components.VolumeRow
import com.earalarm.app.ui.components.rememberSoundPreview
import com.earalarm.app.ui.theme.AppIcons
import com.earalarm.app.ui.theme.EarAlarmColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 시간 선택 시트. 스크린샷처럼 시계 다이얼 + 취소/OK, 아래에 반복·메모·알람음 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorSheet(
    initial: AlarmEntity,
    settings: AlarmSettings,
    sounds: List<CustomSoundEntity>,
    saving: Boolean,
    saveError: String?,
    onDismiss: () -> Unit,
    onSave: (AlarmEntity) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    val preview = rememberSoundPreview()
    var alarm by rememberSaveable(initial) { mutableStateOf(initial) }
    // 메모·알람음·빠른 반복은 기본으로 접어 두어 시트를 낮게 유지한다. 이미 값이 있으면 펼쳐서 보여 준다.
    var more by rememberSaveable(initial) { mutableStateOf(initial.label.isNotBlank() || initial.useCustomSound) }
    var phraseOpen by rememberSaveable(initial.id) { mutableStateOf(false) }
    var phrase by rememberSaveable(initial.id) { mutableStateOf("") }
    var phraseError by rememberSaveable(initial) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val compact = LocalConfiguration.current.screenHeightDp < 520
    var numeric by rememberSaveable(initial) { mutableStateOf(compact) }
    var pickerRevision by rememberSaveable(initial) { mutableIntStateOf(0) }
    val picker = key(initial.id, pickerRevision) {
        val local = alarm.onceAtMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime() }
            ?: LocalTime.of(alarm.hour, alarm.minute)
        rememberTimePickerState(local.hour, local.minute, settings.use24Hour)
    }
    fun applySelection(parsed: AlarmPhrase) {
        alarm = alarm.copy(hour = parsed.time.hour, minute = parsed.time.minute,
            repeatMask = parsed.repeatDays.mask, onceAtMillis = parsed.onceAtMillis)
        pickerRevision++
        phraseError = null
        phrase = ""
        phraseOpen = false
        focus.clearFocus()
    }
    fun readPhrase(): AlarmPhrase? = try {
        parseAlarmPhrase(phrase, ZonedDateTime.now())
    } catch (e: IllegalArgumentException) {
        phraseError = e.message
        null
    }
    fun saveDraft() {
        if (phraseOpen && phrase.isNotBlank()) {
            val parsed = readPhrase() ?: return
            applySelection(parsed)
            onSave(alarm.copy(enabled = true))
            return
        }
        val now = ZonedDateTime.now()
        val time = LocalTime.of(picker.hour, picker.minute)
        val onceAt = alarm.onceAtMillis?.let {
            val original = Instant.ofEpochMilli(it).atZone(now.zone)
            if (original.hour == time.hour && original.minute == time.minute) it
            else original.toLocalDate().atTime(time).atZone(now.zone).toInstant().toEpochMilli()
        }
        if (onceAt != null && onceAt <= now.toInstant().toEpochMilli()) {
            phraseError = "예약 시각이 지났어요. 새 시각을 선택하거나 날짜를 지워 주세요."
        } else {
            onSave(alarm.copy(hour = time.hour, minute = time.minute, enabled = true, onceAtMillis = onceAt))
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { !saving || it != SheetValue.Hidden })

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheet,
        containerColor = EarAlarmColors.Sheet,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFBDBDBD)) },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (initial.id == 0L) "새 알람" else "알람 수정", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { numeric = !numeric }) { Text(if (numeric) "시계로 입력" else "숫자로 입력") }
                if (onDelete != null) IconButton(onClick = onDelete, enabled = !saving) { Icon(AppIcons.Delete, "알람 삭제", tint = EarAlarmColors.TextMuted) }
            }
            TextButton(onClick = { phraseOpen = !phraseOpen; phraseError = null }) {
                Text(if (phraseOpen) "문장 입력 닫기" else "문장으로 설정", color = EarAlarmColors.TealBright)
            }
            if (phraseOpen) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    OutlinedTextField(
                        value = phrase,
                        onValueChange = { phrase = it.take(120); phraseError = null },
                        label = { Text("알람 문장") },
                        placeholder = { Text("내일 오전 7시") },
                        supportingText = { Text(phraseError ?: "평일 오전 7시 반 · 30분 뒤") },
                        isError = phraseError != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (phrase.isNotBlank()) readPhrase()?.let(::applySelection) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { readPhrase()?.let(::applySelection) }, enabled = phrase.isNotBlank(), modifier = Modifier.align(Alignment.End)) {
                        Text("적용", color = if (phrase.isNotBlank()) EarAlarmColors.TealBright else EarAlarmColors.TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (numeric) TimeInput(state = picker, colors = timePickerColors()) else TimePicker(state = picker, colors = timePickerColors())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15 to "15분 뒤", 30 to "30분 뒤", 60 to "1시간 뒤").forEach { (minutes, label) ->
                    SuggestionChip(
                        onClick = {
                            applySelection(onceAt(ZonedDateTime.now().plusMinutes(minutes.toLong())))
                        },
                        label = { Text(label) },
                        border = BorderStroke(1.dp, EarAlarmColors.Teal),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("반복", Modifier.weight(1f), fontSize = 17.sp)
                    Text(alarm.repeatDays.summary(context.resources), color = EarAlarmColors.TealBright)
                }
                DayRow(alarm.repeatDays) { alarm = alarm.copy(repeatMask = it.mask, onceAtMillis = null) }
                alarm.onceAtMillis?.let { millis ->
                    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(day, Modifier.weight(1f), color = EarAlarmColors.TealBright)
                        TextButton(onClick = { alarm = alarm.copy(onceAtMillis = null) }) { Text("날짜 지우기") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { more = !more }.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("메모·알람음·빠른 반복", fontSize = 15.sp, color = EarAlarmColors.TextMuted)
                Spacer(Modifier.weight(1f))
                if (alarm.label.isNotBlank()) Text(alarm.label, Modifier.widthIn(max = 140.dp), color = EarAlarmColors.TealBright, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(AppIcons.ChevronRight, if (more) "접기" else "펼치기", Modifier.size(24.dp).rotate(if (more) 90f else 0f), tint = EarAlarmColors.TextMuted)
            }
            AnimatedVisibility(visible = more) {
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("매일" to RepeatDays.EVERYDAY, "평일" to RepeatDays.WEEKDAYS, "주말" to RepeatDays.WEEKEND).forEach { (label, days) ->
                                val selected = alarm.repeatDays == days
                                FilterChip(selected = selected, onClick = { alarm = alarm.copy(repeatMask = if (selected) 0 else days.mask, onceAtMillis = null) }, label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EarAlarmColors.TealDark, selectedLabelColor = Color.White))
                            }
                        }
                        OutlinedTextField(
                            value = alarm.label, onValueChange = { alarm = alarm.copy(label = it.take(100)) },
                            label = { Text("알람 메모") }, placeholder = { Text("예: 출근 준비") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EarAlarmColors.TealBright, focusedLabelColor = EarAlarmColors.TealBright,
                                cursorColor = EarAlarmColors.TealBright),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    ToggleRow("이 알람만 다른 알람음·음량", alarm.useCustomSound, description = if (alarm.useCustomSound) null else "꺼 두면 설정의 기본 알람음을 써요") {
                        alarm = alarm.copy(useCustomSound = it)
                    }
                    if (alarm.useCustomSound) {
                        val sound = alarm.soundRef?.let(SoundRef::decode) ?: settings.defaultSound
                        val volume = alarm.volumePercent ?: settings.volumePercent
                        SoundChoiceRow(sound, sounds, preview = preview, previewVolume = volume) { alarm = alarm.copy(soundRef = it.encode()) }
                        VolumeRow(volume, preview = { preview.playOrAdjust(sound, it) }) { alarm = alarm.copy(volumePercent = it) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        val feedback = saveError ?: phraseError?.takeUnless { phraseOpen }
        if (feedback != null) {
            Text(feedback, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
            if (saveError != null && !context.appContainer.scheduler.canSchedule()) {
                TextButton(onClick = { openExactAlarmSettings(context) }) { Text("정확한 알람 허용") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(
                onClick = onDismiss, enabled = !saving,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.5.dp, EarAlarmColors.Teal),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = EarAlarmColors.Text),
            ) { Text("취소", fontSize = 18.sp) }
            Button(
                onClick = ::saveDraft,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EarAlarmColors.Teal, contentColor = Color.White),
            ) { Text(if (saving) "저장 중…" else "저장", fontSize = 18.sp) }
        }
    }
}

@Composable
private fun DayRow(days: RepeatDays, onChange: (RepeatDays) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.values().forEach { day ->
            val selected = day in days
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .toggleable(value = selected, role = Role.Checkbox) { onChange(days.toggle(day)) }
                    .semantics { contentDescription = "${day.shortKoreanName()}요일" }
                    .padding(horizontal = 2.dp, vertical = 5.dp).clip(CircleShape)
                    .background(if (selected) EarAlarmColors.Teal else Color.Transparent)
                    .border(1.dp, if (selected) EarAlarmColors.Teal else EarAlarmColors.TextMuted, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(day.shortKoreanName(), color = when {
                    selected -> Color.White
                    day == DayOfWeek.SUNDAY -> Color(0xFFFF8A80)
                    day == DayOfWeek.SATURDAY -> Color(0xFF82B1FF)
                    else -> EarAlarmColors.Text
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun timePickerColors() = TimePickerDefaults.colors(
    clockDialColor = EarAlarmColors.Dial,
    clockDialSelectedContentColor = Color.White,
    clockDialUnselectedContentColor = EarAlarmColors.Text,
    selectorColor = EarAlarmColors.Teal,
    containerColor = EarAlarmColors.Sheet,
    periodSelectorBorderColor = EarAlarmColors.Field,
    periodSelectorSelectedContainerColor = EarAlarmColors.TealDark,
    periodSelectorUnselectedContainerColor = EarAlarmColors.Field,
    periodSelectorSelectedContentColor = Color.White,
    periodSelectorUnselectedContentColor = EarAlarmColors.Text,
    timeSelectorSelectedContainerColor = EarAlarmColors.TealDark,
    timeSelectorUnselectedContainerColor = EarAlarmColors.Field,
    timeSelectorSelectedContentColor = Color.White,
    timeSelectorUnselectedContentColor = EarAlarmColors.Text,
)

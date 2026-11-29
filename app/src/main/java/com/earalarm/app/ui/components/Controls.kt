package com.earalarm.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earalarm.app.data.local.CustomSoundEntity
import com.earalarm.app.data.model.BuiltInSounds
import com.earalarm.app.data.model.SoundRef
import com.earalarm.app.ui.theme.AppIcons
import com.earalarm.app.ui.theme.EarAlarmColors
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun appSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = EarAlarmColors.TealBright,
    checkedTrackColor = EarAlarmColors.Teal,
    checkedBorderColor = EarAlarmColors.Teal,
    uncheckedThumbColor = EarAlarmColors.SwitchOff,
    uncheckedTrackColor = Color(0xFF2E2D33),
    uncheckedBorderColor = EarAlarmColors.SwitchOff,
)

@Composable
fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
        color = EarAlarmColors.TealBright, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

/** 한 줄 설정 항목. 누르면 [onClick] */
@Composable
fun SettingRow(title: String, modifier: Modifier = Modifier, value: String? = null, description: String? = null,
               valueColor: Color = EarAlarmColors.TealBright, leading: ImageVector? = null, onClick: (() -> Unit)? = null,
               trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, Modifier.size(24.dp), tint = EarAlarmColors.TextMuted); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontSize = 17.sp)
            if (value != null) Text(value, color = valueColor, style = MaterialTheme.typography.bodyMedium)
            if (description != null) Text(description, color = EarAlarmColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, description: String? = null, onChange: (Boolean) -> Unit) {
    SettingRow(title, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), description = description) {
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

/**
 * 현재 값을 보여 주고 누르면 라디오 목록 대화상자를 연다.
 * [onPreview]가 있으면 '선택 후 미리 듣기' 방식: 항목을 누르면 고르기만 하고 미리 듣기, 확인을 눌러야 적용된다.
 * [onPreviewEnd]는 대화상자가 닫힐 때 호출된다.
 */
@Composable
fun <T> ChoiceRow(title: String, selected: T, values: List<T>, label: (T) -> String, description: String? = null,
                  leading: ImageVector? = null,
                  onPreview: ((T) -> Unit)? = null, onPreviewEnd: (() -> Unit)? = null, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, value = label(selected), description = description, leading = leading, onClick = { open = true })
    if (open) ChoiceDialog(title, selected, values, label, onDismiss = { open = false },
        onPreview = onPreview, onPreviewEnd = onPreviewEnd) { open = false; onSelect(it) }
}

@Composable
fun <T> ChoiceDialog(title: String, selected: T, values: List<T>, label: (T) -> String, onDismiss: () -> Unit,
                     onPreview: ((T) -> Unit)? = null,
                     onPreviewEnd: (() -> Unit)? = null, onSelect: (T) -> Unit) {
    val previewing = onPreview != null
    var pending by remember { mutableStateOf(selected) }
    val current = if (previewing) pending else selected
    val dismiss: (@Composable () -> Unit)? = if (previewing) {
        { TextButton(onClick = onDismiss) { Text("취소", color = EarAlarmColors.TextMuted) } }
    } else null
    if (onPreviewEnd != null) DisposableEffect(Unit) { onDispose { onPreviewEnd() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EarAlarmColors.Sheet,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                values.forEach { value ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small)
                            .selectable(selected = value == current, role = Role.RadioButton) {
                                if (onPreview != null) { pending = value; onPreview(value) } else onSelect(value)
                            }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == current, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = EarAlarmColors.TealBright))
                        Spacer(Modifier.width(12.dp))
                        Text(label(value), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            if (previewing) TextButton(onClick = { onSelect(pending) }) { Text("확인", color = EarAlarmColors.TealBright) }
            else TextButton(onClick = onDismiss) { Text("닫기", color = EarAlarmColors.TealBright) }
        },
        dismissButton = dismiss,
    )
}

/** [preview]가 있으면 드래그 중 현재 값으로 호출하고(정수 값이 바뀔 때만), 스피커 버튼으로 바로 들어 볼 수 있다. */
@Composable
fun VolumeRow(value: Int, preview: ((Int) -> Unit)? = null, onSet: (Int) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("음량", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontSize = 17.sp)
            Text("${draft.toInt()}%", color = EarAlarmColors.TealBright)
            if (preview != null) IconButton(onClick = { preview(draft.toInt()) }, Modifier.size(48.dp)) {
                Icon(AppIcons.Speaker, "미리 듣기", Modifier.size(22.dp), tint = EarAlarmColors.TealBright)
            }
        }
        Slider(value = draft, onValueChange = {
            val changed = it.toInt() != draft.toInt()
            draft = it
            if (changed) preview?.invoke(it.toInt())
        }, modifier = Modifier.semantics { contentDescription = "알람 음량"; stateDescription = "${draft.toInt()}%" }, valueRange = 0f..100f, onValueChangeFinished = { onSet(draft.toInt()) },
            colors = SliderDefaults.colors(thumbColor = EarAlarmColors.TealBright, activeTrackColor = EarAlarmColors.Teal,
                inactiveTrackColor = EarAlarmColors.Field))
    }
}

@Composable
fun SoundChoiceRow(selected: SoundRef, sounds: List<CustomSoundEntity>, preview: SoundPreview? = null, previewVolume: Int = 70,
                   onSelect: (SoundRef) -> Unit) {
    val context = LocalContext.current
    val choices = listOf<SoundRef>(SoundRef.SystemDefault) + BuiltInSounds.all.map { SoundRef.BuiltIn(it.resName) } + sounds.map { SoundRef.Custom(it.uri) }
    ChoiceRow("알람음", selected, choices, { ref -> when (ref) {
        SoundRef.SystemDefault -> "시스템 기본 알람음"
        is SoundRef.BuiltIn -> BuiltInSounds.all.firstOrNull { it.resName == ref.resName }?.let { context.getString(it.labelRes) } ?: "기본 알람음"
        is SoundRef.Custom -> sounds.firstOrNull { it.uri == ref.uri }?.displayName ?: "내 음악"
    } }, onPreview = preview?.let { p -> { ref: SoundRef -> p.play(ref, previewVolume); Unit } },
        onPreviewEnd = preview?.let { p -> { p.stop() } }, onSelect = onSelect)
}

private val shortClock = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
private val fullClock = DateTimeFormatter.ofPattern("a h:mm:ss", Locale.KOREAN)
private val short24 = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREAN)
private val full24 = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.KOREAN)

fun clockText(time: LocalTime, use24Hour: Boolean, seconds: Boolean = false): String = time.format(
    if (use24Hour) { if (seconds) full24 else short24 } else { if (seconds) fullClock else shortClock }
)

fun formatDuration(duration: Duration): String {
    if (duration.isNegative || duration.isZero) return "잠시"
    val seconds = duration.seconds + if (duration.nano > 0) 1 else 0
    if (seconds < 60) return "${seconds}초"
    val minutes = (seconds + 59) / 60
    val days = minutes / 1440
    val hours = minutes / 60 % 24
    val mins = minutes % 60
    return buildList {
        if (days > 0) add("${days}일")
        if (hours > 0) add("${hours}시간")
        if (mins > 0) add("${mins}분")
    }.joinToString(" ")
}

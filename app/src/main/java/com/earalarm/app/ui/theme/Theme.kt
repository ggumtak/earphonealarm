package com.earalarm.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 기본 시계 앱처럼 짙은 회색 바탕 + 청록 포인트 */
object EarAlarmColors {
    val Background = Color(0xFF111A1B)
    val Sheet = Color(0xFF202E30)
    val Dial = Color(0xFF293B3D)
    val Field = Color(0xFF304345)
    val Teal = Color(0xFF00766D)
    val TealDark = Color(0xFF15554F)
    val TealBright = Color(0xFF69E3CC)
    val Text = Color(0xFFF0F6F4)
    val TextMuted = Color(0xFFB0C1BE)
    val SwitchOff = Color(0xFF92A5A1)
    val ConnectedContainer = Color(0xFF173C38)
    val ConnectedContent = TealBright
    val DisconnectedContainer = Color(0xFF45351F)
    val DisconnectedContent = Color(0xFFFFB86B)
}

private val DarkColors = darkColorScheme(
    primary = EarAlarmColors.TealBright,
    onPrimary = Color(0xFF073B32),
    primaryContainer = EarAlarmColors.TealDark,
    onPrimaryContainer = Color.White,
    secondary = EarAlarmColors.TealBright,
    onSecondary = Color(0xFF00201D),
    secondaryContainer = EarAlarmColors.TealDark,
    onSecondaryContainer = Color.White,
    background = EarAlarmColors.Background,
    onBackground = EarAlarmColors.Text,
    surface = EarAlarmColors.Background,
    onSurface = EarAlarmColors.Text,
    surfaceVariant = EarAlarmColors.Field,
    onSurfaceVariant = Color(0xFFC9C5CC),
    surfaceContainerLowest = Color(0xFF0C1414),
    surfaceContainerLow = Color(0xFF182224),
    surfaceContainer = Color(0xFF1C2829),
    surfaceContainerHigh = EarAlarmColors.Sheet,
    surfaceContainerHighest = EarAlarmColors.Dial,
    inverseSurface = Color(0xFFE6E1E5),
    inverseOnSurface = Color(0xFF313033),
    inversePrimary = EarAlarmColors.TealBright,
    outline = Color(0xFF8B8B8B),
    outlineVariant = Color(0xFF405452),
    error = Color(0xFFFFB4AB),
)

/** 다크 테마 고정 */
@Composable
fun EarAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = Typography(),
        content = content,
    )
}

package com.earalarm.app

import android.Manifest
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.earalarm.app.data.local.AlarmEntity
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * 실제 화면을 JVM에서 그려 PNG로 남기는 스크린샷 테스트.
 *
 * - `./gradlew testDebugUnitTest` : Roborazzi가 꺼진 상태라 캡처는 건너뛰고 화면 동작만 확인한다.
 * - `./gradlew recordRoborazziDebug` : app/screenshots 폴더의 PNG 를 새로 만든다.
 *
 * 화면에 `while (true) { delay(...) }` 루프가 있어 waitForIdle로는 안정 상태가 오지 않는다.
 * 그래서 시계를 직접 돌린다(mainClock.autoAdvance = false).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ko-rKR-w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        // 알림 권한 요청 UI가 화면에 끼어들지 않도록 미리 허용해 둔다.
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        // 화면이 뜨기 전에 알람 2개를 저장소에 직접 넣는다(AlarmManager를 거치지 않는다).
        val repository = (app as EarAlarmApp).container.alarmRepository
        runBlocking {
            repository.save(AlarmEntity(hour = 6, minute = 0, repeatMask = 127, label = "출근"))
            repository.save(AlarmEntity(hour = 11, minute = 10, enabled = false))
        }

        compose.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
        settle()
    }

    @After
    fun tearDown() {
        scenario?.close()
    }

    @Test
    fun timer() {
        compose.onNodeWithText("시작").assertIsDisplayed()
        captureScreenRoboImage("screenshots/01_timer.png")
    }

    private fun openAlarms() {
        compose.onNodeWithText("알람").performClick()
        settle()
        compose.onNodeWithText("다음 알람").assertIsDisplayed()
    }

    @Test
    fun alarms() {
        openAlarms()
        captureScreenRoboImage("screenshots/02_alarms.png")
    }

    @Test
    fun alarmEditor() {
        openAlarms()
        compose.onNodeWithText("알람 추가").performClick()
        settle()
        compose.onNodeWithText("새 알람").assertIsDisplayed()
        compose.onNodeWithText("저장").assertIsDisplayed()
        captureScreenRoboImage("screenshots/03_alarm_editor.png")
    }

    @Test
    fun settings() {
        compose.onNodeWithContentDescription("설정").performClick()
        settle()
        compose.onNodeWithText("앱 업데이트").assertIsDisplayed()
        captureScreenRoboImage("screenshots/04_settings.png")
    }

    @Test
    @Config(qualifiers = "ko-rKR-w640dp-h320dp-land-mdpi")
    fun compactLandscapeKeepsStartReachable() {
        compose.onRoot().performTouchInput { swipeUp() }
        settle()
        compose.onNodeWithText("시작").assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("일시정지").assertIsDisplayed()
    }

    @Test
    fun timerControlsKeepTimeWhileMovingBetweenTabs() {
        compose.onNodeWithText("+5분").performClick()
        settle()
        compose.onNodeWithText("시작").performClick()
        settle()
        compose.onNodeWithText("일시정지", substring = false).performClick()
        settle()
        openAlarms()
        compose.onNodeWithText("타이머").performClick()
        settle()
        compose.onNodeWithText("계속하기").performClick()
        settle()
        compose.onNodeWithText("타이머 취소").performClick()
        settle()
        compose.onNodeWithText("시작").assertIsDisplayed()
        assertFalse(RuntimeEnvironment.getApplication().appContainer.scheduler.timerState().running)
    }

    @Test
    fun quickAlarmReplacesWeeklyRepeatAndKeepsTheExactDelay() {
        openAlarms()
        compose.onNodeWithText("출근 · 매일").performClick()
        settle()
        val before = System.currentTimeMillis()
        compose.onNodeWithText("15분 뒤").assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("저장").performClick()
        settle()
        val repo = RuntimeEnvironment.getApplication().appContainer.alarmRepository
        val saved = runBlocking { repo.enabledAlarms().single { it.label == "출근" } }
        assertEquals(0, saved.repeatMask)
        assertTrue(requireNotNull(saved.onceAtMillis) in (before + 900_000)..(System.currentTimeMillis() + 900_000))
    }

    @Test
    fun failedSaveRetainsPhraseAcrossRecreationAndAllowsRetry() {
        val app = RuntimeEnvironment.getApplication()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        openAlarms()
        compose.onNodeWithText("알람 추가").performClick()
        settle()
        compose.onNodeWithText("문장으로 설정").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextInput("매주 수요일 오후 6시")
        compose.onNodeWithText("저장").performClick()
        settle()
        compose.onNodeWithText("정확한 알람 권한을 먼저 허용해 주세요").assertIsDisplayed()
        scenario!!.recreate()
        settle()
        compose.onNodeWithText("새 알람").assertIsDisplayed()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.onNodeWithText("저장").performClick()
        settle()
        val saved = runBlocking { app.appContainer.alarmRepository.enabledAlarms().single { it.hour == 18 } }
        assertEquals(4, saved.repeatMask)
    }

    /**
     * Room·DataStore는 실제 스레드에서 돌고 Compose 시계는 멈춰 있으므로,
     * 실시간으로 조금씩 기다리면서 시계와 메인 루퍼를 같이 돌린다.
     */
    private fun settle(rounds: Int = 30, frameMs: Long = 100) {
        repeat(rounds) {
            Thread.sleep(40)
            ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(frameMs)
        }
        ShadowLooper.idleMainLooper()
    }

}

package com.salathabit.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.salathabit.core.Prayer
import com.salathabit.core.PrayerId
import com.salathabit.core.Status
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the real app: first launch, setup, one prayer, then a reminder. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 32, 35], qualifiers = "w390dp-h844dp-xhdpi")
class FirstRunTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 12, 29)
    private var now: Instant = at(15)
    private fun at(h: Int, m: Int = 0): Instant = day.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            app.store.now = { now }
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        }
    }).around(compose)

    private fun nextAlarm() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
    private fun notifications() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    private fun setUpApp() {
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.onNodeWithText("Welcome to Hafizu").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("One tap after you pray").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Your streak never resets").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Cairo"))
        compose.onNodeWithText("Cairo").performClick()
        compose.onNodeWithText("Notifications only").performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** Delivers the alarm that is set now, as the phone would. */
    private fun fireAlarm() {
        val alarm = nextAlarm()
        now = Instant.ofEpochMilli(alarm.triggerAtMs)
        ReminderReceiver().onReceive(app, shadowOf(alarm.operation).savedIntent)
    }

    @Test fun fromFirstLaunchToTheNextReminder() {
        setUpApp()
        compose.onNodeWithText("I prayed Asr").performScrollTo().performClick()
        compose.onNodeWithText("1 prayer in your streak").assertIsDisplayed()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.onNodeWithText("Next prayer").assertIsDisplayed()

        // Asr is prayed, so the next alarm is the start of Maghrib.
        fireAlarm()
        val shown = notifications().single()
        assertTrue(shown.extras.getString("android.title")!!.contains("Maghrib"))
        assertTrue("a later alarm follows", nextAlarm().triggerAtMs > now.toEpochMilli())

        // The button on the notification records the prayer.
        ReminderReceiver().onReceive(app, shadowOf(shown.actions.single().actionIntent).savedIntent)
        assertEquals(2, app.store.state.value.log.streak)
        assertEquals(Status.ON_TIME, app.store.state.value.log.entries[PrayerId(day, Prayer.MAGHRIB)]?.status)
        assertTrue(notifications().isEmpty())
    }

    @Test fun anUnansweredPrayerGetsOneNudgeAndIsThenWaiting() {
        setUpApp()
        fireAlarm()
        assertTrue(notifications().single().extras.getString("android.title")!!.contains("Asr"))
        now = app.store.tracker()!!.clock.window(PrayerId(day, Prayer.ASR)).end
        assertEquals(listOf(PrayerId(day, Prayer.ASR)), app.store.tracker()!!.waiting)
    }

    @Test @Config(sdk = [28, 32]) fun remindersUseTheChosenLanguageOnOlderPhones() {
        setUpApp()
        app.store.setLanguage("tr")
        fireAlarm()
        assertTrue(notifications().single().extras.getString("android.title")!!.contains("İkindi"))
    }

    @Test fun theIntroductionCanBeSkippedAndBackReturnsToTheLanguage() {
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Where are you?").assertIsDisplayed()
        repeat(2) { compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
        compose.onNodeWithText("Choose your language").assertIsDisplayed()
    }

    @Test fun restartingThePhoneSetsTheAlarmAgain() {
        setUpApp()
        val before = nextAlarm().triggerAtMs
        app.getSystemService(AlarmManager::class.java).cancel(nextAlarm().operation!!)
        RescheduleReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(before, nextAlarm().triggerAtMs)
    }
}

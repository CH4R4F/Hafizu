package com.hafizu.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import com.hafizu.core.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

/** From the alarm at prayer time to the adhan stopping, with the app closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 32, 35])
class AdhanTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 12, 29)
    private val asr = PrayerId(day, Prayer.ASR)
    private var now: Instant = day.atTime(14, 35).atZone(zone).toInstant()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var service: ServiceController<AdhanService>? = null

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(86_000, 0) }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.store.now = { now }
        app.store.finishSetup()
        app.store.updateSettings { it.copy(place = Place(30.04, 31.24), method = Method.EGYPT, reminders = true) }
        alert(Alert.ADHAN)
    }

    @After fun tearDown() { service?.destroy() }

    private fun alert(a: Alert) = app.store.updateSettings { it.copy(alerts = Prayer.entries.associateWith { a }) }
    private fun shown() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    private fun fireAlarm() {
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        now = Instant.ofEpochMilli(alarm.triggerAtMs)
        ReminderReceiver().onReceive(app, shadowOf(alarm.operation).savedIntent)
    }

    /** Runs whatever the app asked Android to start, and returns the notification it holds. */
    private fun runService(): Notification {
        val intent = shadowOf(app).nextStartedService
        assertEquals(AdhanService::class.java.name, intent.component!!.className)
        service = service?.withIntent(intent) ?: Robolectric.buildService(AdhanService::class.java, intent).create()
        service!!.startCommand(0, 1)
        return shadowOf(service!!.get()).lastForegroundNotification
    }

    @Test fun theAdhanPlaysAndTakesTheScreenAtPrayerTime() {
        fireAlarm()
        val n = runService()
        assertEquals(asr, AdhanService.playing.value!!.id)
        assertEquals(AdhanActivity::class.java.name, shadowOf(n.fullScreenIntent).savedIntent.component!!.className)
        assertEquals(Notification.CATEGORY_ALARM, n.category)
        assertEquals("Stop the adhan", n.actions.single().title)
    }

    @Test fun stoppingFromTheNotificationLeavesIPrayedOneTapAway() {
        fireAlarm()
        val stop = shadowOf(runService().actions.single().actionIntent).savedIntent
        service!!.withIntent(stop).startCommand(0, 2)
        assertNull(AdhanService.playing.value)
        assertTrue(shadowOf(service!!.get()).isStoppedBySelf)
        assertEquals("I prayed Asr", shown().last().actions.single().title)
    }

    @Test fun aVolumeButtonStopsItAndTheScreenCloses() {
        fireAlarm()
        runService()
        val activity = Robolectric.buildActivity(AdhanActivity::class.java).setup()
        assertFalse(activity.get().isFinishing)
        activity.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        service!!.withIntent(shadowOf(app).nextStartedService).startCommand(0, 2)
        assertNull(AdhanService.playing.value)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(activity.get().isFinishing)
        activity.pause().stop().destroy()
    }

    @Test fun onSilentItSendsANotificationInstead() {
        app.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_VIBRATE
        fireAlarm()
        assertNull(shadowOf(app).nextStartedService)
        assertEquals("I prayed Asr", shown().single().actions.single().title)
    }

    @Test fun offMeansNothingAtAll() {
        alert(Alert.OFF)
        fireAlarm()
        fireAlarm()
        assertNull(shadowOf(app).nextStartedService)
        assertTrue(shown().isEmpty())
    }

    @Test fun onlyTheStartOfAPrayerHasTheAdhan() {
        alert(Alert.NOTIFICATION)
        fireAlarm()
        alert(Alert.ADHAN)
        fireAlarm() // Thirty minutes before Asr ends.
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun choicesAreKept() {
        app.store.updateSettings { it.copy(alerts = it.alerts + (Prayer.FAJR to Alert.OFF)) }
        val again = Store(app).state.value.settings
        assertEquals(Alert.OFF, again.alerts[Prayer.FAJR])
        assertEquals(Alert.ADHAN, again.alerts[Prayer.ISHA])
    }

    @Test fun aPrayerRecordedInTheAppEndsTheAdhan() {
        fireAlarm()
        runService()
        Reminders.clear(app)
        assertEquals(AdhanService::class.java.name, shadowOf(app).nextStoppedService.component!!.className)
    }

    @Test fun aPersonCanUseTheirOwnRecordingAndGoBack() {
        val source = java.io.File(app.cacheDir, "My muezzin.mp3").apply { writeText("audio") }
        assertEquals("My muezzin", Recording.FAJR.use(app, android.net.Uri.fromFile(source)))
        source.delete()
        val copy = java.io.File(app.filesDir, "adhan-FAJR")
        assertEquals("audio", copy.readText())
        assertNotNull(Recording.FAJR.open(app))
        Recording.FAJR.useIncluded(app)
        assertFalse(copy.exists())
        assertNotNull(Recording.FAJR.open(app))
        assertNull(Recording.FAJR.use(app, android.net.Uri.fromFile(source))) // The file is gone.
    }

    @Test fun everyRecordingOpensAndFajrKeepsItsOwn() {
        for (v in Voice.entries) assertNotNull(v.name, Recording.open(app, v)?.also { it.release() })
        assertEquals(Voice.ALAFASY_FAJR, Recording.FAJR.voice(app.store.state.value.settings))
        app.store.updateSettings { Recording.FAJR.choose(it.copy(voice = Voice.OZCAN), Voice.ZAHRANI_FAJR) }
        val s = Store(app).state.value.settings
        assertEquals(Voice.OZCAN, Recording.of(Prayer.ISHA).voice(s))
        assertEquals(Voice.ZAHRANI_FAJR, Recording.of(Prayer.FAJR).voice(s))
    }
}

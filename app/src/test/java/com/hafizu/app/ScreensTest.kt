package com.hafizu.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.hafizu.core.*
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 12, 29)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m).atZone(zone).toInstant()
    private val clock = PrayerClock(Place(30.04, 31.24), Method.EGYPT, false, zone)
    private val settings = Settings(Place(30.04, 31.24), "Cairo", Method.EGYPT, reminders = true, onboarded = true)
    private lateinit var store: Store

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        store = Store(ApplicationProvider.getApplicationContext())
    }

    /** Two weeks of prayers with a few made up, up to Dhuhr today. */
    private fun sample(): PrayerLog {
        var log = PrayerLog(at(6, 45, day.minusDays(13)))
        val made = mapOf(4 to Reason.ASLEEP, 5 to Reason.ASLEEP, 1 to Reason.WORK, 0 to Reason.ASLEEP)
        for (n in 13 downTo 0) for (p in Prayer.entries) {
            val id = PrayerId(day.minusDays(n.toLong()), p)
            if (clock.start(id) > at(14) || clock.window(id).end <= log.trackingSince) continue
            val reason = made[n].takeIf { p == Prayer.FAJR }
            log = if (reason != null) log.mark(id, Status.MADE_UP).because(id, reason) else log.mark(id, Status.ON_TIME)
        }
        return log
    }

    private fun show(route: String, log: PrayerLog = sample(), h: Int = 15, m: Int = 0, d: LocalDate = day) =
        compose.setContent { SalatTheme { Screen(route, Nav({ listOf(route) }, {}), store, AppState(settings, log), Tracker(clock, log, at(h, m, d))) } }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png")

    private val behind = PrayerLog(at(5, 30, day.minusDays(14))).mark(PrayerId(day.minusDays(14), Prayer.FAJR), Status.MADE_UP)

    @Test fun language() { show("language"); shot("01-language") }
    @Test fun location() { show("location"); shot("02-location") }
    @Test fun reminders() { show("reminders"); shot("03-reminders") }
    @Test fun today() { show("today"); shot("04-today"); compose.onNodeWithText("I prayed Asr").assertIsDisplayed() }
    @Test fun todayAfterPraying() {
        show("today", sample().mark(PrayerId(day, Prayer.ASR), Status.ON_TIME)); shot("05-today-prayed")
        compose.onAllNodesWithText("I prayed", substring = true).assertCountEquals(0)
    }
    /** The big number is only ever the wait for the next adhan. When the current prayer becomes qada is said in words. */
    @Test fun todayTellsTheNextAdhanFromTheEndOfThisPrayer() {
        val c = RuntimeEnvironment.getApplication()
        show("today", sample().mark(PrayerId(day, Prayer.FAJR), null), 5, 30) // Fajr ends at sunrise, long before the adhan of Dhuhr.
        shot("06-today-fajr")
        val sunrise = clock.window(PrayerId(day, Prayer.FAJR)).end
        val dhuhr = clock.start(PrayerId(day, Prayer.DHUHR))
        compose.onNodeWithContentDescription(c.span(java.time.Duration.between(at(5, 30), dhuhr), R.string.in_h, R.string.in_m)).assertIsDisplayed()
        compose.onNodeWithText("Adhan at ${formatTime(c, dhuhr)}").assertIsDisplayed()
        compose.onNodeWithText("On time until ${formatTime(c, sunrise)}, then qada").assertIsDisplayed()
    }
    @Test fun countdownIsPaddedAndNeverNegative() {
        val c = RuntimeEnvironment.getApplication()
        assertEquals("2:08:09", c.countdown(java.time.Duration.ofSeconds(2 * 3600 + 8 * 60 + 9)))
        assertEquals("0:00:01", c.countdown(java.time.Duration.ofMillis(10)))
        assertEquals("0:00:00", c.countdown(java.time.Duration.ofSeconds(-5)))
    }
    @Test fun settingsIsATab() {
        var went = emptyList<String>()
        compose.setContent { SalatTheme { Screen("today", Nav({ listOf("today") }, { went = it }), store, AppState(settings, sample()), Tracker(clock, sample(), at(15))) } }
        compose.onNodeWithText("Settings").performClick()
        assertEquals(listOf("today", "settings"), went)
    }
    @Test fun prayed() { show("prayed:$day/ASR", sample().mark(PrayerId(day, Prayer.ASR), Status.ON_TIME)); shot("06-prayed") }
    @Test fun times() { show("times"); shot("07-times") }
    @Test fun checkIn() { show("checkin:$day/ASR", h = 17, m = 30); shot("08-checkin") }
    @Test fun missed() { show("missed:$day/ASR", sample().because(PrayerId(day, Prayer.ASR), Reason.FORGOT), 17, 30); shot("09-missed") }
    @Test fun comeBack() { show("comeback:$day/ASR", h = 17, m = 30); shot("10-comeback") }
    @Test fun streak() { show("streak"); shot("11-streak") }
    @Test fun makeUp() { show("makeup", behind); shot("12-makeup") }
    @Test fun allMadeUp() { show("makeup"); shot("13-makeup-clear"); compose.onNodeWithText("Nothing is waiting").assertIsDisplayed() }
    @Test fun waiting() { show("waiting", behind); shot("14-waiting") }
    @Test fun settings() { show("settings"); shot("15-settings") }
    @Test fun qibla() { show("qibla"); shot("16-qibla") }

    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun todayArabic() { show("today"); shot("20-today-ar"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun streakArabic() { show("streak"); shot("21-streak-ar") }
    @Test @Config(qualifiers = "ur-ldrtl-w390dp-h844dp-xhdpi") fun todayUrdu() { show("today"); shot("22-today-ur") }
    @Test @Config(qualifiers = "bn-w390dp-h844dp-xhdpi") fun todayBengali() { show("today"); shot("23-today-bn") }
    @Test @Config(qualifiers = "fr-w390dp-h844dp-xhdpi") fun checkInFrench() { show("checkin:$day/ASR", h = 17, m = 30); shot("24-checkin-fr") }
    @Test @Config(qualifiers = "tr-w390dp-h844dp-xhdpi") fun prayedTurkish() { show("prayed:$day/ASR"); shot("25-prayed-tr") }
    @Test @Config(qualifiers = "in-w390dp-h844dp-xhdpi") fun waitingIndonesian() { show("waiting", behind); shot("26-waiting-in") }
    @Test @Config(qualifiers = "ms-w390dp-h844dp-xhdpi") fun missedMalay() { show("missed:$day/ASR", h = 17, m = 30); shot("27-missed-ms") }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun smallPhoneLargeText() {
        RuntimeEnvironment.setFontScale(1.5f)
        show("checkin:$day/ASR", h = 17, m = 30); shot("30-small-checkin")
        compose.onNodeWithText("Not yet").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun smallPhoneToday() {
        RuntimeEnvironment.setFontScale(1.5f)
        show("today"); shot("31-small-today")
        compose.onNodeWithText("I prayed Asr").performScrollTo().assertIsDisplayed()
    }

    @Test fun answeringMadeUpSavesItAndKeepsTheStreak() {
        val id = PrayerId(day, Prayer.ASR)
        var went = emptyList<String>()
        val before = store.state.value.log.streak
        compose.setContent {
            SalatTheme { Screen("checkin:$id", Nav({ listOf("today", "checkin:$id") }, { went = it }), store, AppState(settings, sample()), Tracker(clock, sample(), at(17, 30))) }
        }
        compose.onNodeWithText("Made up").performClick()
        assertEquals(listOf("today", "prayed:$id"), went)
        assertEquals(before + 1, store.state.value.log.streak)
        assertEquals(Status.MADE_UP, Store(ApplicationProvider.getApplicationContext()).state.value.log.entries[id]?.status)
    }

    @Test fun aDamagedFileIsKeptNotOverwritten() {
        val dir = RuntimeEnvironment.getApplication().filesDir
        dir.resolve("prayers.log").writeText("broken")
        val again = Store(RuntimeEnvironment.getApplication())
        assertTrue(again.state.value.loadFailed)
        assertEquals("broken", dir.listFiles()!!.single { it.name.endsWith(".damaged") }.readText())
    }

    @Test fun everyLanguageHasQuotes() {
        val c = RuntimeEnvironment.getApplication()
        for (q in Quotes.all(c)) for ((tag, _) in LANGUAGES) {
            val text = q.translation(java.util.Locale.forLanguageTag(tag))
            if (tag == "ar") assertNull(text) else assertTrue(!text.isNullOrBlank())
        }
    }

    /** Stops the clock part-way to look at the motion, then checks where it comes to rest. */
    @Test fun prayedMotion() {
        compose.mainClock.autoAdvance = false
        show("prayed:$day/ASR", sample().mark(PrayerId(day, Prayer.ASR), Status.ON_TIME))
        for (n in 1..5) { compose.mainClock.advanceTimeBy(if (n == 1) 100 else 130); shot("40-prayed-$n") }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("67").assertExists()
        compose.onNodeWithText("66").assertDoesNotExist()
    }

    @Test fun pageMotion() {
        var stack by mutableStateOf(listOf("today"))
        compose.setContent { SalatTheme { PageMotion(stack) { Screen(it, Nav({ stack }, { s -> stack = s }), store, AppState(settings, sample()), Tracker(clock, sample(), at(15))) } } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        stack = listOf("today", "settings")
        for (n in 1..3) { compose.mainClock.advanceTimeBy(80); shot("41-page-$n") }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        shot("41-page-4")
        compose.onNodeWithText("I prayed Asr").assertDoesNotExist()
    }

    private fun welcome(name: String, next: String) {
        show("welcome")
        shot("50-welcome-$name-1")
        for (n in 2..3) { compose.onNodeWithText(next).performClick(); compose.waitForIdle(); compose.mainClock.advanceTimeBy(3000); shot("50-welcome-$name-$n") }
    }

    @Test fun welcomeEnglish() = welcome("en", "Next")
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun welcomeArabic() = welcome("ar", "التالي")
    @Test @Config(qualifiers = "ms-w390dp-h844dp-xhdpi") fun welcomeMalay() = welcome("ms", "Seterusnya")
    @Test @Config(qualifiers = "ur-ldrtl-w390dp-h844dp-xhdpi") fun welcomeUrdu() = welcome("ur", "آگے")
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun welcomeSmallPhoneLargeText() { RuntimeEnvironment.setFontScale(1.5f); welcome("small", "Next") }

    /** Nothing on these pages may be left in Latin letters for someone reading Arabic or Bengali. */
    private fun assertNoLatinText(allowed: Set<String> = emptySet()) {
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
        assertTrue(texts.isNotEmpty())
        assertEquals(emptyList<String>(), texts.filter { t -> t !in allowed && t.any { it in 'a'..'z' || it in 'A'..'Z' } })
    }

    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h2400dp-xhdpi") fun locationArabic() { show("location"); shot("60-location-ar"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar") fun jerusalemAndGazaAreInPalestine() {
        val c = RuntimeEnvironment.getApplication()
        for (name in listOf("Jerusalem", "Gaza")) assertEquals("فلسطين", CITIES.single { it.name == name }.country(c))
    }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun settingsArabic() { show("settings"); shot("61-settings-ar"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun timesArabic() { show("times"); shot("62-times-ar"); assertNoLatinText(); compose.onNodeWithText("٢٩", substring = true).assertExists() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun checkInArabic() { show("checkin:$day/ASR", h = 17, m = 30); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun missedArabic() { show("missed:$day/ASR", h = 17, m = 30); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun comeBackArabic() { show("comeback:$day/ASR", h = 17, m = 30); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun makeUpArabic() { show("makeup", behind); shot("63-makeup-ar"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun waitingArabic() { show("waiting", behind); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun qiblaArabic() { show("qibla"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun remindersArabic() { show("reminders"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun prayedArabic() { show("prayed:$day/DHUHR"); assertNoLatinText() }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun methodsArabic() {
        show("settings")
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.method)).performClick()
        assertNoLatinText()
    }
    @Test @Config(qualifiers = "bn-w390dp-h2400dp-xhdpi") fun locationBengali() { show("location"); shot("64-location-bn"); assertNoLatinText() }
    @Test @Config(qualifiers = "tr-w390dp-h2400dp-xhdpi") fun locationTurkish() { show("location"); shot("65-location-tr") }

    private val adhans = settings.copy(alerts = Prayer.entries.associateWith { Alert.ADHAN } + (Prayer.DHUHR to Alert.NOTIFICATION))
    private fun showAdhanSettings() = compose.setContent { SalatTheme { Screen("adhan", Nav({ listOf("adhan") }, {}), store, AppState(adhans, sample()), Tracker(clock, sample(), at(15))) } }
    private fun showAdhan(p: Prayer) {
        store.updateSettings { adhans }
        store.now = { clock.start(PrayerId(day, p)) }
        RuntimeEnvironment.getApplication().store.updateSettings { adhans }
        RuntimeEnvironment.getApplication().store.now = store.now
        compose.setContent { SalatTheme { AdhanScreen(PrayerId(day, p), remember { mutableFloatStateOf(.45f) }) {} } }
    }

    @Test @Config(qualifiers = "w390dp-h1900dp-xhdpi") fun adhanSettings() { showAdhanSettings(); shot("70-adhan-settings") }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h1900dp-xhdpi") fun adhanSettingsArabic() { showAdhanSettings(); shot("71-adhan-settings-ar"); assertNoLatinText(setOf(RuntimeEnvironment.getApplication().getString(R.string.adhan_credits))) }
    @Test fun adhanScreen() { showAdhan(Prayer.MAGHRIB); shot("72-adhan") }
    @Test @Config(qualifiers = "ar-ldrtl-w390dp-h844dp-xhdpi") fun adhanScreenArabic() { showAdhan(Prayer.FAJR); shot("73-adhan-ar"); assertNoLatinText() }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun adhanSmallPhoneLargeText() {
        RuntimeEnvironment.setFontScale(1.5f)
        showAdhan(Prayer.MAGHRIB); shot("74-adhan-small")
        compose.onNodeWithText("Stop the adhan").assertIsDisplayed()
    }
}

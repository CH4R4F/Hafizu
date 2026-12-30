package com.hafizu.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val clock = PrayerClock(Place(30.0444, 31.2357), Method.EGYPT, false, zone)
    private val day = LocalDate.of(2026, 12, 29)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day): Instant = d.atTime(h, m).atZone(zone).toInstant()
    private fun id(p: Prayer, d: LocalDate = day) = PrayerId(d, p)
    private fun tracker(now: Instant, log: PrayerLog) = Tracker(clock, log, now)

    @Test fun `prayers come in order and match Cairo's winter times`() {
        val starts = Prayer.entries.map { clock.start(id(it)).atZone(zone).toLocalTime() }
        assertEquals(starts.sorted(), starts)
        assertEquals(listOf(5, 11, 14, 17, 18), starts.map { it.hour })
    }

    @Test fun `fajr ends at sunrise so the morning has no current prayer`() {
        assertEquals(id(Prayer.FAJR), clock.current(at(6)))
        assertNull(clock.current(at(9)))
        assertEquals(id(Prayer.DHUHR), clock.next(at(9)))
    }

    @Test fun `isha after midnight belongs to the evening before`() {
        val now = at(1, 0, day.plusDays(1))
        assertEquals(id(Prayer.ISHA), clock.current(now))
        assertEquals(day, tracker(now, PrayerLog(at(20))).shownDay)
    }

    @Test fun `hanafi asr is later`() {
        val hanafi = PrayerClock(clock.place, Method.EGYPT, true, zone)
        assertTrue(hanafi.start(id(Prayer.ASR)) > clock.start(id(Prayer.ASR)))
    }

    @Test fun `far north still gets ordered times all year`() {
        val tromso = PrayerClock(Place(69.65, 18.96), Method.MWL, false, ZoneId.of("Europe/Oslo"))
        for (n in 0L..365L) {
            val d = day.plusDays(n)
            for (p in Prayer.entries) tromso.window(id(p, d)).let { assertTrue(it.end > it.start, "$d $p") }
        }
    }

    @Test fun `the first tracked prayer is the one in progress`() {
        val log = PrayerLog(at(15, 30))
        assertEquals(id(Prayer.ASR), tracker(at(15, 30), log).open)
        assertTrue(tracker(at(15, 30), log).waiting.isEmpty())
        assertEquals(Cell.UNTRACKED, tracker(at(15, 30), log).cell(id(Prayer.DHUHR)))
        assertEquals(listOf(id(Prayer.ASR)), tracker(at(17, 30), log).waiting)
    }

    @Test fun `missing prayers never lowers the streak`() {
        val log = PrayerLog(at(5, 30)).mark(id(Prayer.FAJR), Status.ON_TIME).mark(id(Prayer.DHUHR), Status.ON_TIME)
        val later = tracker(at(12, 0, day.plusDays(14)), log)
        assertEquals(2, later.log.streak)
        // 3 left today, 13 full days, and Fajr of the last day.
        assertEquals(3 + 13 * 5 + 1, later.waiting.size)
        assertEquals(id(Prayer.ASR), later.waiting.first())
    }

    @Test fun `making a prayer up adds to the streak and clears it from waiting`() {
        val log = PrayerLog(at(15)).because(id(Prayer.ASR), Reason.FORGOT).mark(id(Prayer.ASR), Status.MADE_UP)
        val t = tracker(at(18), log)
        assertEquals(1, log.streak)
        assertTrue(t.waiting.isEmpty())
        assertEquals(Cell.MADE_UP, t.cell(id(Prayer.ASR)))
        assertEquals(listOf(Reason.FORGOT to 1), t.weekReasons())
    }

    @Test fun `a mistaken tap can be undone`() {
        val start = PrayerLog(at(15))
        assertEquals(start, start.mark(id(Prayer.ASR), Status.ON_TIME).mark(id(Prayer.ASR), null))
    }

    @Test fun `paused prayers are never waiting`() {
        val paused = PrayerLog(at(5, 30)).mark(id(Prayer.FAJR), Status.ON_TIME).pause(at(10))
        assertTrue(paused.isPaused)
        assertTrue(tracker(at(12, 0, day.plusDays(5)), paused).waiting.isEmpty())
        assertNull(tracker(at(10, 5), paused).nextAlarm())
        val back = paused.resume(at(10, 0, day.plusDays(5)))
        assertFalse(back.isPaused)
        assertEquals(listOf(id(Prayer.DHUHR, day.plusDays(5))), tracker(at(15, 0, day.plusDays(5)), back).waiting)
    }

    @Test fun `log survives saving and refuses damaged text`() {
        val log = PrayerLog(at(5, 30)).mark(id(Prayer.FAJR), Status.ON_TIME)
            .because(id(Prayer.DHUHR), Reason.WORK).pause(at(13)).resume(at(14)).pause(at(20))
        assertEquals(log, PrayerLog.decode(log.encode()))
        assertFailsWith<IllegalArgumentException> { PrayerLog.decode("") }
        assertFailsWith<Exception> { PrayerLog.decode(log.encode().replace("FAJR", "FA")) }
    }

    @Test fun `reminders come at the start, then once before the end if still open`() {
        val log = PrayerLog(at(5, 30))
        val asrEnd = clock.window(id(Prayer.ASR)).end
        assertEquals(Alarm(AlarmKind.NUDGE, id(Prayer.ASR), asrEnd - Duration.ofMinutes(30)), tracker(at(15), log).nextAlarm())
        assertEquals(AlarmKind.SNOOZE, tracker(at(15), log).nextAlarm(at(15, 15))?.kind)
        val prayed = log.mark(id(Prayer.ASR), Status.ON_TIME)
        assertEquals(Alarm(AlarmKind.START, id(Prayer.MAGHRIB), asrEnd), tracker(at(15), prayed).nextAlarm(at(15, 15)))
    }

    @Test fun `goals stay close`() {
        assertEquals(listOf(5, 10, 10, 70, 200, 250), listOf(0, 5, 9, 64, 199, 200).map(Tracker::goalAfter))
    }

    @Test fun `qibla from Cairo points south-east`() {
        assertEquals(136.1, clock.qiblaBearing(), 0.5)
    }

    @Test fun `the wait for the next adhan runs from the last adhan, not from the end of a prayer`() {
        val day = java.time.LocalDate.of(2026, 12, 20)
        val fajr = PrayerId(day, Prayer.FAJR)
        assertEquals(PrayerId(day.minusDays(1), Prayer.ISHA), clock.before(fajr))
        assertEquals(fajr, clock.before(PrayerId(day, Prayer.DHUHR)))
        fun wait(at: java.time.Instant) = Tracker(clock, PrayerLog(at), at).waitForNext
        val start = clock.start(fajr)
        val dhuhr = clock.start(PrayerId(day, Prayer.DHUHR))
        assertEquals(1f, wait(start), .001f)
        assertEquals(.5f, wait(start.plus(java.time.Duration.between(start, dhuhr).dividedBy(2))), .001f) // After sunrise.
        assertEquals(1f, wait(dhuhr), .001f)
    }

    @Test fun restoringACopyNeverLosesAPrayer() {
        val day = java.time.LocalDate.of(2026, 12, 20)
        val t = java.time.Instant.parse("2026-12-20T00:00:00Z")
        fun id(p: Prayer) = PrayerId(day, p)
        val copy = PrayerLog(t).mark(id(Prayer.FAJR), Status.ON_TIME).mark(id(Prayer.ASR), Status.MADE_UP).pause(t.plusSeconds(100))
        val here = PrayerLog(t.plusSeconds(500)).mark(id(Prayer.ASR), Status.ON_TIME).mark(id(Prayer.ISHA), Status.ON_TIME)
            .because(id(Prayer.FAJR), Reason.entries.first()).pause(t.plusSeconds(600)).resume(t.plusSeconds(700))
        val both = here.plus(PrayerLog.decode(copy.encode()))
        assertEquals(3, both.streak)
        assertEquals(Status.ON_TIME, both.entries[id(Prayer.ASR)]!!.status)
        assertEquals(t, both.trackingSince)
        assertEquals(false, both.isPaused)
        assertEquals(both, both.plus(copy))
        assertEquals(both, PrayerLog.decode(both.encode()))
    }
}

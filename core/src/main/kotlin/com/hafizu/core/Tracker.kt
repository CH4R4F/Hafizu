package com.hafizu.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class Cell { ON_TIME, MADE_UP, WAITING, NOW, UPCOMING, UNTRACKED }

enum class AlarmKind { START, NUDGE, SNOOZE }

data class Alarm(val kind: AlarmKind, val id: PrayerId, val at: Instant)

/** Answers every question the screens ask, for one moment in time. */
class Tracker(val clock: PrayerClock, val log: PrayerLog, val now: Instant) {
    val today: LocalDate = clock.today(now)
    val current: PrayerId? = clock.current(now)
    val next: PrayerId = clock.next(now)

    /** How much of the wait between the last adhan and the next one is left, from 1 to 0. */
    val waitForNext: Float
        get() {
            val end = clock.start(next)
            return Duration.between(now, end).toMillis().toFloat() / Duration.between(clock.start(clock.before(next)), end).toMillis()
        }

    /** The current prayer, if it still has to be prayed. */
    val open: PrayerId? = current?.takeIf { isTracked(it) && log.entries[it]?.status == null }

    /** Prayers whose time has passed without being prayed, oldest first. */
    val waiting: List<PrayerId> by lazy {
        buildList {
            var date = clock.today(log.trackingSince).minusDays(1)
            while (date <= today) {
                for (p in Prayer.entries) {
                    val id = PrayerId(date, p)
                    if (cell(id) == Cell.WAITING) add(id)
                }
                date = date.plusDays(1)
            }
        }
    }

    private fun isTracked(id: PrayerId): Boolean {
        val w = clock.window(id)
        return w.end > log.trackingSince && log.pauses.none { w.start in it }
    }

    fun cell(id: PrayerId): Cell {
        when (log.entries[id]?.status) {
            Status.ON_TIME -> return Cell.ON_TIME
            Status.MADE_UP -> return Cell.MADE_UP
            null -> Unit
        }
        if (!isTracked(id)) return Cell.UNTRACKED
        val w = clock.window(id)
        return when {
            now < w.start -> Cell.UPCOMING
            now < w.end -> Cell.NOW
            else -> Cell.WAITING
        }
    }

    /** The day shown on the home screen. After midnight, Isha still belongs to the evening before. */
    val shownDay: LocalDate = if (current?.prayer == Prayer.ISHA) current.date else today

    val week: List<LocalDate> = (6L downTo 0L).map { shownDay.minusDays(it) }

    fun weekReasons(): List<Pair<Reason, Int>> = log.entries
        .filterKeys { it.date in week }.values
        .mapNotNull { it.reason }
        .groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    fun goal(): Int = goalAfter(log.streak)

    /** The next reminder worth waking the phone for. */
    fun nextAlarm(snoozeAt: Instant? = null): Alarm? {
        if (log.isPaused) return null
        val start = Alarm(AlarmKind.START, next, clock.start(next))
        val nudge = (open ?: next).let { Alarm(AlarmKind.NUDGE, it, clock.window(it).end - NUDGE_BEFORE_END) }
        val snooze = open?.let { id ->
            snoozeAt?.takeIf { it < clock.window(id).end }?.let { Alarm(AlarmKind.SNOOZE, id, it) }
        }
        return listOfNotNull(start, nudge, snooze).filter { it.at > now }.minByOrNull { it.at }
    }

    companion object {
        val NUDGE_BEFORE_END: Duration = Duration.ofMinutes(30)

        fun goalAfter(n: Int): Int = when {
            n < 5 -> 5
            n < 200 -> (n / 10 + 1) * 10
            else -> (n / 50 + 1) * 50
        }
    }
}

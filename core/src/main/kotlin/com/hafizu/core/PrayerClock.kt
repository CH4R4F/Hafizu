package com.hafizu.core

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.Qibla
import com.batoulapps.adhan.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

enum class Prayer { FAJR, DHUHR, ASR, MAGHRIB, ISHA }

data class PrayerId(val date: LocalDate, val prayer: Prayer) {
    override fun toString() = "$date/$prayer"

    companion object {
        fun parse(text: String): PrayerId {
            val (date, prayer) = text.split("/")
            return PrayerId(LocalDate.parse(date), Prayer.valueOf(prayer))
        }
    }
}

enum class Method(internal val adhan: CalculationMethod) {
    MWL(CalculationMethod.MUSLIM_WORLD_LEAGUE),
    EGYPT(CalculationMethod.EGYPTIAN),
    KARACHI(CalculationMethod.KARACHI),
    MAKKAH(CalculationMethod.UMM_AL_QURA),
    ISNA(CalculationMethod.NORTH_AMERICA),
    DUBAI(CalculationMethod.DUBAI),
    KUWAIT(CalculationMethod.KUWAIT),
    QATAR(CalculationMethod.QATAR),
    SINGAPORE(CalculationMethod.SINGAPORE),
    MOONSIGHTING(CalculationMethod.MOON_SIGHTING_COMMITTEE);

    companion object {
        /** A sensible first guess from the phone's time zone. The user can change it in settings. */
        fun forZone(zone: String): Method = when {
            zone == "Africa/Cairo" -> EGYPT
            zone in setOf("Asia/Karachi", "Asia/Dhaka", "Asia/Kolkata", "Asia/Calcutta", "Asia/Kabul") -> KARACHI
            zone in setOf("Asia/Riyadh", "Asia/Aden") -> MAKKAH
            zone in setOf("Asia/Dubai", "Asia/Muscat") -> DUBAI
            zone == "Asia/Kuwait" -> KUWAIT
            zone in setOf("Asia/Qatar", "Asia/Bahrain") -> QATAR
            zone in setOf(
                "Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Kuching", "Asia/Brunei",
                "Asia/Jakarta", "Asia/Pontianak", "Asia/Makassar", "Asia/Jayapura",
            ) -> SINGAPORE
            zone.startsWith("America/") -> ISNA
            else -> MWL
        }
    }
}

data class Place(val latitude: Double, val longitude: Double)

data class Window(val start: Instant, val end: Instant) {
    operator fun contains(t: Instant) = t >= start && t < end
}

/** Works out when each prayer begins and ends for one place. */
class PrayerClock(
    val place: Place,
    val method: Method,
    val hanafiAsr: Boolean,
    val zone: ZoneId,
) {
    private class Day(val times: List<Instant>, val sunrise: Instant)

    private val days = HashMap<LocalDate, Day>()

    private fun day(date: LocalDate): Day = synchronized(days) {
        days.getOrPut(date) {
            compute(date, place.latitude)
                // Near the poles the sun may not rise or set. Use the times of a lower latitude on the same meridian.
                ?: compute(date, place.latitude.coerceIn(-POLAR_FALLBACK, POLAR_FALLBACK))
                ?: error("No prayer times for $place on $date")
        }
    }

    private fun compute(date: LocalDate, latitude: Double): Day? {
        val params = method.adhan.parameters
        params.madhab = if (hanafiAsr) Madhab.HANAFI else Madhab.SHAFI
        // Summer nights are short far from the equator. This keeps Isha from running into Fajr.
        if (abs(latitude) > 48) params.highLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        val t = PrayerTimes(
            Coordinates(latitude, place.longitude),
            DateComponents(date.year, date.monthValue, date.dayOfMonth),
            params,
        )
        val all = listOf(t.fajr, t.dhuhr, t.asr, t.maghrib, t.isha)
        if (all.any { it == null } || t.sunrise == null) return null
        val instants = all.map { it.toInstant() }
        if (instants.zipWithNext().any { (a, b) -> a >= b }) return null
        return Day(instants, t.sunrise.toInstant())
    }

    fun start(id: PrayerId): Instant = day(id.date).times[id.prayer.ordinal]

    /** Fajr ends at sunrise, Isha at the next Fajr, and the others when the next prayer begins. */
    fun window(id: PrayerId): Window = Window(
        start(id),
        when (id.prayer) {
            Prayer.FAJR -> day(id.date).sunrise
            Prayer.ISHA -> day(id.date.plusDays(1)).times[0]
            else -> day(id.date).times[id.prayer.ordinal + 1]
        },
    )

    /** The prayer whose time it is, or null between sunrise and Dhuhr. */
    fun current(now: Instant): PrayerId? = around(now).firstOrNull { now in window(it) }

    fun next(now: Instant): PrayerId = around(now).first { start(it) > now }

    /** The prayer that comes just before this one. */
    fun before(id: PrayerId): PrayerId =
        if (id.prayer == Prayer.FAJR) PrayerId(id.date.minusDays(1), Prayer.ISHA) else id.copy(prayer = Prayer.entries[id.prayer.ordinal - 1])

    fun today(now: Instant): LocalDate = now.atZone(zone).toLocalDate()

    private fun around(now: Instant): Sequence<PrayerId> = sequence {
        val today = today(now)
        for (offset in -1L..2L) for (p in Prayer.entries) yield(PrayerId(today.plusDays(offset), p))
    }

    fun qiblaBearing(): Double = Qibla(Coordinates(place.latitude, place.longitude)).direction

    private companion object { const val POLAR_FALLBACK = 60.0 }
}

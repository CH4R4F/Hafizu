package com.salathabit.core

import java.time.Instant

enum class Status { ON_TIME, MADE_UP }

enum class Reason { ASLEEP, WORK, NO_PLACE, FORGOT, NOT_FELT }

data class Entry(val status: Status? = null, val reason: Reason? = null)

/** A time the user asked us not to track. [end] is null while it is still going on. */
data class Pause(val start: Instant, val end: Instant?) {
    operator fun contains(t: Instant) = t >= start && (end == null || t < end)
}

/** Everything the user has told us. Immutable, so a screen never sees half a change. */
data class PrayerLog(
    val trackingSince: Instant,
    val entries: Map<PrayerId, Entry> = emptyMap(),
    val pauses: List<Pause> = emptyList(),
) {
    val isPaused get() = pauses.lastOrNull()?.end == null && pauses.isNotEmpty()

    /** The streak only ever counts prayers that were prayed, so missing one can never lower it. */
    val streak get() = entries.values.count { it.status != null }

    val madeUp get() = entries.values.count { it.status == Status.MADE_UP }

    fun mark(id: PrayerId, status: Status?): PrayerLog =
        put(id, (entries[id] ?: Entry()).copy(status = status))

    fun because(id: PrayerId, reason: Reason?): PrayerLog =
        put(id, (entries[id] ?: Entry()).copy(reason = reason))

    private fun put(id: PrayerId, entry: Entry) =
        copy(entries = if (entry == Entry()) entries - id else entries + (id to entry))

    fun pause(now: Instant) = if (isPaused) this else copy(pauses = pauses + Pause(now, null))

    fun resume(now: Instant) =
        if (isPaused) copy(pauses = pauses.dropLast(1) + pauses.last().copy(end = now)) else this

    fun encode(): String = buildString {
        appendLine(HEADER)
        appendLine("since|${trackingSince.toEpochMilli()}")
        pauses.forEach { appendLine("pause|${it.start.toEpochMilli()}|${it.end?.toEpochMilli() ?: "-"}") }
        entries.forEach { (id, e) -> appendLine("prayer|$id|${e.status ?: "-"}|${e.reason ?: "-"}") }
    }

    companion object {
        private const val HEADER = "salat-log 1"

        /** Throws on anything unexpected, so a damaged file is noticed instead of read as an empty one. */
        fun decode(text: String): PrayerLog {
            val lines = text.lines().filter { it.isNotBlank() }
            require(lines.firstOrNull() == HEADER) { "Not a prayer log" }
            var since: Instant? = null
            val entries = LinkedHashMap<PrayerId, Entry>()
            val pauses = mutableListOf<Pause>()
            for (line in lines.drop(1)) {
                val f = line.split("|")
                when (f[0]) {
                    "since" -> since = Instant.ofEpochMilli(f[1].toLong())
                    "pause" -> pauses += Pause(
                        Instant.ofEpochMilli(f[1].toLong()),
                        f[2].takeIf { it != "-" }?.let { Instant.ofEpochMilli(it.toLong()) },
                    )
                    "prayer" -> entries[PrayerId.parse(f[1])] = Entry(
                        f[2].takeIf { it != "-" }?.let(Status::valueOf),
                        f[3].takeIf { it != "-" }?.let(Reason::valueOf),
                    )
                    else -> error("Unknown line: $line")
                }
            }
            return PrayerLog(requireNotNull(since) { "Missing start" }, entries, pauses)
        }
    }
}

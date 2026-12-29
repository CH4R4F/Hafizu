package com.salathabit.app

import android.content.Context
import android.icu.text.SimpleDateFormat
import android.text.BidiFormatter
import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.salathabit.core.Prayer
import com.salathabit.core.Reason
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import org.json.JSONArray

@get:StringRes
val Prayer.title get() = when (this) {
    Prayer.FAJR -> R.string.fajr
    Prayer.DHUHR -> R.string.dhuhr
    Prayer.ASR -> R.string.asr
    Prayer.MAGHRIB -> R.string.maghrib
    Prayer.ISHA -> R.string.isha
}

val Prayer.arabic get() = when (this) {
    Prayer.FAJR -> "الفجر"
    Prayer.DHUHR -> "الظهر"
    Prayer.ASR -> "العصر"
    Prayer.MAGHRIB -> "المغرب"
    Prayer.ISHA -> "العشاء"
}

@get:StringRes
val Reason.title get() = when (this) {
    Reason.ASLEEP -> R.string.r_asleep
    Reason.WORK -> R.string.r_work
    Reason.NO_PLACE -> R.string.r_no_place
    Reason.FORGOT -> R.string.r_forgot
    Reason.NOT_FELT -> R.string.r_not_felt
}

val Context.locale: Locale get() = resources.configuration.locales[0]

fun Context.num(n: Int): String = NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = false }.format(n)

/** "6:27 PM", kept in that order inside right-to-left text. */
fun formatTime(context: Context, at: Instant): String =
    BidiFormatter.getInstance(context.locale).unicodeWrap(DateFormat.getTimeFormat(context).format(Date.from(at)))

fun Context.day(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale))

/** Two-letter day names where a language has them. java.time has no such form, so this uses Android's own. */
fun Context.shortDay(date: LocalDate): String =
    SimpleDateFormat("EEEEEE", locale).format(Date.from(date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()))

/** "2 h 8 min left", rounded up so it never says 0 while there is time. */
fun Context.span(d: Duration, @StringRes hours: Int, @StringRes minutes: Int): String {
    val total = ((d.seconds + 59) / 60).toInt().coerceAtLeast(0)
    return if (total >= 60) getString(hours, num(total / 60), num(total % 60)) else getString(minutes, num(total))
}

class Quote(val kind: String, val ref: String, val arabic: String, private val translations: Map<String, String>) {
    fun source(c: Context): String {
        val digits = ref.map { if (it.isDigit()) c.num(it.digitToInt()) else it.toString() }.joinToString("")
        return c.getString(if (kind == "quran") R.string.quran_ref else R.string.bukhari_ref, digits)
    }

    /** Null in Arabic, which needs no translation. English stands in where we have no checked translation. */
    fun translation(locale: Locale): String? = when (val lang = locale.language) {
        "ar" -> null
        "in" -> translations["id"]
        else -> translations[lang] ?: translations["en"]
    }
}

object Quotes {
    private var cache: List<Quote>? = null

    fun all(c: Context): List<Quote> = cache ?: run {
        val json = JSONArray(c.resources.openRawResource(R.raw.quotes).bufferedReader().use { it.readText() })
        List(json.length()) { i ->
            val o = json.getJSONObject(i)
            val tr = o.getJSONObject("tr")
            Quote(o.getString("kind"), o.getString("ref"), o.getString("ar"), tr.keys().asSequence().associateWith(tr::getString))
        }.also { cache = it }
    }

    fun byRef(c: Context, ref: String): Quote = all(c).first { it.ref == ref }

    fun ofDay(c: Context, date: LocalDate): Quote = all(c).let { it[(date.toEpochDay() % it.size).toInt()] }
}

class City(val name: String, val latitude: Double, val longitude: Double)

val CITIES = listOf(
    City("Abu Dhabi", 24.45, 54.38), City("Algiers", 36.75, 3.06), City("Amman", 31.95, 35.93), City("Amsterdam", 52.37, 4.90),
    City("Ankara", 39.93, 32.86), City("Baghdad", 33.31, 44.37), City("Beirut", 33.89, 35.50), City("Berlin", 52.52, 13.40),
    City("Birmingham", 52.48, -1.90), City("Brussels", 50.85, 4.35), City("Cairo", 30.04, 31.24), City("Casablanca", 33.57, -7.59),
    City("Chicago", 41.88, -87.63), City("Dakar", 14.72, -17.47), City("Damascus", 33.51, 36.28), City("Dearborn", 42.32, -83.18),
    City("Delhi", 28.61, 77.21), City("Dhaka", 23.81, 90.41), City("Doha", 25.29, 51.53), City("Dubai", 25.20, 55.27),
    City("Gaza", 31.50, 34.47), City("Houston", 29.76, -95.37), City("Hyderabad", 17.39, 78.49), City("Istanbul", 41.01, 28.98),
    City("Jakarta", -6.21, 106.85), City("Jeddah", 21.49, 39.19), City("Jerusalem", 31.77, 35.21), City("Kabul", 34.56, 69.21),
    City("Karachi", 24.86, 67.01), City("Khartoum", 15.50, 32.56), City("Kuala Lumpur", 3.14, 101.69), City("Kuwait City", 29.38, 47.98),
    City("Lagos", 6.52, 3.38), City("Lahore", 31.55, 74.34), City("London", 51.51, -0.13), City("Madinah", 24.47, 39.61),
    City("Makkah", 21.42, 39.83), City("Manama", 26.23, 50.59), City("Mogadishu", 2.05, 45.32), City("Mumbai", 19.08, 72.88),
    City("Muscat", 23.59, 58.41), City("Nairobi", -1.29, 36.82), City("New York", 40.71, -74.01), City("Oslo", 59.91, 10.75),
    City("Paris", 48.86, 2.35), City("Rabat", 34.02, -6.84), City("Riyadh", 24.71, 46.68), City("Sanaa", 15.37, 44.19),
    City("Sarajevo", 43.86, 18.41), City("Singapore", 1.35, 103.82), City("Stockholm", 59.33, 18.07), City("Surabaya", -7.26, 112.75),
    City("Sydney", -33.87, 151.21), City("Tashkent", 41.30, 69.24), City("Tehran", 35.69, 51.39), City("Toronto", 43.65, -79.38),
    City("Tripoli", 32.89, 13.19), City("Tunis", 36.81, 10.18),
)

val LANGUAGES = listOf(
    "en" to "English", "ar" to "العربية", "ur" to "اردو", "tr" to "Türkçe",
    "fr" to "Français", "id" to "Bahasa Indonesia", "ms" to "Bahasa Melayu", "bn" to "বাংলা",
)

/** The language on screen now. Android still calls Indonesian "in" on some versions. */
val Context.languageTag: String
    get() = locale.language.let { if (it == "in") "id" else it }.takeIf { l -> LANGUAGES.any { it.first == l } } ?: "en"

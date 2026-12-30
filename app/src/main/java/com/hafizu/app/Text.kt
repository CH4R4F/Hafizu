package com.hafizu.app

import android.content.Context
import android.icu.text.SimpleDateFormat
import android.text.BidiFormatter
import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.hafizu.core.Method
import com.hafizu.core.Prayer
import com.hafizu.core.Reason
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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

fun Context.day(date: LocalDate): String = date(date, DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"))

/** Two-letter day names where a language has them. */
fun Context.shortDay(date: LocalDate): String = date(date, "EEEEEE")

/** Android's own formatter, because java.time lacks two-letter days and the digits of the language. */
private fun Context.date(date: LocalDate, pattern: String): String =
    SimpleDateFormat(pattern, locale).format(Date.from(date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()))

/** "2:08:09", rounded up to the second, in the digits of the language. */
fun Context.countdown(d: Duration): String {
    val s = ((d.toMillis() + 999) / 1000).toInt().coerceAtLeast(0)
    fun two(n: Int) = num(n / 10) + num(n % 10)
    return "${num(s / 3600)}:${two(s / 60 % 60)}:${two(s % 60)}"
}

/** "In 2 h 8 min", rounded up so it never says 0 while there is time. */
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

/** [name] is how a choice is saved, so it never changes. [title] is what people read. */
class City(val name: String, @get:StringRes val title: Int, private val country: String, val latitude: Double, val longitude: Double) {
    /** The country in the reader's language. Android has its own name for each, but calls Palestine "Palestinian Territories". */
    fun country(c: Context): String = if (country == "PS") c.getString(R.string.palestine) else Locale("", country).getDisplayCountry(c.locale)
}

@get:StringRes
val Method.title get() = when (this) {
    Method.MWL -> R.string.m_mwl
    Method.EGYPT -> R.string.m_egypt
    Method.KARACHI -> R.string.m_karachi
    Method.MAKKAH -> R.string.m_makkah
    Method.ISNA -> R.string.m_isna
    Method.DUBAI -> R.string.m_dubai
    Method.KUWAIT -> R.string.m_kuwait
    Method.QATAR -> R.string.m_qatar
    Method.SINGAPORE -> R.string.m_singapore
    Method.MOONSIGHTING -> R.string.m_moonsighting
}

val CITIES = listOf(
    City("Abu Dhabi", R.string.city_abu_dhabi, "AE", 24.45, 54.38),
    City("Algiers", R.string.city_algiers, "DZ", 36.75, 3.06),
    City("Amman", R.string.city_amman, "JO", 31.95, 35.93),
    City("Amsterdam", R.string.city_amsterdam, "NL", 52.37, 4.90),
    City("Ankara", R.string.city_ankara, "TR", 39.93, 32.86),
    City("Baghdad", R.string.city_baghdad, "IQ", 33.31, 44.37),
    City("Beirut", R.string.city_beirut, "LB", 33.89, 35.50),
    City("Berlin", R.string.city_berlin, "DE", 52.52, 13.40),
    City("Birmingham", R.string.city_birmingham, "GB", 52.48, -1.90),
    City("Brussels", R.string.city_brussels, "BE", 50.85, 4.35),
    City("Cairo", R.string.city_cairo, "EG", 30.04, 31.24),
    City("Casablanca", R.string.city_casablanca, "MA", 33.57, -7.59),
    City("Chicago", R.string.city_chicago, "US", 41.88, -87.63),
    City("Dakar", R.string.city_dakar, "SN", 14.72, -17.47),
    City("Damascus", R.string.city_damascus, "SY", 33.51, 36.28),
    City("Dearborn", R.string.city_dearborn, "US", 42.32, -83.18),
    City("Delhi", R.string.city_delhi, "IN", 28.61, 77.21),
    City("Dhaka", R.string.city_dhaka, "BD", 23.81, 90.41),
    City("Doha", R.string.city_doha, "QA", 25.29, 51.53),
    City("Dubai", R.string.city_dubai, "AE", 25.20, 55.27),
    City("Gaza", R.string.city_gaza, "PS", 31.50, 34.47),
    City("Houston", R.string.city_houston, "US", 29.76, -95.37),
    City("Hyderabad", R.string.city_hyderabad, "IN", 17.39, 78.49),
    City("Istanbul", R.string.city_istanbul, "TR", 41.01, 28.98),
    City("Jakarta", R.string.city_jakarta, "ID", -6.21, 106.85),
    City("Jeddah", R.string.city_jeddah, "SA", 21.49, 39.19),
    City("Jerusalem", R.string.city_jerusalem, "PS", 31.77, 35.21),
    City("Kabul", R.string.city_kabul, "AF", 34.56, 69.21),
    City("Karachi", R.string.city_karachi, "PK", 24.86, 67.01),
    City("Khartoum", R.string.city_khartoum, "SD", 15.50, 32.56),
    City("Kuala Lumpur", R.string.city_kuala_lumpur, "MY", 3.14, 101.69),
    City("Kuwait City", R.string.city_kuwait_city, "KW", 29.38, 47.98),
    City("Lagos", R.string.city_lagos, "NG", 6.52, 3.38),
    City("Lahore", R.string.city_lahore, "PK", 31.55, 74.34),
    City("London", R.string.city_london, "GB", 51.51, -0.13),
    City("Madinah", R.string.city_madinah, "SA", 24.47, 39.61),
    City("Makkah", R.string.city_makkah, "SA", 21.42, 39.83),
    City("Manama", R.string.city_manama, "BH", 26.23, 50.59),
    City("Mogadishu", R.string.city_mogadishu, "SO", 2.05, 45.32),
    City("Mumbai", R.string.city_mumbai, "IN", 19.08, 72.88),
    City("Muscat", R.string.city_muscat, "OM", 23.59, 58.41),
    City("Nairobi", R.string.city_nairobi, "KE", -1.29, 36.82),
    City("New York", R.string.city_new_york, "US", 40.71, -74.01),
    City("Oslo", R.string.city_oslo, "NO", 59.91, 10.75),
    City("Paris", R.string.city_paris, "FR", 48.86, 2.35),
    City("Rabat", R.string.city_rabat, "MA", 34.02, -6.84),
    City("Riyadh", R.string.city_riyadh, "SA", 24.71, 46.68),
    City("Sanaa", R.string.city_sanaa, "YE", 15.37, 44.19),
    City("Sarajevo", R.string.city_sarajevo, "BA", 43.86, 18.41),
    City("Singapore", R.string.city_singapore, "SG", 1.35, 103.82),
    City("Stockholm", R.string.city_stockholm, "SE", 59.33, 18.07),
    City("Surabaya", R.string.city_surabaya, "ID", -7.26, 112.75),
    City("Sydney", R.string.city_sydney, "AU", -33.87, 151.21),
    City("Tashkent", R.string.city_tashkent, "UZ", 41.30, 69.24),
    City("Tehran", R.string.city_tehran, "IR", 35.69, 51.39),
    City("Toronto", R.string.city_toronto, "CA", 43.65, -79.38),
    City("Tripoli", R.string.city_tripoli, "LY", 32.89, 13.19),
    City("Tunis", R.string.city_tunis, "TN", 36.81, 10.18),
)

val LANGUAGES = listOf(
    "en" to "English", "ar" to "العربية", "ur" to "اردو", "tr" to "Türkçe",
    "fr" to "Français", "id" to "Bahasa Indonesia", "ms" to "Bahasa Melayu", "bn" to "বাংলা",
)

/** The language on screen now. Android still calls Indonesian "in" on some versions. */
val Context.languageTag: String
    get() = locale.language.let { if (it == "in") "id" else it }.takeIf { l -> LANGUAGES.any { it.first == l } } ?: "en"

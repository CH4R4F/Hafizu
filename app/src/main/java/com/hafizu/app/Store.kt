package com.hafizu.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.AtomicFile
import android.util.Log
import androidx.core.content.edit
import com.hafizu.core.Method
import com.hafizu.core.Place
import com.hafizu.core.Prayer
import com.hafizu.core.PrayerClock
import com.hafizu.core.PrayerId
import com.hafizu.core.PrayerLog
import com.hafizu.core.Reason
import com.hafizu.core.Status
import com.hafizu.core.Tracker
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val place: Place? = null,
    val city: String? = null,
    val method: Method = Method.MWL,
    val hanafiAsr: Boolean = false,
    val reminders: Boolean = false,
    val onboarded: Boolean = false,
    val snoozeAt: Instant? = null,
    val alerts: Map<Prayer, Alert> = Prayer.entries.associateWith { Alert.NOTIFICATION },
    val voice: Voice = Voice.ALAFASY_1,
    val fajrVoice: Voice = Voice.ALAFASY_FAJR,
    /** Names of the audio files chosen by the person, in place of the ones that come with the app. */
    val ownAdhans: Map<Recording, String> = emptyMap(),
)

data class AppState(val settings: Settings, val log: PrayerLog, val loadFailed: Boolean = false)

class SalatApp : Application() {
    val store by lazy { Store(this) }
}

val Context.store get() = (applicationContext as SalatApp).store

/** Holds the user's prayers and settings, and saves every change at once. */
class Store(private val context: Context) {
    /** The time. Tests replace it. */
    var now: () -> Instant = Instant::now

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.filesDir, "prayers.log"))
    private val flow = MutableStateFlow(load())
    val state: StateFlow<AppState> = flow
    private var clock: PrayerClock? = null

    private fun load(): AppState {
        val settings = Settings(
            place = prefs.getString("place", null)?.split(",")?.let { Place(it[0].toDouble(), it[1].toDouble()) },
            city = prefs.getString("city", null),
            method = prefs.getString("method", null)?.let { name -> Method.entries.find { it.name == name } }
                ?: Method.forZone(ZoneId.systemDefault().id),
            hanafiAsr = prefs.getBoolean("hanafi", false),
            reminders = prefs.getBoolean("reminders", false),
            onboarded = prefs.getBoolean("onboarded", false),
            snoozeAt = prefs.getLong("snooze", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli),
            alerts = Prayer.entries.associateWith { p -> Alert.entries.find { it.name == prefs.getString("alert_${p.name}", null) } ?: Alert.NOTIFICATION },
            voice = Voice.entries.find { it.name == prefs.getString("voice", null) } ?: Voice.ALAFASY_1,
            fajrVoice = Voice.entries.find { it.name == prefs.getString("fajr_voice", null) } ?: Voice.ALAFASY_FAJR,
            ownAdhans = Recording.entries.mapNotNull { r -> prefs.getString("own_${r.name}", null)?.let { r to it } }.toMap(),
        )
        val fresh = PrayerLog(now())
        if (!file.baseFile.exists()) return AppState(settings, fresh)
        return try {
            AppState(settings, PrayerLog.decode(file.readFully().decodeToString()))
        } catch (e: Exception) {
            Log.e("Hafizu", "Could not read the prayer log", e)
            // Never overwrite what we could not read.
            file.baseFile.copyTo(File(context.filesDir, "prayers-${System.currentTimeMillis()}.damaged"))
            AppState(settings, fresh, loadFailed = true)
        }
    }

    fun tracker(state: AppState = flow.value, at: Instant = now()): Tracker? {
        val s = state.settings
        val place = s.place ?: return null
        val zone = ZoneId.systemDefault()
        val c = clock?.takeIf { it.place == place && it.method == s.method && it.hanafiAsr == s.hanafiAsr && it.zone == zone }
            ?: PrayerClock(place, s.method, s.hanafiAsr, zone).also { clock = it }
        return Tracker(c, state.log, at)
    }

    @Synchronized
    private fun updateLog(change: (PrayerLog) -> PrayerLog) {
        val log = change(flow.value.log)
        val out = file.startWrite()
        try {
            out.write(log.encode().encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        flow.value = flow.value.copy(log = log, loadFailed = false)
        Reminders.schedule(context)
    }

    fun mark(id: PrayerId, status: Status?) = updateLog { it.mark(id, status) }
    fun because(id: PrayerId, reason: Reason?) = updateLog { it.because(id, reason) }
    fun copyOfPrayers(): String = flow.value.log.encode()

    /** Throws if the text is not a copy made by Hafizu. */
    fun restorePrayers(text: String) {
        val copy = PrayerLog.decode(text)
        updateLog { it.plus(copy) }
    }

    fun setPaused(paused: Boolean) = updateLog { if (paused) it.pause(now()) else it.resume(now()) }

    @Synchronized
    fun updateSettings(change: (Settings) -> Settings) {
        val s = change(flow.value.settings)
        prefs.edit {
            putString("place", s.place?.let { "${it.latitude},${it.longitude}" })
            putString("city", s.city)
            putString("method", s.method.name)
            putBoolean("hanafi", s.hanafiAsr)
            putBoolean("reminders", s.reminders)
            putBoolean("onboarded", s.onboarded)
            for ((p, a) in s.alerts) putString("alert_${p.name}", a.name)
            putString("voice", s.voice.name)
            putString("fajr_voice", s.fajrVoice.name)
            for (r in Recording.entries) putString("own_${r.name}", s.ownAdhans[r])
            putLong("snooze", s.snoozeAt?.toEpochMilli() ?: 0)
        }
        flow.value = flow.value.copy(settings = s)
        Reminders.schedule(context)
    }

    /** Android 12 and older only know the chosen language while a screen is open, so reminders need their own copy. */
    fun setLanguage(tag: String) = prefs.edit { putString("language", tag) }
    val language: String? get() = prefs.getString("language", null)

    /** Counting starts when setup is finished, not when the app was first opened. */
    fun finishSetup() {
        if (flow.value.log.entries.isEmpty()) updateLog { PrayerLog(now()) }
        updateSettings { it.copy(onboarded = true) }
    }
}

fun Context.inChosenLanguage(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = store.language ?: return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
}

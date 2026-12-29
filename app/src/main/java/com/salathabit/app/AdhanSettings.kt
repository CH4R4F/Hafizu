package com.salathabit.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.salathabit.core.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Alert.title get() = when (this) {
    Alert.ADHAN -> R.string.al_adhan
    Alert.NOTIFICATION -> R.string.al_notification
    Alert.OFF -> R.string.al_off
}

private fun canFillLockScreen(c: Context) =
    Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

@Composable
fun AdhanSettingsScreen(state: AppState, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    val s = state.settings
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> store.updateSettings { it.copy(reminders = ok) } }
    Band(stringResource(R.string.adhan_settings), stringResource(R.string.adhan_choose), nav::back)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp).navigationBarsPadding()) {
        Toggle(stringResource(R.string.reminders), stringResource(R.string.reminders_body), s.reminders) { on ->
            if (on && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(c)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else store.updateSettings { it.copy(reminders = on) }
        }
        if (!s.reminders) return@Column
        if (!Reminders.canNotify(c)) QuietButton(stringResource(R.string.notif_blocked)) {
            c.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, c.packageName))
        }
        val same = s.alerts.values.distinct().singleOrNull()
        Setting(stringResource(R.string.all_prayers), stringResource(same?.title ?: R.string.mixed)) { picking = "all" }
        for (p in Prayer.entries) Setting(stringResource(p.title), stringResource(s.alerts.getValue(p).title)) { picking = p.name }
        if (Alert.ADHAN !in s.alerts.values) return@Column
        Recordings(s, store)
        if (!canFillLockScreen(c)) QuietButton(stringResource(R.string.screen_blocked)) {
            if (Build.VERSION.SDK_INT >= 34) c.startActivity(Intent(ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${c.packageName}")))
        }
        MainButton(stringResource(R.string.test_adhan), Modifier.padding(top = 18.dp)) {
            val quiet = AdhanService.phoneIsQuiet(c)
            if (!quiet) AdhanService.tryOut(c)
            Toast.makeText(c, if (quiet) R.string.adhan_quiet else R.string.test_adhan_body, Toast.LENGTH_LONG).show()
        }
        T(stringResource(R.string.test_adhan_body), Modifier.fillMaxWidth().padding(top = 8.dp), 14, color = Muted, align = TextAlign.Center)
        T(stringResource(R.string.adhan_quiet), Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), 14, color = Muted, align = TextAlign.Center)
        T(stringResource(R.string.adhan_credits), Modifier.fillMaxWidth().padding(bottom = 12.dp), 12, color = Muted, align = TextAlign.Center)
    }
    val which = picking
    if (which != null) {
        val names = Alert.entries.associateWith { stringResource(it.title) }
        val prayer = Prayer.entries.find { it.name == which }
        val now = if (prayer != null) s.alerts.getValue(prayer) else s.alerts.values.distinct().singleOrNull()
        Picker(stringResource(prayer?.title ?: R.string.all_prayers), Alert.entries, now, { names.getValue(it) }, { picking = null }) { a ->
            store.updateSettings { it.copy(alerts = if (prayer != null) it.alerts + (prayer to a) else Prayer.entries.associateWith { a }) }
        }
    }
}

/** Each recording can be heard before it is chosen, and the last choice is an audio file from the phone. */
@Composable
private fun Recordings(s: Settings, store: Store) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<Pair<Any, MediaPlayer>?>(null) }
    var changing by rememberSaveable { mutableStateOf(Recording.EVERY_DAY) }
    fun quiet() { player?.second?.release(); player = null }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { quiet() }
    DisposableEffect(Unit) { onDispose { quiet() } }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch {
            val r = changing
            val name = withContext(Dispatchers.IO) { r.use(c.applicationContext, file) }
            if (name != null) store.updateSettings { it.copy(ownAdhans = it.ownAdhans + (r to name)) }
            else Toast.makeText(c, R.string.not_audio, Toast.LENGTH_LONG).show()
        }
    }
    @Composable fun Entry(key: Any, name: String, chosen: Boolean, sub: String? = null, open: (() -> MediaPlayer?)?, pick: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
        Choice(name, chosen, Modifier.weight(1f), sub) { quiet(); pick() }
        val on = player?.first == key
        if (open != null) QuietButton(stringResource(if (on) R.string.stop else R.string.listen), Modifier.padding(start = 8.dp)) {
            quiet()
            if (!on) open()?.let { p -> p.setOnCompletionListener { quiet() }; p.start(); player = key to p }
        }
    }
    for (r in Recording.entries) {
        val own = s.ownAdhans[r]
        Title(stringResource(if (r == Recording.FAJR) R.string.fajr_adhan else R.string.adhan_voice), Modifier.padding(top = 22.dp, bottom = 4.dp), 18)
        for (v in r.voices) Entry(v, stringResource(v.title), own == null && r.voice(s) == v, open = { Recording.open(c, v) }) {
            r.useIncluded(c)
            store.updateSettings { it.copy(voice = if (r == Recording.FAJR) it.voice else v, ownAdhans = it.ownAdhans - r) }
        }
        Entry(r, stringResource(R.string.choose_file), own != null, own, if (own != null) ({ r.open(c) }) else null) {
            changing = r
            choose.launch(arrayOf("audio/*", "application/ogg"))
        }
    }
}

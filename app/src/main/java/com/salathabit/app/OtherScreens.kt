package com.salathabit.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.LocaleListCompat
import com.salathabit.core.*
import java.text.Collator
import java.time.Duration
import kotlin.math.abs
import kotlinx.coroutines.delay

@Composable
fun LanguageScreen(fromSettings: Boolean, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    val current = c.languageTag
    Band(stringResource(R.string.choose_language), stringResource(R.string.change_any_time), if (fromSettings) nav::back else null)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
        for ((tag, name) in LANGUAGES) Choice(name, tag == current) {
            store.setLanguage(tag)
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
        T(stringResource(R.string.arabic_note), Modifier.padding(bottom = 14.dp), 14, color = Muted)
        MainButton(stringResource(if (fromSettings) R.string.done else R.string.continue_)) { if (fromSettings) nav.back() else nav.go("welcome") }
    }
}

@Composable
fun LocationScreen(state: AppState, store: Store, nav: Nav) = Column(Modifier.fillMaxSize().background(Color.White)) {
    val c = LocalContext.current
    // In the alphabetical order of the language on screen.
    val cities = remember(c.locale) { CITIES.sortedWith(compareBy(Collator.getInstance(c.locale)) { c.getString(it.title) }) }
    var finding by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val cancel = remember { CancellationSignal() }
    DisposableEffect(Unit) { onDispose { cancel.cancel() } }
    fun choose(place: Place, city: String?) {
        store.updateSettings { it.copy(place = place, city = city) }
        if (state.settings.onboarded) nav.back() else nav.go("reminders")
    }
    fun find() {
        finding = true
        locate(c, cancel) { found ->
            finding = false
            failed = found == null
            // Two decimals is about a kilometre: enough for prayer times, and no more than we need to keep.
            if (found != null) choose(Place(Math.round(found.latitude * 100) / 100.0, Math.round(found.longitude * 100) / 100.0), null)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) find() else failed = true }
    LaunchedEffect(finding) {
        if (finding) { delay(20_000); finding = false; failed = true; }
    }
    Band(stringResource(R.string.where_are_you), stringResource(R.string.location_body), nav::back)
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 32.dp)) {
        item {
            MainButton(stringResource(if (finding) R.string.finding else R.string.use_location), enabled = !finding) {
                if (ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) find()
                else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (failed) T(stringResource(R.string.location_fail), Modifier.padding(top = 12.dp), 15, FontWeight.Medium)
            Title(stringResource(R.string.or_city), Modifier.padding(top = 22.dp, bottom = 4.dp), 18)
        }
        items(cities, { it.name }) { city ->
            Choice(stringResource(city.title), state.settings.city == city.name, sub = city.country(c.locale)) { choose(Place(city.latitude, city.longitude), city.name) }
        }
    }
}

@SuppressLint("MissingPermission") // Only called once the permission has been granted.
private fun locate(c: Context, cancel: CancellationSignal, done: (Location?) -> Unit) {
    val manager = c.getSystemService(LocationManager::class.java)
    val providers = manager.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER && (it != LocationManager.GPS_PROVIDER || Build.VERSION.SDK_INT >= 31) }
    val recent = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    if (recent != null && System.currentTimeMillis() - recent.time < 6 * 3_600_000) return done(recent)
    val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
        ?: return done(recent)
    LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(c)) { done(it ?: recent) }
}

@Composable
fun RemindersScreen(store: Store, nav: Nav) = Page(Green) {
    fun finish(on: Boolean) {
        store.updateSettings { it.copy(reminders = on) }
        store.finishSetup()
        nav.home()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish(it) }
    Column(
        Modifier.weight(1f).fillMaxWidth().lattice().statusBarsPadding().heightIn(min = 420.dp).arch(310.dp, 24.dp, 180.dp)
            .padding(start = 60.dp, end = 60.dp, top = 110.dp, bottom = 60.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Star(Mark.WHITE, 56.dp)
        Title(stringResource(R.string.reminders), Modifier.padding(top = 18.dp), 28, Color.White, TextAlign.Center)
        T(stringResource(R.string.reminders_body), Modifier.padding(top = 10.dp), 16, color = OnGreenSoft, align = TextAlign.Center)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White)
            .navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 12.dp),
    ) {
        MainButton(stringResource(R.string.turn_on_reminders)) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else finish(true)
        }
        QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth()) { finish(false) }
    }
}

@Composable
fun TimesScreen(t: Tracker, nav: Nav) = TabPage("times", nav) {
    val c = LocalContext.current
    Band(stringResource(R.string.prayer_times), c.day(t.shownDay)) {
        Button(
            { nav.go("qibla") }, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, Brass),
            colors = ButtonDefaults.buttonColors(Green, Color.White), contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(painterResource(R.drawable.ic_qibla), null, Modifier.size(20.dp))
            T(stringResource(R.string.qibla), Modifier.padding(start = 8.dp), 15, FontWeight.Medium)
        }
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        for (p in Prayer.entries) {
            val id = PrayerId(t.shownDay, p)
            val cell = t.cell(id)
            val w = t.clock.window(id)
            val now = t.current == id
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (now) Green else Color.Transparent)
                    .heightIn(min = 104.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Star(if (now && cell == Cell.NOW) Mark.OPEN else cell.mark(), 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    T(stringResource(p.title), size = 21, weight = FontWeight.SemiBold, color = if (now) Color.White else Ink)
                    val sub = when {
                        now -> stringResource(R.string.now_until, formatTime(c, w.end))
                        t.now < w.start -> c.span(Duration.between(t.now, w.start), R.string.in_h, R.string.in_m)
                        else -> stringResource(cell.label())
                    }
                    T(sub, size = 14, color = if (now) OnGreenSoft else Muted)
                }
                Column(horizontalAlignment = Alignment.End) {
                    T(formatTime(c, w.start), size = 20, weight = FontWeight.SemiBold, color = if (now) Color.White else Ink)
                    if (c.locale.language != "ar") Arabic(p.arabic, 18, color = if (now) Brass else Muted)
                }
            }
            if (!now && p != Prayer.ISHA && t.current != PrayerId(t.shownDay, Prayer.entries[p.ordinal + 1])) HorizontalDivider(color = Line)
        }
    }
}

@Composable
fun StreakScreen(t: Tracker, nav: Nav) = TabPage("streak", nav) {
    val c = LocalContext.current
    val streak = t.log.streak
    Band(pluralStringResource(R.plurals.streak, streak, c.num(streak)), stringResource(R.string.streak_sub))
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row {
            Spacer(Modifier.width(74.dp))
            for (d in t.week) T(c.shortDay(d), Modifier.weight(1f), 12, if (d == t.shownDay) FontWeight.SemiBold else FontWeight.Normal, Muted, TextAlign.Center)
        }
        for (p in Prayer.entries) Row(verticalAlignment = Alignment.CenterVertically) {
            T(stringResource(p.title), Modifier.width(74.dp), 14)
            for (d in t.week) {
                val id = PrayerId(d, p)
                val cell = t.cell(id)
                val tap = cell in setOf(Cell.ON_TIME, Cell.MADE_UP, Cell.WAITING)
                Box(Modifier.weight(1f).height(44.dp).clip(CardShape).clickable(tap) { nav.go("checkin:$id") }, Alignment.Center) {
                    Star(cell.mark(), 32.dp, tick = false, label = "${stringResource(p.title)}, ${c.day(d)}, ${stringResource(cell.label())}")
                }
            }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
            for (cell in listOf(Cell.ON_TIME, Cell.MADE_UP, Cell.WAITING, Cell.UPCOMING)) Row(verticalAlignment = Alignment.CenterVertically) {
                Star(cell.mark(), 18.dp, tick = false)
                T(stringResource(cell.label()), Modifier.padding(start = 6.dp), 13, color = Muted)
            }
        }
        val goal = t.goal()
        Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(CardShape).background(Sage).padding(16.dp)) {
            Title(stringResource(R.string.more_to_goal, c.num(goal - streak), c.num(goal)), size = 18)
            Bar(streak.toFloat() / goal, Brass, Color.White, 10, Modifier.padding(top = 10.dp))
        }
        if (t.waiting.isNotEmpty()) QuietButton(stringResource(R.string.next_make_up_is, stringResource(t.waiting.first().prayer.title)), Modifier.fillMaxWidth().padding(top = 6.dp)) { nav.go("makeup") }
        val reasons = t.weekReasons()
        if (reasons.isNotEmpty()) {
            Title(stringResource(R.string.what_got), Modifier.padding(top = 14.dp, bottom = 4.dp), 16)
            for ((r, n) in reasons) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(stringResource(r.title), Modifier.width(130.dp), 14)
                Bar(n.toFloat() / reasons.first().second, Green, Color.Transparent, 8, Modifier.weight(1f))
                T(c.num(n), Modifier.width(28.dp), 14, FontWeight.SemiBold, align = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Bar(part: Float, color: Color, track: Color, height: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val filled by grow(part.coerceIn(0f, 1f))
    Box(modifier.fillMaxWidth().height(height.dp).clip(shape).background(track)) {
        Box(Modifier.fillMaxWidth(filled).fillMaxHeight().clip(shape).background(color))
    }
}

@Composable
fun SettingsScreen(state: AppState, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    val s = state.settings
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> store.updateSettings { it.copy(reminders = ok) } }
    Band(stringResource(R.string.settings), onBack = nav::back)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp).navigationBarsPadding()) {
        Setting(stringResource(R.string.language), LANGUAGES.first { it.first == c.languageTag }.second) { nav.go("language") }
        Setting(stringResource(R.string.location), stringResource(CITIES.find { it.name == s.city }?.title ?: R.string.my_location)) { nav.go("location") }
        Setting(stringResource(R.string.method), stringResource(s.method.title)) { picking = "method" }
        Setting(stringResource(R.string.asr_time), stringResource(if (s.hanafiAsr) R.string.asr_hanafi else R.string.asr_standard)) { picking = "asr" }
        Toggle(stringResource(R.string.reminders), stringResource(R.string.reminders_body), s.reminders) { on ->
            if (on && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(c)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else store.updateSettings { it.copy(reminders = on) }
        }
        if (!Reminders.canNotify(c)) QuietButton(stringResource(R.string.notif_blocked)) {
            c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName))
        }
        Toggle(stringResource(R.string.pause), stringResource(R.string.pause_body), state.log.isPaused) { store.setPaused(it) }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { nav.go("welcome") }.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            T(stringResource(R.string.how_it_works), size = 17, weight = FontWeight.SemiBold)
        }
    }
    when (picking) {
        "method" -> Picker(stringResource(R.string.method), Method.entries, s.method, { c.getString(it.title) }, { picking = null }) { m -> store.updateSettings { it.copy(method = m) } }
        "asr" -> {
            val names = mapOf(false to stringResource(R.string.asr_standard), true to stringResource(R.string.asr_hanafi))
            Picker(stringResource(R.string.asr_time), listOf(false, true), s.hanafiAsr, { names.getValue(it) }, { picking = null }) { h -> store.updateSettings { it.copy(hanafiAsr = h) } }
        }
    }
}

@Composable
private fun Setting(title: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp)) {
        T(title, size = 17, weight = FontWeight.SemiBold)
        T(value, size = 15, color = Muted)
    }
    HorizontalDivider(color = Line)
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            T(title, size = 17, weight = FontWeight.SemiBold)
            T(sub, size = 14, color = Muted)
        }
        Switch(on, null)
    }
    HorizontalDivider(color = Line)
}

@Composable
private fun <V> Picker(title: String, options: List<V>, chosen: V, label: (V) -> String, close: () -> Unit, pick: (V) -> Unit) = AlertDialog(
    close, confirmButton = { QuietButton(stringResource(R.string.close), onClick = close) }, title = { Title(title, size = 20) }, containerColor = Color.White,
    text = { LazyColumn { items(options) { o -> Choice(label(o), o == chosen) { pick(o); close() } } } },
)

@Composable
fun QiblaScreen(t: Tracker, nav: Nav) = Page(Green) {
    val c = LocalContext.current
    val bearing = t.clock.qiblaBearing().toFloat()
    val sensor = remember { c.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val heading = if (sensor != null) rememberHeading(sensor, t.clock.place) else null
    val turn = bearing - (heading?.value ?: 0f)
    val off = abs((turn % 360 + 540) % 360 - 180)
    val facing = heading?.value != null && off < 5
    Column(Modifier.fillMaxSize().lattice().systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back)) { nav.back() }
            Title(stringResource(R.string.qibla), size = 28, color = Color.White)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(300.dp).rotate(turn), Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(DeepGreen)
                drawCircle(Brass, style = Stroke((if (facing) 5 else 2).dp.toPx()))
                drawLine(Brass.copy(alpha = .6f), center, Offset(center.x, 78.dp.toPx()), 2.dp.toPx())
                drawCircle(Brass, 5.dp.toPx())
            }
            Star(if (facing) Mark.MADE_UP else Mark.WHITE, 56.dp, Modifier.padding(top = 18.dp).size(56.dp), tick = facing)
        }
        T(stringResource(R.string.qibla_degrees, c.num(Math.round(bearing))), Modifier.padding(top = 28.dp), 26, FontWeight.SemiBold, Color.White, TextAlign.Center)
        val help = when {
            sensor == null -> R.string.qibla_none
            facing -> R.string.qibla_facing
            else -> R.string.qibla_turn
        }
        T(stringResource(help), Modifier.padding(top = 6.dp), 17, color = Color.White, align = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        if (sensor != null) T(stringResource(R.string.qibla_metal), Modifier.padding(bottom = 24.dp), 14, color = OnGreenSoft, align = TextAlign.Center)
    }
}

/** Which way the top of the screen points, in degrees from true north. Null until the first reading. */
@Composable
private fun rememberHeading(sensor: Sensor, place: Place): State<Float?> {
    val c = LocalContext.current
    val heading = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(sensor, place) {
        val manager = c.getSystemService(SensorManager::class.java)
        val declination = GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        val raw = FloatArray(9)
        val turned = FloatArray(9)
        val angles = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(raw, e.values)
                @Suppress("DEPRECATION")
                val rotation = (c.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
                val (x, y) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(raw, x, y, turned)
                SensorManager.getOrientation(turned, angles)
                val now = Math.toDegrees(angles[0].toDouble()).toFloat() + declination
                val before = heading.value
                // Ease towards the new reading the short way round, so the star does not jitter.
                heading.value = if (before == null) now else before + ((now - before) % 360 + 540).rem(360f).minus(180) * .2f
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    return heading
}

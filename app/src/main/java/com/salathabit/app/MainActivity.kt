package com.salathabit.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.salathabit.core.PrayerId
import com.salathabit.core.Status
import com.salathabit.core.Tracker
import java.time.Instant
import kotlinx.coroutines.delay

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { SalatTheme { App() } }
    }
}

/** Where the user is, as a stack of short names such as "today" or "checkin:2026-12-29/ASR". */
class Nav(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    fun go(to: String) = set(get() + to)
    fun replace(to: String) = set(get().dropLast(1) + to)
    fun tab(to: String) = set(if (to == "today") listOf(to) else listOf("today", to))
    fun home() = set(listOf("today"))
    fun back() = set(get().dropLast(1).ifEmpty { listOf("today") })
}

@Composable
fun App() {
    val context = LocalContext.current
    val store = context.store
    val state by store.state.collectAsState()
    val now by rememberNow(store.now)
    var stack by rememberSaveable { mutableStateOf(listOf(if (state.settings.onboarded) "today" else "language")) }
    val nav = remember { Nav({ stack }, { stack = it }) }
    val tracker = remember(state, now) { store.tracker(state, now) }
    LaunchedEffect(Unit) { Reminders.schedule(context) }
    BackHandler(stack.size > 1) { nav.back() }
    PageMotion(stack) { Screen(it, nav, store, state, tracker) }
}

@Composable
fun Screen(route: String, nav: Nav, store: Store, state: AppState, tracker: Tracker?) {
    val name = route.substringBefore(":")
    when {
        name == "language" -> LanguageScreen(state.settings.onboarded, store, nav)
        name == "welcome" -> WelcomeScreen(state.settings.onboarded, nav)
        name == "location" || tracker == null -> LocationScreen(state, store, nav)
        name == "reminders" -> RemindersScreen(store, nav)
        name == "today" -> TodayScreen(state, tracker, store, nav)
        name == "times" -> TimesScreen(tracker, nav)
        name == "streak" -> StreakScreen(tracker, nav)
        name == "adhan" -> AdhanSettingsScreen(state, store, nav)
        name == "settings" -> SettingsScreen(state, store, nav)
        name == "qibla" -> QiblaScreen(tracker, nav)
        name == "makeup" -> MakeUpScreen(tracker, store, nav)
        name == "waiting" -> WaitingScreen(tracker, store, nav)
        else -> {
            val id = PrayerId.parse(route.substringAfter(":"))
            when (name) {
                "prayed" -> PrayedScreen(id, tracker, nav)
                "checkin" -> CheckInScreen(id, tracker, store, nav)
                "missed" -> MissedScreen(id, tracker, store, nav)
                "comeback" -> ComeBackScreen(id, tracker, store, nav)
                else -> error("Unknown screen $route")
            }
        }
    }
}

/** The time, refreshed at each minute while the app is on screen and at once when it comes back. */
@Composable
private fun rememberNow(clock: () -> Instant): State<Instant> {
    val now = remember { mutableStateOf(clock()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now.value = clock()
                delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            }
        }
    }
    return now
}

fun prayed(id: PrayerId, status: Status, store: Store, nav: Nav, context: android.content.Context) {
    store.mark(id, status)
    Reminders.clear(context)
    nav.replace("prayed:$id")
}

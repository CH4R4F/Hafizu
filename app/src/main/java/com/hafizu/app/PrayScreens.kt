package com.hafizu.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hafizu.core.*
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

@Composable
fun Tabs(on: String, nav: Nav) = NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
    val colors = NavigationBarItemDefaults.colors(Ink, Ink, Sage, Muted, Muted)
    for ((route, label, icon) in listOf(
        Triple("today", R.string.tab_today, R.drawable.ic_today),
        Triple("times", R.string.tab_times, R.drawable.ic_times),
        Triple("streak", R.string.tab_streak, R.drawable.ic_streak),
        Triple("settings", R.string.settings, R.drawable.ic_settings),
    )) NavigationBarItem(
        on == route, { if (on != route) nav.tab(route) }, { Icon(painterResource(icon), null, Modifier.size(24.dp)) },
        colors = colors,
        label = {
            // Four names share the width of the screen, so they grow less than other text.
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.15f))) {
                T(stringResource(label), size = 13, weight = if (on == route) FontWeight.SemiBold else FontWeight.Normal)
            }
        },
    )
}

@Composable
fun TabPage(on: String, nav: Nav, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(Color.White)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
    HorizontalDivider(color = Line)
    Tabs(on, nav)
}

/** A page that fills the screen when it fits and scrolls when it does not, such as with large text. */
@Composable
fun Page(color: Color = Color.White, content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().background(color)) {
    Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).height(IntrinsicSize.Max), content = content)
}

@Composable
private fun streakText(n: Int) = pluralStringResource(R.plurals.streak, n, LocalContext.current.num(n))

@Composable
fun TodayScreen(state: AppState, t: Tracker, store: Store, nav: Nav) = TabPage("today", nav) {
    val c = LocalContext.current
    // The arch only ever counts to the next adhan. How long the current prayer has left is said beside its button.
    val adhan = t.clock.start(t.next)
    Box(Modifier.fillMaxWidth().background(Green).lattice().arch(262.dp, 48.dp, 150.dp, grow(t.waitForNext))) {
        Column(Modifier.fillMaxWidth().heightIn(min = 350.dp).padding(start = 64.dp, end = 64.dp, top = 96.dp, bottom = 24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            T(stringResource(R.string.next_prayer), size = 15, color = OnGreenSoft)
            PrayerName(t.next.prayer)
            Countdown(t.now, adhan)
            T(stringResource(R.string.adhan_at, formatTime(c, adhan)), size = 15, color = OnGreenSoft, align = TextAlign.Center)
        }
    }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp)) {
        if (state.loadFailed) T(stringResource(R.string.load_failed), Modifier.padding(bottom = 12.dp), 15, FontWeight.Medium)
        val streak = t.log.streak
        val name = stringResource((t.open ?: t.next).prayer.title)
        Title(if (streak == 0) stringResource(R.string.streak_start, name) else streakText(streak), size = 22)
        val open = t.open
        when {
            t.log.isPaused -> {
                T(stringResource(R.string.paused_title), Modifier.padding(top = 2.dp, bottom = 12.dp), 15, color = Muted)
                MainButton(stringResource(R.string.resume)) { store.setPaused(false) }
            }
            open != null -> {
                if (streak > 0) T(stringResource(R.string.pray_to_reach, name, c.num(streak + 1)), Modifier.padding(top = 2.dp), 15, color = Muted)
                val end = t.clock.window(open).end
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(CardShape).background(Sage).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Star(Mark.OPEN, 32.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        T(stringResource(R.string.time_for, name), size = 16, weight = FontWeight.SemiBold)
                        T(stringResource(R.string.then_qada, formatTime(c, end)), size = 14, color = Muted)
                    }
                }
                MainButton(stringResource(R.string.i_prayed_x, name), Modifier.padding(top = 12.dp)) {
                    store.mark(open, Status.ON_TIME)
                    Reminders.clear(c)
                    nav.go("prayed:$open")
                }
                val snooze = t.now.plusSeconds(15 * 60)
                if (state.settings.reminders && snooze < end) QuietButton(stringResource(R.string.remind_15), Modifier.fillMaxWidth()) {
                    val at = store.now().plusSeconds(15 * 60)
                    store.updateSettings { it.copy(snoozeAt = at) }
                    Toast.makeText(c, c.getString(R.string.reminder_set, formatTime(c, at)), Toast.LENGTH_SHORT).show()
                }
            }
            else -> T(stringResource(R.string.prayed_rest), Modifier.padding(top = 2.dp), 15, color = Muted)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            for (p in Prayer.entries) {
                val id = PrayerId(t.shownDay, p)
                val cell = t.cell(id)
                val tap = cell in setOf(Cell.ON_TIME, Cell.MADE_UP, Cell.WAITING)
                Column(
                    Modifier.weight(1f).clip(CardShape).clickable(tap) { nav.go("checkin:$id") }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Star(cell.mark(), 46.dp)
                    T(stringResource(p.title), Modifier.padding(top = 3.dp), 13, if (cell == Cell.NOW) FontWeight.SemiBold else FontWeight.Medium, align = TextAlign.Center)
                    T(if (cell == Cell.UPCOMING) formatTime(c, t.clock.start(id)) else stringResource(cell.label()), size = 12, color = Muted, align = TextAlign.Center)
                }
            }
        }
        // Only ever the next one. The full count lives on its own quiet page.
        t.waiting.firstOrNull()?.let { first ->
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(CardShape).clickable { nav.go(if (t.waiting.size == 1) "checkin:$first" else "makeup") }
                    .heightIn(min = 48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Star(Mark.WAITING, 28.dp)
                T(stringResource(R.string.next_make_up_is, stringResource(first.prayer.title)), Modifier.padding(start = 12.dp), 15, FontWeight.Medium, Green)
            }
        }
        QuoteCard(Quotes.ofDay(c, t.today), Modifier.padding(top = 10.dp))
    }
}

/** Hours, minutes and seconds until [end], ticking while on screen. A screen reader hears it in words, to the minute. */
@Composable
private fun Countdown(now: Instant, end: Instant) {
    val c = LocalContext.current
    val began = remember(now) { SystemClock.elapsedRealtime() }
    var passed by remember(now) { mutableLongStateOf(0) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(now, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                passed = SystemClock.elapsedRealtime() - began
                delay(1000 - passed % 1000)
            }
        }
    }
    val words = c.span(Duration.between(now, end), R.string.in_h, R.string.in_m)
    val size = if (LocalDensity.current.fontScale > 1.3f) 28 else 42
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = size.sp, fontWeight = FontWeight.SemiBold))
    val widths = (0..9).map { measurer.measure(c.num(it), style).size.width }
    // Arabic digits differ too much in width to share one: a narrow zero would stand in a gap.
    val digit = if (widths.min() * 2 < widths.max()) null else with(LocalDensity.current) { widths.max().toDp() }
    // Other digits get the width of the widest one, so the numbers do not shift as they change. Time reads left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.clearAndSetSemantics { contentDescription = words }) {
            for (ch in c.countdown(Duration.between(now, end).minusMillis(passed))) {
                Box(if (ch == ':' || digit == null) Modifier else Modifier.width(digit), Alignment.Center) { T("$ch", size = size, weight = FontWeight.SemiBold, color = Color.White) }
            }
        }
    }
}

@Composable
fun PrayedScreen(id: PrayerId, t: Tracker, nav: Nav) = Page(Green) {
    val c = LocalContext.current
    val streak = t.log.streak
    val goal = t.goal()
    val quotes = Quotes.all(c)
    var shown by rememberSaveable { mutableIntStateOf(quotes.indexOfFirst { it.ref == "6464" }) }
    Column(Modifier.fillMaxSize().lattice().systemBarsPadding().padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 400.dp).weight(1f).arch(290.dp, 20.dp, 170.dp, bottom = 20.dp).padding(start = 40.dp, end = 40.dp, top = 92.dp, bottom = 40.dp),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Star(Mark.WHITE, 52.dp, celebrate = true)
            val name = stringResource(id.prayer.title)
            val madeUp = t.log.entries[id]?.status == Status.MADE_UP
            T(stringResource(if (madeUp) R.string.prayed_made_up else R.string.prayed_on_time, name), Modifier.padding(top = 12.dp), 17, color = Color.White, align = TextAlign.Center)
            CountUp(streak) { n ->
                T(c.num(n), Modifier.padding(top = 6.dp).semantics { contentDescription = "" }, if (streak < 1000) 96 else 72, FontWeight.SemiBold, Color.White, line = 1.1f)
            }
            T(streakText(streak), size = 19, weight = FontWeight.SemiBold, color = Color.White, align = TextAlign.Center)
            T(stringResource(R.string.more_to_goal, c.num(goal - streak), c.num(goal)), Modifier.padding(top = 4.dp), 15, color = OnGreenSoft, align = TextAlign.Center)
        }
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(horizontal = 16.dp)) {
            Swap(shown) { QuoteText(quotes[it], Modifier.padding(top = 10.dp), arabicSize = 22, size = 16) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                QuietButton(stringResource(R.string.share)) { share(c, quotes[shown]) }
                QuietButton(stringResource(R.string.show_another)) { shown = (shown + 1) % quotes.size }
            }
        }
        MainButton(stringResource(R.string.done), Modifier.padding(top = 14.dp), brass = true) { nav.home() }
    }
}

private fun share(c: Context, quote: Quote) {
    val text = listOfNotNull(quote.arabic, quote.translation(c.locale), quote.source(c)).joinToString("\n")
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

@Composable
fun CheckInScreen(id: PrayerId, t: Tracker, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    val name = stringResource(id.prayer.title)
    val end = formatTime(c, t.clock.window(id).end)
    val now = t.cell(id) == Cell.NOW || t.now < t.clock.window(id).end
    val ended = if (now) stringResource(R.string.now_until, end) else stringResource(R.string.time_ended, end)
    Band(stringResource(R.string.did_you_pray, name), if (id.date == t.today) ended else "${c.day(id.date)}\n$ended", trailing = {
        IconAction(R.drawable.ic_close, stringResource(R.string.close)) { nav.back() }
    })
    Column(Modifier.weight(1f).padding(horizontal = 24.dp, vertical = 20.dp).navigationBarsPadding(), Arrangement.spacedBy(14.dp)) {
        Answer(Mark.ON_TIME, stringResource(R.string.st_on_time), stringResource(R.string.on_time_desc, end), Modifier.weight(1f)) {
            prayed(id, Status.ON_TIME, store, nav, c)
        }
        if (!now) Answer(Mark.MADE_UP, stringResource(R.string.st_made_up), stringResource(R.string.made_up_desc, end), Modifier.weight(1f)) {
            prayed(id, Status.MADE_UP, store, nav, c)
        }
        Answer(Mark.WAITING, stringResource(R.string.not_yet), stringResource(if (now) R.string.n_still_time else R.string.not_yet_desc), Modifier.weight(1f)) {
            store.mark(id, null)
            if (now) nav.back() else nav.replace("missed:$id")
        }
        T(stringResource(R.string.stays_yours), Modifier.fillMaxWidth().padding(top = 6.dp), 16, FontWeight.Medium, Green, TextAlign.Center)
    }
}

@Composable
private fun Answer(mark: Mark, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) = OutlinedCard(
    onClick, modifier.fillMaxWidth().heightIn(min = 104.dp), shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.outlinedCardColors(Color.White, Ink), border = BorderStroke(1.5.dp, Line),
) {
    Row(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Star(mark, 60.dp)
        Column(Modifier.padding(start = 18.dp)) {
            T(title, size = 24, weight = FontWeight.SemiBold)
            T(sub, size = 15, color = Muted)
        }
    }
}

@Composable
fun MissedScreen(id: PrayerId, t: Tracker, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    val name = stringResource(id.prayer.title)
    val chosen = t.log.entries[id]?.reason
    Band(stringResource(R.string.missed_title, name), stringResource(R.string.missed_sub), nav::back)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
        for (r in Reason.entries) Choice(stringResource(r.title), r == chosen) { store.because(id, if (r == chosen) null else r) }
    }
    Spacer(Modifier.weight(1f))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Green).lattice(.12f)
            .navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 14.dp, bottom = 12.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { QuoteText(Quotes.byRef(c, "597"), size = 17, soft = OnGreenSoft) }
        MainButton(stringResource(R.string.make_up_x, name), Modifier.padding(top = 16.dp), brass = true) { nav.replace("comeback:$id") }
        QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), Color.White) { nav.home() }
    }
}

@Composable
fun ComeBackScreen(id: PrayerId, t: Tracker, store: Store, nav: Nav) = Page(Green) {
    val c = LocalContext.current
    Column(Modifier.weight(1f).fillMaxWidth().lattice()) {
        Column(
            Modifier.weight(1f).statusBarsPadding().fillMaxWidth().heightIn(min = 440.dp).arch(330.dp, 16.dp, 190.dp, bottom = 24.dp)
                .padding(start = 48.dp, end = 48.dp, top = 120.dp, bottom = 48.dp),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Title(stringResource(R.string.safe_title), size = 28, color = Color.White, align = TextAlign.Center)
            T(stringResource(R.string.safe_body, stringResource(id.prayer.title)), Modifier.padding(top = 8.dp, bottom = 18.dp), 16, color = OnGreenSoft, align = TextAlign.Center)
            Star(Mark.WHITE, 34.dp, tick = false)
            CompositionLocalProvider(LocalContentColor provides Color.White) { QuoteText(Quotes.byRef(c, "39:53"), arabicSize = 28, size = 16, soft = OnGreenSoft) }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White)
            .navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(stringResource(R.string.next_order), Modifier.weight(1f), 20)
            IconAction(R.drawable.ic_close, stringResource(R.string.close), color = Green) { nav.home() }
        }
        Step(stringResource(R.string.make_up_x, stringResource(id.prayer.title)), stringResource(R.string.few_minutes), true) { prayed(id, Status.MADE_UP, store, nav, c) }
        t.open?.let { open ->
            HorizontalDivider(color = Line)
            Step(stringResource(R.string.pray_x, stringResource(open.prayer.title)), stringResource(R.string.now_until, formatTime(c, t.clock.window(open).end)), false) {
                store.mark(open, Status.ON_TIME)
                Reminders.clear(c)
            }
        }
    }
}

@Composable
private fun Step(title: String, sub: String, main: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Star(Mark.WAITING, 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            T(title, size = 18, weight = FontWeight.SemiBold)
            T(sub, size = 14, color = Muted)
        }
        SideButton(stringResource(R.string.i_prayed), main, onClick)
    }

@Composable
fun MakeUpScreen(t: Tracker, store: Store, nav: Nav) = Page(Green) {
    val c = LocalContext.current
    val first = t.waiting.firstOrNull()
    val done = t.log.madeUp
    val progress = done.toFloat() / (done + t.waiting.size).coerceAtLeast(1)
    Column(
        Modifier.weight(1f).fillMaxWidth().lattice().statusBarsPadding().heightIn(min = 390.dp).arch(290.dp, 16.dp, 170.dp, grow(progress))
            .padding(start = 60.dp, end = 60.dp, top = 90.dp, bottom = 40.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Swap(first) { id ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (id != null) {
                    T(stringResource(R.string.next_to_make_up), Modifier.padding(bottom = 6.dp), 16, color = OnGreenSoft, align = TextAlign.Center)
                    PrayerName(id.prayer)
                    T(c.day(id.date), Modifier.padding(top = 6.dp), 17, color = Color.White, align = TextAlign.Center)
                    T(stringResource(R.string.just_this), Modifier.padding(top = 20.dp), 16, FontWeight.Medium, Color.White, TextAlign.Center)
                } else {
                    Star(Mark.WHITE, 64.dp, Modifier.padding(top = 20.dp), celebrate = true)
                    Title(stringResource(R.string.all_clear), Modifier.padding(top = 16.dp), 26, Color.White, TextAlign.Center)
                    T(stringResource(R.string.all_clear_body), Modifier.padding(top = 6.dp), 16, color = OnGreenSoft, align = TextAlign.Center)
                }
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White)
            .navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 22.dp, bottom = 14.dp),
    ) {
        if (first != null) {
            MainButton(stringResource(R.string.i_made_it_up)) { store.mark(first, Status.MADE_UP) }
            QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth()) { nav.back() }
        } else MainButton(stringResource(R.string.done), Modifier.padding(bottom = 14.dp)) { nav.home() }
        QuoteCard(Quotes.byRef(c, "94:5"))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Star(Mark.MADE_UP, 28.dp)
            T(stringResource(R.string.made_up_so_far, c.num(done)), Modifier.weight(1f).padding(horizontal = 8.dp), 15, FontWeight.Medium)
            if (first != null) QuietButton(stringResource(R.string.see_all)) { nav.go("waiting") }
        }
    }
}

@Composable
fun WaitingScreen(t: Tracker, store: Store, nav: Nav) = Page {
    val c = LocalContext.current
    Band(stringResource(R.string.waiting_title), stringResource(R.string.waiting_sub), nav::back)
    Column(Modifier.weight(1f).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp).navigationBarsPadding()) {
        for (p in Prayer.entries) {
            val list = t.waiting.filter { it.prayer == p }
            Row(Modifier.weight(1f).fillMaxWidth().heightIn(min = 76.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Star(if (list.isEmpty()) Mark.ON_TIME else Mark.WAITING, 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    T(stringResource(p.title), size = 19, weight = FontWeight.SemiBold)
                    T(stringResource(R.string.n_waiting, c.num(list.size)), size = 14, color = Muted)
                }
                if (list.isNotEmpty()) SideButton(stringResource(R.string.made_up_one)) { store.mark(list.first(), Status.MADE_UP) }
            }
            HorizontalDivider(color = Line)
        }
        Row(Modifier.padding(top = 18.dp, bottom = 14.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
            for ((n, label) in listOf(t.log.madeUp to R.string.made_up_label, t.waiting.size to R.string.still_waiting)) {
                Column(Modifier.weight(1f).fillMaxHeight().clip(CardShape).background(Sage).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    T(c.num(n), size = 26, weight = FontWeight.SemiBold, line = 1.2f)
                    T(stringResource(label), size = 14, color = Muted)
                }
            }
        }
        MainButton(stringResource(R.string.back_next)) { nav.back() }
    }
}

package com.salathabit.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salathabit.core.Prayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGES = 3

/** Three short pages on first launch: the name, how to track, and why the streak is safe. Settings can show them again. */
@Composable
fun WelcomeScreen(again: Boolean, nav: Nav) {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == PAGES - 1
    val finish = { if (again) nav.back() else nav.go("location") }
    BackHandler(page > 0) { scope.launch { pager.animateScrollToPage(page - 1) } }
    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column {
            HorizontalPager(pager, Modifier.weight(1f)) { n ->
                val shown = pager.settledPage == n
                when (n) {
                    0 -> Intro(R.string.welcome, R.string.name_meaning) {
                        QuoteText(Quotes.byRef(LocalContext.current, "2:238"), arabicSize = 28, soft = OnGreenSoft)
                    }
                    1 -> Intro(R.string.intro_tap, R.string.intro_tap_body, { Legend() }) { TapExample(shown) }
                    else -> Intro(R.string.intro_safe, R.string.intro_safe_body) { MakeUpExample(shown) }
                }
            }
            Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 10.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.padding(bottom = 16.dp).clearAndSetSemantics { }, Arrangement.spacedBy(10.dp)) {
                    repeat(PAGES) { Star(if (it == page) Mark.ON_TIME else Mark.UPCOMING, 18.dp, tick = false) }
                }
                MainButton(stringResource(if (!last) R.string.next_page else if (again) R.string.done else R.string.continue_)) {
                    if (last) finish() else scope.launch { pager.animateScrollToPage(page + 1) }
                }
            }
        }
        if (!last) QuietButton(stringResource(if (again) R.string.close else R.string.skip), Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp), Color.White) { finish() }
    }
}

@Composable
private fun Intro(title: Int, body: Int, more: @Composable () -> Unit = {}, inArch: @Composable () -> Unit) = Page(Green) {
    Column(
        Modifier.weight(1f).fillMaxWidth().lattice().statusBarsPadding().heightIn(min = 260.dp).arch(330.dp, 40.dp, 150.dp)
            .padding(start = 48.dp, end = 48.dp, top = 110.dp, bottom = 28.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) { CompositionLocalProvider(LocalContentColor provides Color.White, inArch) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White).padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Title(stringResource(title), size = 26, align = TextAlign.Center)
        T(stringResource(body), Modifier.padding(top = 8.dp), 16, color = Muted, align = TextAlign.Center)
        more()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
    for ((mark, label) in listOf(Mark.ON_TIME to R.string.st_on_time, Mark.MADE_UP to R.string.st_made_up, Mark.WAITING to R.string.st_waiting)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Star(mark, 26.dp)
            T(stringResource(label), Modifier.padding(start = 6.dp), 14, FontWeight.Medium)
        }
    }
}

/** Becomes true a moment after the page comes to rest, so the example plays once in front of the user. */
@Composable
private fun playOnce(shown: Boolean): Boolean {
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (shown) { delay(600); played = true } }
    return played
}

@Composable
private fun TapExample(shown: Boolean) {
    val done = playOnce(shown)
    Card {
        Box(Modifier.fillMaxWidth().clip(CardShape).background(Green).padding(12.dp), Alignment.Center) {
            T(stringResource(R.string.i_prayed_x, stringResource(Prayer.ASR.title)), size = 16, weight = FontWeight.SemiBold, color = Color.White, align = TextAlign.Center)
        }
        Stars(Mark.ON_TIME, Mark.ON_TIME, if (done) Mark.ON_TIME else Mark.OPEN, Mark.UPCOMING, Mark.UPCOMING)
    }
}

@Composable
private fun MakeUpExample(shown: Boolean) {
    val done = playOnce(shown)
    val c = LocalContext.current
    Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
        CountUp(if (done) 13 else 12, from = 12) { T(c.num(it), size = 80, weight = FontWeight.SemiBold, color = Color.White, line = 1.1f) }
        T(pluralStringResource(R.plurals.streak, 13, c.num(if (done) 13 else 12)), Modifier.padding(bottom = 18.dp), 17, FontWeight.Medium, Color.White, TextAlign.Center)
        Card { Stars(Mark.ON_TIME, if (done) Mark.MADE_UP else Mark.WAITING, Mark.ON_TIME, Mark.ON_TIME, Mark.ON_TIME) }
    }
}

/** A picture of the app rather than something to use, so screen readers skip it. */
@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(14.dp).clearAndSetSemantics { },
    Arrangement.spacedBy(12.dp), content = content,
)

@Composable
private fun Stars(vararg marks: Mark) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { for (m in marks) Star(m, 38.dp) }

package com.salathabit.app

import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salathabit.core.PrayerId
import kotlinx.coroutines.delay

/** Fills the screen while the adhan plays, over the lock screen too, and closes itself when it ends. */
class AdhanActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            SalatTheme {
                val playing by AdhanService.playing.collectAsState()
                val shown = remember { AdhanService.playing.value }
                LaunchedEffect(playing) { if (playing == null) finish() }
                if (shown != null) {
                    val heard = produceState(0f) { while (true) { value = shown.progress(); delay(100) } }
                    AdhanScreen(shown.id, heard) { AdhanService.stop(this) }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP) return super.onKeyDown(keyCode, event)
        AdhanService.stop(this)
        return true
    }
}

/** The arch fills with brass as the adhan is heard. */
@Composable
fun AdhanScreen(id: PrayerId, heard: State<Float>, onStop: () -> Unit) = Page(Green) {
    val c = LocalContext.current
    Column(Modifier.fillMaxSize().lattice().systemBarsPadding().padding(horizontal = 24.dp).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).fillMaxWidth().heightIn(min = 340.dp).arch(330.dp, 24.dp, 200.dp, heard, bottom = 24.dp).padding(start = 24.dp, end = 24.dp, top = 120.dp, bottom = 56.dp),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            PrayerName(id.prayer)
            c.store.tracker()?.let {
                T(stringResource(R.string.now_until, formatTime(c, it.clock.window(id).end)), Modifier.padding(top = 10.dp), 17, color = Color.White, align = TextAlign.Center)
            }
            // Left out on a small phone with large text, so that the button is always in view.
            if (LocalConfiguration.current.screenHeightDp / LocalDensity.current.fontScale > 480) {
                Star(Mark.WHITE, 30.dp, Modifier.padding(top = 26.dp, bottom = 6.dp).size(30.dp), tick = false)
                Arabic("حَيَّ عَلَى ٱلصَّلَاةِ", 34, color = Brass, quran = true)
            }
        }
        MainButton(stringResource(R.string.stop_adhan), brass = true, onClick = onStop)
        T(stringResource(R.string.volume_hint), Modifier.padding(top = 12.dp), 14, FontWeight.Normal, OnGreenSoft, TextAlign.Center)
    }
}

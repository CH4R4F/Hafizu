package com.hafizu.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// Motion only answers something the user did, and stays short. Compose skips it all
// when the phone's "remove animations" setting is on.

/** The new page fades in over the old one: from the side it lies on, or in place between tabs. */
@Composable
fun PageMotion(stack: List<String>, content: @Composable (String) -> Unit) {
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val layer = remember { floatArrayOf(0f) }
    AnimatedContent(
        stack, contentKey = { it.last() }, label = "page",
        transitionSpec = {
            val tabs = setOf("today", "times", "streak", "settings")
            val side = when {
                initialState.last() in tabs && targetState.last() in tabs -> 0
                targetState.size < initialState.size -> -forward
                else -> forward
            }
            layer[0] += 1f
            ContentTransform(
                fadeIn(tween(220)) + slideInHorizontally(tween(280, easing = LinearOutSlowInEasing)) { side * it / 14 },
                ExitTransition.KeepUntilTransitionsFinished, layer[0], null,
            )
        },
    ) { content(it.last()) }
}

/** Follows [target] smoothly, starting from nothing when the page opens. Read it while drawing. */
@Composable
fun grow(target: Float): State<Float> {
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) { value.animateTo(target, tween(700, easing = FastOutSlowInEasing)) }
    return value.asState()
}

/** Swaps one piece of content for another with a soft fade. */
@Composable
fun <S> Swap(state: S, modifier: Modifier = Modifier, content: @Composable (S) -> Unit) = AnimatedContent(
    state, modifier, { fadeIn(tween(260, 90)) togetherWith fadeOut(tween(120)) }, Alignment.Center, "swap",
) { content(it) }

/** The streak number: the old one lifts away and the new one rises into its place. */
@Composable
fun CountUp(to: Int, from: Int = (to - 1).coerceAtLeast(0), content: @Composable (Int) -> Unit) {
    var n by remember { mutableIntStateOf(from) }
    LaunchedEffect(to) { n = to }
    AnimatedContent(
        n, label = "count",
        transitionSpec = {
            (slideInVertically(tween(420, 260)) { it / 2 } + fadeIn(tween(300, 300))) togetherWith
                (slideOutVertically(tween(300, 200)) { -it / 2 } + fadeOut(tween(200, 200)))
        },
    ) { content(it) }
}

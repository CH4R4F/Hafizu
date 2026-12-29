package com.salathabit.app

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import com.salathabit.core.Cell
import com.salathabit.core.Prayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Green = Color(0xFF0E4B3C)
val DeepGreen = Color(0xFF0A3A2F)
val Brass = Color(0xFFD9B972)
val Sage = Color(0xFFEDF3EF)
val Ink = Color(0xFF10241E)
val Muted = Color(0xFF4F645C)
val Line = Color(0xFFD5E0DA)
val OnGreenSoft = Color(0xFFDCE9E3)
private val WaitingLine = Color(0xFF8FA79D)

@OptIn(ExperimentalTextApi::class)
private val Readex = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
    Font(R.font.readex_pro, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
})
private val AmiriQuran = FontFamily(Font(R.font.amiri_quran))

@Composable
fun SalatTheme(content: @Composable () -> Unit) {
    // Readex Pro lacks some Urdu letters, and mixing two fonts inside a word breaks it, so Urdu uses the phone's own.
    val family = if (LocalContext.current.locale.language == "ur") FontFamily.Default else Readex
    val base = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 23.sp)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, onPrimary = Color.White, background = Color.White, surface = Color.White,
            onSurface = Ink, onBackground = Ink, surfaceContainerHigh = Color.White, outline = Muted,
        ),
        typography = Typography(
            bodyLarge = base, bodyMedium = base.copy(fontSize = 15.sp),
            labelLarge = base.copy(fontWeight = FontWeight.SemiBold), labelMedium = base.copy(fontSize = 13.sp),
            headlineSmall = base.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        ),
    ) { CompositionLocalProvider(LocalContentColor provides Ink) { ProvideTextStyle(base, content) } }
}

@Composable
fun T(
    text: String, modifier: Modifier = Modifier, size: Int = 16, weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified, align: TextAlign? = null, line: Float = 1.35f,
) = Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, lineHeight = (size * line).sp)

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: Int = 30, color: Color = Color.Unspecified, align: TextAlign? = null) =
    T(text, modifier.semantics { heading() }, size, FontWeight.SemiBold, color, align, 1.2f)

// ---- Shapes: the eight-point star, the lattice it makes, and the mihrab arch

private fun starPath(center: Offset, radius: Float, into: Path = Path()): Path = into.apply {
    for (k in 0 until 16) {
        val r = if (k % 2 == 0) radius else radius * 0.7654f
        val a = (k * 22.5 - 90) * PI / 180
        val x = center.x + r * cos(a).toFloat()
        val y = center.y + r * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

fun Modifier.lattice(alpha: Float = 0.16f): Modifier = clipToBounds().drawWithCache {
    val tile = 56.dp.toPx()
    val path = Path()
    var y = 4.dp.toPx()
    while (y < size.height + tile) {
        var x = 0f
        while (x < size.width + tile) { starPath(Offset(x, y), tile / 2, path); x += tile }
        y += tile
    }
    onDrawBehind { drawPath(path, Brass.copy(alpha = alpha), style = Stroke(1.dp.toPx())) }
}

/** The arch outline doubles as a clock: [remaining] of it, from 0 to 1, is drawn in brass. */
fun Modifier.arch(width: Dp, top: Dp, spring: Dp, remaining: State<Float>? = null, bottom: Dp = 0.dp): Modifier = drawBehind {
    val w = width.toPx().coerceAtMost(size.width - 32.dp.toPx())
    val left = (size.width - w) / 2
    val right = left + w
    val c = size.width / 2
    val y = top.toPx()
    val s = spring.toPx()
    val base = size.height - bottom.toPx()
    val outline = Path().apply {
        moveTo(left, base)
        lineTo(left, y + s)
        cubicTo(left, y + s * .45f, c - w * .17f, y + s * .2f, c, y)
        cubicTo(c + w * .17f, y + s * .2f, right, y + s * .45f, right, y + s)
        lineTo(right, base)
    }
    drawPath(outline, DeepGreen)
    if (remaining == null) {
        drawPath(outline, Brass, style = Stroke(2.dp.toPx()))
    } else {
        val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
        drawPath(outline, Brass.copy(alpha = .3f), style = stroke)
        val measure = PathMeasure().apply { setPath(outline, false) }
        val part = Path()
        measure.getSegment(0f, measure.length * remaining.value.coerceIn(0f, 1f), part, true)
        drawPath(part, Brass, style = stroke)
    }
}

enum class Mark { ON_TIME, MADE_UP, OPEN, WAITING, UPCOMING, UNTRACKED, WHITE }

fun Cell.mark() = when (this) {
    Cell.ON_TIME -> Mark.ON_TIME
    Cell.MADE_UP -> Mark.MADE_UP
    Cell.WAITING -> Mark.WAITING
    Cell.NOW -> Mark.OPEN
    Cell.UPCOMING -> Mark.UPCOMING
    Cell.UNTRACKED -> Mark.UNTRACKED
}

fun Cell.label() = when (this) {
    Cell.ON_TIME -> R.string.st_on_time
    Cell.MADE_UP -> R.string.st_made_up
    Cell.WAITING -> R.string.st_waiting
    Cell.NOW -> R.string.st_now
    Cell.UPCOMING -> R.string.st_upcoming
    Cell.UNTRACKED -> R.string.st_untracked
}

private val Mark.done get() = this == Mark.ON_TIME || this == Mark.MADE_UP || this == Mark.WHITE

/** Fills with colour and draws its tick when its mark changes, or as it appears when [celebrate] is set. */
@Composable
fun Star(mark: Mark, size: Dp, modifier: Modifier = Modifier, tick: Boolean = true, label: String? = null, celebrate: Boolean = false) {
    val (toFill, toLine, width) = mark.look()
    val fill by animateColorAsState(toFill, tween(300), label = "fill")
    val line by animateColorAsState(toLine, tween(300), label = "line")
    val ticked = remember { Animatable(if (mark.done && !celebrate) 1f else 0f) }
    val scale = remember { Animatable(if (celebrate) .7f else 1f) }
    LaunchedEffect(mark) { ticked.animateTo(if (mark.done) 1f else 0f, tween(320, if (celebrate) 220 else 120)) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMediumLow)) }
    val m = if (label != null) modifier.semantics { contentDescription = label } else modifier
    Canvas(m.size(size)) {
        scale(scale.value) { drawStar(fill, line, width, if (mark == Mark.ON_TIME) Color.White else Ink, if (tick) ticked.value else 0f) }
    }
}

private fun Mark.look() = when (this) {
    Mark.ON_TIME -> Triple(Green, Green, 1.5f)
    Mark.MADE_UP -> Triple(Brass, Brass, 1.5f)
    Mark.WHITE -> Triple(Color.White, Color.White, 1.5f)
    Mark.OPEN -> Triple(Color.White, Green, 2.6f)
    Mark.WAITING -> Triple(Color.White, WaitingLine, 2.6f)
    Mark.UPCOMING -> Triple(Sage, Line, 1.5f)
    Mark.UNTRACKED -> Triple(Color.Transparent, Line, 1f)
}

private fun DrawScope.drawStar(fill: Color, line: Color, width: Float, tickColor: Color, ticked: Float) {
    val u = size.minDimension / 48
    val path = starPath(center, 22 * u)
    drawPath(path, fill)
    drawPath(path, line, style = Stroke(width * u, join = StrokeJoin.Round))
    if (ticked > 0f) {
        val check = Path().apply { moveTo(17 * u, 24.5f * u); lineTo(22 * u, 29.5f * u); lineTo(31.5f * u, 19 * u) }
        val measure = PathMeasure().apply { setPath(check, false) }
        val part = Path()
        measure.getSegment(0f, measure.length * ticked, part, true)
        drawPath(part, tickColor, style = Stroke(2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ---- Building blocks

private val ButtonShape = RoundedCornerShape(16.dp)
val CardShape = RoundedCornerShape(16.dp)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, brass: Boolean = false, outlined: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, ButtonShape,
    ButtonDefaults.buttonColors(if (outlined) Color.White else if (brass) Brass else Green, if (outlined) Green else if (brass) Ink else Color.White),
    border = if (outlined) BorderStroke(1.5.dp, Green) else null,
) { T(text, size = 17, weight = FontWeight.SemiBold, align = TextAlign.Center) }

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = Green, onClick: () -> Unit) = TextButton(
    onClick, modifier.heightIn(min = 48.dp), shape = ButtonShape, colors = ButtonDefaults.textButtonColors(contentColor = color),
) { T(text, size = 15, weight = FontWeight.Medium, align = TextAlign.Center) }

@Composable
fun SideButton(text: String, filled: Boolean = false, onClick: () -> Unit) = Button(
    onClick, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(if (filled) Green else Color.White, if (filled) Color.White else Green),
    border = if (filled) null else BorderStroke(1.5.dp, Green), contentPadding = PaddingValues(horizontal = 16.dp),
) { T(text, size = 15, weight = FontWeight.SemiBold) }

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, color: Color = Color.White, onClick: () -> Unit) =
    IconButton(onClick, modifier.size(48.dp)) {
        Icon(androidx.compose.ui.res.painterResource(icon), label, Modifier.size(24.dp), color)
    }

/** The green heading at the top of most screens. */
@Composable
fun Band(title: String, sub: String? = null, onBack: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().background(Green).lattice().statusBarsPadding()
        .padding(start = if (onBack != null) 8.dp else 24.dp, end = 16.dp, top = 28.dp, bottom = 18.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) IconAction(R.drawable.ic_back, androidx.compose.ui.res.stringResource(R.string.back), onClick = onBack)
    Column(Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp, end = 8.dp)) {
        Title(title, size = 28, color = Color.White)
        if (sub != null) T(sub, Modifier.padding(top = 4.dp), 15, color = OnGreenSoft)
    }
    trailing()
}

@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, sub: String? = null, onClick: () -> Unit) = Column(modifier) {
    val back by animateColorAsState(if (selected) Sage else Sage.copy(alpha = 0f), tween(200), label = "choice")
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(back)
            .selectable(selected, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(text, size = 18, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (sub != null) T(sub, size = 14, color = Muted)
        }
        if (selected) Star(Mark.ON_TIME, 28.dp, celebrate = true)
    }
    if (!selected) HorizontalDivider(color = Line)
}

@Composable
fun Arabic(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.Unspecified, quran: Boolean = false) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Text(
            text, modifier, color, size.sp, textAlign = TextAlign.Center, lineHeight = (size * if (quran) 1.9f else 1.35f).sp,
            fontFamily = if (quran) AmiriQuran else Readex,
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl, localeList = LocaleList("ar")),
        )
    }

@Composable
fun QuoteText(quote: Quote, modifier: Modifier = Modifier, arabicSize: Int = 26, size: Int = 15, soft: Color = Muted) {
    val c = LocalContext.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Arabic(quote.arabic, arabicSize, quran = true)
        quote.translation(c.locale)?.let { T(it, Modifier.padding(top = 4.dp), size, align = TextAlign.Center) }
        T(quote.source(c), Modifier.padding(top = 4.dp), 13, color = soft, align = TextAlign.Center)
    }
}

@Composable
fun QuoteCard(quote: Quote, modifier: Modifier = Modifier) =
    QuoteText(quote, modifier.clip(CardShape).background(Sage).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 12.dp))

/** The prayer's name inside the arch, with the Arabic above it unless the app is already in Arabic. */
@Composable
fun PrayerName(prayer: Prayer) {
    val c = LocalContext.current
    if (c.locale.language != "ar") Arabic(prayer.arabic, 28, color = Brass)
    Title(c.getString(prayer.title), size = if (LocalDensity.current.fontScale > 1.3f) 42 else 54, color = Color.White, align = TextAlign.Center)
}

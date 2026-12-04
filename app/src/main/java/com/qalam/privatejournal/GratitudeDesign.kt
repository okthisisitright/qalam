package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

internal val JournalMargin = 22.dp
private val PaperLight = Color.White.copy(alpha = .55f)
private val largePanel = RoundedCornerShape(28.dp)

private enum class Atmosphere { JOURNAL, GARDEN, PAPER }

@Composable
internal fun ScreenAtmosphere(route: Route, p: Palette, motion: Boolean, modifier: Modifier) {
    val atmosphere = when (route) {
        Route.SANCTUARY, Route.AUTH -> Atmosphere.JOURNAL
        Route.CALENDAR, Route.DAY -> Atmosphere.GARDEN
        else -> Atmosphere.PAPER
    }
    Crossfade(atmosphere, modifier, animationSpec = if (motion) tween(285) else snap(), label = "journal atmosphere") { scene ->
        when (scene) {
            Atmosphere.JOURNAL, Atmosphere.GARDEN -> Image(
                painterResource(if (scene == Atmosphere.GARDEN) R.drawable.gratitude_mint else R.drawable.gratitude_sky),
                null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
            )
            Atmosphere.PAPER -> Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(lerp(p.paper, p.distant, .17f), p.paper, lerp(p.paper, p.horizon, .23f)))
            ))
        }
    }
}

@Composable
internal fun JournalIcon(@DrawableRes icon: Int, description: String? = null) {
    Icon(painterResource(icon), description, Modifier.size(20.dp))
}

@Composable
internal fun GratitudeHome(
    state: JournalState,
    p: Palette,
    model: JournalModel,
    motion: Boolean,
    artwork: Bitmap?,
    scroll: ScrollState,
    row: @Composable (Entry) -> Unit,
) {
    val today = LocalDate.now()
    val todayEntries by remember(today) { model.forDay(today, 1) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val recent by remember { model.recent() }.collectAsStateWithLifecycle(initialValue = emptyList())
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = JournalMargin).padding(top = 3.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.qalam_emblem), null, Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)))
            Text("Qalam", Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.titleMedium)
            JournalLink("Settings", p) { model.navigate(Route.SETTINGS) }
            JournalIconButton(R.drawable.journal_lock, "Close", p, model::lock)
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.labelLarge, color = p.muted)
            Heading(
                when (LocalTime.now().hour) {
                    in 0..11 -> "Good morning"
                    in 12..16 -> "Good afternoon"
                    else -> "Good evening"
                }, p,
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(largePanel).background(
                Brush.horizontalGradient(listOf(Color(0xFFFEE3E6), Color(0xFFF0CDEB), Color(0xFFC9D7FB)))
            ).border(1.dp, PaperLight, largePanel).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Daily gratitude", style = MaterialTheme.typography.labelLarge, color = p.muted)
                    Text("What are you grateful for today?", style = MaterialTheme.typography.headlineMedium, color = p.ink)
                }
                val frame = Modifier.size(width = 95.dp, height = 116.dp)
                    .clip(RoundedCornerShape(topStart = 52.dp, topEnd = 52.dp, bottomStart = 19.dp, bottomEnd = 19.dp))
                if (artwork == null) {
                    EnvironmentArtwork(p.art, frame, motion)
                } else {
                    Image(artwork.asImageBitmap(), null, frame, contentScale = ContentScale.Crop)
                }
            }
            Action(if (todayEntries.isEmpty()) "Begin writing" else "Continue writing", p, motion = motion) {
                model.openGratitude(today)
            }
        }
        Row(
            Modifier.fillMaxWidth().pressable(onClick = model::createNote)
                .clip(RoundedCornerShape(16.dp)).background(p.paper.copy(alpha = .42f)).padding(horizontal = 15.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(34.dp).background(p.paper, CircleShape), contentAlignment = Alignment.Center) {
                JournalIcon(R.drawable.journal_pen)
            }
            Text("New note", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            JournalIcon(R.drawable.journal_arrow)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.takeIf { it.startsWith("Backup") }?.let { Text(it, color = p.accent) }
        if (recent.isNotEmpty()) {
            Column {
                Text("Recent entries", style = MaterialTheme.typography.titleLarge)
                recent.forEach { entry -> key(entry.id) { row(entry) } }
            }
        }
        if (state.options.onThisDay) {
            val memories by remember(today) { model.onThisDay(today) }.collectAsStateWithLifecycle(initialValue = emptyList())
            if (memories.isNotEmpty()) {
                Column {
                    Text("On this day", style = MaterialTheme.typography.titleLarge)
                    memories.forEach { entry -> key(entry.id) { EntryRow(entry, p, model = model) { model.open(entry) } } }
                }
            }
        }
    }
}

@Composable
internal fun EnvironmentArtwork(@DrawableRes art: Int, modifier: Modifier, motion: Boolean) {
    Crossfade(art, modifier, animationSpec = if (motion) tween(300) else snap(), label = "environment artwork") {
        Image(painterResource(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun CalendarGrid(
    p: Palette,
    model: JournalModel,
    month: YearMonth,
    day: LocalDate,
    motion: Boolean,
    setMonth: (YearMonth) -> Unit,
    jumpToYear: () -> Unit,
    openDay: (LocalDate) -> Unit,
    dayModifier: @Composable (LocalDate) -> Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val next = month < YearMonth.of(9999, 12)
    val previous = month > YearMonth.of(1, 1)
    val onPage by rememberUpdatedState(setMonth)
    var pageDrag by remember { mutableFloatStateOf(0f) }
    val translation by animateFloatAsState(pageDrag, if (motion && pageDrag == 0f) spring(.94f, 530f) else snap(),
        label = "calendar drag")
    Column(
        Modifier.fillMaxWidth().clip(largePanel).background(p.paper.copy(alpha = .64f)).border(1.dp, PaperLight, largePanel)
            .pointerInput(month, rtl) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        pageDrag = 0f
                        val threshold = 39.dp.toPx()
                        if (abs(drag) > threshold) {
                            val forward = (drag < 0) != rtl
                            if (forward && next) onPage(month.plusMonths(1))
                            if (!forward && previous) onPage(month.minusMonths(1))
                        }
                    },
                    onDragCancel = { pageDrag = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        drag += amount
                        if (motion) pageDrag = (drag * .34f).coerceIn(-size.width * .19f, size.width * .19f)
                    },
                )
            }.padding(horizontal = 9.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            JournalLink("‹", p, enabled = previous, description = "Previous month") { setMonth(month.minusMonths(1)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                JournalLink(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), p, onClick = jumpToYear)
            }
            JournalLink("›", p, enabled = next, description = "Next month") { setMonth(month.plusMonths(1)) }
        }
        val weekdays = remember {
            java.time.DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            weekdays.forEach {
                Box(Modifier.weight(1f).height(29.dp), contentAlignment = Alignment.Center) {
                    Text(it, color = p.muted, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        AnimatedContent(
            targetState = month, label = "calendar pages",
            modifier = Modifier.graphicsLayer { translationX = translation },
            transitionSpec = {
                val forward = (targetState > initialState) != rtl
                val sign = if (forward) 1 else -1
                val move = spring(.94f, 430f, IntOffset(1, 1))
                if (motion) {
                    (slideInHorizontally(move) { sign * it / 3 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(move) { -sign * it / 4 } + fadeOut(tween(140)))
                } else EnterTransition.None togetherWith ExitTransition.None
            },
        ) { page ->
            val marked by remember(page) { model.daysIn(page) }.collectAsStateWithLifecycle(initialValue = emptyList())
            val counts = remember(marked) { marked.associate { it.journalDate to it.count } }
            MonthDates(page, day, p, motion, counts, openDay, dayModifier)
        }
    }
}

@Composable
private fun MonthDates(
    month: YearMonth, day: LocalDate, p: Palette, motion: Boolean, counts: Map<String, Int>,
    onSelect: (LocalDate) -> Unit, shared: @Composable (LocalDate) -> Modifier,
) {
    val today = LocalDate.now()
    val offset = month.atDay(1).dayOfWeek.value - 1
    val label = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy") }
    val weeks = (offset + month.lengthOfMonth() + 6) / 7
    val selectedAmount by animateFloatAsState(
        if (YearMonth.from(day) == month) 1f else 0f,
        if (motion) spring(.85f, 630f) else snap(),
        label = "selected date in this month",
    )
    Column {
        repeat(weeks) { week ->
            if (week > 0) HorizontalDivider(thickness = .5.dp, color = p.muted.copy(alpha = .13f))
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val number = week * 7 + column - offset + 1
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 2.dp, vertical = 2.dp)) {
                        if (number in 1..month.lengthOfMonth()) {
                            val date = month.atDay(number)
                            val count = counts[date.toString()] ?: 0
                            val active = date == day
                            val outline = RoundedCornerShape(15.dp)
                            val ink = if (active) p.paper else p.ink
                            val marked = lerp(p.horizon, p.distant, .28f)
                            Column(
                                shared(date).fillMaxWidth().heightIn(min = 44.dp)
                                    .clip(outline)
                                    .background(if (active) p.accent.copy(alpha = selectedAmount.coerceIn(.82f, 1f))
                                        else if (count > 0) marked else Color.Transparent)
                                    .then(if (date == today && !active) Modifier.border(.7.dp, p.accent.copy(alpha = .60f), outline) else Modifier)
                                    .semantics {
                                        selected = active
                                        val entries = if (count == 1) "1 entry" else "$count entries"
                                        contentDescription = "${date.format(label)}, $entries"
                                    }.clickable(
                                        interactionSource = null, indication = null,
                                        onClickLabel = "Open journal for this date", onClick = { onSelect(date) },
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(number.toString(), color = ink, style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active || count > 0) FontWeight.Bold else FontWeight.Medium)
                                Box(Modifier.padding(top = 2.dp).size(4.dp)
                                    .background(if (count > 0) if (active) p.paper else p.accent else Color.Transparent, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun JournalLink(
    text: String, p: Palette, modifier: Modifier = Modifier, enabled: Boolean = true,
    description: String? = null, onClick: () -> Unit,
) {
    Box(
        modifier.sizeIn(minWidth = 46.dp, minHeight = 48.dp).clip(RoundedCornerShape(19.dp))
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .pressable(enabled, onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = p.accent.copy(alpha = if (enabled) 1f else .37f),
            style = if (description == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge)
    }
}

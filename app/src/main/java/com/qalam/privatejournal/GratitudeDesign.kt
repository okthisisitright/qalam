package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val Glass = Color(0xFFF9F8FF).copy(alpha = .61f)
private val Frost = Color.White.copy(alpha = .52f)
private val Panel = RoundedCornerShape(28.dp)
internal val JournalMargin = 20.dp

@Composable
internal fun GratitudeBackdrop(mint: Boolean, modifier: Modifier = Modifier) {
    Image(
        painterResource(if (mint) R.drawable.gratitude_mint else R.drawable.gratitude_sky),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.FillBounds
    )
}

@Composable
internal fun JournalIcon(@DrawableRes icon: Int, description: String? = null, modifier: Modifier = Modifier) {
    Icon(painterResource(icon), description, modifier.size(20.dp))
}

internal val Route.hasJournalTabs: Boolean
    get() = this == Route.SANCTUARY || this == Route.CALENDAR || this == Route.MEMORIES

private enum class JournalTab(val route: Route, val label: String, @DrawableRes val icon: Int) {
    TODAY(Route.SANCTUARY, "Journal", R.drawable.journal_journal),
    CALENDAR(Route.CALENDAR, "Calendar", R.drawable.journal_calendar),
    MEMORIES(Route.MEMORIES, "Memories", R.drawable.journal_memories)
}

@Composable
internal fun JournalDock(route: Route, p: Palette, motion: Boolean, navigate: (Route) -> Unit) {
    Row(
        Modifier.padding(horizontal = JournalMargin, vertical = 9.dp)
            .widthIn(max = 460.dp).fillMaxWidth()
            .background(Glass, RoundedCornerShape(36.dp))
            .border(1.dp, Frost, RoundedCornerShape(36.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        JournalTab.entries.forEach { tab ->
            val active = tab.route == route
            val fill by animateColorAsState(
                if (active) p.accent else Color.Transparent,
                if (motion) tween(200) else snap(), label = "journal tab"
            )
            val tone = if (active) Color.White else p.ink
            Column(
                Modifier.weight(1f).heightIn(min = 53.dp)
                    .clip(RoundedCornerShape(29.dp)).background(fill)
                    .semantics { selected = active }
                    .clickable(role = Role.Tab, onClick = { if (!active) navigate(tab.route) })
                    .padding(horizontal = 5.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CompositionLocalProvider(LocalContentColor provides tone) { JournalIcon(tab.icon) }
                Text(tab.label, style = MaterialTheme.typography.labelMedium, color = tone, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun GratitudeHome(
    state: JournalState,
    p: Palette,
    model: JournalModel,
    motion: Boolean,
    artwork: Bitmap?,
    row: @Composable (Entry) -> Unit
) {
    val today = LocalDate.now()
    val month = YearMonth.from(today)
    val todayEntries by remember(today) { model.forDay(today, 1) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val days by remember(month) { model.daysIn(month) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val recent by remember { model.recent() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        else progress.snapTo(1f)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = JournalMargin).padding(top = 3.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.qalam_emblem), null, Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)))
            Text("Qalam", Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { model.navigate(Route.SETTINGS) }) { Text("Settings", color = p.ink) }
            FilledTonalIconButton(
                onClick = model::lock,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Glass, contentColor = p.ink)
            ) {
                JournalIcon(R.drawable.journal_lock, "Close")
            }
        }
        Column(Modifier.arrive({ progress.value }, .03f, .7f)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.labelLarge, color = p.muted)
            Heading(
                when (LocalTime.now().hour) {
                    in 0..11 -> "Good morning"
                    in 12..16 -> "Good afternoon"
                    else -> "Good evening"
                }, p
            )
        }
        val todayEntry = todayEntries.firstOrNull()
        val heroTint = Brush.horizontalGradient(listOf(Color(0xFFFFDCE8), Color(0xFFF2C4ED), Color(0xFFCED9FF)))
        Column(
            Modifier.arrive({ progress.value }, .10f, .87f).fillMaxWidth().clip(Panel)
                .background(heroTint).border(1.dp, Frost, Panel)
                .padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Daily gratitude", style = MaterialTheme.typography.labelLarge, color = p.muted)
                    Text("What are you grateful for today?", style = MaterialTheme.typography.headlineMedium, color = p.ink)
                }
                val frame = Modifier.size(width = 84.dp, height = 101.dp)
                    .clip(RoundedCornerShape(topStart = 47.dp, topEnd = 47.dp, bottomStart = 21.dp, bottomEnd = 21.dp))
                if (artwork == null) {
                    Image(painterResource(p.art), null, frame, contentScale = ContentScale.Crop)
                } else {
                    Image(artwork.asImageBitmap(), null, frame, contentScale = ContentScale.Crop)
                }
            }
            Action(if (todayEntry == null) "Begin writing" else "Continue writing", p, motion = motion) {
                model.openGratitude(today)
            }
        }
        Row(Modifier.arrive({ progress.value }, .22f, 1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JournalWidget(
                month.format(DateTimeFormatter.ofPattern("MMMM")),
                if (days.size == 1) "1 day with entries" else "${days.size} days with entries",
                R.drawable.journal_calendar, Color(0xFFCDE9DA), Modifier.weight(1f)
            ) { model.navigate(Route.CALENDAR) }
            JournalWidget("Quiet time", "Take a breath", R.drawable.journal_arrow, Color(0xFFD9DEFF), Modifier.weight(1f)) {
                model.navigate(Route.SILENCE)
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.takeIf { it.startsWith("Backup") }?.let { Text(it, color = p.accent) }
        if (recent.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent entries", style = MaterialTheme.typography.titleLarge)
                recent.forEach { entry -> key(entry.id) { row(entry) } }
            }
        }
        if (state.options.onThisDay) {
            val memories by remember(today) { model.onThisDay(today) }.collectAsStateWithLifecycle(initialValue = emptyList())
            if (memories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("On this day", style = MaterialTheme.typography.titleLarge)
                    memories.forEach { entry -> key(entry.id) { EntryRow(entry, p, model = model) { model.open(entry) } } }
                }
            }
        }
    }
}

private fun Modifier.arrive(progress: () -> Float, start: Float, end: Float) = graphicsLayer {
    val fraction = ((progress() - start) / (end - start)).coerceIn(0f, 1f)
    alpha = fraction
    translationY = (1 - fraction) * 10.dp.toPx()
}

@Composable
private fun JournalWidget(
    title: String, subtitle: String, @DrawableRes icon: Int, tint: Color, modifier: Modifier, onClick: () -> Unit
) {
    Column(
        modifier.heightIn(min = 108.dp).clip(Panel).background(tint).border(1.dp, Frost, Panel)
            .clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(28.dp).background(Frost, CircleShape), contentAlignment = Alignment.Center) {
            JournalIcon(icon)
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun CalendarGrid(
    p: Palette,
    month: YearMonth,
    day: LocalDate,
    counts: Map<String, Int>,
    motion: Boolean,
    setMonth: (YearMonth) -> Unit,
    jumpToYear: () -> Unit,
    openDay: (LocalDate) -> Unit,
    dayModifier: @Composable (LocalDate) -> Modifier
) {
    val today = LocalDate.now()
    val offset = month.atDay(1).dayOfWeek.value - 1
    val dateLabel = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy") }
    Column(
        Modifier.fillMaxWidth().background(Glass, Panel).border(1.dp, Frost, Panel).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ setMonth(month.minusMonths(1)) }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                enabled = month > YearMonth.of(1, 1)) {
                Text("‹", fontSize = 27.sp, modifier = Modifier.semantics { contentDescription = "Previous month" })
            }
            TextButton(jumpToYear, Modifier.weight(1f)) {
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.titleMedium, color = p.ink)
            }
            TextButton({ setMonth(month.plusMonths(1)) }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                enabled = month < YearMonth.of(9999, 12)) {
                Text("›", fontSize = 27.sp, modifier = Modifier.semantics { contentDescription = "Next month" })
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f).height(25.dp), contentAlignment = Alignment.Center) {
                    Text(it, color = p.muted, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val number = week * 7 + col - offset + 1
                    Box(Modifier.weight(1f).heightIn(min = 47.dp).padding(horizontal = 2.dp)) {
                        if (number in 1..month.lengthOfMonth()) {
                            val date = month.atDay(number)
                            val count = counts[date.toString()] ?: 0
                            val active = date == day
                            val shape = RoundedCornerShape(12.dp)
                            val tile by animateColorAsState(
                                when {
                                    active -> p.accent
                                    count > 0 -> Color(0xFFCAE4D0)
                                    else -> Color.White.copy(alpha = .55f)
                                }, if (motion) tween(160) else snap(), label = "date tile"
                            )
                            val ink = if (active) Color.White else p.ink
                            Column(
                                dayModifier(date).fillMaxWidth().heightIn(min = 47.dp)
                                    .clip(shape).background(tile)
                                    .then(if (date == today) Modifier.border(1.dp, p.accent, shape) else Modifier)
                                    .semantics {
                                        selected = active
                                        val entries = if (count == 1) "1 entry" else "$count entries"
                                        contentDescription = "${date.format(dateLabel)}, $entries"
                                    }
                                    .clickable(role = Role.Button, onClickLabel = "Open journal for this date") { openDay(date) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(number.toString(), color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Box(Modifier.size(4.dp).background(if (count > 0) ink else Color.Transparent, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun Modifier.journalPanel() = clip(Panel).background(Glass).border(1.dp, Frost, Panel)

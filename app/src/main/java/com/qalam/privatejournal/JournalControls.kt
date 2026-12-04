package com.qalam.privatejournal

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal val LocalJournalMotion = staticCompositionLocalOf { false }

@Composable
internal fun Modifier.pressable(
    enabled: Boolean = true, role: Role = Role.Button, label: String? = null,
    compression: Float = .977f, onClick: () -> Unit,
): Modifier {
    val motion = LocalJournalMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (motion && pressed) compression else 1f,
        animationSpec = if (motion) spring(.91f, if (pressed) 880f else 570f) else snap(),
        label = "surface pressure",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled,
            onClickLabel = label, role = role, onClick = onClick)
}

@Composable
internal fun JournalIconButton(@DrawableRes icon: Int, label: String, p: Palette, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(21.dp), tint = p.ink)
    }
}

private enum class Destination(
    val route: Route, val label: String, @DrawableRes val icon: Int,
    val start: Float, val width: Float, val radius: Float,
) {
    JOURNAL(Route.SANCTUARY, "Journal", R.drawable.journal_journal, 0f, .31f, 24f),
    CALENDAR(Route.CALENDAR, "Calendar", R.drawable.journal_calendar, .31f, .34f, 22f),
    MEMORIES(Route.MEMORIES, "Memories", R.drawable.journal_memories, .65f, .35f, 26f),
}

@Composable
internal fun JournalDock(route: Route, p: Palette, motion: Boolean, enabled: Boolean, navigate: (Route) -> Unit) {
    val target = Destination.entries[route.journalIndex]
    val spring = if (motion) spring<Float>(.93f, 515f, .0007f) else snap()
    val left = animateFloatAsState(target.start, spring, label = "capsule position")
    val width = animateFloatAsState(target.width, spring, label = "capsule width")
    val radius = animateFloatAsState(target.radius, if (motion) spring(.85f, 430f) else snap(), label = "capsule shape")
    val rail = RoundedCornerShape(38.dp)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier.padding(horizontal = 24.dp, vertical = 9.dp).widthIn(max = 452.dp).fillMaxWidth()
            .background(lerp(p.paper, p.horizon, .16f).copy(alpha = .84f), rail)
            .border(1.dp, Color.White.copy(alpha = .55f), rail).padding(5.dp)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val fraction = if (rtl) 1 - left.value - width.value else left.value
            val inset = 2.dp.toPx()
            val radiusPx = radius.value.dp.toPx().coerceAtMost(size.height / 2)
            drawRoundRect(
                p.accent, Offset(size.width * fraction + inset, 0f),
                Size((size.width * width.value - inset * 2).coerceAtLeast(0f), size.height),
                CornerRadius(radiusPx),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Destination.entries.forEach { item ->
                val active = item == target
                val tone by remember(p.ink, p.paper, item) {
                    derivedStateOf {
                        val center = item.start + item.width / 2
                        val capsuleCenter = left.value + width.value / 2
                        val distance = abs(center - capsuleCenter)
                        val coverage = (1 - distance / (width.value / 2)).coerceIn(0f, 1f)
                        lerp(p.ink, p.paper, ((coverage - .37f) / .48f).coerceIn(0f, 1f))
                    }
                }
                Column(
                    Modifier.weight(item.width).heightIn(min = 54.dp).clip(RoundedCornerShape(27.dp))
                        .semantics { selected = active }
                        .pressable(enabled = enabled, role = Role.Tab, compression = .94f) { if (!active) navigate(item.route) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    Icon(painterResource(item.icon), null, Modifier.size(19.dp).graphicsLayer {
                        if (motion) {
                            val distance = abs(item.start + item.width / 2 - left.value - width.value / 2)
                            translationY = (-1.5f * (1 - distance * 4f).coerceIn(0f, 1f)).dp.toPx()
                        }
                    }, tint = tone)
                    Text(item.label, style = MaterialTheme.typography.labelMedium, color = tone,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

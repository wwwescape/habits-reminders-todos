package com.wwwescape.habitsreminderstodos.ui.screens.routine

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Task
import com.wwwescape.habitsreminderstodos.data.db.TaskList
import com.wwwescape.habitsreminderstodos.ui.components.ListDot
import com.wwwescape.habitsreminderstodos.ui.components.PutOffChip
import com.wwwescape.habitsreminderstodos.util.dueText
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a card was swiped. */
private enum class Swipe { TODAY, NOT_TODAY, LET_GO }

/**
 * The morning plan as a deck: one task at a time, swipe right for today, left for not today,
 * up to let it go. Buttons below do the same, for one hand or a screen reader. Sorting cards
 * goes faster than reading a list, and it's more fun.
 */
@Composable
fun PlanDeck(
    tasks: List<Task>,
    listById: Map<Long, TaskList>,
    today: LocalDate,
    slotsLeft: Int,
    onToday: (Task) -> Unit,
    onNotToday: (Task) -> Unit,
    onLetGo: (Task) -> Unit,
    onOpen: (Task) -> Unit,
) {
    val top = tasks.firstOrNull() ?: return
    val next = tasks.getOrNull(1)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // One offset per card: a new top card starts centered.
    val offset = remember(top.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var armed by remember(top.id) { mutableStateOf<Swipe?>(null) }
    var widthPx by remember { mutableFloatStateOf(1080f) }
    // A card is decided once, however fast the taps come.
    var deciding by remember(top.id) { mutableStateOf(false) }

    val sideways = widthPx * 0.28f
    val upwards = with(density) { 96.dp.toPx() }

    fun swipeOf(at: Offset): Swipe? = when {
        at.y < -upwards && abs(at.y) > abs(at.x) -> Swipe.LET_GO
        at.x > sideways -> Swipe.TODAY
        at.x < -sideways -> Swipe.NOT_TODAY
        else -> null
    }

    fun decide(swipe: Swipe) {
        if (deciding) return
        deciding = true
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch {
            val away = when (swipe) {
                Swipe.TODAY -> Offset(widthPx * 1.4f, offset.value.y)
                Swipe.NOT_TODAY -> Offset(-widthPx * 1.4f, offset.value.y)
                Swipe.LET_GO -> Offset(offset.value.x, -widthPx)
            }
            offset.animateTo(away, tween(220))
            when (swipe) {
                Swipe.TODAY -> onToday(top)
                Swipe.NOT_TODAY -> onNotToday(top)
                Swipe.LET_GO -> onLetGo(top)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            pluralStringResource(R.plurals.deck_hint, slotsLeft, slotsLeft),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(modifier = Modifier.fillMaxWidth().height(176.dp).onSizeChanged { widthPx = it.width.toFloat() }) {
            // The next card waits behind, a little smaller, and grows as the top one leaves.
            if (next != null) {
                DeckCard(
                    task = next,
                    list = listById[next.listId],
                    today = today,
                    onOpen = {},
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Read while drawing, so dragging doesn't recompose the deck.
                            val lift = (abs(offset.value.x) / sideways).coerceIn(0f, 1f)
                            val scale = 0.92f + 0.08f * lift
                            scaleX = scale
                            scaleY = scale
                            translationY = (1f - lift) * 14.dp.toPx()
                        },
                )
            }
            DeckCard(
                task = top,
                list = listById[top.listId],
                today = today,
                onOpen = { onOpen(top) },
                hint = armed,
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(offset.value.x.roundToInt(), offset.value.y.roundToInt()) }
                    .graphicsLayer { rotationZ = (offset.value.x / widthPx) * 12f }
                    .pointerInput(top.id, widthPx) {
                        detectDragGestures(
                            onDragEnd = {
                                val swipe = swipeOf(offset.value)
                                if (swipe != null) decide(swipe) else scope.launch { offset.animateTo(Offset.Zero, spring(Spring.DampingRatioMediumBouncy)) }
                            },
                            onDragCancel = { scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                        ) { change, drag ->
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + drag) }
                            val now = swipeOf(offset.value + drag)
                            if (now != armed) {
                                // A light tick when a swipe would count, so it can be felt.
                                if (now != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                armed = now
                            }
                        }
                    },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { decide(Swipe.LET_GO) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.action_let_go), maxLines = 1)
            }
            FilledTonalButton(onClick = { decide(Swipe.NOT_TODAY) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.deck_not_today), maxLines = 1)
            }
            Button(onClick = { decide(Swipe.TODAY) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.deck_today), maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DeckCard(task: Task, list: TaskList?, today: LocalDate, onOpen: () -> Unit, modifier: Modifier = Modifier, hint: Swipe? = null) {
    val context = LocalContext.current
    val (hintText, hintColor) = when (hint) {
        Swipe.TODAY -> stringResource(R.string.deck_today) to MaterialTheme.colorScheme.primary
        Swipe.NOT_TODAY -> stringResource(R.string.deck_not_today) to MaterialTheme.colorScheme.tertiary
        Swipe.LET_GO -> stringResource(R.string.action_let_go) to MaterialTheme.colorScheme.outline
        null -> "" to Color.Transparent
    }
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list?.let { ListDot(Color(it.color), size = 10.dp) }
                    Text(
                        listOfNotNull(list?.name, dueText(context, task, today)).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    PutOffChip(task.rescheduleCount)
                }
                Text(
                    task.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = hintColor.copy(alpha = 0.15f),
                contentColor = hintColor,
                modifier = Modifier.align(Alignment.BottomEnd).alpha(if (hint == null) 0f else 1f),
            ) {
                Text(hintText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
}

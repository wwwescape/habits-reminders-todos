package com.wwwescape.habitsreminderstodos.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.settings.FunSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Something worth celebrating, from the view model. */
sealed interface Celebration {
    /** Ticked a task or logged a habit: a small burst where the finger was, in [colorArgb]. */
    data class Burst(val colorArgb: Int?) : Celebration

    /** Everything planned for today is settled. [streak] counts days in a row of that. */
    data class DayDone(val streak: Int) : Celebration

    /** A habit's streak just reached [count] days, weeks or months. */
    data class Milestone(val title: String, val count: Int, val unitRes: Int) : Celebration
}

/** The soft tick on finishing: one tiny bundled clip, played only when the ringer is on. */
private class CompletionSound(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val tick = pool.load(context, R.raw.tick, 1)

    fun play() {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        pool.play(tick, 0.6f, 0.6f, 1, 0, 1f)
    }

    fun release() = pool.release()
}

/** One piece of confetti: where it heads, how fast, and how it looks. */
private class Piece(val angle: Float, val speed: Float, val spin: Float, val size: Float, val color: Color, val wide: Boolean)

private class Shower(val origin: Offset, val pieces: List<Piece>, val durationMillis: Int) {
    val progress = Animatable(0f)
}

/**
 * Wraps the app: remembers where the last touch was, and draws the celebrations over everything.
 * Nothing runs between celebrations: the confetti is composed only while it falls (about a second),
 * then removed, so it costs no battery at rest.
 */
@Composable
fun CelebrationHost(events: Flow<Celebration>, settings: FunSettings, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    // The theme as it is now, even if it changed after this started listening.
    val scheme by rememberUpdatedState(MaterialTheme.colorScheme)
    val current by rememberUpdatedState(settings)
    // Where the finger last went down, read only when a burst starts: not state, so no redraws.
    val lastTouch = remember { floatArrayOf(Float.NaN, Float.NaN) }
    val showers = remember { mutableStateListOf<Shower>() }
    var moment by remember { mutableStateOf<Celebration?>(null) }
    var screen by remember { mutableStateOf(Size.Zero) }
    val sound = remember(settings.completionSound) { if (settings.completionSound) CompletionSound(context.applicationContext) else null }
    DisposableEffect(sound) { onDispose { sound?.release() } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun animationsOn(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    /** [aim] is the direction in degrees (-90 is straight up), [spread] how far either side. */
    fun shower(origin: Offset, count: Int, spread: Float, speed: Float, durationMillis: Int, colors: List<Color>, aim: Float = -90f) {
        val random = Random(System.nanoTime())
        val pieces = List(count) {
            Piece(
                angle = (aim + (random.nextFloat() - 0.5f) * spread) * (Math.PI.toFloat() / 180f),
                speed = speed * (0.55f + random.nextFloat() * 0.6f),
                spin = (random.nextFloat() - 0.5f) * 1080f,
                size = 6f + random.nextFloat() * 7f,
                color = colors[random.nextInt(colors.size)],
                wide = random.nextBoolean(),
            )
        }
        val shower = Shower(origin, pieces, durationMillis)
        showers += shower
        scope.launch {
            shower.progress.animateTo(1f, tween(durationMillis, easing = LinearEasing))
            showers -= shower
        }
    }

    LaunchedEffect(events) {
        events.collect { event ->
            val feel = current
            val palette = listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.primaryContainer, scheme.tertiaryContainer)
            val visuals = feel.celebrations && animationsOn() && screen != Size.Zero
            when (event) {
                is Celebration.Burst -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    sound?.play()
                    if (visuals) {
                        val origin = if (lastTouch[0].isNaN()) Offset(screen.width / 2, screen.height * 0.6f) else Offset(lastTouch[0], lastTouch[1])
                        val colors = event.colorArgb?.let { listOf(Color(it), Color(it)) + palette.take(2) } ?: palette
                        shower(origin, count = 22, spread = 150f, speed = 900f, durationMillis = 850, colors = colors)
                    }
                }
                is Celebration.DayDone, is Celebration.Milestone -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    sound?.play()
                    if (feel.celebrations) {
                        moment = event
                        if (visuals) {
                            // Two fountains from the bottom corners, meeting in the middle.
                            shower(Offset(0f, screen.height), 70, 40f, 2300f, 1700, palette, aim = -65f)
                            shower(Offset(screen.width, screen.height), 70, 40f, 2300f, 1700, palette, aim = -115f)
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { screen = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // Watches touches on the way down without taking them from anything.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull { it.pressed }?.let {
                            lastTouch[0] = it.position.x
                            lastTouch[1] = it.position.y
                        }
                    }
                }
            },
    ) {
        content()
        if (showers.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gravity = 2600f
                showers.forEach { shower ->
                    val p = shower.progress.value
                    val t = p * shower.durationMillis / 1000f
                    val alpha = (1f - p * p).coerceIn(0f, 1f)
                    shower.pieces.forEach { piece ->
                        val x = shower.origin.x + cos(piece.angle) * piece.speed * t
                        val y = shower.origin.y + sin(piece.angle) * piece.speed * t + gravity * t * t / 2
                        val w = if (piece.wide) piece.size * 1.6f else piece.size
                        rotate(piece.spin * t, pivot = Offset(x, y)) {
                            drawRect(piece.color.copy(alpha = alpha), topLeft = Offset(x - w / 2, y - piece.size / 2), size = Size(w, piece.size))
                        }
                    }
                }
            }
        }
        CelebrationCard(moment, onDismiss = { moment = null })
    }
}

/** The big moments: the plan done, or a streak milestone. Goes by itself after a few seconds. */
@Composable
private fun BoxScope.CelebrationCard(moment: Celebration?, onDismiss: () -> Unit) {
    // Kept while the card fades out, so it doesn't empty first.
    var shown by remember { mutableStateOf<Celebration?>(null) }
    if (moment != null && moment != shown) shown = moment
    // A fresh line each time, so it doesn't go stale.
    val lines = androidx.compose.ui.res.stringArrayResource(
        if (shown is Celebration.Milestone) R.array.milestone_lines else R.array.day_done_lines,
    )
    val line = remember(shown) { lines.random() }
    LaunchedEffect(moment) {
        if (moment != null) {
            delay(3_200)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = moment != null,
        enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.7f),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.Center),
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .padding(32.dp)
                .widthIn(max = 360.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            ) {
                val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
                when (val m = shown) {
                    is Celebration.DayDone -> {
                        Text("🎉", style = MaterialTheme.typography.displayMedium)
                        Text(line, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = onContainer, textAlign = TextAlign.Center)
                        if (m.streak > 1) {
                            Text(
                                androidx.compose.ui.res.pluralStringResource(R.plurals.commitment_streak, m.streak, m.streak),
                                style = MaterialTheme.typography.bodyLarge,
                                color = onContainer,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    is Celebration.Milestone -> {
                        Text("🏆", style = MaterialTheme.typography.displayMedium)
                        Text(
                            androidx.compose.ui.res.pluralStringResource(m.unitRes, m.count, m.count, m.title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = onContainer,
                            textAlign = TextAlign.Center,
                        )
                        Text(line, style = MaterialTheme.typography.bodyLarge, color = onContainer, textAlign = TextAlign.Center)
                    }
                    else -> Unit
                }
            }
        }
    }
}

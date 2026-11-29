package com.better_video_player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.better_video_player.ui.Palette
import kotlin.math.abs
import kotlin.math.roundToInt

const val MAX_VOLUME = 200

// Vessel's own volume, 0 to 200 percent, as the desktop's slider: past the tick at 100% the
// sound is amplified (and may distort), and that part is orange. Sticks to 100% when dragged
// close to it.
//
// It takes the finger as soon as it touches: the video around it swipes to seek, minimize and
// leave full screen, which a slightly slanted drag would otherwise set off. `onHeld` says
// while a finger is on it, so the controls aren't hidden from under it.
@Composable
fun VolumeSlider(volume: Int, onChange: (Int) -> Unit, onHeld: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange)
    val held by rememberUpdatedState(onHeld)
    Box(
        modifier
            .height(40.dp)
            // For TalkBack, which can't see what's drawn or drag it.
            .semantics {
                contentDescription = "Volume"
                stateDescription = "$volume percent"
                progressBarRangeInfo = ProgressBarRangeInfo(volume.toFloat(), 0f..MAX_VOLUME.toFloat(), MAX_VOLUME / 10 - 1)
                setProgress { target ->
                    change(target.roundToInt().coerceIn(0, MAX_VOLUME))
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held(true)
                    try {
                        change(volumeAt(down.position.x, size.width, 8.dp.toPx()))
                        while (true) {
                            val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            finger.consume()
                            if (!finger.pressed) break
                            change(volumeAt(finger.position.x, size.width, 8.dp.toPx()))
                        }
                    } finally {
                        held(false)
                    }
                }
            }
    ) {
        // Inset by the thumb's size, so it isn't cut off at either end.
        Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            val h = 4.dp.toPx()
            val y = size.height / 2 - h / 2
            val r = CornerRadius(h / 2)
            val at = size.width * volume / MAX_VOLUME
            val full = size.width * 100 / MAX_VOLUME
            drawRoundRect(Palette.track, Offset(0f, y), Size(size.width, h), r)
            drawRoundRect(Palette.accent, Offset(0f, y), Size(minOf(at, full), h), r)
            if (at > full) drawRect(Palette.boost, Offset(full, y), Size(at - full, h))
            // The tick where amplifying starts.
            drawRect(Palette.textPrimary, Offset(full - 1.dp.toPx(), size.height / 2 - 6.dp.toPx()), Size(2.dp.toPx(), 12.dp.toPx()))
            drawCircle(if (volume > 100) Palette.boost else Palette.accent, 7.dp.toPx(), Offset(at, size.height / 2))
        }
    }
}

private fun volumeAt(x: Float, width: Int, inset: Float): Int {
    val fraction = ((x - inset) / (width - inset * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val volume = (fraction * MAX_VOLUME).roundToInt()
    return if (abs(volume - 100) < 5) 100 else volume
}

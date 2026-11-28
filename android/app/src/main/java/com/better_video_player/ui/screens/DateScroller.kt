package com.better_video_player.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.better_video_player.ui.AppIcon
import com.better_video_player.ui.AppIcons
import com.better_video_player.ui.Metrics
import com.better_video_player.ui.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ThumbHeight = 48.dp
private val HandleWidth = 36.dp

// A handle that comes out from the grid's right-hand edge while it's scrolled, as in Glide:
// grab it to get a long way quickly, with `label` (the month of the videos at the top, while
// they're sorted by date) said beside it. It goes again a moment after, leaving the videos
// under it to tap, and is only there when there are a few screenfuls to get through.
@Composable
fun DateScroller(state: LazyGridState, label: String, bottomPadding: Dp, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    // While dragged, the handle goes where the finger is, rather than where the grid has got to.
    var heldFraction by remember { mutableFloatStateOf(0f) }
    // What was said last: faded out rather than gone at once.
    var said by remember { mutableStateOf("") }

    // Read through derivedStateOf, so that only a change in these redraws the handle, not
    // every step of a scroll.
    val total by remember(state) { derivedStateOf { state.layoutInfo.totalItemsCount } }
    val visible by remember(state) { derivedStateOf { state.layoutInfo.visibleItemsInfo.size } }
    val needed = visible > 0 && total > visible * 3
    val gridFraction by remember(state) {
        derivedStateOf {
            val i = state.layoutInfo
            val last = (i.totalItemsCount - i.visibleItemsInfo.size).coerceAtLeast(1)
            (state.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
        }
    }

    // Out while scrolled (or held), and for a moment after.
    val active = state.isScrollInProgress || dragging
    LaunchedEffect(active) {
        if (active) shown = true else {
            delay(1200)
            shown = false
        }
    }
    LaunchedEffect(active, label) {
        if (active) said = label
    }

    // How many items are on screen changes along the way (headings, rows half shown), so the
    // handle, once there, isn't taken away in the middle of a scroll or a drag.
    var there by remember { mutableStateOf(false) }
    LaunchedEffect(needed, active) {
        if (needed) there = true else if (!active) there = false
    }
    if (!there) return
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(200), label = "scroller")

    BoxWithConstraints(modifier.fillMaxSize().padding(bottom = bottomPadding + 8.dp)) {
        val density = LocalDensity.current
        val travel = with(density) { (maxHeight - ThumbHeight).toPx() }.coerceAtLeast(0f)
        val fraction = if (dragging) heldFraction else gridFraction
        val thumbY = (fraction * travel).roundToInt()
        // Read afresh by the drag, which mustn't restart (and so let go) as the grid changes.
        val travelNow by rememberUpdatedState(travel)
        val lastIndex by rememberUpdatedState((total - visible).coerceAtLeast(0))

        Row(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, thumbY) }.alpha(alpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (said.isNotEmpty()) {
                Box(
                    Modifier.padding(end = 8.dp).shadow(8.dp, RoundedCornerShape(Metrics.radiusArt))
                        .background(Palette.surfaceHigh, RoundedCornerShape(Metrics.radiusArt))
                        .border(1.dp, Palette.borderSoft, RoundedCornerShape(Metrics.radiusArt))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(said, color = Palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            val grab = if (shown || dragging) Modifier.pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        heldFraction = gridFraction
                        dragging = true
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        if (travelNow <= 0f) return@detectVerticalDragGestures
                        heldFraction = (heldFraction + amount / travelNow).coerceIn(0f, 1f)
                        val target = (heldFraction * lastIndex).roundToInt()
                        scope.launch { state.scrollToItem(target) }
                    },
                )
            } else Modifier
            val shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
            Box(
                Modifier.size(HandleWidth, ThumbHeight).shadow(6.dp, shape)
                    .background(if (dragging) Palette.accent else Palette.surfaceHigh, shape).then(grab),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(AppIcons.unfoldMore, tint = if (dragging) Palette.accentText else Palette.textPrimary, size = 22.dp)
            }
        }
    }
}

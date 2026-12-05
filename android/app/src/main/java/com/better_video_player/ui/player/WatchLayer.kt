@file:androidx.annotation.OptIn(UnstableApi::class)

package com.better_video_player.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.better_video_player.LocalInPictureInPicture
import com.better_video_player.MainActivity
import androidx.compose.ui.layout.boundsInWindow
import com.better_video_player.Queue
import com.better_video_player.VesselViewModel
import com.better_video_player.data.Video
import com.better_video_player.data.codecName
import com.better_video_player.data.dateText
import com.better_video_player.data.formatTime
import com.better_video_player.data.sizeText
import com.better_video_player.ui.AppIcon
import com.better_video_player.ui.AppIcons
import com.better_video_player.ui.IconBtn
import com.better_video_player.ui.Metrics
import com.better_video_player.ui.Palette
import com.better_video_player.ui.PillButton
import com.better_video_player.ui.TextAction
import androidx.compose.foundation.border
import com.better_video_player.ui.VideoCard
import com.better_video_player.ui.VideoRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Where the player is: the watch page, the mini player above the tabs, or full screen.
// Kept by the app, so the pages can open and expand it.
@Stable
class WatchState {
    // 0 = watch page, 1 = mini player; follows the finger while swiping.
    val mini = Animatable(0f)
    var full by mutableStateOf(false)
    // 0 = where the video sits on the page, 1 = filling the screen. Follows `full` with an
    // animation, and the finger while the video is swiped up into full screen (or down out of it).
    val fullProgress = Animatable(0f)
    // The mini player swiped sideways, in pixels: it follows the finger, fading.
    var dismissX by mutableFloatStateOf(0f)
    var controlsShown by mutableStateOf(true)
    // Bumped by anything that should keep the controls up a while longer.
    var activity by mutableIntStateOf(0)
    // The skip in progress: which side (-1 back, 1 forward), and how far so far.
    var seekSide by mutableIntStateOf(0)
    var seekTotal by mutableIntStateOf(0)
    // The screen's brightness for Vessel's window while the video is open (not the mini player),
    // 0.01 to 1, set with the sun button; -1 leaves it to the phone. A button rather than a
    // swipe, as in VLC, so it can't be changed by accident.
    var brightness by mutableFloatStateOf(-1f)
    // A brief pill at the top of the video saying what just changed.
    var flashText by mutableStateOf("")
    var settingsOpen by mutableStateOf(false)
    // The volume or brightness slider, in place of the time under the video (one at a time).
    var volumeOpen by mutableStateOf(false)
    var brightnessOpen by mutableStateOf(false)
    // A finger is on one of them: the controls stay meanwhile.
    var volumeHeld by mutableStateOf(false)
    // The subtitle timing panel (SubtitleTimingPanel), over the top of the video.
    var timingOpen by mutableStateOf(false)
    // A finger is dragging the player, which started out as the mini player or not. Its layout
    // keeps that shape until the finger lifts, so the drag's own handler isn't removed halfway.
    var dragging by mutableStateOf(false)
    var dragFromMini by mutableStateOf(false)

    val isMini: Boolean get() = mini.value > 0.5f && !full
    // Laid out as the mini player: as when the drag began, while one is going on.
    val miniLayout: Boolean get() = if (dragging) dragFromMini && !full else isMini

    suspend fun expand() = mini.animateTo(0f, tween(320))
    suspend fun minimize() {
        full = false
        mini.animateTo(1f, tween(320))
    }

    fun wake() {
        controlsShown = true
        activity++
    }
}

private val MiniHeight = 64.dp

// The player, laid over the whole app, as on the desktop and in YouTube's app. One video
// moves smoothly between the watch page (video on top, its details, the rest of its folder
// and more videos below), the mini player above the tabs, and full screen.
// Swipe the video down for the mini player and up for full screen (it grows with the finger);
// swipe the mini player up (or tap it) to bring the watch page back, and down or sideways to
// close it.
@Composable
fun WatchLayer(vm: VesselViewModel, watch: WatchState, navHeight: Dp) {
    val video = vm.current.collectAsStateWithLifecycle().value ?: return
    val engine by vm.engine.collectAsStateWithLifecycle()
    val ui = rememberPlayerUiState(engine)
    val notice by vm.notice.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val countdown by vm.autoplayCountdown.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val skipSeconds by vm.settings.skipSeconds.collectAsStateWithLifecycle()
    val autoplay by vm.settings.autoplay.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val activity = LocalActivity.current
    // In a picture-in-picture window: just the video, filling it.
    val pip = LocalInPictureInPicture.current
    val pipSetting by vm.settings.pictureInPicture.collectAsStateWithLifecycle()
    var videoBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val picture by vm.picture.collectAsStateWithLifecycle()
    val subtitleStyle by vm.settings.subtitleStyle.collectAsStateWithLifecycle()
    val foundSubtitles by vm.foundSubtitles.collectAsStateWithLifecycle()
    val seekPreview = rememberSeekPreview(video)

    // A new video opens on the watch page (from the mini player, it grows into it).
    LaunchedEffect(video.key) {
        watch.dismissX = 0f
        watch.timingOpen = false
        watch.wake()
        if (!watch.full) watch.expand()
    }

    // Controls hide after a few seconds of playing untouched.
    LaunchedEffect(watch.controlsShown, watch.activity, ui.isPlaying, watch.settingsOpen, watch.volumeHeld) {
        if (watch.controlsShown && ui.isPlaying && !watch.settingsOpen && !watch.volumeHeld) {
            delay(3000)
            watch.controlsShown = false
        }
    }
    // The volume slider goes away with the controls.
    LaunchedEffect(watch.controlsShown) {
        if (!watch.controlsShown) {
            watch.volumeOpen = false
            watch.brightnessOpen = false
        }
    }
    // Skips in quick succession add up on one bubble.
    LaunchedEffect(watch.seekSide, watch.seekTotal) {
        if (watch.seekSide != 0) {
            delay(800)
            watch.seekSide = 0
            watch.seekTotal = 0
        }
    }
    // The engine changed by itself (ExoPlayer couldn't play it): say so briefly.
    LaunchedEffect(notice) {
        if (notice.isNotEmpty()) {
            watch.flashText = notice
            vm.clearNotice()
        }
    }
    LaunchedEffect(watch.flashText) {
        if (watch.flashText.isNotEmpty()) {
            delay(1200)
            watch.flashText = ""
        }
    }

    // The screen stays on while a video plays.
    val view = LocalView.current
    DisposableEffect(ui.isPlaying) {
        view.keepScreenOn = ui.isPlaying
        onDispose { view.keepScreenOn = false }
    }

    val portraitVideo = ui.videoHeight > ui.videoWidth || (ui.videoWidth == 0 && video.portrait)
    // Leaving the app while a video plays shrinks it into a floating window (if allowed).
    LaunchedEffect(pipSetting, ui.isPlaying, ui.videoWidth, ui.videoHeight, videoBounds) {
        // Once the video stops moving: not on every frame of a swipe or an animation (each is a call to the system).
        delay(150)
        (activity as? MainActivity)?.updatePictureInPicture(pipSetting && ui.isPlaying, ui.videoWidth, ui.videoHeight, videoBounds)
    }
    DisposableEffect(Unit) {
        onDispose {
            (activity as? MainActivity)?.updatePictureInPicture(false, 0, 0, null)
        }
    }

    // However full screen was entered or left (a swipe, the button, a double tap, turning the
    // phone, Back), the video grows into it or shrinks back onto the page, from wherever a
    // swipe left it.
    LaunchedEffect(watch.full) {
        watch.fullProgress.animateTo(if (watch.full) 1f else 0f, tween(300, easing = FastOutSlowInEasing))
    }

    FullScreenEffect(activity, watch.full, portraitVideo)
    ScreenBrightnessEffect(activity, if (!watch.isMini && !pip) watch.brightness else -1f)
    RotateToFullScreen(activity, watch, enabled = !watch.isMini && !portraitVideo && !pip)

    BackHandler(enabled = watch.full) { watch.full = false }
    BackHandler(enabled = !watch.full && !watch.isMini) { scope.launch { watch.minimize() } }
    // Back closes the timing panel first (the handler declared last is asked first).
    BackHandler(enabled = watch.timingOpen && !watch.isMini) { watch.timingOpen = false }

    // However the video closes (the close button, swiping the mini player away, deleting the
    // video that's playing), the next one starts at the phone's own brightness again. This
    // part of the player leaves the screen whenever there's no video, so that's the moment.
    DisposableEffect(Unit) {
        onDispose { watch.brightness = -1f }
    }

    fun close() {
        vm.close()
        watch.full = false
        scope.launch { watch.mini.snapTo(1f) }
    }

    fun seekBy(side: Int) {
        val from = engine.positionMs
        var target = (from + side * skipSeconds * 1000L).coerceAtLeast(0)
        // Not past the end, once that's known.
        if (ui.durationMs > 0) target = target.coerceAtMost(ui.durationMs)
        if (side != watch.seekSide) watch.seekTotal = 0
        watch.seekSide = side
        // What it really skipped: less than usual near the start or the end.
        watch.seekTotal += (abs(target - from) / 1000.0).roundToInt()
        vm.seekTo(target)
        ui.update()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val top = WindowInsets.statusBars.getTop(density).toFloat()
        val miniH = with(density) { MiniHeight.toPx() }
        val miniTop = h - with(density) { navHeight.toPx() } - miniH
        // The video is as wide as the screen, but leaves room for its details on a wide one.
        val watchRect = Rect(0f, top, w, top + min(w * 9 / 16, h * 0.6f))
        val miniRect = Rect(0f, miniTop, miniH * 16 / 9, miniTop + miniH)
        val dragRange = (miniRect.top - watchRect.top).coerceAtLeast(1f)
        val p = watch.mini.value

        // How far a swipe up (or down, in full screen) goes from the page to filling the screen.
        val fullRange = h * 0.4f

        // A phone held sideways in full screen has no page to shrink back onto: the page only
        // comes back once full screen ends and the screen turns upright again. Until then a
        // swipe down shrinks the video towards the middle, over black, rather than onto a
        // stretched sideways page. (Not in split screen, where the window can be wide anyway.)
        val pageTurnsUpright = activity != null && MainActivity.isPhone(activity) && w > h && !activity.isInMultiWindowMode
        val shrunkRect = Rect(w * 0.2f, h * 0.2f, w * 0.8f, h * 0.8f)

        // On the page (or between it and the mini player), grown towards the whole screen as
        // far as fullProgress says.
        fun videoRect(): Rect =
            if (pip) Rect(0f, 0f, w, h)
            else lerp(
                if (pageTurnsUpright) shrunkRect else lerp(watchRect, miniRect, watch.mini.value).translate(watch.dismissX, 0f),
                Rect(0f, 0f, w, h), watch.fullProgress.value,
            )

        // Called when a swipe on the video (or the mini player) ends.
        fun finishSwipe(axis: Int, delta: Offset, velocity: Offset, startMini: Float) {
            val far = with(density) { 60.dp.toPx() }
            val fast = with(density) { 900.dp.toPx() }
            scope.launch {
                when {
                    axis == 1 && startMini > 0.5f && !watch.full -> {
                        // Thrown far or fast enough: off it goes, the way it was swiped.
                        val away = abs(delta.x) > w * 0.35f || abs(velocity.x) > fast
                        if (away) {
                            val side = if ((if (abs(velocity.x) > fast) velocity.x else delta.x) < 0) -1 else 1
                            Animatable(watch.dismissX).animateTo(side * w, tween(200)) { watch.dismissX = value }
                            close()
                        } else {
                            Animatable(watch.dismissX).animateTo(0f, tween(200)) { watch.dismissX = value }
                        }
                    }
                    axis != 2 -> {}
                    // Out of full screen (the animation follows `full`), or back to filling it.
                    watch.full ->
                        if (delta.y > far || velocity.y > fast) watch.full = false
                        else watch.fullProgress.animateTo(1f, tween(200))
                    startMini < 0.5f && (delta.y < -far || velocity.y < -fast) -> {
                        watch.mini.snapTo(0f)
                        watch.full = true
                    }
                    startMini < 0.5f -> {
                        // Pulled up a little, not far enough: settle back onto the page.
                        if (watch.fullProgress.value > 0f) launch { watch.fullProgress.animateTo(0f, tween(200)) }
                        if (watch.mini.value > 0.3f || velocity.y > fast) watch.minimize() else watch.expand()
                    }
                    delta.y > far * 0.8f -> close()
                    else -> if (watch.mini.value < 0.8f || velocity.y < -fast) watch.expand() else watch.minimize()
                }
            }
        }

        // Swipes, followed in window coordinates since the video moves under the finger.
        // Sideways swipes only move the mini player (to close it); on the video they do nothing.
        val swipeModifier = Modifier.swipes(watch, onSwipe = { axis, delta, startMini ->
            when {
                axis == 1 -> if (startMini > 0.5f && !watch.full) watch.dismissX = delta.x
                // Down in full screen: the video shrinks back towards its place on the page.
                watch.full -> scope.launch { watch.fullProgress.snapTo(1f - (delta.y / fullRange).coerceIn(0f, 1f)) }
                else -> scope.launch {
                    watch.mini.snapTo((startMini + delta.y / dragRange).coerceIn(0f, 1f))
                    // Up from the watch page: the video grows towards full screen under the finger.
                    if (startMini < 0.5f) watch.fullProgress.snapTo((-delta.y / fullRange).coerceIn(0f, 1f))
                }
            }
        }, onEnd = ::finishSwipe)

        // --- The watch page ----------------------------------------------------
        // Still drawn while the video grows into full screen or shrinks out of it, under the
        // black that fades in behind the video.
        if (!pip && !pageTurnsUpright && p < 1f && watch.fullProgress.value < 1f) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = 1f - watch.mini.value }
                    .background(Palette.background)
                    .blockTouches()
            )
            WatchDetails(
                vm, video, ui, queue, suggestions,
                Modifier.fillMaxSize()
                    .padding(top = with(density) { watchRect.bottom.toDp() })
                    .graphicsLayer {
                        alpha = (1f - watch.mini.value * 1.6f).coerceAtLeast(0f)
                        translationY = watch.mini.value * 80.dp.toPx()
                    },
            )
        }
        if (pip || pageTurnsUpright || watch.fullProgress.value > 0f) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = if (pip || pageTurnsUpright) 1f else watch.fullProgress.value }
                    .background(Color.Black)
                    .then(if (watch.full || pip || pageTurnsUpright) Modifier.blockTouches() else Modifier)
            )
        }

        // --- The mini player's bar ----------------------------------------------
        if (!watch.full && !pip && (p > 0.5f || watch.miniLayout)) {
            Box(
                Modifier
                    .placeAt { Rect(0f, miniTop, w, miniTop + miniH) }
                    .graphicsLayer {
                        translationX = watch.dismissX
                        alpha = ((watch.mini.value - 0.5f) * 2f).coerceAtLeast(0f) * (1f - min(1f, abs(watch.dismissX) / w))
                    }
                    .background(Palette.surfaceHigh)
                    .then(swipeModifier)
                    .clickable { scope.launch { watch.expand() } }
            ) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(MiniHeight * 16 / 9 + 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(video.title, color = Palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                             maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(queue?.name ?: video.folderName, color = Palette.textSecondary, fontSize = 12.sp,
                             maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconBtn(if (ui.isPlaying) AppIcons.pause else if (ui.ended) AppIcons.replay else AppIcons.play,
                            onClick = { vm.togglePlay() }, contentDescription = "Play or pause")
                    IconBtn(AppIcons.close, onClick = ::close, contentDescription = "Close")
                }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(ui.progress).height(2.dp).background(Palette.accent))
            }
        }

        // --- The video -----------------------------------------------------------
        Box(
            Modifier
                .placeAt(::videoRect)
                .onGloballyPositioned { c ->
                    // Where the video is, so a picture-in-picture window grows out of it.
                    val b = c.boundsInWindow()
                    videoBounds = android.graphics.Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
                }
                .graphicsLayer { alpha = 1f - min(1f, abs(watch.dismissX) / w) }
                .background(Color.Black)
                .then(
                    if (watch.miniLayout || pip) Modifier
                    // Keyed on the engine too: seekBy reads it, and mpv may take over from ExoPlayer.
                    else swipeModifier.pointerInput(watch.full, skipSeconds, engine) {
                        // -1 for the left side (a double tap skips back), 1 for the right, 0 the middle.
                        fun sideOf(offset: Offset) =
                            if (offset.x < size.width * 0.35f) -1 else if (offset.x > size.width * 0.65f) 1 else 0
                        detectQuickTaps(
                            // On the sides a double tap skips, and is far more likely than in the
                            // middle: wait to see, so a skip doesn't flash the controls or close
                            // the timing panel. Not while a skip is going on, where each tap skips.
                            waitForSecond = { offset -> sideOf(offset).let { it != 0 && it != watch.seekSide } },
                            onTap = { offset ->
                                val side = sideOf(offset)
                                when {
                                    // Still tapping on one side after a double tap: keep skipping.
                                    watch.seekSide != 0 && side == watch.seekSide -> { seekBy(side); null }
                                    // A tap beside the timing panel closes it, as beside a menu.
                                    watch.timingOpen -> { watch.timingOpen = false; { watch.timingOpen = true } }
                                    watch.controlsShown -> { watch.controlsShown = false; { watch.controlsShown = true } }
                                    else -> { watch.wake(); { watch.controlsShown = false } }
                                }
                            },
                            onDoubleTap = { offset ->
                                when {
                                    offset.x < size.width * 0.35f -> seekBy(-1)
                                    offset.x > size.width * 0.65f -> seekBy(1)
                                    else -> watch.full = !watch.full
                                }
                            },
                        )
                    }
                )
        ) {
            VideoSurface(engine, picture = picture, subtitleStyle = subtitleStyle,
                         videoRatio = if (ui.videoWidth > 0 && ui.videoHeight > 0) ui.videoWidth.toFloat() / ui.videoHeight else 0f)

            if (error != null && !watch.isMini) {
                Text(error!!, Modifier.align(Alignment.Center).padding(24.dp), color = Palette.textSecondary,
                     fontSize = 14.sp, textAlign = TextAlign.Center)
            }

            if (!watch.isMini && !pip) {
                SeekBubble(watch, side = -1)
                SeekBubble(watch, side = 1)
                PlayerControls(vm, watch, ui, queue, countdown, autoplay, video, hasError = error != null, seekPreview,
                               onMinimize = { scope.launch { watch.minimize() } })
                foundSubtitles?.takeIf { it.videoKey == video.key }?.let { offer ->
                    FoundSubtitlesPrompt(offer.subtitles.first().name, Modifier.align(Alignment.BottomCenter).padding(bottom = if (watch.full) 72.dp else 28.dp),
                                         onAnswer = vm::answerFoundSubtitles)
                }
                if (ui.buffering && !watch.controlsShown)
                    CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Palette.accent, strokeWidth = 3.dp)
                if (watch.timingOpen) SubtitleTimingPanel(vm, watch, ui, Modifier.align(Alignment.TopCenter))
            }
            // While the controls are hidden on the watch page, a thin line still shows how far in.
            if (!watch.full && !pip && !watch.controlsShown && p < 0.2f && ui.durationMs > 0) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(ui.progress).height(2.dp).background(Palette.accent))
            }
        }

        if (watch.settingsOpen && !pip) PlayerSettingsSheet(vm, watch, ui, onDismiss = { watch.settingsOpen = false })
    }
}

// Lays a child out at a rectangle read at layout time, so the video can follow a swipe
// without recomposing every frame.
private fun Modifier.placeAt(rect: () -> Rect): Modifier = layout { measurable, _ ->
    val r = rect()
    val placeable = measurable.measure(
        Constraints.fixed(r.width.roundToInt().coerceAtLeast(0), r.height.roundToInt().coerceAtLeast(0))
    )
    layout(placeable.width, placeable.height) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
}

// Keeps touches from reaching the pages underneath.
private fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
}

// Sideways (axis 1) or up-and-down (axis 2) swipes, with the distance moved in window
// coordinates and the velocity at the end.
private fun Modifier.swipes(
    watch: WatchState,
    onSwipe: (axis: Int, delta: Offset, startMini: Float) -> Unit,
    onEnd: (axis: Int, delta: Offset, velocity: Offset, startMini: Float) -> Unit,
): Modifier = composed {
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val swipe by rememberUpdatedState(onSwipe)
    val end by rememberUpdatedState(onEnd)
    val lockDistance = with(LocalDensity.current) { 14.dp.toPx() }
    this
        .onGloballyPositioned { coords[0] = it }
        .pointerInput(Unit) {
            val tracker = VelocityTracker()
            var axis = 0
            var start = Offset.Zero
            var delta = Offset.Zero
            var startMini = 0f
            fun windowPos(local: Offset) = coords[0]?.takeIf { it.isAttached }?.localToWindow(local) ?: local
            try {
                detectDragGestures(
                    onDragStart = { local ->
                        watch.dragFromMini = watch.isMini
                        watch.dragging = true
                        tracker.resetTracking()
                        axis = 0
                        start = windowPos(local)
                        delta = Offset.Zero
                        startMini = watch.mini.value
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = windowPos(change.position)
                        tracker.addPosition(change.uptimeMillis, pos)
                        delta = pos - start
                        if (axis == 0 && delta.getDistance() > lockDistance)
                            axis = if (abs(delta.x) > abs(delta.y)) 1 else 2
                        if (axis != 0) swipe(axis, delta, startMini)
                    },
                    onDragEnd = {
                        watch.dragging = false
                        val v = tracker.calculateVelocity()
                        end(axis, delta, Offset(v.x, v.y), startMini)
                    },
                    onDragCancel = {
                        watch.dragging = false
                        end(axis, delta, Offset.Zero, startMini)
                    },
                )
            } finally {
                // The handler went away mid-drag (picture-in-picture, full screen): end it all the same,
                // or the player would stay laid out for a drag that never ends.
                if (watch.dragging) {
                    watch.dragging = false
                    end(axis, delta, Offset.Zero, startMini)
                }
            }
        }
}

// The "10 seconds" bubble for skipping: a circle's edge coming in from the side, with the total.
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SeekBubble(watch: WatchState, side: Int) {
    AnimatedVisibility(
        visible = watch.seekSide == side,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(200)),
        modifier = Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.38f),
    ) {
        val shape = if (side < 0) RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                    else RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
        Box(Modifier.fillMaxSize().background(Palette.pressed, shape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppIcon(if (side < 0) AppIcons.rewind else AppIcons.forward, size = 30.dp)
                Text("${watch.seekTotal} seconds", color = Palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// The phone's own brightness, 0 to 1, where the slider starts before Vessel has a level of its
// own, and goes back to after Reset. Null with automatic brightness on: the saved setting then
// isn't what the screen shows, so there's no honest number to give.
// The setting doesn't run 0 to 255 everywhere: Xiaomi's goes to 2047 or 4095, for one. Android
// keeps each phone's top value in a system resource, read here, with 255 when it can't be found.
private fun phoneBrightness(activity: Activity?): Float? {
    val resolver = activity?.contentResolver ?: return null
    val auto = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    if (auto) return null
    val system = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
    if (system < 0) return null
    val res = android.content.res.Resources.getSystem()
    @android.annotation.SuppressLint("DiscouragedApi")
    val id = res.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
    val max = (if (id != 0) runCatching { res.getInteger(id) }.getOrNull() else null)?.takeIf { it > 0 } ?: 255
    return (system.toFloat() / max).coerceIn(0.01f, 1f)
}

// Vessel's window at `level` brightness (0 to 1), or at the phone's own when -1. Only the
// window's setting changes, never the phone's, so it needs no permission and comes undone by
// itself when Vessel is left; the mini player hands it back to the phone too.
@Composable
private fun ScreenBrightnessEffect(activity: Activity?, level: Float) {
    if (activity == null) return
    DisposableEffect(level) {
        fun apply(value: Float) {
            val window = activity.window
            window.attributes = window.attributes.apply { screenBrightness = value }
        }
        apply(if (level >= 0f) level else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        onDispose { apply(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
}

// "Subtitles found" over the video, the first time it's opened (as on the desktop): a
// subtitle file next to it, to turn on, or not; the answer is remembered.
@Composable
private fun FoundSubtitlesPrompt(name: String, modifier: Modifier, onAnswer: (Boolean) -> Unit) {
    Row(
        modifier.padding(horizontal = 12.dp).background(Color(0xF21C1C1C), RoundedCornerShape(14.dp))
            .border(1.dp, Palette.border, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(AppIcons.subtitles, tint = Palette.accent, size = 20.dp)
        Column(Modifier.weight(1f, fill = false).padding(start = 10.dp, end = 4.dp)) {
            Text("Subtitles found", color = Palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(name, color = Palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextAction("No thanks", { onAnswer(false) })
        TextAction("Turn on", { onAnswer(true) })
    }
}

// Play/pause, previous/next, time, seek bar, full screen and settings, over the video.
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PlayerControls(
    vm: VesselViewModel,
    watch: WatchState,
    ui: PlayerUiState,
    queue: Queue?,
    countdown: Int,
    autoplay: Boolean,
    video: Video,
    hasError: Boolean,
    preview: SeekPreview,
    onMinimize: () -> Unit,
) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val picture by vm.picture.collectAsStateWithLifecycle()
    val volume by vm.volume.collectAsStateWithLifecycle()
    val muted by vm.muted.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val shown = watch.controlsShown || scrubbing != null || countdown > 0
    // Quick to come in, so a tap feels answered at once; slower to go, so it isn't abrupt.
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 90 else 200), label = "controls")
    val full = watch.full
    val bottomInset = if (full) 12.dp else 0.dp

    if (alpha > 0f) {
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
            Box(Modifier.fillMaxSize().background(Color(0x73000000)))

            // Top: down to the mini player (or out of full screen), the title, settings.
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = if (full) 12.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBtn(AppIcons.expandMore, onClick = { if (full) watch.full = false else onMinimize() }, iconSize = 28.dp,
                        enabled = shown, contentDescription = "Minimize")
                Text(if (full) video.title else "", Modifier.weight(1f), color = Palette.textPrimary, fontSize = 16.sp,
                     fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconBtn(AppIcons.settings, onClick = { watch.settingsOpen = true; watch.wake() }, enabled = shown,
                        tint = if (ui.speed != 1f || ui.repeat || !picture.isDefault) Palette.accent else Palette.textPrimary,
                        contentDescription = "Settings")
            }

            // Middle: previous, play/pause, next; or the "Up next" card while autoplay counts down.
            if (countdown > 0 && queue?.next != null) {
                UpNextCard(queue.next!!, countdown, Modifier.align(Alignment.Center),
                           onCancel = { vm.cancelAutoplay() }, onPlayNow = { vm.playNext() })
            } else if (!hasError) {
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (full) 40.dp else 24.dp)) {
                    IconBtn(AppIcons.skipPrevious, onClick = { vm.playPrevious(); watch.wake() }, iconSize = 30.dp, size = 48.dp,
                            enabled = shown && queue?.previous != null, contentDescription = "Previous video")
                    Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                        if (ui.buffering) {
                            CircularProgressIndicator(Modifier.size(48.dp), color = Palette.accent, strokeWidth = 3.dp)
                        } else {
                            Box(Modifier.size(60.dp).background(Palette.accent, CircleShape)
                                    .clickable(enabled = shown) { vm.togglePlay(); watch.wake() },
                                contentAlignment = Alignment.Center) {
                                AppIcon(if (ui.ended) AppIcons.replay else if (ui.isPlaying) AppIcons.pause else AppIcons.play,
                                        tint = Palette.accentText, size = 34.dp)
                            }
                        }
                    }
                    IconBtn(AppIcons.skipNext, onClick = { vm.playNext(); watch.wake() }, iconSize = 30.dp, size = 48.dp,
                            enabled = shown && queue?.next != null, contentDescription = "Next video")
                }
            }

            // Bottom: the time, volume and full screen; in full screen the seek bar sits above them.
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = bottomInset)) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, bottom = if (full) 0.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val silent = muted || volume == 0
                    if (watch.brightnessOpen) {
                        // Null: the phone sets it by itself (automatic brightness), so no number yet.
                        val known = if (watch.brightness >= 0f) watch.brightness else phoneBrightness(activity)
                        val level = known ?: 0.5f
                        Box(Modifier.weight(1f)) {
                            Row(Modifier.widthIn(max = 360.dp).align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                                BrightnessSlider(level, onChange = { watch.brightness = it; watch.wake() }, onHeld = { watch.volumeHeld = it },
                                                 modifier = Modifier.weight(1f))
                                Text(known?.let { "${(it * 100).roundToInt()}%" } ?: "Auto", Modifier.width(44.dp), color = Palette.textPrimary,
                                     fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
                                // Back to the phone's own brightness (only once Vessel has its own).
                                if (watch.brightness >= 0f)
                                    TextAction("Reset", { watch.brightness = -1f; watch.wake() })
                            }
                        }
                    } else if (watch.volumeOpen) {
                        val level = if (muted) 0 else volume
                        // Its share of the row, but no longer than is comfortable on a wide screen.
                        Box(Modifier.weight(1f)) {
                            Row(Modifier.widthIn(max = 320.dp).align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                                VolumeSlider(level, onChange = { vm.setVolume(it); watch.wake() }, onHeld = { watch.volumeHeld = it },
                                             modifier = Modifier.weight(1f))
                                Text("$level%", Modifier.width(44.dp), color = if (level > 100) Palette.boost else Palette.textPrimary,
                                     fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
                            }
                        }
                    } else {
                        val position = scrubbing?.let { it * ui.durationMs } ?: ui.positionMs.toFloat()
                        Text("${formatTime(position / 1000.0)} / ${formatTime(ui.durationMs / 1000.0)}",
                             color = Palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (!autoplay) {
                            Text("  •  Autoplay off", color = Palette.textSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    // Opens the brightness slider, or closes it again.
                    IconBtn(AppIcons.brightness,
                            onClick = { watch.brightnessOpen = !watch.brightnessOpen; watch.volumeOpen = false; watch.wake() },
                            enabled = shown, tint = if (watch.brightness >= 0f) Palette.accent else Palette.textPrimary,
                            contentDescription = "Brightness")
                    // The first tap opens the slider; with it open, the speaker mutes.
                    IconBtn(if (silent) AppIcons.volumeOff else AppIcons.volume,
                            onClick = {
                                if (watch.volumeOpen) vm.toggleMute() else watch.volumeOpen = true
                                watch.brightnessOpen = false
                                watch.wake()
                            },
                            enabled = shown, tint = if (!silent && volume > 100) Palette.boost else Palette.textPrimary,
                            contentDescription = if (!watch.volumeOpen) "Volume" else if (silent) "Unmute" else "Mute")
                    IconBtn(if (full) AppIcons.fullscreenExit else AppIcons.fullscreen, onClick = { watch.full = !full; watch.wake() },
                            enabled = shown, contentDescription = "Full screen")
                }
                if (full) {
                    SeekBar(
                        fraction = ui.progress,
                        buffered = if (ui.durationMs > 0) ui.bufferedMs.toFloat() / ui.durationMs else 0f,
                        showThumb = true,
                        onScrubStart = { vm.setScrubbing(true); watch.wake() },
                        onScrub = { f -> scrubbing = f; vm.seekTo((f * ui.durationMs).toLong()); watch.wake() },
                        onScrubEnd = { f -> vm.setScrubbing(false); vm.seekTo((f * ui.durationMs).toLong()); scrubbing = null; ui.update() },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    // On the watch page the seek bar runs along the video's bottom edge, half over it.
    if (!full && ui.durationMs > 0 && watch.mini.value < 0.2f && shown) {
        SeekBar(
            fraction = ui.progress,
            buffered = if (ui.durationMs > 0) ui.bufferedMs.toFloat() / ui.durationMs else 0f,
            showThumb = true,
            onScrubStart = { vm.setScrubbing(true); watch.wake() },
            onScrub = { f -> scrubbing = f; vm.seekTo((f * ui.durationMs).toLong()); watch.wake() },
            onScrubEnd = { f -> vm.setScrubbing(false); vm.seekTo((f * ui.durationMs).toLong()); scrubbing = null; ui.update() },
            modifier = Modifier.align(Alignment.BottomStart).offset(y = 14.dp),
        )
    }

    // While the seek bar is dragged: the frame there, above the thumb (as on the desktop).
    scrubbing?.let { f ->
        BoxWithConstraints(Modifier.matchParentSize()) {
            val bubble = if (full) 200.dp else 140.dp
            val x = (maxWidth * f - bubble / 2).coerceIn(8.dp, (maxWidth - bubble - 8.dp).coerceAtLeast(8.dp))
            SeekPreviewBubble(preview, (f * ui.durationMs).toLong(), ui.durationMs,
                              Modifier.align(Alignment.BottomStart).offset(x = x).padding(bottom = if (full) 84.dp else 22.dp)
                                  .width(bubble), width = bubble)
        }
    }

    // What just changed ("Speed 1.5×").
    if (watch.flashText.isNotEmpty()) {
        Text(watch.flashText,
             Modifier.align(Alignment.TopCenter).padding(top = if (full) 64.dp else 48.dp)
                 .background(Palette.badge, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
             color = Palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UpNextCard(next: Video, seconds: Int, modifier: Modifier, onCancel: () -> Unit, onPlayNow: () -> Unit) {
    Column(modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
           verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Up next in $seconds", color = Palette.textSecondary, fontSize = 13.sp)
        Text(next.title, color = Palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2,
             overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
            PillButton("Cancel", null, onCancel, soft = true)
            PillButton("Play now", AppIcons.play, onPlayNow)
        }
    }
}

// Below the video: its details, the rest of its folder (or the Play all list), more videos.
@Composable
private fun WatchDetails(
    vm: VesselViewModel,
    video: Video,
    ui: PlayerUiState,
    queue: Queue?,
    suggestions: List<Video>,
    modifier: Modifier,
) {
    val list = rememberLazyListState()
    val actions = com.better_video_player.ui.LocalAppActions.current
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(video.key) { list.scrollToItem(0) }

    LazyColumn(modifier, state = list, contentPadding = PaddingValues(top = 20.dp)) {
        item {
            Column(Modifier.padding(horizontal = Metrics.pagePadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(video.title, color = Palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                // Created: when it was recorded (a camera's tag, else the file's date). Added: when it arrived.
                val created = if (video.takenMs > 0) video.takenMs else video.modifiedMs
                Text(listOf(video.folderName, formatTime(ui.durationMs.coerceAtLeast(video.durationMs) / 1000.0),
                            if (created > 0) "Created ${dateText(created)}" else "",
                            if (video.addedMs > 0) "Added ${dateText(video.addedMs)}" else "")
                         .filter { it.isNotEmpty() }.joinToString("  •  "),
                     color = Palette.textSecondary, fontSize = 13.sp)
                // Save to a playlist (as beside the title on the desktop), and the video's menu.
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    PillButton("Save", AppIcons.playlistAdd, { actions.saveToPlaylist(video) }, soft = true)
                    if (video.id >= 0) PillButton("More", AppIcons.more, { actions.showVideoMenu(video) }, soft = true)
                }
                FileInfo(vm, video, ui)
            }
        }

        if (queue != null && queue.videos.size > 1) {
            item {
                QueueHeader(queue, queueOpen, onToggle = { queueOpen = !queueOpen })
            }
            if (queueOpen) {
                items(queue.videos, key = { "q" + it.key }) { v ->
                    VideoRow(v, durationTextOf(v), Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                             current = v.key == video.key, onClick = { vm.open(v) })
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item {
                Text("More videos", Modifier.padding(start = Metrics.pagePadding, top = 24.dp, bottom = 12.dp),
                     color = Palette.textPrimary, fontSize = Metrics.subsectionSize, fontWeight = FontWeight.Bold)
            }
            items(suggestions, key = { "s" + it.key }) { v ->
                VideoCard(v, v.folderName, Modifier.fillMaxWidth().padding(horizontal = Metrics.pagePadding, vertical = 6.dp),
                          onClick = { vm.open(v) })
            }
        }
        item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars).height(24.dp)) }
    }
}

private fun durationTextOf(v: Video) = com.better_video_player.data.durationText(v.durationMs)

// "MP4  •  H.264 (AVC)  •  1920 × 1080  •  30 fps  •  1.4 GB", and where the file is.
@Composable
private fun FileInfo(vm: VesselViewModel, video: Video, ui: PlayerUiState) {
    val type = video.fileName.substringAfterLast('.', "").uppercase()
    // "30 fps", "29.97 fps", "59.9 fps": with a dot, whatever the phone's language.
    val fps = ui.frameRate.takeIf { it > 0 }?.let { f ->
        "%.2f".format(java.util.Locale.ROOT, f).trimEnd('0').trimEnd('.') + " fps"
    } ?: ""
    val width = if (ui.videoWidth > 0) ui.videoWidth else video.width
    val height = if (ui.videoHeight > 0) ui.videoHeight else video.height
    val details = listOf(type, ui.videoCodec, if (width > 0) "$width × $height" else "", fps, sizeText(video.size),
                         // Which engine is playing it, when it isn't the usual one.
                         if (ui.engine.name != "ExoPlayer") "Played by ${ui.engine.name}" else "")
        .filter { it.isNotEmpty() }.joinToString("  •  ")
    val location = vm.library.locationOf(video)

    Column(
        Modifier.padding(top = 8.dp).fillMaxWidth().background(Palette.surfaceHigh, RoundedCornerShape(Metrics.radiusArt)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(video.fileName, color = Palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(details, color = Palette.textSecondary, fontSize = 13.sp)
        if (location.isNotEmpty()) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppIcon(AppIcons.folderOpen, tint = Palette.accent, size = 16.dp)
                Text(location, color = Palette.accent, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// The folder (or Play all list), as on YouTube's playlist panel: folded to what's next, or open.
@Composable
private fun QueueHeader(queue: Queue, open: Boolean, onToggle: () -> Unit) {
    Column(
        Modifier.padding(start = Metrics.pagePadding, end = Metrics.pagePadding, top = 20.dp, bottom = 4.dp)
            .fillMaxWidth()
            .background(Palette.surface, RoundedCornerShape(Metrics.radiusArt))
            .clickable(onClick = onToggle)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (queue.playlist) (if (queue.shuffled) "Shuffle: " else "Play all: ") + queue.name else queue.name,
                     color = Palette.textPrimary, fontSize = Metrics.subsectionSize, fontWeight = FontWeight.Bold,
                     maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (open || queue.next == null) "${queue.index + 1} / ${queue.videos.size}"
                    else "Next: ${queue.next!!.title}  •  ${queue.index + 1} / ${queue.videos.size}",
                    color = Palette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            AppIcon(AppIcons.expandMore, Modifier.graphicsLayer { rotationZ = if (open) 180f else 0f }.padding(8.dp), tint = Palette.textSecondary)
        }
    }
}

// Like detectTapGestures, but a single tap can act the moment the finger lifts. detectTapGestures
// holds every tap back for about 300 ms to see whether a second one follows, which made the
// controls feel slow to appear. Where `waitForSecond` says a double tap is likely, the tap waits
// as before; elsewhere it's handled at once, and if a second tap does follow, what the first one
// did (the undo `onTap` hands back) is put back before the double tap is reported.
private suspend fun PointerInputScope.detectQuickTaps(
    waitForSecond: (Offset) -> Boolean,
    onTap: (Offset) -> (() -> Unit)?,
    onDoubleTap: (Offset) -> Unit,
) = awaitEachGesture {
    awaitFirstDown()
    // Null when a swipe took the gesture over (it consumes the movement), a button under the
    // finger took the tap, or the finger left.
    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
    up.consume()
    val waiting = waitForSecond(up.position)
    val undo = if (waiting) null else onTap(up.position)
    // The second tap is read before the controls over the video get it (the Initial pass), and
    // its lift is consumed there: the first tap may just have shown them, and the second one
    // belongs to the double tap, not to whichever button is now under the finger.
    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    }
    val secondUp = second?.let { down ->
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            // Moved too far: a swipe, not a tap.
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            if (change.changedToUp()) return@let change
        }
        null
    }
    if (second == null || secondUp == null) {
        if (waiting) onTap(up.position)
        return@awaitEachGesture
    }
    secondUp.consume()
    undo?.invoke()
    onDoubleTap(second.position)
}

// Full screen: the system bars hide, and a landscape video turns the screen sideways.
@Composable
private fun FullScreenEffect(activity: Activity?, full: Boolean, portraitVideo: Boolean) {
    if (activity == null) return
    DisposableEffect(full, portraitVideo) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (full) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation =
                if (portraitVideo) MainActivity.normalOrientation(activity) else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = MainActivity.normalOrientation(activity)
        }
    }
}

// As on YouTube: turning the phone sideways on the watch page goes full screen, and turning it
// back upright leaves it. Only with auto-rotate on, and only once the phone has actually been
// turned the other way since the last change (so the full screen button isn't undone at once).
@Composable
private fun RotateToFullScreen(activity: Activity?, watch: WatchState, enabled: Boolean) {
    val context = LocalContext.current
    if (activity == null || !MainActivity.isPhone(activity)) return
    val active by rememberUpdatedState(enabled)
    DisposableEffect(Unit) {
        var armed = false
        var lastFull = watch.full
        // Read once and then followed: the sensor fires many times a second, and each read is a
        // call into another process.
        fun readAutoRotate() = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        var autoRotate = readAutoRotate()
        val rotationObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                autoRotate = readAutoRotate()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, rotationObserver)
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees == ORIENTATION_UNKNOWN || !active) return
                if (!autoRotate) return
                if (watch.full != lastFull) {
                    lastFull = watch.full
                    armed = false
                }
                val landscape = degrees in 65..115 || degrees in 245..295
                val upright = degrees <= 25 || degrees >= 335
                if (!watch.full) {
                    if (upright) armed = true
                    else if (landscape && armed) {
                        watch.full = true
                        lastFull = true
                        armed = false
                    }
                } else {
                    if (landscape) armed = true
                    else if (upright && armed) {
                        watch.full = false
                        lastFull = false
                        armed = false
                    }
                }
            }
        }
        listener.enable()
        onDispose {
            listener.disable()
            context.contentResolver.unregisterContentObserver(rotationObserver)
        }
    }
}

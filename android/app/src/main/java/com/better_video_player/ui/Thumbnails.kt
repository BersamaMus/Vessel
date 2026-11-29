package com.better_video_player.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.better_video_player.data.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Thumbnails come from Android's own cache (MediaStore makes and keeps one per video), read a
// few at a time and kept in memory while they're on screen or nearby. For the videos Android
// can't thumbnail, or only with a black picture (it takes a frame near the start, where films
// and episodes often fade in), mpv makes one from further in (see MpvThumbnailer).
object Thumbnails {
    private val io = Dispatchers.IO.limitedParallelism(4)

    // Makes a thumbnail file when Android can't, or makes a black one: set by the view model.
    @Volatile var fallback: (suspend (Video) -> File?)? = null

    // Videos whose thumbnail couldn't be made (a broken file): not asked for again.
    private val failed = HashSet<String>()

    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    // Also changes when the file does, so an edited video gets a new thumbnail.
    private fun keyOf(video: Video) = "${video.uri}#${video.modifiedMs}"

    fun cached(video: Video): ImageBitmap? = cache.get(keyOf(video))

    fun hasFailed(video: Video): Boolean = synchronized(failed) { keyOf(video) in failed }

    // `meanwhile` is given Android's black picture to show while a better one is made.
    suspend fun load(context: Context, video: Video, meanwhile: (ImageBitmap) -> Unit = {}): ImageBitmap? {
        val key = keyOf(video)
        cache.get(key)?.let { return it }
        if (hasFailed(video)) return null
        return withContext(io) {
            val own = try {
                context.contentResolver.loadThumbnail(video.uri, Size(512, 288), null)
            } catch (_: Exception) {
                null
            }
            val black = own != null && isBlack(own)
            if (own != null && black) meanwhile(own.asImageBitmap())
            // If mpv can't do better than a black one, the black one stays.
            val image = (if (own == null || black) fromFallback(video) ?: own else own)?.asImageBitmap()
            if (image != null) cache.put(key, image) else synchronized(failed) { failed += key }
            image
        }
    }

    private suspend fun fromFallback(video: Video): Bitmap? =
        fallback?.invoke(video)?.let { file -> BitmapFactory.decodeFile(file.path) }

    // Whether next to nothing in the picture is brighter than a very dark grey. Judged from a
    // grid of points, which is plenty to tell.
    private fun isBlack(picture: Bitmap): Boolean {
        // A picture held by the graphics chip can't be read from directly.
        val readable = if (picture.config == Bitmap.Config.HARDWARE) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
        var bright = 0
        for (row in 0 until SAMPLES) for (column in 0 until SAMPLES) {
            val c = readable.getPixel((column * 2 + 1) * readable.width / (SAMPLES * 2),
                                      (row * 2 + 1) * readable.height / (SAMPLES * 2))
            if (maxOf(Color.red(c), Color.green(c), Color.blue(c)) > DARK) bright++
        }
        return bright <= SAMPLES * SAMPLES / 100
    }

    private const val SAMPLES = 24
    // Out of 255. Above the black of a video that doesn't use quite the whole range (16).
    private const val DARK = 32
}

// The video's thumbnail once it's loaded; null until then, or if there's none.
@Composable
fun rememberThumbnail(video: Video): ImageBitmap? {
    val context = LocalContext.current
    var image by remember(video.uri, video.modifiedMs) { mutableStateOf(Thumbnails.cached(video)) }
    LaunchedEffect(video.uri, video.modifiedMs) {
        if (image == null) image = Thumbnails.load(context.applicationContext, video) { image = it }
    }
    return image
}

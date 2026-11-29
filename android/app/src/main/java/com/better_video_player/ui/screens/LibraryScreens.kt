package com.better_video_player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.derivedStateOf
import com.better_video_player.data.sizeText
import com.better_video_player.data.totalTimeText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.better_video_player.data.Folder
import com.better_video_player.data.Seen
import com.better_video_player.data.remainingText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.better_video_player.ui.Palette
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.better_video_player.VesselViewModel
import com.better_video_player.data.NaturalOrder
import com.better_video_player.data.Video
import com.better_video_player.data.countText
import com.better_video_player.data.dateText
import com.better_video_player.ui.AppIcons
import com.better_video_player.ui.EmptyNote
import com.better_video_player.ui.FolderCard
import com.better_video_player.ui.IconBtn
import com.better_video_player.ui.LocalAppActions
import com.better_video_player.ui.LocalSeen
import com.better_video_player.ui.Metrics
import com.better_video_player.ui.PillButton
import com.better_video_player.ui.VideoCard

// The sort menu of the Videos tab and folder pages, as on the desktop.
enum class VideoSort(val label: String) {
    // Search's own order: the best matches first (see SearchScreen).
    Relevance("Relevance"),
    Name("Name"), Added("Recently added"), Watched("Recently watched"), Year("Release year"), Longest("Longest first"),
    Largest("Largest first");

    companion object {
        // What the pages offer (all but Relevance).
        val pages = entries.filter { it != Relevance }
    }
}

@Composable
fun sortVideos(videos: List<Video>, sort: VideoSort): List<Video> {
    val seen = LocalSeen.current
    return remember(videos, sort, if (sort == VideoSort.Watched) seen else null) {
        when (sort) {
            VideoSort.Relevance -> videos
            VideoSort.Name -> videos.sortedWith(compareBy(NaturalOrder) { it.title })
            // Newest first; videos with no year last, by name.
            VideoSort.Year -> videos.sortedWith(compareByDescending<Video> { it.year }.thenBy(NaturalOrder) { it.title })
            VideoSort.Added -> videos.sortedByDescending { it.addedMs }
            VideoSort.Watched -> videos.sortedByDescending { seen[it.key]?.watchedAt ?: 0 }
            VideoSort.Longest -> videos.sortedByDescending { it.durationMs }
            VideoSort.Largest -> videos.sortedByDescending { it.size }
        }
    }
}

private val gridPadding = PaddingValues(horizontal = Metrics.pagePadding, vertical = 8.dp)

@Composable
private fun VideoGrid(
    videos: List<Video>,
    state: LazyGridState,
    bottomPadding: Dp,
    subtitle: (Video) -> String,
    header: (androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit)? = null,
) {
    LazyVerticalGrid(
        CardColumns,
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(start = Metrics.pagePadding, end = Metrics.pagePadding, top = 8.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        header?.invoke(this)
        items(videos, key = { it.key }) { v -> VideoCard(v, subtitle(v)) }
    }
}

// The columns of every grid of cards: as many 160 dp cards as fit, but never fewer than two.
// Many phones are 360 dp wide or less (or are with a larger Display size set), a little short
// of two such cards, and would show one huge card a row.
object CardColumns : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = maxOf(2, (availableSize + spacing) / (160.dp.roundToPx() + spacing))
        val width = availableSize - spacing * (count - 1)
        // The pixels left over from dividing go one each to the first columns.
        return List(count) { width / count + if (it < width % count) 1 else 0 }
    }
}

// The headings the Videos tab can put its videos under, as on the desktop.
enum class VideoGroup(val label: String) { None("All"), Date("By date"), Folder("By folder") }

// One heading's videos. `location` is the folder's place, under a folder's name.
private class VideoSection(val key: String, val title: String, val location: String, val videos: List<Video>)

// Puts sorted videos under headings, keeping the sort inside each: the month each was added
// (newest first), or the folder each is in (by where it is).
private fun sectionsOf(videos: List<Video>, group: VideoGroup, locationOf: (Video) -> String): List<VideoSection> =
    when (group) {
        VideoGroup.None -> listOf(VideoSection("all", "", "", videos))
        VideoGroup.Date -> {
            val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val calendar = Calendar.getInstance()
            fun monthOf(v: Video): Int {
                if (v.addedMs <= 0) return 0   // not known: last
                calendar.timeInMillis = v.addedMs
                return calendar.get(Calendar.YEAR) * 12 + calendar.get(Calendar.MONTH)
            }
            videos.groupBy(::monthOf).entries.sortedByDescending { it.key }.map { (m, list) ->
                VideoSection("m$m", if (m == 0) "Date unknown" else month.format(Date(list.first().addedMs)), "", list)
            }
        }
        VideoGroup.Folder ->
            videos.groupBy { it.folder }.map { (key, list) ->
                val first = list.first()
                VideoSection("f$key", first.folderName.ifEmpty { locationOf(first) }, locationOf(first), list)
            }.sortedWith(compareBy(NaturalOrder) { it.location })
    }

// What the scroller says at a video: what the list is in order of there. The month for dates
// (as a phone's gallery says), the first letter for names, and so on.
private fun scrollLabelOf(v: Video, sort: VideoSort, seen: Seen?): String {
    val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    return when (sort) {
        VideoSort.Added -> if (v.addedMs > 0) month.format(Date(v.addedMs)) else ""
        VideoSort.Watched -> seen?.watchedAt?.takeIf { it > 0 }?.let { month.format(Date(it)) } ?: "Not watched"
        VideoSort.Year -> if (v.year > 0) v.year.toString() else "Year unknown"
        VideoSort.Longest -> totalTimeText(v.durationMs)
        VideoSort.Largest -> sizeText(v.size)
        VideoSort.Name -> v.title.take(1).uppercase().takeIf { it.isNotEmpty() && it[0].isLetter() } ?: "#"
        VideoSort.Relevance -> ""
    }
}

// What's left to watch of a video: all of it, if it hasn't been started.
private fun timeLeftText(v: Video, seen: Seen?): String = when {
    seen?.finished == true -> "Watched"
    v.durationMs <= 0 -> ""
    seen?.started == true -> remainingText(seen.position, v.durationSeconds)
    else -> remainingText(0.0, v.durationSeconds)
}

// The tab Vessel opens on: every video on the phone in one grid, newest first. Each card
// says when it was added, how much is left to watch, and where the file is. The pills put
// the videos under headings; the sort and headings are remembered.
@Composable
fun VideosScreen(vm: VesselViewModel, bottomPadding: Dp) {
    val actions = LocalAppActions.current
    val seen = LocalSeen.current
    val index by vm.index.collectAsStateWithLifecycle()
    val loaded by vm.library.loaded.collectAsStateWithLifecycle()
    val sortName by vm.settings.videosSort.collectAsStateWithLifecycle()
    val groupName by vm.settings.videosGroup.collectAsStateWithLifecycle()
    val sort = VideoSort.pages.firstOrNull { it.name == sortName } ?: VideoSort.Added
    val group = VideoGroup.entries.firstOrNull { it.name == groupName } ?: VideoGroup.None
    var filter by rememberSaveable(stateSaver = VideoFilter.saver) { mutableStateOf(VideoFilter()) }
    val grid = rememberLazyGridState()
    val videos = sortVideos(filterVideos(index.videos, filter), sort)
    val sections = remember(videos, group) { sectionsOf(videos, group, vm.library::locationOf) }
    // The first video at the top of the grid, for the scroller to say where it is.
    val scrollLabel by remember(index, sort, seen) {
        derivedStateOf {
            grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { index.byKey[it.key as? String] }
                ?.let { scrollLabelOf(it, sort, seen[it.key]) } ?: ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar("Videos", if (!loaded) "" else if (filter.count > 0) "${videos.size} of ${countText(index.videos.size, "video", "videos")}"
                           else countText(videos.size, "video", "videos"), grid.canScrollBackward) {
            IconBtn(AppIcons.search, onClick = actions::openSearch, contentDescription = "Search")
            FilterButton(filter, index.videos) { filter = it }
            SortButton(VideoSort.pages.map { it to it.label }, sort) { vm.settings.setVideosSort(it.name) }
        }
        if (loaded && index.videos.isEmpty()) {
            EmptyNote("No videos on this phone yet. Videos you record, download or copy here show up by themselves.",
                      Modifier.padding(top = 16.dp), icon = AppIcons.movie)
            return@Column
        }
        Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            CardColumns,
            Modifier.fillMaxSize(),
            state = grid,
            contentPadding = PaddingValues(start = Metrics.pagePadding, end = Metrics.pagePadding, top = 8.dp, bottom = bottomPadding + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "pills", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (g in VideoGroup.entries) Chip(g.label, g == group) { vm.settings.setVideosGroup(g.name) }
                }
            }
            if (loaded && videos.isEmpty()) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyNote("No videos match these filters.", Modifier.padding(top = 8.dp), icon = AppIcons.filter,
                              actionText = "Clear filters", onAction = { filter = VideoFilter() })
                }
            }
            for (section in sections) {
                if (group != VideoGroup.None) {
                    item(key = "h" + section.key, span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
                            Text(section.title, color = Palette.textPrimary, fontSize = Metrics.sectionSize,
                                 fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // The whole place, as two folders can have the same name.
                            if (section.location.isNotEmpty())
                                Text(section.location, color = Palette.textSecondary, fontSize = 13.sp, maxLines = 1,
                                     overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
                items(section.videos, key = { it.key }) { v ->
                    VideoCard(
                        v,
                        listOf(dateText(v.addedMs), timeLeftText(v, seen[v.key])).filter { it.isNotEmpty() }.joinToString("  •  "),
                        extra = vm.library.locationOf(v).let { if (it.isEmpty()) v.fileName else "$it/${v.fileName}" },
                    )
                }
            }
        }
        DateScroller(grid, scrollLabel, bottomPadding)
        }
    }
}

// The Library's order, as on the desktop: the Videos tab's sorts that suit folders, and the
// folders' own (most videos, longest running time).
enum class FolderSort(val label: String) {
    Name("Name"), Added("Recently added"), Watched("Recently watched"), Count("Most videos"),
    Runtime("Longest total runtime"), Largest("Largest first"),
}

// Every folder that holds videos, each with how many, how long they run altogether, and where.
@Composable
fun LibraryScreen(vm: VesselViewModel, bottomPadding: Dp) {
    val index by vm.index.collectAsStateWithLifecycle()
    val loaded by vm.library.loaded.collectAsStateWithLifecycle()
    val sortName by vm.settings.librarySort.collectAsStateWithLifecycle()
    val sort = FolderSort.entries.firstOrNull { it.name == sortName } ?: FolderSort.Name
    val seen = LocalSeen.current
    val grid = rememberLazyGridState()
    // When one of a folder's videos was last watched; 0 if none has been.
    fun lastWatched(f: Folder) = f.videos.maxOf { seen[it.key]?.watchedAt ?: 0L }
    // Biggest (or newest) first; the folders come in name order, which ties keep.
    val folders = remember(index, sort, if (sort == FolderSort.Watched) seen else null) {
        when (sort) {
            FolderSort.Name -> index.folders
            FolderSort.Added -> index.folders.sortedByDescending { it.newestMs }
            FolderSort.Watched -> index.folders.sortedByDescending { lastWatched(it) }
            FolderSort.Count -> index.folders.sortedByDescending { it.videos.size }
            FolderSort.Runtime -> index.folders.sortedByDescending { it.durationMs }
            FolderSort.Largest -> index.folders.sortedByDescending { it.size }
        }
    }
    val actions = LocalAppActions.current
    // What the scroller says at the first folder at the top: what they're in order of there.
    val scrollLabel by remember(index, sort, seen) {
        derivedStateOf {
            val f = grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { index.byFolder[it.key as? String] }
            val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            if (f == null) "" else when (sort) {
                FolderSort.Name -> f.name.take(1).uppercase().takeIf { it.isNotEmpty() && it[0].isLetter() } ?: "#"
                FolderSort.Added -> month.format(Date(f.newestMs))
                FolderSort.Watched -> lastWatched(f).takeIf { it > 0 }?.let { month.format(Date(it)) } ?: "Not watched"
                FolderSort.Count -> countText(f.videos.size, "video", "videos")
                FolderSort.Runtime -> totalTimeText(f.durationMs)
                FolderSort.Largest -> sizeText(f.size)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar("Library", if (loaded) countText(folders.size, "folder", "folders") else "", grid.canScrollBackward) {
            IconBtn(AppIcons.search, onClick = actions::openSearch, contentDescription = "Search")
            SortButton(FolderSort.entries.map { it to it.label }, sort) { vm.settings.setLibrarySort(it.name) }
        }
        if (loaded && folders.isEmpty())
            EmptyNote("Folders with videos in them show up here.", Modifier.padding(top = 16.dp), icon = AppIcons.folder)
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                CardColumns,
                Modifier.fillMaxSize(),
                state = grid,
                contentPadding = PaddingValues(start = Metrics.pagePadding, end = Metrics.pagePadding, top = 8.dp, bottom = bottomPadding + 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(folders, key = { it.key }) { f -> FolderCard(f) }
            }
            DateScroller(grid, scrollLabel, bottomPadding)
        }
    }
}

// One folder's videos, with Play all and Shuffle.
@Composable
fun FolderScreen(vm: VesselViewModel, key: String, bottomPadding: Dp, onBack: () -> Unit) {
    val actions = LocalAppActions.current
    val index by vm.index.collectAsStateWithLifecycle()
    val folder = index.byFolder[key]
    var sort by rememberSaveable { mutableStateOf(VideoSort.Name) }
    var filter by rememberSaveable(stateSaver = VideoFilter.saver) { mutableStateOf(VideoFilter()) }
    val grid = rememberLazyGridState()
    val videos = sortVideos(filterVideos(folder?.videos ?: emptyList(), filter), sort)
    val seen = LocalSeen.current
    // What the scroller says at the first video at the top: what they're in order of there.
    val scrollLabel by remember(index, sort, seen) {
        derivedStateOf {
            grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { index.byKey[it.key as? String] }
                ?.let { scrollLabelOf(it, sort, seen[it.key]) } ?: ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar(folder?.name ?: "Folder", folder?.let { countText(videos.size, "video", "videos") } ?: "",
                 grid.canScrollBackward, onBack = onBack) {
            FilterButton(filter, folder?.videos ?: emptyList()) { filter = it }
            SortButton(VideoSort.pages.map { it to it.label }, sort) { sort = it }
        }
        if (folder == null) {
            EmptyNote("This folder has no videos any more.", Modifier.padding(top = 16.dp), icon = AppIcons.folder)
            return@Column
        }
        Box(Modifier.fillMaxSize()) {
        // When each was recorded; sorted by Recently added, when it was added, so the cards
        // agree with their order and with the scroller.
        VideoGrid(videos, grid, bottomPadding, subtitle = {
            dateText(if (sort != VideoSort.Added && it.takenMs > 0) it.takenMs else it.addedMs)
        }) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Text(folder.location, color = Palette.textSecondary, fontSize = 13.sp)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Play all", AppIcons.play, { actions.playAll(folder.name, videos, false) })
                        PillButton("Shuffle", AppIcons.shuffle, { actions.playAll(folder.name, videos, true) }, soft = true)
                    }
                }
            }
        }
        DateScroller(grid, scrollLabel, bottomPadding)
        }
    }
}

# Vessel

Vessel is an offline video player for Windows and Android. It turns the videos
already on your PC, your drives and your phone into a library: no accounts, no
ads, and it works offline.

<p>
  <img src="docs/img/windows-videos.png" alt="Vessel on Windows: the Videos tab, every video newest first with its date, time left and path, and the tabs down the side">
</p>
<p>
  <img src="docs/img/windows-watch.png" width="49%" alt="Vessel's watch page, with the video, its details and the rest of the folder up next">
  <img src="docs/img/windows-folder.png" width="49%" alt="A folder in Vessel, showing its videos as a grid of thumbnails, with the mini player in the corner">
</p>

## Download

**Windows 10 and 11:** get `Vessel-Setup.exe` from the
[latest release](../../releases/latest), or install it with
[Jeti](https://github.com/BersamaMus/Jeti), which keeps it up to date.

Windows may warn that the installer is from an unknown publisher. Click
**More info**, then **Run anyway**.

**Android 10 and up:** get `Vessel.apk` from the same release, or install it with
Jeti for Android. The first time, Android asks you to let your browser (or Jeti)
install apps.

**Private:** Vessel collects nothing. It only goes online to ask GitHub whether
a newer version is out when it opens, and to search for subtitles when you ask.
See the [privacy policy](https://bersamamus.com/vessel/privacy).

## Building

Vessel for Windows is built with C++20, Qt 6 (Qt Quick/QML) and libmpv (which
bundles FFmpeg for demuxing/decoding). The Android app, in `android/`, is Kotlin
and Jetpack Compose, with ExoPlayer and libmpv. The look follows Blimp: black
surfaces with a light purple accent.

### Dependencies (Windows)

| Dependency | Location | Source |
|---|---|---|
| Qt 6.11.3, MSVC 64-bit | `C:\Qt\6.11.3\msvc2022_64` | qtbase, qtsvg and qtdeclarative archives from download.qt.io |
| libmpv dev package | `third_party/mpv/` (`include/`, `libmpv-2.dll`) | [shinchiro/mpv-winbuild-cmake](https://github.com/shinchiro/mpv-winbuild-cmake/releases) `mpv-dev-x86_64-*.7z` |
| MSVC + CMake + Ninja | Visual Studio 2026 Community | |

CMake generates the MSVC import library (`mpv.lib`) from `libmpv-2.dll` at configure time.
A different Qt location can be set by overriding `CMAKE_PREFIX_PATH` in a `CMakeUserPresets.json`.

### Build

From a *Developer PowerShell for VS*:

The exe is `VesselPlayer.exe` rather than `Vessel.exe`: Xbox Game Bar takes `Vessel.exe` for a
game of that name and, with background recording on, records it, microphone included.

```powershell
cmake --preset debug          # or: release
cmake --build --preset debug
.\build\debug\VesselPlayer.exe path\to\video.mp4
```

The post-build step copies `libmpv-2.dll` and runs `windeployqt`, so the build folder runs as-is.

Online subtitle search needs an [OpenSubtitles API key](https://www.opensubtitles.com/consumers),
in a file named `opensubtitles.key` next to `CMakeLists.txt` (git ignores it) or passed as
`-DVESSEL_OPENSUBTITLES_KEY=…`. Without one, Vessel builds without that menu item. Adding the
file later is picked up by the next build. The Android app reads the same file (in
`android/app/build.gradle.kts`) for its own **Search online**.

You can also open the folder directly in Visual Studio or Qt Creator. Both pick up `CMakePresets.json`.

The **Release** build is several times faster than Debug at scanning and searching (Debug Qt
and libmpv checks are slow): use it for everyday watching, and Debug for development.

For testing and profiling:

- `VESSEL_DATA_DIR=<folder>` points the app at its own settings, history and thumbnail cache, so a
  test copy can't touch your real ones.
- `VESSEL_LIBRARY_DIR=<folder>` makes that one folder the whole library, instead of the
  computer's drives: for a test copy, or screenshots with demo videos.
- `QT_LOGGING_RULES=vessel.perf.debug=true` logs how long scans and library updates take.

### Installer and Android

```powershell
powershell -File installer\build_installer.ps1   # build\installer\Vessel-Setup-<version>.exe (needs Inno Setup)
powershell -File installer\build_apk.ps1         # build\installer\Vessel-<version>.apk
```

Release APKs are signed with Vessel's own key, which `android/key.properties`
describes (kept out of Git, as is the key). Every APK must be signed with that
same key, or Android won't let it update the Vessel already installed, so keep a
backup of both. Without a complete `key.properties`, release builds stop with an
error. To try one out anyway, run `build_apk.ps1 -AllowDebugKey` (or set
`VESSEL_DEBUG_SIGNED_RELEASE=1`) and it's signed with the debug key (never
publish that APK).

### Releasing

1. Raise the version in `project(Vessel VERSION x.y.z ...)` in `CMakeLists.txt`;
   the installer and the Android app both read it from there.
2. Run `installer\build_installer.ps1` and `installer\build_apk.ps1`.
3. Make a release tagged `v` plus the version (`v1.6.0`), and attach the
   installer renamed to `Vessel-Setup.exe` and the APK renamed to `Vessel.apk`.
   Jeti, on Windows and Android, then offers the update to everyone who has
   Vessel, and Vessel itself says a new version is out when it opens. Both read
   the tag, so keep it `vX.Y.Z`.

## The player

Playing a video opens the **watch page**: the video, its details below, and on the right the
rest of its folder (as a playlist) followed by more videos, laid out in YouTube's proportions.
The same video can shrink into a **mini player** in the corner, so you can keep browsing while it
plays, or go **full screen**.

When a video ends, the next one in its folder plays after a 5-second "Up next" countdown
(Cancel or Play now; turn Autoplay off with the switch next to the volume, or in Settings). Closing the app while a video is
playing asks first.

While something plays, the computer doesn't go to sleep, however long it runs. The screen stays on
too while there's a picture to watch (a video, in the window or the mini player); for music, or
with Vessel minimised, it can turn off as usual. Paused, finished, or if a file fails part-way,
the usual power settings apply again.

| Gesture (mouse drag or touch) | Action |
|---|---|
| Swipe the video left or right | Full screen, and back |
| Swipe the video down | Mini player (it follows your finger) |
| Swipe the mini player up, or click it | Back to the watch page |
| Swipe the mini player down or sideways | Close it |
| Click the video | Play / pause |
| Double-click the middle of the video | Full screen |
| Double-click the left or right side | Skip back or forward (keep tapping to skip more) |

| Key | Action |
|---|---|
| Space / K | Play / pause |
| ← / → | Seek -5s / +5s |
| J / L | Skip back / forward (10s; change it in Settings) |
| Shift+P / Shift+N | Previous / next video in the folder |
| ↑ / ↓ | Volume ±5 |
| M | Mute |
| C | Subtitles on / off |
| Z / X | Subtitles 0.1s earlier / later (Shift: 1s) |
| A | Next audio track |
| < / > | Slower / faster playback |
| F | Full screen |
| I | Mini player, and back |
| Esc | Leave full screen, or shrink to the mini player |
| Ctrl+O | Open a file (drag & drop also works) |
| Ctrl+F | Search |

Below the video, the file's details read like "MP4 • H.264 (AVC) • 1920 × 1080 • 23.98 fps • 1.4 GB":
the file type, compression standard, size in pixels, frame rate and file size.

### Subtitles

When a video has a subtitle file that seems to belong to it, the player offers it the first
time you open the video ("Subtitles found: Turn on / No thanks") and remembers your answer.
A subtitle file matches when it has the same name, ignoring case, spaces and punctuation, with an
optional language tag (`Movie.en.srt`); or the same episode (`S01E02`, `1x02`, "Season 1 Episode
2"); or when it is in a folder that holds just that one video. `Subs` and `Subtitles` folders next
to the video count too. The subtitles button on the video lists every track, built-in or from a
file, and can add a subtitle file by hand.

**Search online…** in the same menu looks for subtitles on OpenSubtitles.com, and only when you
ask (the one other time Vessel goes online is its [update check](#updates)). It searches by the video's title (which you can edit)
in the language you pick (Windows' own at first, then the last one used), and by a fingerprint of
the file: the hash OpenSubtitles uses, made from its size and its first and last 64 KB. Subtitles
that match the fingerprint were made for that exact file, so they're in sync; they're listed
first as "Made for this file". Phone videos are searched by title only. Picking one downloads it
next to the video as `Movie.en.srt` (`Movie.en.2.srt` if that's taken), so it's found again and
moves with the video, and turns it on. When the folder can't be written to (a phone, a read-only
drive) it goes in Vessel's data folder instead, under `subtitles`; those are deleted at the next
start once no video's history points to them (the video was deleted, say). Subtitles downloaded for the
video before are marked "Downloaded" in later searches (as long as the file is still there, also
after the video is renamed or moved), and picking one turns the saved file on again without
downloading it. Without an OpenSubtitles
account a few downloads a day are allowed; once they're used up, the dialog says so and when more
are allowed (counting down, and remembered after a restart), and picking a subtitle opens its
page on the website, to download it there and drop it on the video.

Subtitles that are out of step can be fixed with Z / X (0.1s earlier / later, Shift for 1s) or
**Timing…** in the subtitles menu, a panel in the corner of the video that leaves the subtitles in
view while you move them (**Reset** goes back to the file's own timing). It works for subtitle
files and the ones built into a video alike, without changing any file: the timing is remembered
for that video and that subtitle track, and follows a subtitle file renamed or moved with its
video. On Android it's **Timing** in the player's Subtitles list (while subtitles are on): a panel
at the top of the video with the same steps, Reset, and play/pause to stop on a line; a tap beside
it or Back closes it. It works with either engine (ExoPlayer or mpv) and is remembered the same way.

## The library

The app scans the computer's own drives (C: and any other built-in drive) in the background.
It skips Windows' and apps' folders (`Windows`, `Program Files`, `ProgramData`, `AppData`,
dot-folders, the recycle bin), code projects (a folder with `.git`, `package.json`,
`CMakeLists.txt` and the like), games' files (`steamapps`) and empty files, such as unfinished
downloads. The side rail has two views of the result. **Videos**, where Vessel opens, is every
video on those drives in one grid, newest first; each card shows the title, the date the file
was made, how much is left to watch (all of it, for one not started) and the file's path. Pills
under the title put the videos under headings: **All** (none), **By date** (the month each was
made) or **By folder**. It has the sort menu and filters below, and remembers the sort and the
headings. Down its right-hand side, a scroller to drag (or click along) says where you are as
you go: the month, while it's sorted by date ("October 2026"), or the first letter, year, length
or size for the other sorts. On the PC, these lists keep your place when videos are added or
removed (and the Videos tab when the window is resized). The Library, folder pages and the External and Phone tabs' Videos
view have it too (the Library's says what the folders are sorted by: the first letter of
their names, the month, their running time and so on). On a phone it's a handle that comes out from the edge while you
scroll. On the PC, the Videos, Library, Playlists and folder pages show four big cards to a row,
fewer only in a narrow window; the phone shows two. **Library** is every folder on those drives that holds videos; each card
shows how many videos it has, how long they run altogether and where it is. Its sort (remembered)
puts them by Name, Recently added, Recently watched, Most videos, Longest total runtime or
Largest first. New and removed videos show up by
themselves; only the folder that changed is looked at again. For each video, a headless libmpv instance grabs a frame 20% in
and reads the duration, size in pixels and any release-date tag. All are cached, and so is
the list of videos each drive's last scan found: later launches show the library straight away
and look through the drives again in the background, adding and removing what changed.

Background work shows as it happens. A ring at the bottom of the side rail spins while folders
and drives are scanned, then fills as thumbnails are made (hover it for counts). Drive cards and
folder pages show "Making thumbnails • 124 of 830" for their own videos, and cards waiting for a
thumbnail pulse. The folder you're looking at is done first: its own videos, then a cover for
each sub-folder, then the rest. Otherwise the newest videos (the top of the Videos tab) go first.

A folder's page with sub-folders has two views, picked with the pills under the title:
**Folders** (the sub-folders, then the folder's own videos) and **Videos** (every video in the
folder and its sub-folders in one grid). The choice is remembered for all folder pages. The
External and Phone tabs have the same switch: **Drives** / **Phones** (the cards) or **Videos**
(every video on the connected drives, or phones). **History**, its own tab under Playlists, lists
everything you've watched as rows (not a grid), newest first under the day it was watched, with
how much is left of each. In a wide window a panel at the right sums up Your stats (today, the
last 7 days, your streak, videos finished) and has **Clear history**. The Videos tab and view have a **sort** menu (Name,
Recently added, Recently watched, Release year, Longest first, Largest first) and **filters**
(Length, Progress, Type, Resolution). The release year comes from the file name ("Speed (1994)", "Ne Zha 2019 1080p"), or
failing that from the file's tags.

**Search** (the magnifier at the top right of each tab, or Ctrl+F) looks through the library and connected
drives by title and folder name, ignoring case, accents and punctuation. Titles that start with
what you typed come first, then titles that contain it, then videos whose title and folders
contain every word ("house season 2"). It has the same sort and filters, and remembers your
last few searches.

## Watch stats

**Your stats** (the Stats tab, or Your stats on the History tab, where Back returns to
History) shows how long you've spent
watching: today, the last 7 days and all time, your streak of days in a row, videos played and
watched to the end, and your biggest day. Bar charts show the last 30 days, the hours of the day
and the days of the week you watch most (hover a bar for its time), with a title to match
("Night owl", "Early bird", "Prime-time viewer").
It's the time that passes while a video plays (a minute at 2x is a minute), counted from when
this version was first run (`stats.json` in the data folder). Clearing the history leaves the
stats be; Reset stats starts them over.

## Playlists

The **Playlists** tab lists the playlists you've made, the most recently added to first. Save a
video to one from anywhere: right-click it (on the Videos tab, in a folder, in Search, History, or the
watch page's side list) and choose **Save to playlist…**, or use **Save** beside the title on the
watch page (also in the player's More menu, for full screen). The dialog ticks the playlists the
video is in; ticking or unticking one saves it there and then, and a new playlist can be made
from it with the video already in it.

A playlist's page plays it from the top, shuffled, or from any of its videos on, and each video
can be moved up or down or taken out (with Undo). Right-click a playlist's card (or More on its
page) to rename or delete it; deleting one leaves the videos where they are. Videos are kept by
the same key as the watch history, so they stay in their playlists when renamed or moved in
Vessel, and a drive's videos come back when it's plugged in again (they're hidden meanwhile).

App data lives in `%LOCALAPPDATA%\Vessel` (moved there from `%LOCALAPPDATA%\BetterVideoPlayer`,
the app's folder before it was renamed, the first time Vessel runs):

- `thumbnails\`: JPEG thumbnails, named by a hash of path, size and modified time
- `metadata.json`: durations, sizes and tagged years, and which files could not be thumbnailed
- `history.json`: how far each video was watched (for History and resume)
- `playlists.json`: your playlists, each a name and its videos' keys in order
- `settings.ini`: the volume, other settings, and recent searches

Delete `metadata.json` and `thumbnails\` to rebuild the thumbnails.

## On Android

The Android app has the same features, laid out for a phone (the tabs are along the bottom:
Videos, Library, Playlists, History, Settings). Videos has the same pills for headings, and its cards say
when the video was added to the phone. Where they work differently:

- **The player's settings** (the gear on the video) hold what the desktop's controls bar and
  More menu do: speed, audio track, subtitles (with **Timing**), **Picture** (Fill the screen,
  Rotate 90°, aspect ratio), **Save to playlist**, repeat and autoplay. **Save** and **More**
  are also under the title on the watch page. Dragging the seek bar shows the frame there:
  the keyframe nearest it, so quick rather than exact. A video only mpv can play shows just the time.
- **Swipes on the video:** up for full screen (the video grows with your finger, and the rest of
  the way when you let go), down for the mini player, and down again to leave full screen.
- **Brightness:** the sun button beside the speaker opens a slider in place of the time, with
  **Reset** to go back to the phone's own brightness. It's a button, not a swipe as in VLC, so
  it can't be changed by accident. It changes only Vessel's screen, never the phone's setting:
  the mini player and other apps keep the phone's brightness, and closing the video resets it.
- **Volume:** Vessel has its own level on top of the phone's, as on the desktop: the speaker
  button on the video opens a slider from 0 to 200% (orange past 100%, where the sound is
  amplified, as much as on the desktop), and with it open the speaker mutes. The phone's
  volume keys work as usual; past the phone's maximum, Volume up raises Vessel's level in 10%
  steps, on into the boost ("Volume boost 150%"), and Volume down takes a boost off before the
  phone's own volume.
  Holding a key steps a few times a second; this starts only with a fresh press of Volume up
  once the phone is at its maximum. Muted, that press only unmutes, to no more than 100%.
  The level is remembered up to 100%; a boost lasts until Vessel is closed.
- **Thumbnails** are Android's own. Where it can't make one, or makes a black one (it takes a
  frame near the start, where episodes often fade in), Vessel makes its own from 20% in, as on
  the desktop.
- **Remembered tracks:** the audio track and subtitle picked for a video (one of its own, a file
  added to it, or Off) are picked again next time, with either engine.
- **Subtitles found:** Android doesn't let an app read subtitle files beside videos, so Vessel
  only looks in folders you add in **Settings > Subtitles > Folders to look in** (with Android's
  folder picker). A matching file there (the same rules as on the desktop) is offered the first
  time the video plays; **Turn on** copies it into Vessel's own folder and adds it each time.
- **Subtitle look** (size, colour, background) is in Settings > Subtitles, as on the desktop, for
  both engines.
- **Rename, Move to… and Delete** are in a video's menu (a long press). Android asks you to
  allow each change in its own dialog. Delete moves the video to the phone's trash, where it
  stays for 30 days (on Android 10, which has no trash, it's deleted for good, after asking).
  Move offers the library's folders on the same storage, and Movies. A renamed or moved video
  keeps its history, subtitles, timing, track choices, playlists and stats; a deleted one's are
  forgotten, so another file given its name later starts afresh.
- **Filters and sort:** the Videos tab, folder pages and Search have the filter button (Length,
  Progress, Type, Resolution) and the sort menu with Release year. Search keeps your last few
  searches.
- **Stats:** **Your stats** on the History tab, or in Settings. Tap a bar for its time.
- **Undo:** removing from history, clearing it, marking watched or unwatched, removing a video
  from a playlist and deleting a playlist each show a note with **Undo** at the bottom.

Its data is in the app's own storage: `history.json`, `playlists.json` and `stats.json` in the
desktop's formats, `choices.json` (track choices and "Subtitles found" answers),
`subtitle-timing.json`, and `subtitles.json` with the `subtitles` folder.

## The window

On Windows, Vessel opens maximized the first time, then the way you left it: maximized, or at
the size and place it had (where Windows puts it if that monitor is gone). Full screen isn't
remembered: Vessel comes back as it was before going full screen. It's kept in the settings
file in the data folder, so a test copy (`VESSEL_DATA_DIR`) keeps its own.

## Updates

Each time Vessel opens, on Windows and on Android, it asks GitHub whether a newer version is
out, and says so if there is one ("Vessel 1.7.0 is out"), with **Download** opening the
[latest release](https://github.com/BersamaMus/Vessel/releases/latest). Only the question is
sent: nothing about you or your videos. Turn it off with **Check for updates** in Settings. It
reads the release's tag, so tags must stay `vX.Y.Z`.

## Phones (Smartphone tab)

A phone connected by USB doesn't get a drive letter: Android phones speak MTP (iPhones PTP),
which Windows exposes through Windows Portable Devices. `PhoneDevices` checks for phones every
two seconds, walks their folders (one bulk request per folder: about 6 s for 1,500 videos among
20,000 files), and skips hidden folders and files (the bin's `.trashed-…` ones) and apps'
private `Android/data` and `Android/obb`.

Videos are played and thumbnailed **straight from the phone**, without copying: MTP's
GetPartialObject64 reads any part of a file, and an `mtp://` stream protocol hands those reads
to libmpv, so seeking works too (about 35 MB/s over USB). The phone answers one request at a
time and turns others away as busy, so requests are retried for a few seconds, and only one
thumbnail worker reads from a phone at once.

Phone videos are listed as `mtp://<serial>/<path on the phone>`; watch history and thumbnails
are keyed by the serial number and path, which stay the same across connections (MTP's object
ids don't). The phone must be unlocked and, on Android, set to **File transfer**; until then its
card says so. Windows only, for now.

## Architecture

- **C++** (`src/`), registered as the `Vessel` QML module:
  - `MpvItem`: a QML video item (`QQuickFramebufferObject`) that owns an mpv instance and
    draws through mpv's OpenGL render API. Qt Quick is forced onto OpenGL in `main.cpp`.
  - `VideoLibrary` (QML singleton): scanning, the metadata cache, watch history, playlists, and the models.
  - `VideoModel` / `FolderModel`: list models for shelves, folder pages and folder cards.
  - `VideoRows`: a `VideoQuery`'s videos in rows of cards, so the Videos tab's `ListView` can put
    headings between groups (a `GridView` can't).
  - `PlaylistModel`: the playlists (Playlists tab); `VideoLibrary` keeps them and saves `playlists.json`.
  - `PhoneDevices`: phones over USB (Windows Portable Devices / MTP), and the `mtp://` stream.
  - `VideoQuery`: a `VideoModel` created in QML, with search text, sort and filter properties
    (behind `FilterBar` and `SearchPage`).
  - `Thumbnailer`: 2 to 4 worker processes (the app run as `VesselPlayer --thumbnail-worker`),
    each grabbing one frame at a time with headless libmpv (`vo=image`) and answering over
    stdin/stdout. A file that crashes the decoder only takes its worker down (the file is then
    remembered as unreadable), one taking over 45 s is killed, and workers exit when the queue
    is empty so their memory goes too. If workers can't start, it falls back to threads.
- **QML** (`qml/`): `Main` (window, navigation), `VideosPage`, `LibraryPage`, `FolderPage`, `WatchView` (the player layer), and
  components (`Shelf`, `VideoCard`, `FolderCard`, `PickRow`, `NavRail`, ...). Colours and radii
  live in `Theme.qml`. Icons are Material Icons (Apache 2.0) path data in `Icons.js`, drawn with
  `QtQuick.Shapes` so they take any colour. Lists that can hold thousands of videos (folder
  pages, search results) are `GridView`s, which only create the cards on screen.

## Licence

Vessel is free software, released under the [GNU General Public License v3.0](LICENSE): you may use, change and share it, as long as what you share stays under the same licence. Icons are Material Icons (Apache 2.0).


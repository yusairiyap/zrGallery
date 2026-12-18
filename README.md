# zrGallery

A photo and video gallery for Android, written in Kotlin with Jetpack Compose.
It has a frosted glass look in light and dark mode and a floating navigation bar.
Version 1 was a Flutter app; version 2 installs over it and keeps its albums,
collages and settings.

## Features

| Area | What it does |
| --- | --- |
| Folder backgrounds | Any folder can use one of its photos or videos as a live background. The folder's accent colour is taken from that background. |
| Tablet view | At 720 dp and wider the floating nav becomes a side rail. At 980 dp and wider, Albums shows the list and the open album side by side, and the line between them can be dragged to resize. |
| Pan, zoom and rotate | Pinch, drag and double-tap zoom on photos and videos. Twist with two fingers to turn the picture; it settles on the nearest quarter turn and resets when you leave. Nothing is saved to the file. |
| Live collage | Select several items, then open them as a live collage. It fills the screen edge to edge, and the bars fade away after 3 idle seconds. Pick a ready-made layout (lines, one big tile, grids, mosaics), drag the dividers to resize, long-press and drop to swap tiles, zoom inside a tile, add or remove items, shuffle, rotate, and pick aspect ratio, background, spacing and corners. |
| Custom albums | Make albums inside zrGallery, add items from any folder or from the viewer, move or remove them, and hold and drag to arrange the order. Albums only list items, so no files are moved. |
| Hide from list | Long-press any album or folder to hide it from the Albums tab. Settings > Hidden albums shows it again. |
| Folders in My albums | Hold a folder and drag it onto My albums (or back onto Folders). The folder stays where it is on the phone. |
| Collage presets and export | Save a collage as a preset (Collages tab), group presets in folders, and export a collage as a PNG to `Pictures/zrGallery`. Video tiles are exported as their cover frame. |
| Smart albums | Library (Recent, Photos, Videos, Favorites), On this day, then Screenshots, Camera, Downloads, Panoramas, GIFs, Long videos and Large files. Empty ones are hidden and each card shows its count. |
| Viewer | Title first, then date, time, size and length with icons. A floating timeline strip jumps to any item. Swipe down to close. |
| Files | Move, copy and delete the real files between folders. Deleted files go to the phone's trash. |
| Smooth motion | Predictive back on Android 14+, animated tab switches, calm placeholders while thumbnails load, and 90/120 Hz where the screen supports it. |
| Backup and restore | Settings > Backup saves albums, collages, backgrounds, favourites, vault list and settings to a JSON file. Restore finds each photo again by name, size and date, so it works on a new phone too. |
| Video player | A slim bar with a strip of live frame previews instead of a plain seek bar. Swipe sideways for the next or previous file (or to seek, in Settings), swipe up or down for volume and brightness or to close, double-tap the sides to jump 10 seconds, speed from 0.25x to 3x, loop, mute, and save the current frame as a photo. |
| Hidden vault | Hide items or whole folders behind the fingerprint or device lock. The vault locks again when the app goes to the background. |
| Slideshow | Crossfades with an optional slow zoom, plays videos to the end, and can loop a song from the device. |
| Grid | Photo and video grids come as rounded tiles with small gaps, or edge to edge squares with no gaps. Album cards stay rounded, with the name and count centred on the cover. Uniform or masonry, 1 to 8 per row. Pinch to change the columns: only the grid zooms, and titles stay put. Works inside an album and on the Albums and Smart tabs. Hold an empty spot to peek at the background. |
| Sort order | Photos and videos by newest, oldest, last edited or name. Albums by your order, name, most items or newest photo. Collages by newest, oldest or name. |
| App size | Small, medium or large, which scales the whole app. |
| Menus | Three-dot menus open as glass cards next to the button, frosted from the first frame. Bars with too many buttons show a More arrow that opens a second row instead of scrolling. |
| Theme | System, light or dark, an accent colour (presets or your own), and an app background (gradient, colour, or your own photo or video). |
| Settings | Grouped into Look, Grid and albums, Videos, Slideshow, Backup and restore, Privacy and About. Tablets show the groups and the chosen page side by side. |
| Version | Settings > About shows the short commit hash the APK was built from, and the Actions run number. |

The vault hides items inside zrGallery only. The files stay where they are and
are not encrypted, so other gallery apps can still see them.

## Architecture

```
app/src/main/java/com/zr/zr_gallery/
  MainActivity.kt           Edge to edge, theme, app size, permission gate, screen switch
  ZrApp.kt                  Application: settings, media repository, backup, file helpers
  data/
    MediaItem.kt            One photo or video, folders, the in-memory Library index
    MediaRepository.kt      Reads MediaStore once, keeps the index fresh with a content observer
    AppSettings.kt          Every setting as Compose state, saved in SharedPreferences.
                            Reads the Flutter app's saved settings once on first start.
    AlbumSource.kt          Folders, custom albums and the smart albums as filters over the index
    Backup.kt               Backup to and restore from a JSON file (same format as version 1)
    FileOps.kt, OwnFolders.kt  Move, copy, delete, and the Collages and Snaps folders
    ActivityBridge.kt       System dialogs, file pickers, permission and fingerprint prompts
  model/                    Collage split tree, ready-made layouts, custom albums
  ui/
    theme/                  Material 3 colours from the accent, background presets, grid sizes
    glass/                  Glass panels (Haze blur on Android 12+), menus, sheets, toasts
    nav/                    Small screen stack with enter and leave animations
    common/                 Thumbnails, grid tiles, album cards, pinch to resize, shared actions
    home/                   The four tabs and the Albums tab
    album/                  One album: background, grid, multi-select actions, reorder
    viewer/                 Full-screen pager, zoom and twist, video player, timeline strip
    collage/                Live collage editor, collage tab, export to PNG
    smart/, vault/, slideshow/, picker/, settings/
app/src/test/               Collage tree, layouts and settings tests
```

Thumbnails come from `ContentResolver.loadThumbnail` at the size each tile
needs, through Coil. Nothing is copied or uploaded.

## Building in the cloud (GitHub Actions)

The workflow (`.github/workflows/build-apk.yml`) follows the pc-ify recipe. It
runs the unit tests, builds a signed release APK with
`./gradlew assembleRelease`, checks the signature with `apksigner`, and uploads
the APK. The short commit hash becomes the version name and the version code is
100000 plus the run number, above every Flutter build, so each build installs
over the last one and over version 1.

It runs on every pull request, on pushes to `main`, and by hand from the
Actions tab ("Run workflow").

### Getting the APK

1. Open the repository's **Actions** tab and pick the latest green **Build APK** run.
2. Under **Artifacts**, download `zrgallery-<run number>`.
3. Unzip it to get `zrgallery-<run number>.apk`, copy it to the device and open it.
   Android will ask you to allow installs from that app the first time.

Artifacts are kept for 30 days.

### Release signing

Every build is signed with the same key from these repository secrets, as in
pc-ify:

- `ANDROID_KEYSTORE_BASE64` (the `.jks` file, base64 encoded)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

An APK signed with one key can't be installed over one signed with another.

## Building locally

Needs JDK 17 and the Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest
./gradlew installDebug        # on a connected device
./gradlew assembleRelease     # signed only when key.properties is present
```

## Permissions

Photos and videos (and, on Android 14+, partial "selected photos" access), music
for the slideshow song picker (asked for when you pick a song), and biometrics
for the vault. On Android 12 and older it uses the old storage permission
instead. Android 10 or newer is needed.

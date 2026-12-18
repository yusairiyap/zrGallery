# zrGallery

A photo and video gallery for Android, written in Flutter. It has a frosted
glass look in light and dark mode and a floating navigation bar.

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
lib/
  main.dart                 App start: loads settings, theme, edge-to-edge, permission gate
  core/
    app_theme.dart          Light and dark Material 3 themes, GlassColors helpers
    layout.dart             Phone / tablet / wide breakpoints and grid columns
    platform.dart           Keep-screen-on channel, duration formatting
    build_info.dart         Commit hash and run number stamped in by the build
  data/
    app_settings.dart       AppSettings (ChangeNotifier, saved with shared_preferences) and AppScope
    media_repository.dart   MediaRepository over photo_manager, AlbumSource for folders, smart and custom albums
    backup.dart             Backup to and restore from a JSON file
  models/
    collage.dart            Collage layout as a binary split tree, style, presets (JSON)
    collage_layouts.dart    Ready-made layouts for any number of items
    custom_album.dart       Custom albums, collage folders, list reorder helper
  widgets/
    glass.dart              Glass panel, glass icon button, shared blur group, coloured backdrop, toast
    glass_menu.dart         Glass pop-up menu for the three-dot buttons
    expandable_bar.dart     Button bar that opens a second row instead of scrolling
    pinch_columns.dart      Pinch to change grid columns with a live zoom
    sort_menu.dart          Sort order menu entries for each tab
    glass_nav.dart          Floating glass navigation (bottom bar or side rail)
    sheets.dart             Glass action sheets, name prompt, album picker
    shimmer.dart            Loading placeholders and fade-in images
    view_rotation.dart      Two-finger rotate for the viewers
    media.dart              Thumbnails, grid tiles, looping video, folder background and accent
    album_card.dart         Folder and smart-album cards
    zoom_image.dart         Pan and zoom image with double-tap zoom
    video_page.dart         Video player with gestures, speed and loop
    collage_view.dart       Live collage layout with draggable dividers and swaps
  screens/
    home_shell.dart         Permission screen and the four tabs
    albums_screen.dart      Folder grid (two panes on wide screens)
    album_screen.dart       One folder: background, grid, multi-select actions
    viewer_screen.dart      Full-screen pager for photos and videos
    collage_screen.dart     Collage editor, presets and export
    collages_screen.dart    Saved collage presets
    smart_albums_screen.dart
    settings_screen.dart
    vault_screen.dart       Fingerprint-locked hidden items and folders
    slideshow_screen.dart
    asset_picker.dart       Picker used to add items to a collage or pick a background
android/                    Only the files we customise (manifest, MainActivity, styles, Gradle)
test/                       Collage tree unit tests and a floating-nav widget test
```

State lives in one `AppSettings` object shared through an `InheritedNotifier`
(`AppScope`), so there is no extra state-management package. Media comes from
the device's media store through `photo_manager`, so nothing is copied or uploaded.

## Building in the cloud (GitHub Actions)

The build copies the pc-ify recipe. Only the Android files we change are in the
repository. On the runner, `flutter create` fills in the rest (Gradle wrapper and
so on), then the workflow runs `flutter analyze`, `flutter test`, and
`flutter build apk --release --split-per-abi`. The build passes the short commit
hash and the run number in with `--dart-define`, and uses the run number as the
Android version code so each build installs over the last.

The workflow (`.github/workflows/build-apk.yml`) runs on every pull request, on
pushes to `main`, and by hand from the Actions tab ("Run workflow").

### Getting the APK

1. Open the repository's **Actions** tab and pick the latest green **Build APK** run.
2. Under **Artifacts**, download `zrgallery-arm64-<run number>` (most phones and
   tablets). Pushes to `main` and manual runs also upload `zrgallery-armv7-<run number>`
   for older 32-bit devices.
3. Unzip it to get `app-arm64-v8a-release.apk`, copy it to the device and open it.
   Android will ask you to allow installs from that app the first time.

Artifacts are kept for 30 days.

### Release signing

Without secrets each run signs the APK with a fresh debug key, so a new build
won't install over the last one ("App not installed"). Add these repository
secrets, as in pc-ify, and every build is signed with the same key:

- `ANDROID_KEYSTORE_BASE64` (the `.jks` file, base64 encoded)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

An APK signed with one key can't be installed over one signed with another, so
uninstall the debug build once if you switch.

## Building locally

Needs Flutter 3.50 (stable) and the Android SDK.

```bash
flutter pub get
flutter create --org com.zr --project-name zr_gallery --platforms=android .
flutter analyze
flutter test
flutter run            # on a connected device
flutter build apk --release --split-per-abi
```

## Permissions

Photos and videos (and, on Android 14+, partial "selected photos" access), music
for the slideshow song picker, and biometrics for the vault. On Android 9 and
older it uses the old storage permission instead.

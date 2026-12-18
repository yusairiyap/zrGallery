import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'core/app_theme.dart';
import 'data/app_settings.dart';
import 'data/media_repository.dart';
import 'screens/home_shell.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // Draw behind the status and navigation bars for a full-screen glass look.
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  // Room for a few screens of thumbnails, so scrolling back up shows
  // pictures at once instead of loading them again.
  PaintingBinding.instance.imageCache
    ..maximumSizeBytes = 200 << 20
    ..maximumSize = 1500;
  final settings = AppSettings();
  await settings.load();
  // The order of items in every album follows Settings.
  MediaRepository.instance.sort = settings.itemSort;
  settings.addListener(
    () => MediaRepository.instance.setSort(settings.itemSort),
  );
  runApp(AppScope(settings: settings, child: const ZrGalleryApp()));
}

class ZrGalleryApp extends StatefulWidget {
  const ZrGalleryApp({super.key});

  @override
  State<ZrGalleryApp> createState() => _ZrGalleryAppState();
}

class _ZrGalleryAppState extends State<ZrGalleryApp> {
  // Themes are made again only when the accent changes. A new theme on
  // every settings change made the whole app animate to an equal theme.
  int? _accent;
  bool _made = false;
  late ThemeData _light;
  late ThemeData _dark;

  void _themesFor(int? accent) {
    if (_made && accent == _accent) return;
    _made = true;
    _accent = accent;
    _light = AppTheme.light(AppTheme.schemeFor(accent, Brightness.light));
    _dark = AppTheme.dark(AppTheme.schemeFor(accent, Brightness.dark));
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    _themesFor(settings.accentColor);
    final scale = settings.uiScale;
    return MaterialApp(
      title: 'zrGallery',
      debugShowCheckedModeBanner: false,
      themeMode: settings.themeMode,
      theme: _light,
      darkTheme: _dark,
      builder: (context, child) {
        final dark = Theme.of(context).brightness == Brightness.dark;
        return AnnotatedRegion<SystemUiOverlayStyle>(
          value: (dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark)
              .copyWith(
                statusBarColor: Colors.transparent,
                systemNavigationBarColor: Colors.transparent,
                systemNavigationBarContrastEnforced: false,
              ),
          child: UiScale(scale: scale, child: child!),
        );
      },
      home: const PermissionGate(child: HomeShell()),
    );
  }
}

/// Draws the whole app a little smaller or bigger (Settings > UI size).
/// The app is laid out for a screen [scale] times the real size, then
/// drawn to fit, so every button, text and gap changes together.
class UiScale extends StatelessWidget {
  const UiScale({super.key, required this.scale, required this.child});

  final double scale;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final media = MediaQuery.of(context);
    final size = media.size / scale;
    return MediaQuery(
      data: media.copyWith(
        size: size,
        padding: media.padding / scale,
        viewPadding: media.viewPadding / scale,
        viewInsets: media.viewInsets / scale,
        systemGestureInsets: media.systemGestureInsets / scale,
        devicePixelRatio: media.devicePixelRatio * scale,
      ),
      // The same widgets for every scale, so changing it keeps the screen
      // that is open.
      child: SizedBox.expand(
        child: FittedBox(
          fit: BoxFit.fill,
          alignment: Alignment.topLeft,
          child: SizedBox(width: size.width, height: size.height, child: child),
        ),
      ),
    );
  }
}

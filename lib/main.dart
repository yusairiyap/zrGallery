import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'core/app_theme.dart';
import 'data/app_settings.dart';
import 'screens/home_shell.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // Draw behind the status and navigation bars for a full-screen glass look.
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  final settings = AppSettings();
  await settings.load();
  runApp(AppScope(settings: settings, child: const ZrGalleryApp()));
}

class ZrGalleryApp extends StatelessWidget {
  const ZrGalleryApp({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    return MaterialApp(
      title: 'zrGallery',
      debugShowCheckedModeBanner: false,
      themeMode: settings.themeMode,
      theme: AppTheme.light(
        AppTheme.schemeFor(settings.accentColor, Brightness.light),
      ),
      darkTheme: AppTheme.dark(
        AppTheme.schemeFor(settings.accentColor, Brightness.dark),
      ),
      builder: (context, child) {
        final dark = Theme.of(context).brightness == Brightness.dark;
        return AnnotatedRegion<SystemUiOverlayStyle>(
          value: (dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark)
              .copyWith(
                statusBarColor: Colors.transparent,
                systemNavigationBarColor: Colors.transparent,
                systemNavigationBarContrastEnforced: false,
              ),
          child: child!,
        );
      },
      home: const PermissionGate(child: HomeShell()),
    );
  }
}

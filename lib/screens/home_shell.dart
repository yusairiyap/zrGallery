import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/media_repository.dart';
import '../widgets/glass.dart';
import '../widgets/glass_nav.dart';
import 'albums_screen.dart';
import 'collages_screen.dart';
import 'settings_screen.dart';
import 'smart_albums_screen.dart';

/// Asks for photo/video access before showing the app.
class PermissionGate extends StatefulWidget {
  const PermissionGate({super.key, required this.child});
  final Widget child;

  @override
  State<PermissionGate> createState() => _PermissionGateState();
}

class _PermissionGateState extends State<PermissionGate>
    with WidgetsBindingObserver {
  PermissionState? _state;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _ask();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Coming back from Android settings: check again.
    if (state == AppLifecycleState.resumed && !(_state?.hasAccess ?? false)) {
      _ask();
    }
  }

  Future<void> _ask() async {
    final state = await MediaRepository.instance.requestAccess();
    if (!mounted) return;
    if (state.hasAccess) MediaRepository.instance.startWatching();
    setState(() => _state = state);
  }

  @override
  Widget build(BuildContext context) {
    final state = _state;
    if (state != null && state.hasAccess) return widget.child;
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          const AppBackdrop(),
          if (state != null)
            Center(
              child: Padding(
                padding: const EdgeInsets.all(28),
                child: Glass(
                  strong: true,
                  radius: 32,
                  padding: const EdgeInsets.all(28),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        Icons.photo_library_rounded,
                        size: 56,
                        color: context.accent,
                      ),
                      const SizedBox(height: 16),
                      Text(
                        'Let zrGallery see your photos',
                        textAlign: TextAlign.center,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 8),
                      Text(
                        'Everything stays on your phone. zrGallery only reads '
                        'your photos and videos to show them.',
                        textAlign: TextAlign.center,
                        style: TextStyle(color: context.onGlassMuted),
                      ),
                      const SizedBox(height: 20),
                      FilledButton.icon(
                        onPressed: _ask,
                        icon: const Icon(Icons.lock_open_rounded),
                        label: const Text('Allow access'),
                      ),
                      TextButton(
                        onPressed: PhotoManager.openSetting,
                        child: const Text('Open settings'),
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

/// The main screen: four tabs and a floating glass navigation bar.
class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _index = 0;

  static const _items = [
    NavItem(
      Icons.photo_library_outlined,
      Icons.photo_library_rounded,
      'Albums',
    ),
    NavItem(Icons.auto_awesome_outlined, Icons.auto_awesome_rounded, 'Smart'),
    NavItem(
      Icons.dashboard_customize_outlined,
      Icons.dashboard_customize_rounded,
      'Collages',
    ),
    NavItem(Icons.tune_outlined, Icons.tune_rounded, 'Settings'),
  ];

  @override
  Widget build(BuildContext context) {
    final tablet = context.isTablet;
    final pages = const [
      AlbumsScreen(),
      SmartAlbumsScreen(),
      CollagesScreen(),
      SettingsScreen(),
    ];
    final nav = GlassNav(
      items: _items,
      index: _index,
      vertical: tablet,
      onChanged: (i) => setState(() => _index = i),
    );
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          const AppBackdrop(),
          Padding(
            padding: EdgeInsets.only(left: tablet ? 108 : 0),
            child: IndexedStack(index: _index, children: pages),
          ),
          if (tablet)
            Positioned(
              left: 14,
              top: 0,
              bottom: 0,
              child: SafeArea(child: Center(child: nav)),
            )
          else
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              child: SafeArea(
                minimum: const EdgeInsets.only(bottom: 14),
                child: Center(child: nav),
              ),
            ),
        ],
      ),
    );
  }
}

/// Bottom space so content can scroll above the floating nav bar.
double navClearance(BuildContext context) =>
    context.isTablet ? 24 : 110 + MediaQuery.paddingOf(context).bottom;

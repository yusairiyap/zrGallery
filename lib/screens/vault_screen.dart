import 'package:local_auth/local_auth.dart';
import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass.dart';
import 'album_screen.dart';

/// Folders and items the user hid, behind fingerprint (or the phone's
/// screen lock). It locks again as soon as the app goes to the background.
///
/// Note: hiding is inside zrGallery only; files are not moved or encrypted.
class VaultScreen extends StatefulWidget {
  const VaultScreen({super.key});

  static Future<void> open(BuildContext context) async {
    final auth = LocalAuthentication();
    try {
      if (!await auth.isDeviceSupported()) {
        if (context.mounted) {
          showGlassToast(
            context,
            'Set a screen lock on your phone to use the vault',
          );
        }
        return;
      }
      final ok = await auth.authenticate(
        localizedReason: 'Unlock your zrGallery vault',
        persistAcrossBackgrounding: true,
      );
      if (!ok || !context.mounted) return;
      await Navigator.of(context)
          .push(MaterialPageRoute(builder: (_) => const VaultScreen()));
    } catch (e) {
      if (context.mounted) showGlassToast(context, 'Vault stayed locked');
    }
  }

  @override
  State<VaultScreen> createState() => _VaultScreenState();
}

class _VaultScreenState extends State<VaultScreen> with WidgetsBindingObserver {
  List<AlbumSource> _folders = const [];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused && mounted) {
      // Lock: close the vault and anything opened from it.
      Navigator.of(context).popUntil((route) => route.isFirst);
    }
  }

  Future<void> _load() async {
    final folders = await MediaRepository.instance.folders();
    if (mounted) {
      setState(() => _folders = folders.map(AlbumSource.folder).toList());
    }
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final hidden = _folders
        .where((f) => settings.hiddenAlbums.contains(f.id))
        .toList();
    final sources = [AlbumSource.hiddenItems(settings), ...hidden];
    final top = MediaQuery.paddingOf(context).top;
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          const AppBackdrop(),
          LayoutBuilder(
            builder: (context, box) {
              final columns = albumColumns(
                box.maxWidth,
                flat: settings.flatGrid,
              );
              return CustomScrollView(
                slivers: [
                  SliverToBoxAdapter(child: SizedBox(height: top + 70)),
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(20, 0, 20, 16),
                      child: Text(
                        'Hidden here means hidden inside zrGallery. Other apps '
                        'can still see these files.',
                        style: TextStyle(color: context.onGlassMuted),
                      ),
                    ),
                  ),
                  SliverPadding(
                    padding: albumGridPadding(
                      flat: settings.flatGrid,
                      bottom: 40,
                    ),
                    sliver: SliverGrid.builder(
                      gridDelegate: albumGridDelegate(
                        flat: settings.flatGrid,
                        columns: columns,
                        width: box.maxWidth,
                      ),
                      itemCount: sources.length,
                      itemBuilder: (context, i) => AlbumCard(
                        key: ValueKey(
                          '${sources[i].id}-${settings.hiddenAssets.length}',
                        ),
                        source: sources[i],
                        onTap: () => Navigator.of(context).push(
                          MaterialPageRoute(
                            builder: (_) => AlbumScreen(
                              source: sources[i],
                              vaultMode: true,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
              );
            },
          ),
          Positioned(
            left: 12,
            right: 12,
            top: top + 10,
            child: Row(
              children: [
                GlassIconButton(
                  icon: Icons.arrow_back_rounded,
                  onPressed: () => Navigator.maybePop(context),
                ),
                const SizedBox(width: 12),
                Icon(Icons.lock_open_rounded, color: context.accent),
                const SizedBox(width: 8),
                Text(
                  'Vault',
                  style: TextStyle(
                    color: context.onGlass,
                    fontSize: 20,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

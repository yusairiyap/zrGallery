import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass.dart';
import 'album_screen.dart';
import 'home_shell.dart';
import 'vault_screen.dart';

/// First tab: every folder on the phone as a card. On wide screens the
/// selected folder opens right next to the list (two-pane tablet view).
class AlbumsScreen extends StatefulWidget {
  const AlbumsScreen({super.key});

  @override
  State<AlbumsScreen> createState() => _AlbumsScreenState();
}

class _AlbumsScreenState extends State<AlbumsScreen> {
  List<AlbumSource>? _albums;
  AlbumSource? _selected;

  @override
  void initState() {
    super.initState();
    MediaRepository.instance.addListener(_load);
    _load();
  }

  @override
  void dispose() {
    MediaRepository.instance.removeListener(_load);
    super.dispose();
  }

  Future<void> _load() async {
    final folders = await MediaRepository.instance.folders();
    if (!mounted) return;
    setState(() {
      _albums = folders.map(AlbumSource.folder).toList();
      if (_selected != null && !_albums!.any((a) => a.id == _selected!.id)) {
        _selected = null;
      }
    });
  }

  void _open(AlbumSource album) {
    if (context.isWide) {
      setState(() => _selected = album);
    } else {
      Navigator.of(context)
          .push(MaterialPageRoute(builder: (_) => AlbumScreen(source: album)));
    }
  }

  void _showAlbumMenu(AlbumSource album) {
    final settings = AppScope.read(context);
    showModalBottomSheet(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Glass(
            strong: true,
            radius: 28,
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                ListTile(
                  title: Text(
                    album.name,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                ),
                if (settings.backgroundFor(album.id) != null)
                  ListTile(
                    leading: const Icon(Icons.hide_image_outlined),
                    title: const Text('Remove background'),
                    onTap: () {
                      settings.setBackground(album.id, null);
                      Navigator.pop(context);
                    },
                  ),
                ListTile(
                  leading: const Icon(Icons.lock_outline_rounded),
                  title: const Text('Move folder to vault'),
                  subtitle: const Text('Hidden here until unlocked'),
                  onTap: () {
                    settings.setAlbumHidden(album.id, true);
                    Navigator.pop(context);
                    showGlassToast(
                      this.context,
                      '${album.name} moved to vault',
                    );
                  },
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final albums = (_albums ?? const <AlbumSource>[])
        .where((a) => !settings.hiddenAlbums.contains(a.id))
        .toList();
    final wide = context.isWide;

    final list = LayoutBuilder(
      builder: (context, box) {
        final columns = (box.maxWidth / 190).floor().clamp(2, 6);
        return CustomScrollView(
          slivers: [
            SliverToBoxAdapter(
              child: PageTitle(
                title: 'zrGallery',
                subtitle: _albums == null
                    ? 'Loading…'
                    : '${albums.length} folders',
                actions: [
                  GlassIconButton(
                    icon: context.isDark
                        ? Icons.light_mode_rounded
                        : Icons.dark_mode_rounded,
                    tooltip: 'Switch light / dark',
                    onPressed: () => settings.setThemeMode(
                      context.isDark ? ThemeMode.light : ThemeMode.dark,
                    ),
                  ),
                  GlassIconButton(
                    icon: Icons.lock_rounded,
                    tooltip: 'Vault',
                    onPressed: () => VaultScreen.open(context),
                  ),
                ],
              ),
            ),
            SliverPadding(
              padding: EdgeInsets.fromLTRB(16, 0, 16, navClearance(context)),
              sliver: SliverGrid.builder(
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: columns,
                  mainAxisSpacing: 14,
                  crossAxisSpacing: 14,
                  childAspectRatio: 0.82,
                ),
                itemCount: albums.length,
                itemBuilder: (context, i) => AlbumCard(
                  source: albums[i],
                  selected: wide && _selected?.id == albums[i].id,
                  onTap: () => _open(albums[i]),
                  onLongPress: () => _showAlbumMenu(albums[i]),
                ),
              ),
            ),
          ],
        );
      },
    );

    if (!wide) return list;
    final selected = _selected;
    return Row(
      children: [
        SizedBox(width: 420, child: list),
        Expanded(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(0, 12, 12, 12),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(30),
              child: selected == null
                  ? Glass(
                      radius: 30,
                      child: Center(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.touch_app_rounded,
                              size: 48,
                              color: context.onGlassMuted,
                            ),
                            const SizedBox(height: 8),
                            Text(
                              'Pick a folder',
                              style: TextStyle(color: context.onGlassMuted),
                            ),
                          ],
                        ),
                      ),
                    )
                  : AlbumScreen(
                      key: ValueKey(selected.id),
                      source: selected,
                      embedded: true,
                    ),
            ),
          ),
        ),
      ],
    );
  }
}

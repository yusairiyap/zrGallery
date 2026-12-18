import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../core/backgrounds.dart';
import '../core/build_info.dart';
import '../data/app_settings.dart';
import '../data/backup.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/color_picker.dart';
import '../widgets/glass.dart';
import '../widgets/glass_menu.dart';
import '../widgets/sheets.dart';
import '../widgets/sort_menu.dart';
import 'asset_picker.dart';
import 'home_shell.dart';
import 'vault_screen.dart';

/// Fourth tab: settings, grouped into categories.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  Future<void> _showHiddenAlbums(BuildContext context) async {
    final settings = AppScope.read(context);
    final folders = await MediaRepository.instance.folders();
    if (!context.mounted) return;
    String nameOf(String id) {
      if (id.startsWith('custom:')) {
        return settings.customAlbum(id.substring(7))?.name ?? 'Album';
      }
      for (final f in folders) {
        if (f.id == id) return f.name;
      }
      return 'Folder';
    }

    await showModalBottomSheet<void>(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      builder: (sheet) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Glass(
            strong: true,
            radius: 28,
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: ListenableBuilder(
              listenable: settings,
              builder: (sheet, _) {
                final ids = settings.listHiddenAlbums.toList();
                return Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const ListTile(
                      title: Text(
                        'Hidden albums',
                        style: TextStyle(fontWeight: FontWeight.w700),
                      ),
                      subtitle: Text('Hidden from the Albums tab, not locked'),
                    ),
                    if (ids.isEmpty)
                      const Padding(
                        padding: EdgeInsets.all(20),
                        child: Text('Nothing hidden'),
                      ),
                    for (final id in ids)
                      ListTile(
                        leading: Icon(
                          id.startsWith('custom:')
                              ? Icons.photo_album_rounded
                              : Icons.folder_rounded,
                        ),
                        title: Text(nameOf(id)),
                        trailing: TextButton.icon(
                          icon: const Icon(Icons.visibility_rounded),
                          label: const Text('Show'),
                          onPressed: () => settings.setListHidden(id, false),
                        ),
                      ),
                  ],
                );
              },
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _backup(BuildContext context) async {
    final settings = AppScope.read(context);
    try {
      final saved = await BackupService.export(settings);
      if (context.mounted && saved) {
        showGlassToast(context, 'Backup saved');
      }
    } catch (e) {
      if (context.mounted) showGlassToast(context, 'Could not save backup: $e');
    }
  }

  Future<void> _restore(BuildContext context) async {
    final settings = AppScope.read(context);
    final ok = await confirm(
      context,
      title: 'Restore from backup?',
      message:
          'Your albums, collages, backgrounds, favourites, vault list and '
          'settings will be replaced by the ones in the file. '
          'Photos and videos are not touched.',
      action: 'Pick file',
    );
    if (!ok || !context.mounted) return;
    try {
      final report = await BackupService.restore(settings);
      if (!context.mounted || report == null) return;
      showGlassToast(
        context,
        report.missing == 0
            ? 'Restored. All ${report.items} items found.'
            : 'Restored. ${report.missing} of ${report.items} items are not '
                  'on this phone.',
      );
    } on FormatException catch (e) {
      if (context.mounted) showGlassToast(context, e.message);
    } catch (e) {
      if (context.mounted) showGlassToast(context, 'Could not restore: $e');
    }
  }

  Future<void> _pickMusic(BuildContext context) async {
    final settings = AppScope.read(context);
    final allowed = await MediaRepository.instance.requestAudioAccess();
    if (!context.mounted) return;
    if (!allowed) {
      showGlassToast(context, 'Allow music access to pick a song');
      return;
    }
    final songs = await MediaRepository.instance.audio();
    if (!context.mounted) return;
    final picked = await showModalBottomSheet<AssetEntity>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: Colors.transparent,
      builder: (sheet) => Padding(
        padding: const EdgeInsets.all(8),
        child: Glass(
          strong: true,
          radius: 28,
          child: songs.isEmpty
              ? const Padding(
                  padding: EdgeInsets.all(32),
                  child: Text('No music found on this phone'),
                )
              : ListView.builder(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  itemCount: songs.length,
                  itemBuilder: (sheet, i) => ListTile(
                    leading: const Icon(Icons.music_note_rounded),
                    title: Text(
                      songs[i].title ?? 'Song ${i + 1}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                    onTap: () => Navigator.pop(sheet, songs[i]),
                  ),
                ),
        ),
      ),
    );
    if (picked != null) {
      settings.setMusic(picked.id, picked.title ?? 'Music');
    }
  }

  /// Every settings group, in the order shown. [_Category.items] builds the
  /// rows when its page opens, so they always show the current values.
  List<_Category> _categories(BuildContext context, AppSettings s) => [
    _Category(
      id: 'look',
      title: 'Look',
      icon: Icons.palette_rounded,
      color: const Color(0xFF8E7CFF),
      summary:
          '${_themeLabel(s.themeMode)} · ${_sizeLabels[s.uiSize]} · '
          '${_backgroundLabel(s.appBackground)}',
      items: (context, s) => [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
          child: SegmentedButton<ThemeMode>(
            segments: const [
              ButtonSegment(
                value: ThemeMode.system,
                icon: Icon(Icons.brightness_auto_rounded),
                label: Text('Auto'),
              ),
              ButtonSegment(
                value: ThemeMode.light,
                icon: Icon(Icons.light_mode_rounded),
                label: Text('Light'),
              ),
              ButtonSegment(
                value: ThemeMode.dark,
                icon: Icon(Icons.dark_mode_rounded),
                label: Text('Dark'),
              ),
            ],
            selected: {s.themeMode},
            onSelectionChanged: (v) => s.setThemeMode(v.first),
          ),
        ),
        const _UiSizePicker(),
        const _AccentPicker(),
        ListTile(
          leading: const Icon(Icons.wallpaper_rounded),
          title: const Text('App background'),
          subtitle: Text(_backgroundLabel(s.appBackground)),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => _pickBackground(context),
        ),
        SwitchListTile(
          secondary: const Icon(Icons.blur_on_rounded),
          title: const Text('Glass blur'),
          subtitle: const Text('Frosted panels. Turn off to save battery'),
          value: s.glassBlur,
          onChanged: s.setGlassBlur,
        ),
        SwitchListTile(
          secondary: const Icon(Icons.speed_rounded),
          title: const Text('High refresh rate'),
          subtitle: const Text('Smoother scrolling, uses a bit more battery'),
          value: s.highRefresh,
          onChanged: s.setHighRefresh,
        ),
      ],
    ),
    _Category(
      id: 'grid',
      title: 'Grid and albums',
      icon: Icons.grid_view_rounded,
      color: const Color(0xFF2FB7A8),
      summary:
          '${s.flatGrid ? 'Edge to edge' : 'Rounded'} · ${s.columns} per row',
      items: (context, s) => [
        const _GridStylePicker(),
        SwitchListTile(
          secondary: const Icon(Icons.dashboard_rounded),
          title: const Text('Masonry grid'),
          subtitle: const Text('Keep each photo\'s shape instead of squares'),
          value: s.masonry,
          onChanged: s.setMasonry,
        ),
        ListTile(
          leading: const Icon(Icons.grid_on_rounded),
          title: Text('Photos per row: ${s.columns}'),
          // Pinching an album's grid changes this too.
          subtitle: Slider(
            value: s.columns.toDouble(),
            min: 1,
            max: 8,
            divisions: 7,
            onChanged: (v) => s.setColumns(v.round()),
          ),
        ),
        Builder(
          builder: (tile) => ListTile(
            leading: const Icon(Icons.swap_vert_rounded),
            title: const Text('Order'),
            subtitle: Text(
              'Albums: ${albumSortLabels[s.albumSort]} · '
              'Items: ${itemSortLabels[s.itemSort]}',
            ),
            trailing: const Icon(Icons.chevron_right_rounded),
            onTap: () => showGlassMenu(
              tile,
              entries: [
                ...albumSortEntries(s),
                const GlassMenuDivider(),
                ...itemSortEntries(s),
              ],
            ),
          ),
        ),
        ListTile(
          leading: const Icon(Icons.visibility_off_rounded),
          title: const Text('Hidden albums'),
          subtitle: Text(
            s.listHiddenAlbums.isEmpty
                ? 'None. Long-press an album to hide it'
                : '${s.listHiddenAlbums.length} hidden from the list',
          ),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => _showHiddenAlbums(context),
        ),
      ],
    ),
    _Category(
      id: 'videos',
      title: 'Videos',
      icon: Icons.smart_display_rounded,
      color: const Color(0xFFFF7A59),
      summary: s.videoSwipeCloses ? 'Swipe down to close' : 'Swipe for volume',
      items: (context, s) => [
        SwitchListTile(
          secondary: const Icon(Icons.swipe_vertical_rounded),
          title: const Text('Swipe up or down to close'),
          subtitle: const Text(
            'Same as photos. Replaces the brightness and volume swipes',
          ),
          value: s.videoSwipeCloses,
          onChanged: s.setVideoSwipeCloses,
        ),
        SwitchListTile(
          secondary: const Icon(Icons.swipe_rounded),
          title: const Text('Swipe sideways for next or previous'),
          subtitle: const Text('Off: a sideways swipe moves through the video'),
          value: s.videoSwipePages,
          onChanged: s.setVideoSwipePages,
        ),
      ],
    ),
    _Category(
      id: 'slideshow',
      title: 'Slideshow',
      icon: Icons.slideshow_rounded,
      color: const Color(0xFFF2B33D),
      summary: '${s.slideSeconds.round()} s per photo',
      items: (context, s) => [
        ListTile(
          leading: const Icon(Icons.timer_rounded),
          title: Text('Each photo: ${s.slideSeconds.round()} s'),
          subtitle: Slider(
            value: s.slideSeconds,
            min: 2,
            max: 12,
            divisions: 10,
            onChanged: s.setSlideSeconds,
          ),
        ),
        SwitchListTile(
          secondary: const Icon(Icons.zoom_out_map_rounded),
          title: const Text('Slow zoom'),
          subtitle: const Text('Photos drift and zoom a little while shown'),
          value: s.kenBurns,
          onChanged: s.setKenBurns,
        ),
        ListTile(
          leading: const Icon(Icons.library_music_rounded),
          title: const Text('Music'),
          subtitle: Text(s.musicTitle ?? 'None'),
          trailing: s.musicId == null
              ? null
              : IconButton(
                  icon: const Icon(Icons.close_rounded),
                  onPressed: () => s.setMusic(null, null),
                ),
          onTap: () => _pickMusic(context),
        ),
      ],
    ),
    _Category(
      id: 'backup',
      title: 'Backup and restore',
      icon: Icons.cloud_sync_rounded,
      color: const Color(0xFF4C9AFF),
      summary: 'Albums, collages and settings',
      items: (context, s) => [
        ListTile(
          leading: const Icon(Icons.cloud_upload_rounded),
          title: const Text('Back up'),
          subtitle: const Text('Save albums, collages and settings to a file'),
          onTap: () => _backup(context),
        ),
        ListTile(
          leading: const Icon(Icons.settings_backup_restore_rounded),
          title: const Text('Restore'),
          subtitle: const Text('Load a zrGallery backup file'),
          onTap: () => _restore(context),
        ),
      ],
    ),
    _Category(
      id: 'privacy',
      title: 'Privacy',
      icon: Icons.fingerprint_rounded,
      color: const Color(0xFFE5577C),
      summary: '${s.hiddenAssets.length} items in the vault',
      items: (context, s) => [
        ListTile(
          leading: const Icon(Icons.lock_rounded),
          title: const Text('Hidden vault'),
          subtitle: Text(
            '${s.hiddenAlbums.length} folders, ${s.hiddenAssets.length} items',
          ),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => VaultScreen.open(context),
        ),
        SwitchListTile(
          secondary: const Icon(Icons.lock_open_rounded),
          title: const Text('Lock button on the Albums page'),
          subtitle: const Text('A quick way into the vault, next to the title'),
          value: s.showVaultButton,
          onChanged: s.setShowVaultButton,
        ),
      ],
    ),
    _Category(
      id: 'about',
      title: 'About',
      icon: Icons.info_rounded,
      color: const Color(0xFF8A8FA3),
      summary: 'Version $appVersion',
      items: (context, s) => [
        ListTile(
          leading: Icon(Icons.photo_library_rounded, color: context.accent),
          title: const Text('zrGallery'),
          subtitle: Text('Version $appVersion'),
        ),
        if (appBuild.isNotEmpty)
          ListTile(
            leading: const Icon(Icons.build_circle_rounded),
            title: const Text('Build'),
            subtitle: Text('GitHub Actions run #$appBuild'),
          ),
        const ListTile(
          leading: Icon(Icons.shield_rounded),
          title: Text('Your photos stay on your phone'),
          subtitle: Text('Nothing is uploaded anywhere'),
        ),
      ],
    ),
  ];

  @override
  Widget build(BuildContext context) => _SettingsBody(screen: this);
}

/// Settings home: the list of groups. On a wide screen the chosen group
/// opens beside the list; on a phone it opens as its own page.
class _SettingsBody extends StatefulWidget {
  const _SettingsBody({required this.screen});
  final SettingsScreen screen;

  @override
  State<_SettingsBody> createState() => _SettingsBodyState();
}

class _SettingsBodyState extends State<_SettingsBody> {
  String _selected = 'look';

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    final categories = widget.screen._categories(context, s);
    return LayoutBuilder(
      builder: (context, box) {
        final wide = box.maxWidth >= 720;
        final list = ListView(
          padding: EdgeInsets.fromLTRB(16, 0, 16, navClearance(context)),
          children: [
            const PageTitle(title: 'Settings'),
            Glass(
              radius: 24,
              strong: true,
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Material(
                type: MaterialType.transparency,
                child: Column(
                  children: [
                    for (final c in categories)
                      _CategoryRow(
                        category: c,
                        selected: wide && c.id == _selected,
                        onTap: () {
                          if (wide) {
                            setState(() => _selected = c.id);
                          } else {
                            Navigator.of(context).push(
                              MaterialPageRoute(
                                builder: (_) => _CategoryPage(
                                  screen: widget.screen,
                                  id: c.id,
                                ),
                              ),
                            );
                          }
                        },
                      ),
                  ],
                ),
              ),
            ),
          ],
        );
        if (!wide) return list;
        final current = categories.firstWhere(
          (c) => c.id == _selected,
          orElse: () => categories.first,
        );
        return Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SizedBox(width: 340, child: list),
            Expanded(
              child: ListView(
                padding: EdgeInsets.fromLTRB(
                  8,
                  MediaQuery.paddingOf(context).top + 24,
                  20,
                  navClearance(context),
                ),
                children: [
                  _Section(
                    title: current.title,
                    children: current.items(context, s),
                  ),
                ],
              ),
            ),
          ],
        );
      },
    );
  }
}

class _Category {
  const _Category({
    required this.id,
    required this.title,
    required this.icon,
    required this.color,
    required this.summary,
    required this.items,
  });
  final String id;
  final String title;
  final IconData icon;
  final Color color;
  final String summary;
  final List<Widget> Function(BuildContext context, AppSettings s) items;
}

class _CategoryRow extends StatelessWidget {
  const _CategoryRow({
    required this.category,
    required this.onTap,
    this.selected = false,
  });
  final _Category category;
  final VoidCallback onTap;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      selected: selected,
      selectedTileColor: context.accent.withValues(alpha: 0.12),
      leading: Container(
        width: 38,
        height: 38,
        decoration: BoxDecoration(
          color: category.color,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Icon(category.icon, color: Colors.white, size: 21),
      ),
      title: Text(
        category.title,
        style: TextStyle(color: context.onGlass, fontWeight: FontWeight.w600),
      ),
      subtitle: Text(
        category.summary,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(color: context.onGlassMuted),
      ),
      trailing: Icon(Icons.chevron_right_rounded, color: context.onGlassMuted),
      onTap: onTap,
    );
  }
}

/// One settings group on its own page (phones).
class _CategoryPage extends StatelessWidget {
  const _CategoryPage({required this.screen, required this.id});
  final SettingsScreen screen;
  final String id;

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    final category = screen
        ._categories(context, s)
        .firstWhere((c) => c.id == id);
    final top = MediaQuery.paddingOf(context).top;
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          const AppBackdrop(),
          ListView(
            padding: EdgeInsets.fromLTRB(
              16,
              top + 72,
              16,
              24 + MediaQuery.paddingOf(context).bottom,
            ),
            children: [
              _Section(title: '', children: category.items(context, s)),
            ],
          ),
          Positioned(
            left: 12,
            right: 12,
            top: top + 10,
            child: Row(
              children: [
                GlassIconButton(
                  icon: Icons.arrow_back_rounded,
                  tooltip: 'Back',
                  onPressed: () => Navigator.maybePop(context),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    category.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: context.onGlass,
                      fontSize: 22,
                      fontWeight: FontWeight.w800,
                    ),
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

const _sizeLabels = {'small': 'Small', 'medium': 'Medium', 'large': 'Large'};

/// Small, medium or large: three little phone pictures, each drawn at the
/// size the app would be.
class _UiSizePicker extends StatelessWidget {
  const _UiSizePicker();

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    Widget option(String id) {
      final on = s.uiSize == id;
      final k = switch (id) {
        'small' => 0.82,
        'large' => 1.2,
        _ => 1.0,
      };
      return Expanded(
        child: GestureDetector(
          onTap: () => s.setUiSize(id),
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 180),
            padding: const EdgeInsets.fromLTRB(8, 10, 8, 8),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(18),
              color: on
                  ? context.accent.withValues(alpha: 0.14)
                  : Colors.transparent,
              border: Border.all(
                color: on
                    ? context.accent
                    : context.onGlassMuted.withValues(alpha: 0.3),
                width: on ? 2 : 1,
              ),
            ),
            child: Column(
              children: [
                SizedBox(
                  height: 74,
                  child: Center(
                    child: FittedBox(child: _PhonePreview(k: k)),
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  _sizeLabels[id]!,
                  style: TextStyle(
                    color: on ? context.accent : context.onGlass,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
        ),
      );
    }

    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 6, 16, 6),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(left: 4, bottom: 8),
            child: Text(
              'App size',
              style: TextStyle(
                color: context.onGlass,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
          Row(
            children: [
              option('small'),
              const SizedBox(width: 10),
              option('medium'),
              const SizedBox(width: 10),
              option('large'),
            ],
          ),
        ],
      ),
    );
  }
}

/// A tiny phone with a title, a grid and a floating bar, drawn at size [k].
class _PhonePreview extends StatelessWidget {
  const _PhonePreview({required this.k});
  final double k;

  @override
  Widget build(BuildContext context) {
    final accent = context.accent;
    final muted = context.onGlassMuted.withValues(alpha: 0.35);
    final cell = 9.0 * k;
    final cols = (32 / cell).floor().clamp(2, 5);
    return Container(
      width: 44,
      height: 74,
      padding: const EdgeInsets.all(4),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(9),
        border: Border.all(color: muted, width: 1.5),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 18 * k,
            height: 4 * k,
            decoration: BoxDecoration(
              color: context.onGlass.withValues(alpha: 0.7),
              borderRadius: BorderRadius.circular(2),
            ),
          ),
          SizedBox(height: 3 * k),
          Expanded(
            child: ClipRect(
              child: Wrap(
                spacing: 1.5,
                runSpacing: 1.5,
                children: [
                  for (var i = 0; i < cols * 3; i++)
                    Container(
                      width: (32 - (cols - 1) * 1.5) / cols,
                      height: (32 - (cols - 1) * 1.5) / cols,
                      decoration: BoxDecoration(
                        color: accent.withValues(alpha: 0.25 + (i % 3) * 0.15),
                        borderRadius: BorderRadius.circular(1.5),
                      ),
                    ),
                ],
              ),
            ),
          ),
          Center(
            child: Container(
              width: 26 * k,
              height: 6 * k,
              decoration: BoxDecoration(
                color: muted,
                borderRadius: BorderRadius.circular(4),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Two picture choices for how grids look.
class _GridStylePicker extends StatelessWidget {
  const _GridStylePicker();

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    Widget option(String value, String label, String hint) {
      final on = s.gridStyle == value;
      return Expanded(
        child: GestureDetector(
          onTap: () => s.setGridStyle(value),
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 180),
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(18),
              color: on
                  ? context.accent.withValues(alpha: 0.14)
                  : Colors.transparent,
              border: Border.all(
                color: on
                    ? context.accent
                    : context.onGlassMuted.withValues(alpha: 0.3),
                width: on ? 2 : 1,
              ),
            ),
            child: Column(
              children: [
                AspectRatio(
                  aspectRatio: 1,
                  child: _GridPreview(flat: value == 'flat'),
                ),
                const SizedBox(height: 8),
                Text(
                  label,
                  style: TextStyle(
                    color: context.onGlass,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Text(
                  hint,
                  textAlign: TextAlign.center,
                  style: TextStyle(color: context.onGlassMuted, fontSize: 12),
                ),
              ],
            ),
          ),
        ),
      );
    }

    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
      child: Row(
        children: [
          option('glass', 'Rounded', 'Soft corners, small gaps'),
          const SizedBox(width: 12),
          option(
            'flat',
            'Edge to edge',
            'Photo and video grids with no gaps or borders',
          ),
        ],
      ),
    );
  }
}

class _GridPreview extends StatelessWidget {
  const _GridPreview({required this.flat});
  final bool flat;

  @override
  Widget build(BuildContext context) {
    final accent = context.accent;
    final gap = flat ? 0.0 : 4.0;
    return ClipRRect(
      borderRadius: BorderRadius.circular(flat ? 4 : 10),
      child: GridView.count(
        crossAxisCount: 3,
        mainAxisSpacing: gap,
        crossAxisSpacing: gap,
        physics: const NeverScrollableScrollPhysics(),
        padding: EdgeInsets.zero,
        children: [
          for (var i = 0; i < 9; i++)
            DecoratedBox(
              decoration: BoxDecoration(
                color: Color.lerp(
                  accent,
                  Theme.of(context).colorScheme.tertiary,
                  (i % 4) / 3,
                )!.withValues(alpha: 0.35 + (i % 3) * 0.2),
                borderRadius: flat ? null : BorderRadius.circular(6),
              ),
            ),
        ],
      ),
    );
  }
}

String _themeLabel(ThemeMode mode) => switch (mode) {
  ThemeMode.light => 'Light',
  ThemeMode.dark => 'Dark',
  ThemeMode.system => 'Auto',
};

String _backgroundLabel(String value) {
  if (value.startsWith('grad:')) {
    return presetById(value.substring(5))?.name ?? 'Default glow';
  }
  if (value.startsWith('color:')) return 'Plain colour';
  if (value.startsWith('asset:')) return 'Your photo or video';
  return 'Default glow';
}

Future<void> _pickBackground(BuildContext context) async {
  final settings = AppScope.read(context);
  final choice = await showModalBottomSheet<String>(
    context: context,
    useSafeArea: true,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    builder: (sheet) => _BackgroundSheet(current: settings.appBackground),
  );
  if (choice == null || !context.mounted) return;
  if (choice == 'pick-color') {
    final current = settings.appBackground.startsWith('color:')
        ? Color(int.tryParse(settings.appBackground.substring(6)) ?? 0)
        : Theme.of(context).colorScheme.primary;
    final picked = await pickColor(
      context,
      initial: current,
      title: 'Background colour',
    );
    if (picked != null) settings.setAppBackground('color:${picked.toARGB32()}');
  } else if (choice == 'pick-asset') {
    final picked = await AssetPicker.pick(
      context,
      title: 'Choose a background',
    );
    if (picked.isNotEmpty) {
      settings.setAppBackground('asset:${picked.first.id}');
    }
  } else {
    settings.setAppBackground(choice);
  }
}

class _BackgroundSheet extends StatelessWidget {
  const _BackgroundSheet({required this.current});
  final String current;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    Widget tile(String value, String name, Widget swatch) {
      final selected =
          current == value ||
          (value == 'pick-color' && current.startsWith('color:')) ||
          (value == 'pick-asset' && current.startsWith('asset:'));
      return GestureDetector(
        onTap: () => Navigator.pop(context, value),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 160),
              width: 92,
              height: 120,
              padding: const EdgeInsets.all(3),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(18),
                border: Border.all(
                  color: selected ? context.accent : Colors.transparent,
                  width: 2.5,
                ),
              ),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: swatch,
              ),
            ),
            const SizedBox(height: 6),
            Text(name, style: TextStyle(fontSize: 12, color: context.onGlass)),
          ],
        ),
      );
    }

    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 12),
      child: Glass(
        strong: true,
        radius: 28,
        padding: const EdgeInsets.fromLTRB(18, 18, 18, 18),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'App background',
              style: TextStyle(
                fontSize: 18,
                fontWeight: FontWeight.w700,
                color: context.onGlass,
              ),
            ),
            const SizedBox(height: 14),
            Wrap(
              spacing: 10,
              runSpacing: 12,
              children: [
                tile(
                  'default',
                  'Default glow',
                  const IgnorePointer(child: AppBackdropPreview()),
                ),
                for (final p in backgroundPresets)
                  tile(
                    'grad:${p.id}',
                    p.name,
                    DecoratedBox(
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight,
                          colors: p.colors(dark),
                        ),
                      ),
                    ),
                  ),
                tile(
                  'pick-color',
                  'Plain colour',
                  ColoredBox(
                    color: context.onGlass.withValues(alpha: 0.08),
                    child: Icon(Icons.palette_rounded, color: context.onGlass),
                  ),
                ),
                tile(
                  'pick-asset',
                  'Photo or video',
                  ColoredBox(
                    color: context.onGlass.withValues(alpha: 0.08),
                    child: Icon(
                      Icons.add_photo_alternate_rounded,
                      color: context.onGlass,
                    ),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// A row of accent colours: Auto, the presets, and a custom one.
class _AccentPicker extends StatelessWidget {
  const _AccentPicker();

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    final current = s.accentColor;
    final isPreset =
        current == null || accentPresets.any((c) => c.toARGB32() == current);

    Widget dot({
      required bool selected,
      required VoidCallback onTap,
      Color? color,
      Gradient? gradient,
      Widget? child,
      String? tooltip,
    }) {
      return Tooltip(
        message: tooltip ?? '',
        child: GestureDetector(
          onTap: onTap,
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 160),
            width: 38,
            height: 38,
            margin: const EdgeInsets.only(right: 10),
            padding: const EdgeInsets.all(3),
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              border: Border.all(
                color: selected ? context.onGlass : Colors.transparent,
                width: 2,
              ),
            ),
            child: DecoratedBox(
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: color,
                gradient: gradient,
              ),
              child: child,
            ),
          ),
        ),
      );
    }

    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 6, 0, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(Icons.palette_rounded, color: context.onGlassMuted),
              const SizedBox(width: 16),
              Text(
                'Accent colour',
                style: TextStyle(fontSize: 16, color: context.onGlass),
              ),
            ],
          ),
          const SizedBox(height: 10),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                dot(
                  tooltip: 'Auto (follows folder backgrounds)',
                  selected: current == null,
                  onTap: () => s.setAccentColor(null),
                  gradient: const SweepGradient(
                    colors: [
                      Color(0xFF7C5CFF),
                      Color(0xFF00B3C7),
                      Color(0xFFF2B01E),
                      Color(0xFFFF4D6A),
                      Color(0xFF7C5CFF),
                    ],
                  ),
                  child: const Icon(
                    Icons.auto_awesome_rounded,
                    size: 16,
                    color: Colors.white,
                  ),
                ),
                for (final c in accentPresets)
                  dot(
                    selected: current == c.toARGB32(),
                    onTap: () => s.setAccentColor(c.toARGB32()),
                    color: c,
                  ),
                dot(
                  tooltip: 'Custom colour',
                  selected: !isPreset,
                  color: isPreset ? null : Color(current),
                  gradient: isPreset
                      ? LinearGradient(
                          colors: [
                            context.onGlass.withValues(alpha: 0.15),
                            context.onGlass.withValues(alpha: 0.05),
                          ],
                        )
                      : null,
                  child: Icon(
                    Icons.colorize_rounded,
                    size: 16,
                    color: isPreset ? context.onGlass : Colors.white,
                  ),
                  onTap: () async {
                    final picked = await pickColor(
                      context,
                      initial: Color(current ?? AppTheme.seed.toARGB32()),
                      title: 'Accent colour',
                    );
                    if (picked != null) s.setAccentColor(picked.toARGB32());
                  },
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title, required this.children});
  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (title.isNotEmpty)
            Padding(
              padding: const EdgeInsets.fromLTRB(8, 0, 8, 8),
              child: Text(
                title.toUpperCase(),
                style: TextStyle(
                  letterSpacing: 1.2,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  color: context.onGlassMuted,
                ),
              ),
            ),
          Glass(
            radius: 24,
            strong: true,
            padding: const EdgeInsets.symmetric(vertical: 6),
            child: Material(
              type: MaterialType.transparency,
              child: Column(children: children),
            ),
          ),
        ],
      ),
    );
  }
}

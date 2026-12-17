import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/backup.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass.dart';
import '../widgets/sheets.dart';
import 'home_shell.dart';
import 'vault_screen.dart';

/// Fourth tab: look and feel, slideshow and vault.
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

  @override
  Widget build(BuildContext context) {
    final s = AppScope.of(context);
    return ListView(
      padding: EdgeInsets.fromLTRB(16, 0, 16, navClearance(context)),
      children: [
        const PageTitle(title: 'Settings', subtitle: 'Make it yours'),
        _Section(
          title: 'Look',
          children: [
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
            SwitchListTile(
              secondary: const Icon(Icons.dashboard_rounded),
              title: const Text('Masonry grid'),
              subtitle: const Text('Keep photo shapes instead of squares'),
              value: s.masonry,
              onChanged: s.setMasonry,
            ),
            ListTile(
              leading: const Icon(Icons.grid_on_rounded),
              title: Text('Grid columns: ${s.columns}'),
              subtitle: Slider(
                value: s.columns.toDouble(),
                min: 2,
                max: 6,
                divisions: 4,
                onChanged: (v) => s.setColumns(v.round()),
              ),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.speed_rounded),
              title: const Text('High refresh rate'),
              subtitle: const Text(
                'Smoother at 90 to 144 Hz, uses more battery',
              ),
              value: s.highRefresh,
              onChanged: s.setHighRefresh,
            ),
            SwitchListTile(
              secondary: const Icon(Icons.blur_on_rounded),
              title: const Text('Glass blur'),
              subtitle: const Text(
                'Frosted blur behind panels. Off is lighter and saves battery',
              ),
              value: s.glassBlur,
              onChanged: s.setGlassBlur,
            ),
          ],
        ),
        _Section(
          title: 'Slideshow',
          children: [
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
              title: const Text('Ken Burns effect'),
              subtitle: const Text('Slow pan and zoom on photos'),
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
        _Section(
          title: 'Albums',
          children: [
            ListTile(
              leading: const Icon(Icons.visibility_off_rounded),
              title: const Text('Hidden albums'),
              subtitle: Text(
                s.listHiddenAlbums.isEmpty
                    ? 'None. Long-press an album to hide it.'
                    : '${s.listHiddenAlbums.length} hidden from the list',
              ),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: () => _showHiddenAlbums(context),
            ),
          ],
        ),
        _Section(
          title: 'Backup',
          children: [
            ListTile(
              leading: const Icon(Icons.cloud_upload_rounded),
              title: const Text('Back up'),
              subtitle: const Text(
                'Save albums, collages and settings to a file',
              ),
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
        _Section(
          title: 'Privacy',
          children: [
            ListTile(
              leading: const Icon(Icons.fingerprint_rounded),
              title: const Text('Hidden vault'),
              subtitle: Text(
                '${s.hiddenAlbums.length} folders, ${s.hiddenAssets.length} items',
              ),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: () => VaultScreen.open(context),
            ),
          ],
        ),
        _Section(
          title: 'About',
          children: [
            ListTile(
              leading: Icon(Icons.photo_library_rounded, color: context.accent),
              title: const Text('zrGallery 1.0'),
              subtitle: const Text(
                'Built with Flutter. Your photos never '
                'leave your phone.',
              ),
            ),
          ],
        ),
      ],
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

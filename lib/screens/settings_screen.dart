import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass.dart';
import 'home_shell.dart';
import 'vault_screen.dart';

/// Fourth tab: look and feel, slideshow and vault.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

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

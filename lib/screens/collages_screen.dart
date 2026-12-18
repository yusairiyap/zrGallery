import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../models/collage.dart';
import '../widgets/album_card.dart';
import '../widgets/collage_view.dart';
import '../widgets/glass.dart';
import '../widgets/glass_menu.dart';
import '../widgets/sort_menu.dart';
import '../widgets/sheets.dart';
import 'collage_screen.dart';
import 'home_shell.dart';

/// Third tab: saved collages ("presets") with live previews, grouped in
/// folders the user makes.
class CollagesScreen extends StatefulWidget {
  const CollagesScreen({super.key});

  @override
  State<CollagesScreen> createState() => _CollagesScreenState();
}

class _CollagesScreenState extends State<CollagesScreen> {
  /// null shows every collage.
  String? _folder;

  Future<void> _newFolder() async {
    final name = await askName(context, title: 'New folder', action: 'Create');
    if (name == null || !mounted) return;
    final folder = AppScope.read(context).createCollageFolder(name);
    setState(() => _folder = folder.id);
  }

  void _folderMenu(String id, String name) {
    final settings = AppScope.read(context);
    showActionSheet(
      context,
      title: name,
      actions: [
        SheetAction(Icons.edit_rounded, 'Rename', () async {
          final n = await askName(
            context,
            title: 'Rename folder',
            initial: name,
          );
          if (n != null) settings.renameCollageFolder(id, n);
        }),
        SheetAction(Icons.delete_outline_rounded, 'Delete folder', () async {
          final ok = await confirm(
            context,
            title: 'Delete "$name"?',
            message: 'The collages inside move back to All.',
          );
          if (!ok) return;
          settings.deleteCollageFolder(id);
          if (_folder == id) setState(() => _folder = null);
        }),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final folders = settings.collageFolders;
    if (_folder != null && !folders.any((f) => f.id == _folder)) {
      _folder = null;
    }
    final presets =
        (_folder == null
              ? List.of(settings.collages)
              : settings.collages.where((c) => c.folderId == _folder).toList())
          ..sort(
            (a, b) => switch (settings.collageSort) {
              'oldest' => a.createdAt.compareTo(b.createdAt),
              'name' => a.name.toLowerCase().compareTo(b.name.toLowerCase()),
              _ => b.createdAt.compareTo(a.createdAt),
            },
          );
    return LayoutBuilder(
      builder: (context, box) {
        final columns = cardColumns(box.maxWidth, cardWidth: 200);
        return CustomScrollView(
          slivers: [
            SliverToBoxAdapter(
              child: PageTitle(
                title: 'Collages',
                subtitle: presets.isEmpty
                    ? 'Select items in any album, then tap Collage'
                    : '${presets.length} saved',
                actions: [
                  GlassMenuButton(
                    icon: Icons.sort_rounded,
                    tooltip: 'Sort',
                    entries: () => collageSortEntries(settings),
                  ),
                  GlassIconButton(
                    icon: Icons.add_rounded,
                    tooltip: 'New collage',
                    onPressed: () => CollageScreen.open(context),
                  ),
                ],
              ),
            ),
            SliverToBoxAdapter(
              child: SizedBox(
                height: 46,
                child: ListView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
                  children: [
                    _FolderChip(
                      icon: Icons.dashboard_rounded,
                      label: 'All',
                      selected: _folder == null,
                      onTap: () => setState(() => _folder = null),
                    ),
                    for (final f in folders)
                      _FolderChip(
                        icon: Icons.folder_rounded,
                        label:
                            '${f.name}  ${settings.collages.where((c) => c.folderId == f.id).length}',
                        selected: _folder == f.id,
                        onTap: () => setState(() => _folder = f.id),
                        onLongPress: () => _folderMenu(f.id, f.name),
                      ),
                    _FolderChip(
                      icon: Icons.create_new_folder_rounded,
                      label: 'New folder',
                      selected: false,
                      onTap: _newFolder,
                    ),
                  ],
                ),
              ),
            ),
            if (presets.isEmpty && _folder != null)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.all(28),
                  child: Text(
                    'This folder is empty. Long-press a collage and pick '
                    'Move to folder.',
                    textAlign: TextAlign.center,
                    style: TextStyle(color: context.onGlassMuted),
                  ),
                ),
              ),
            if (presets.isEmpty && _folder == null)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Glass(
                    radius: 28,
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      children: [
                        Icon(
                          Icons.dashboard_customize_rounded,
                          size: 52,
                          color: context.accent,
                        ),
                        const SizedBox(height: 12),
                        const Text(
                          'Photos and videos play side by side in a collage. '
                          'Drag the lines between tiles to resize them. '
                          'Layouts you save show up here.',
                          textAlign: TextAlign.center,
                        ),
                        const SizedBox(height: 16),
                        FilledButton.icon(
                          onPressed: () => CollageScreen.open(context),
                          icon: const Icon(Icons.add_rounded),
                          label: const Text('New collage'),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            SliverPadding(
              padding: EdgeInsets.fromLTRB(16, 0, 16, navClearance(context)),
              sliver: SliverGrid.builder(
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: columns,
                  mainAxisSpacing: 14,
                  crossAxisSpacing: 14,
                  childAspectRatio: 0.72,
                ),
                itemCount: presets.length,
                itemBuilder: (context, i) => _PresetCard(preset: presets[i]),
              ),
            ),
          ],
        );
      },
    );
  }
}

class _FolderChip extends StatelessWidget {
  const _FolderChip({
    required this.icon,
    required this.label,
    required this.selected,
    required this.onTap,
    this.onLongPress,
  });

  final IconData icon;
  final String label;
  final bool selected;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(right: 8),
      child: GestureDetector(
        onTap: onTap,
        onLongPress: onLongPress,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 200),
          padding: const EdgeInsets.symmetric(horizontal: 14),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(19),
            color: selected
                ? context.accent.withValues(alpha: 0.85)
                : context.onGlass.withValues(alpha: 0.08),
            border: Border.all(
              color: selected
                  ? Colors.transparent
                  : context.onGlassMuted.withValues(alpha: 0.3),
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                icon,
                size: 17,
                color: selected ? Colors.white : context.onGlass,
              ),
              const SizedBox(width: 6),
              Text(
                label,
                style: TextStyle(
                  fontWeight: FontWeight.w600,
                  color: selected ? Colors.white : context.onGlass,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PresetCard extends StatelessWidget {
  const _PresetCard({required this.preset});
  final CollagePreset preset;

  Future<void> _moveToFolder(BuildContext context, AppSettings settings) async {
    await showActionSheet(
      context,
      title: 'Move "${preset.name}" to',
      actions: [
        SheetAction(
          Icons.dashboard_rounded,
          'No folder',
          () => settings.moveCollageToFolder(preset.id, null),
        ),
        for (final f in settings.collageFolders)
          SheetAction(
            preset.folderId == f.id
                ? Icons.check_circle_rounded
                : Icons.folder_rounded,
            f.name,
            () => settings.moveCollageToFolder(preset.id, f.id),
          ),
        SheetAction(Icons.create_new_folder_rounded, 'New folder', () async {
          final name = await askName(
            context,
            title: 'New folder',
            action: 'Create',
          );
          if (name == null) return;
          final folder = settings.createCollageFolder(name);
          settings.moveCollageToFolder(preset.id, folder.id);
        }),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.read(context);
    final style = preset.style.copyWith(
      gap: preset.style.gap / 2,
      radius: preset.style.radius / 2,
    );
    return GestureDetector(
      onTap: () => CollageScreen.open(context, preset: preset),
      onLongPress: () => showActionSheet(
        context,
        title: preset.name,
        actions: [
          SheetAction(Icons.edit_rounded, 'Rename', () async {
            final name = await askName(
              context,
              title: 'Rename collage',
              initial: preset.name,
            );
            if (name != null) settings.renameCollage(preset.id, name);
          }),
          SheetAction(
            Icons.drive_file_move_rounded,
            'Move to folder',
            () => _moveToFolder(context, settings),
          ),
          SheetAction(Icons.delete_outline_rounded, 'Delete', () async {
            final ok = await confirm(
              context,
              title: 'Delete "${preset.name}"?',
              message: 'Only the saved layout is deleted, not your photos.',
            );
            if (ok) settings.deleteCollage(preset.id);
          }),
        ],
      ),
      child: Glass(
        radius: 24,
        padding: const EdgeInsets.all(8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: CollageView(
                node: preset.root,
                style: style,
                interactive: false,
                onChanged: () {},
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(6, 8, 6, 2),
              child: Text(
                preset.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  color: context.onGlass,
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(6, 0, 6, 4),
              child: Text(
                '${preset.root.ids.length} items',
                style: TextStyle(fontSize: 12, color: context.onGlassMuted),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

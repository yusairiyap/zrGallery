import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass.dart';
import '../widgets/sheets.dart';
import '../widgets/shimmer.dart';
import 'album_screen.dart';
import 'home_shell.dart';
import 'vault_screen.dart';

/// First tab: the user's own albums, then every folder on the phone.
/// On wide screens the selected album opens right next to the list, and
/// the line between the two panes can be dragged to resize them.
class AlbumsScreen extends StatefulWidget {
  const AlbumsScreen({super.key});

  @override
  State<AlbumsScreen> createState() => _AlbumsScreenState();
}

class _AlbumsScreenState extends State<AlbumsScreen> {
  List<AlbumSource>? _folders;
  String? _selectedId;
  double? _dragWidth;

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
    setState(() => _folders = folders.map(AlbumSource.folder).toList());
  }

  void _open(AlbumSource album) {
    if (context.isWide) {
      setState(() => _selectedId = album.id);
    } else {
      Navigator.of(context)
          .push(MaterialPageRoute(builder: (_) => AlbumScreen(source: album)));
    }
  }

  Future<void> _newAlbum() async {
    final name = await askName(context, title: 'New album', action: 'Create');
    if (name == null || !mounted) return;
    final album = AppScope.read(context).createAlbum(name);
    showGlassToast(context, 'Album "${album.name}" created');
  }

  void _showAlbumMenu(AlbumSource album) {
    final settings = AppScope.read(context);
    final customId = album.customId;
    final index = customId == null
        ? -1
        : settings.customAlbums.indexWhere((a) => a.id == customId);
    showActionSheet(
      context,
      title: album.name,
      actions: [
        if (customId != null)
          SheetAction(Icons.edit_rounded, 'Rename', () async {
            final name = await askName(
              context,
              title: 'Rename album',
              initial: album.name,
            );
            if (name != null) settings.renameAlbum(customId, name);
          }),
        if (customId != null && index > 0)
          SheetAction(
            Icons.arrow_back_rounded,
            'Move earlier',
            () => settings.moveAlbum(index, index - 1),
          ),
        if (customId != null && index < settings.customAlbums.length - 1)
          SheetAction(
            Icons.arrow_forward_rounded,
            'Move later',
            () => settings.moveAlbum(index, index + 1),
          ),
        if (settings.backgroundFor(album.id) != null)
          SheetAction(
            Icons.hide_image_outlined,
            'Remove background',
            () => settings.setBackground(album.id, null),
          ),
        SheetAction(Icons.visibility_off_rounded, 'Hide from list', () {
          settings.setListHidden(album.id, true);
          if (_selectedId == album.id) setState(() => _selectedId = null);
          showGlassToast(
            context,
            '${album.name} hidden. Show it again in Settings.',
          );
        }, subtitle: 'Show it again any time from Settings'),
        if (customId == null)
          SheetAction(Icons.lock_outline_rounded, 'Move folder to vault', () {
            settings.setAlbumHidden(album.id, true);
            showGlassToast(context, '${album.name} moved to vault');
          }, subtitle: 'Hidden here until unlocked'),
        if (customId != null)
          SheetAction(Icons.delete_outline_rounded, 'Delete album', () async {
            final ok = await confirm(
              context,
              title: 'Delete "${album.name}"?',
              message:
                  'Only the album goes. Your photos and videos stay '
                  'where they are.',
            );
            if (!ok) return;
            settings.deleteAlbum(customId);
            if (_selectedId == album.id) setState(() => _selectedId = null);
          }),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    bool visible(AlbumSource a) =>
        !settings.hiddenAlbums.contains(a.id) && !settings.isListHidden(a.id);
    final custom = settings.customAlbums
        .map(AlbumSource.custom)
        .where(visible)
        .toList();
    final folders = settings.sortFolders(
      (_folders ?? const <AlbumSource>[]).where(visible).toList(),
      (a) => a.id,
    );
    final all = [...custom, ...folders];
    final wide = context.isWide;
    AlbumSource? selected;
    for (final a in all) {
      if (a.id == _selectedId) selected = a;
    }

    Widget section(String text, {Widget? trailing}) => SliverToBoxAdapter(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(22, 6, 16, 10),
        child: Row(
          children: [
            Expanded(
              child: Text(
                text,
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 16,
                  color: context.onGlass,
                ),
              ),
            ),
            ?trailing,
          ],
        ),
      ),
    );

    Widget grid(List<Widget> cards, int columns, {double bottom = 18}) =>
        SliverPadding(
          padding: EdgeInsets.fromLTRB(16, 0, 16, bottom),
          sliver: SliverGrid.count(
            crossAxisCount: columns,
            mainAxisSpacing: 14,
            crossAxisSpacing: 14,
            childAspectRatio: 0.82,
            children: cards,
          ),
        );

    // Press and hold a card to pick it up, then drag it over another card
    // to reorder. Letting go without moving opens the album's menu.
    Widget card(AlbumSource a) => _ReorderCard(
      key: ValueKey('reorder:${a.id}'),
      album: a,
      onMenu: () => _showAlbumMenu(a),
      onHover: (from) {
        if (from.isCustom != a.isCustom) return;
        if (a.isCustom) {
          settings.moveAlbumById(from.customId!, a.customId!);
        } else {
          settings.moveFolder([for (final f in folders) f.id], from.id, a.id);
        }
      },
      child: AlbumCard(
        key: ValueKey(
          a.isCustom
              ? '${a.id}:${settings.customAlbum(a.customId!)?.assetIds.take(1).join()}'
                    ':${settings.customAlbum(a.customId!)?.assetIds.length}'
              : a.id,
        ),
        source: a,
        selected: wide && _selectedId == a.id,
        onTap: () => _open(a),
      ),
    );

    final list = LayoutBuilder(
      builder: (context, box) {
        final columns = (box.maxWidth / 190).floor().clamp(2, 6);
        return CustomScrollView(
          slivers: [
            SliverToBoxAdapter(
              child: PageTitle(
                title: 'zrGallery',
                subtitle: _folders == null
                    ? 'Loading…'
                    : '${custom.length} albums · ${folders.length} folders',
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
            section(
              'My albums',
              trailing: GlassIconButton(
                icon: Icons.add_rounded,
                size: 36,
                tooltip: 'New album',
                onPressed: _newAlbum,
              ),
            ),
            grid([
              for (final a in custom) card(a),
              _NewAlbumCard(onTap: _newAlbum),
            ], columns),
            section('Folders'),
            if (_folders == null)
              grid(
                [for (var i = 0; i < columns * 2; i++) const _LoadingCard()],
                columns,
                bottom: navClearance(context),
              )
            else
              grid(
                [for (final a in folders) card(a)],
                columns,
                bottom: navClearance(context),
              ),
          ],
        );
      },
    );

    if (!wide) return list;
    return LayoutBuilder(
      builder: (context, box) {
        final min = 300.0;
        final max = (box.maxWidth * 0.6).clamp(min, double.infinity);
        final width = (_dragWidth ?? settings.albumPaneWidth).clamp(min, max);
        return Row(
          children: [
            SizedBox(width: width, child: list),
            _PaneHandle(
              onDrag: (dx) =>
                  setState(() => _dragWidth = (width + dx).clamp(min, max)),
              onEnd: () {
                final w = _dragWidth;
                if (w != null) settings.setAlbumPaneWidth(w);
                _dragWidth = null;
              },
            ),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(0, 12, 12, 12),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(30),
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 320),
                    switchInCurve: Curves.easeOutCubic,
                    transitionBuilder: (child, anim) => FadeTransition(
                      opacity: anim,
                      child: ScaleTransition(
                        scale: Tween(begin: 0.97, end: 1.0).animate(anim),
                        child: child,
                      ),
                    ),
                    child: selected == null
                        ? Glass(
                            key: const ValueKey('empty'),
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
                                    'Pick an album',
                                    style: TextStyle(
                                      color: context.onGlassMuted,
                                    ),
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
            ),
          ],
        );
      },
    );
  }
}

/// An album card that can be picked up and dropped on another card of the
/// same kind (custom album or folder). Cards move out of the way while the
/// finger is still down, so the grid shows the new order live.
class _ReorderCard extends StatefulWidget {
  const _ReorderCard({
    super.key,
    required this.album,
    required this.child,
    required this.onHover,
    required this.onMenu,
  });

  final AlbumSource album;
  final Widget child;
  final ValueChanged<AlbumSource> onHover;
  final VoidCallback onMenu;

  @override
  State<_ReorderCard> createState() => _ReorderCardState();
}

class _ReorderCardState extends State<_ReorderCard> {
  bool _dragging = false;
  double _moved = 0;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) => DragTarget<AlbumSource>(
        onWillAcceptWithDetails: (d) {
          final from = d.data;
          if (from.id == widget.album.id ||
              from.isCustom != widget.album.isCustom) {
            return false;
          }
          widget.onHover(from);
          return true;
        },
        builder: (context, candidates, _) => LongPressDraggable<AlbumSource>(
          data: widget.album,
          onDragStarted: () => setState(() {
            _dragging = true;
            _moved = 0;
          }),
          onDragUpdate: (d) => _moved += d.delta.distance,
          onDragEnd: (_) {
            setState(() => _dragging = false);
            if (_moved < 12) widget.onMenu();
          },
          feedback: SizedBox(
            width: box.maxWidth,
            height: box.maxHeight,
            child: Transform.scale(
              scale: 1.06,
              child: Opacity(opacity: 0.92, child: widget.child),
            ),
          ),
          childWhenDragging: null,
          child: AnimatedOpacity(
            duration: const Duration(milliseconds: 160),
            opacity: _dragging ? 0.25 : 1,
            child: widget.child,
          ),
        ),
      ),
    );
  }
}

/// The grab line between the album list and the open album.
class _PaneHandle extends StatefulWidget {
  const _PaneHandle({required this.onDrag, required this.onEnd});

  final ValueChanged<double> onDrag;
  final VoidCallback onEnd;

  @override
  State<_PaneHandle> createState() => _PaneHandleState();
}

class _PaneHandleState extends State<_PaneHandle> {
  bool _active = false;

  @override
  Widget build(BuildContext context) {
    return MouseRegion(
      cursor: SystemMouseCursors.resizeColumn,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onHorizontalDragStart: (_) => setState(() => _active = true),
        onHorizontalDragUpdate: (d) => widget.onDrag(d.delta.dx),
        onHorizontalDragEnd: (_) {
          setState(() => _active = false);
          widget.onEnd();
        },
        onHorizontalDragCancel: () {
          setState(() => _active = false);
          widget.onEnd();
        },
        child: SizedBox(
          width: 20,
          child: Center(
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 160),
              width: _active ? 6 : 4,
              height: _active ? 96 : 56,
              decoration: BoxDecoration(
                color: _active
                    ? context.accent
                    : context.onGlassMuted.withValues(alpha: 0.5),
                borderRadius: BorderRadius.circular(3),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _NewAlbumCard extends StatelessWidget {
  const _NewAlbumCard({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Glass(
        radius: 26,
        child: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                Icons.add_photo_alternate_rounded,
                size: 40,
                color: context.accent,
              ),
              const SizedBox(height: 8),
              Text(
                'New album',
                style: TextStyle(
                  color: context.onGlass,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _LoadingCard extends StatelessWidget {
  const _LoadingCard();

  @override
  Widget build(BuildContext context) => const Shimmer(radius: 26);
}

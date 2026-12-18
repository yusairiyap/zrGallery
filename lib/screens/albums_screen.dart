import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/edge_scroll.dart';
import '../widgets/glass.dart';
import '../widgets/glass_menu.dart';
import '../widgets/pinch_columns.dart';
import '../widgets/sheets.dart';
import '../widgets/shimmer.dart';
import '../widgets/sort_menu.dart';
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

  /// Item count and newest date per album, for sorting by them.
  final Map<String, (int, DateTime?)> _stats = {};
  bool _statsLoading = false;

  /// Holding an empty spot fades the albums out to show the background.
  bool _peek = false;

  void _setPeek(bool value) {
    if (_peek == value) return;
    if (value) HapticFeedback.mediumImpact();
    setState(() => _peek = value);
  }

  /// Moves a device folder into My albums or back to Folders, as when
  /// it is dropped on the other section.
  void _moveSection(AlbumSource folder, {required bool toMine}) {
    if (folder.customId != null) return;
    HapticFeedback.mediumImpact();
    AppScope.read(context).setInMyAlbums(folder.id, toMine);
    showGlassToast(
      context,
      toMine
          ? '${folder.name} is in My albums'
          : '${folder.name} is back in Folders',
    );
  }

  Widget _maybeDrop(bool? toMine, Widget child) => toMine == null
      ? child
      : _SectionDrop(
          toMine: toMine,
          onDrop: (f) => _moveSection(f, toMine: toMine),
          child: child,
        );

  Widget _holdToPeek(Widget child) => GestureDetector(
    behavior: HitTestBehavior.opaque,
    onLongPressStart: (_) => _setPeek(true),
    onLongPressEnd: (_) => _setPeek(false),
    onLongPressCancel: () => _setPeek(false),
    child: child,
  );

  Future<void> _loadStats(List<AlbumSource> albums) async {
    if (_statsLoading) return;
    _statsLoading = true;
    for (final a in albums) {
      if (_stats.containsKey(a.id)) continue;
      try {
        _stats[a.id] = await a.stats();
      } catch (_) {
        _stats[a.id] = (0, null);
      }
    }
    _statsLoading = false;
    if (mounted) setState(() {});
  }

  /// The albums in the order picked in the sort menu. Pinned albums stay
  /// first whatever the order.
  List<AlbumSource> _ordered(List<AlbumSource> list, AppSettings settings) {
    final sort = settings.albumSort;
    if (sort == 'custom') return list;
    if (sort != 'name' && list.any((a) => !_stats.containsKey(a.id))) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _loadStats(list));
    }
    final epoch = DateTime.fromMillisecondsSinceEpoch(0);
    int compare(AlbumSource a, AlbumSource b) => switch (sort) {
      'name' => a.name.toLowerCase().compareTo(b.name.toLowerCase()),
      'count' => (_stats[b.id]?.$1 ?? -1).compareTo(_stats[a.id]?.$1 ?? -1),
      _ => (_stats[b.id]?.$2 ?? epoch).compareTo(_stats[a.id]?.$2 ?? epoch),
    };
    return List.of(list)..sort((a, b) {
      final pa = settings.isPinned(a.id);
      final pb = settings.isPinned(b.id);
      if (pa != pb) return pa ? -1 : 1;
      return compare(a, b);
    });
  }

  // Dragging a card near the top or bottom edge scrolls the list; holding
  // it on the "Top" zone jumps straight to the top.
  final _scroll = ScrollController();
  late final _edge = EdgeAutoScroller(
    controller: _scroll,
    onChanged: () {
      if (mounted) setState(() {});
    },
  );

  @override
  void initState() {
    super.initState();
    MediaRepository.instance.addListener(_load);
    _load();
  }

  @override
  void dispose() {
    MediaRepository.instance.removeListener(_load);
    _edge.dispose();
    _scroll.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final folders = await MediaRepository.instance.folders();
    if (!mounted) return;
    _stats.clear();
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
        SheetAction(
          settings.isPinned(album.id)
              ? Icons.push_pin_outlined
              : Icons.push_pin_rounded,
          settings.isPinned(album.id) ? 'Unpin' : 'Pin to top',
          () => settings.setPinned(album.id, !settings.isPinned(album.id)),
        ),
        if (customId == null)
          SheetAction(
            settings.isInMyAlbums(album.id)
                ? Icons.folder_open_rounded
                : Icons.collections_bookmark_rounded,
            settings.isInMyAlbums(album.id)
                ? 'Move back to Folders'
                : 'Show in My albums',
            () => settings.setInMyAlbums(
              album.id,
              !settings.isInMyAlbums(album.id),
            ),
            subtitle: settings.isInMyAlbums(album.id)
                ? null
                : 'The folder stays on your device, it just shows up there',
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
    final allFolders = (_folders ?? const <AlbumSource>[])
        .where(visible)
        .toList();
    // "My albums": albums made here plus folders the user moved there.
    final mine = _ordered(
      settings.sortByOrder(
        [...custom, ...allFolders.where((f) => settings.isInMyAlbums(f.id))],
        (a) => a.id,
        mine: true,
      ),
      settings,
    );
    final folders = _ordered(
      settings.sortByOrder(
        allFolders.where((f) => !settings.isInMyAlbums(f.id)).toList(),
        (a) => a.id,
        mine: false,
      ),
      settings,
    );
    final byHand = settings.albumSort == 'custom';
    final all = [...mine, ...folders];
    final wide = context.isWide;
    AlbumSource? selected;
    for (final a in all) {
      if (a.id == _selectedId) selected = a;
    }

    Widget section(String text, {Widget? trailing, bool? dropToMine}) =>
        SliverToBoxAdapter(
          child: _holdToPeek(
            _maybeDrop(
              dropToMine,
              Padding(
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
            ),
          ),
        );

    // Edge to edge is for photo and video grids only; album cards keep
    // their rounded look.
    const flat = false;
    Widget grid(
      List<Widget> cards,
      int columns,
      double width, {
      double bottom = 18,
    }) => SliverPadding(
      padding: albumGridPadding(flat: flat, bottom: bottom),
      sliver: PinchScaled(
        sliver: SliverGrid(
          gridDelegate: albumGridDelegate(
            flat: flat,
            columns: columns,
            width: width,
          ),
          delegate: SliverChildListDelegate(cards),
        ),
      ),
    );

    // Press and hold a card to pick it up, then drag it over another card
    // in the same section to reorder. Letting go without moving opens the
    // album's menu.
    Widget card(AlbumSource a, {required bool inMine}) => _ReorderCard(
      key: ValueKey('reorder:${a.id}'),
      album: a,
      mine: inMine,
      onMenu: () => _showAlbumMenu(a),
      onDragStarted: _edge.start,
      onDragMoved: (g) =>
          _edge.move(g, topInset: MediaQuery.paddingOf(context).top),
      onDragEnded: _edge.stop,
      onCrossDrop: (folder) => _moveSection(folder, toMine: inMine),
      // Dragging only rearranges in "My order"; in a sorted list the card
      // just lifts and drops back.
      onHover: (from) {
        if (!byHand) return;
        settings.moveInSection(
          [for (final x in inMine ? mine : folders) x.id],
          from.id,
          a.id,
          mine: inMine,
        );
      },
      child: Stack(
        fit: StackFit.expand,
        children: [
          AlbumCard(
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
          if (settings.isPinned(a.id))
            const Positioned(
              top: 10,
              left: 10,
              child: IgnorePointer(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: Color(0x73000000),
                  ),
                  child: Padding(
                    padding: EdgeInsets.all(6),
                    child: Icon(
                      Icons.push_pin_rounded,
                      size: 15,
                      color: Colors.white,
                    ),
                  ),
                ),
              ),
            ),
        ],
      ),
    );

    final list = LayoutBuilder(
      builder: (context, box) {
        final columns = albumColumns(
          box.maxWidth,
          flat: flat,
          preferred: settings.albumColumns,
        );
        final title = _holdToPeek(
          PageTitle(
            title: 'zrGallery',
            subtitle: _folders == null
                ? 'Loading…'
                : '${mine.length} albums · ${folders.length} folders',
            actions: [
              GlassMenuButton(
                icon: Icons.sort_rounded,
                tooltip: 'Sort',
                entries: () => [
                  ...albumSortEntries(settings),
                  const GlassMenuDivider(),
                  ...itemSortEntries(settings),
                ],
              ),
              GlassIconButton(
                icon: context.isDark
                    ? Icons.light_mode_rounded
                    : Icons.dark_mode_rounded,
                tooltip: 'Switch light / dark',
                onPressed: () => settings.setThemeMode(
                  context.isDark ? ThemeMode.light : ThemeMode.dark,
                ),
              ),
              if (settings.showVaultButton)
                GlassIconButton(
                  icon: Icons.lock_rounded,
                  tooltip: 'Vault',
                  onPressed: () => VaultScreen.open(context),
                ),
            ],
          ),
        );
        Widget scroll(bool pinching) => CustomScrollView(
          key: _edge.viewKey,
          controller: _scroll,
          physics: pinching ? const NeverScrollableScrollPhysics() : null,
          slivers: [
            SliverToBoxAdapter(child: title),
            section(
              'My albums',
              dropToMine: true,
              trailing: GlassIconButton(
                icon: Icons.add_rounded,
                size: 36,
                tooltip: 'New album',
                onPressed: _newAlbum,
              ),
            ),
            grid(
              [
                for (final a in mine) card(a, inMine: true),
                _SectionDrop(
                  toMine: true,
                  radius: 26,
                  onDrop: (f) => _moveSection(f, toMine: true),
                  child: _NewAlbumCard(onTap: _newAlbum),
                ),
              ],
              columns,
              box.maxWidth,
            ),
            section('Folders', dropToMine: false),
            if (_folders == null)
              grid(
                [for (var i = 0; i < columns * 2; i++) const _LoadingCard()],
                columns,
                box.maxWidth,
                bottom: 0,
              )
            else
              grid(
                [for (final a in folders) card(a, inMine: false)],
                columns,
                box.maxWidth,
                bottom: 0,
              ),
            // Under the last row: hold here to peek too.
            SliverFillRemaining(
              hasScrollBody: false,
              child: _holdToPeek(SizedBox(height: navClearance(context))),
            ),
          ],
        );
        return PinchColumns(
          columns: columns,
          max: maxAlbumColumns(box.maxWidth, flat: flat),
          onColumns: settings.setAlbumColumns,
          builder: (context, pinching) => AnimatedOpacity(
            opacity: _peek ? 0 : 1,
            duration: const Duration(milliseconds: 220),
            curve: Curves.easeOut,
            child: scroll(pinching),
          ),
        );
      },
    );

    // While a card is picked up: a "Top" zone under the status bar.
    final withZone = Stack(
      children: [
        list,
        DragTopZone(scroller: _edge),
      ],
    );

    if (!wide) return withZone;
    return LayoutBuilder(
      builder: (context, box) {
        final min = 300.0;
        final max = (box.maxWidth * 0.6).clamp(min, double.infinity);
        final width = (_dragWidth ?? settings.albumPaneWidth).clamp(min, max);
        return Row(
          children: [
            SizedBox(width: width, child: withZone),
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

/// What travels with a picked-up album card.
class _AlbumDrag {
  const _AlbumDrag(this.album, this.mine);
  final AlbumSource album;
  final bool mine;
}

/// An album card that can be picked up and dropped on another card in the
/// same section. Cards move out of the way while the finger is still down,
/// so the grid shows the new order live.
class _ReorderCard extends StatefulWidget {
  const _ReorderCard({
    super.key,
    required this.album,
    required this.mine,
    required this.child,
    required this.onHover,
    required this.onMenu,
    required this.onDragStarted,
    required this.onDragMoved,
    required this.onDragEnded,
    required this.onCrossDrop,
  });

  final AlbumSource album;
  final bool mine;

  /// A device folder from the other section was dropped on this card: it
  /// moves into this card's section.
  final ValueChanged<AlbumSource> onCrossDrop;
  final Widget child;
  final ValueChanged<AlbumSource> onHover;
  final VoidCallback onMenu;
  final VoidCallback onDragStarted;
  final ValueChanged<Offset> onDragMoved;
  final VoidCallback onDragEnded;

  @override
  State<_ReorderCard> createState() => _ReorderCardState();
}

class _ReorderCardState extends State<_ReorderCard> {
  bool _dragging = false;
  double _moved = 0;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) => DragTarget<_AlbumDrag>(
        onWillAcceptWithDetails: (d) {
          final from = d.data;
          if (from.album.id == widget.album.id) return false;
          if (from.mine != widget.mine) return from.album.customId == null;
          widget.onHover(from.album);
          return true;
        },
        onAcceptWithDetails: (d) {
          if (d.data.mine != widget.mine) widget.onCrossDrop(d.data.album);
        },
        builder: (context, candidates, _) => _DropGlow(
          active: candidates.any((c) => c != null && c.mine != widget.mine),
          radius: 26,
          child: LongPressDraggable<_AlbumDrag>(
            data: _AlbumDrag(widget.album, widget.mine),
            onDragStarted: () {
              setState(() {
                _dragging = true;
                _moved = 0;
              });
              widget.onDragStarted();
            },
            onDragUpdate: (d) {
              _moved += d.delta.distance;
              widget.onDragMoved(d.globalPosition);
            },
            onDragEnd: (_) {
              if (mounted) setState(() => _dragging = false);
              widget.onDragEnded();
              if (_moved < 12) widget.onMenu();
            },
            // The picked-up copy is drawn in the overlay, outside the page's
            // Material, so give it the same text style and text scale.
            feedback: Material(
              type: MaterialType.transparency,
              child: MediaQuery(
                data: MediaQuery.of(context),
                child: SizedBox(
                  width: box.maxWidth,
                  height: box.maxHeight,
                  child: Transform.scale(
                    scale: 1.06,
                    child: Opacity(opacity: 0.92, child: widget.child),
                  ),
                ),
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
      ),
    );
  }
}

/// Where a dragged folder can be dropped to move it between My albums
/// and Folders. Lights up while a folder from the other section is over it.
class _SectionDrop extends StatelessWidget {
  const _SectionDrop({
    required this.toMine,
    required this.onDrop,
    required this.child,
    this.radius = 18,
  });

  final bool toMine;
  final ValueChanged<AlbumSource> onDrop;
  final Widget child;
  final double radius;

  @override
  Widget build(BuildContext context) => DragTarget<_AlbumDrag>(
    onWillAcceptWithDetails: (d) =>
        d.data.mine != toMine && d.data.album.customId == null,
    onAcceptWithDetails: (d) => onDrop(d.data.album),
    builder: (context, candidates, _) =>
        _DropGlow(active: candidates.isNotEmpty, radius: radius, child: child),
  );
}

class _DropGlow extends StatelessWidget {
  const _DropGlow({
    required this.active,
    required this.radius,
    required this.child,
  });

  final bool active;
  final double radius;
  final Widget child;

  @override
  Widget build(BuildContext context) => AnimatedScale(
    scale: active ? 0.95 : 1,
    duration: const Duration(milliseconds: 180),
    curve: Curves.easeOutCubic,
    child: AnimatedContainer(
      duration: const Duration(milliseconds: 180),
      foregroundDecoration: BoxDecoration(
        borderRadius: BorderRadius.circular(radius),
        border: Border.all(
          color: active ? context.accent : Colors.transparent,
          width: 2.5,
        ),
        color: active
            ? context.accent.withValues(alpha: 0.12)
            : Colors.transparent,
      ),
      child: child,
    ),
  );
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
    // A plain tinted card: a live blur inside a scrolling grid is costly.
    return GestureDetector(
      onTap: onTap,
      child: DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(26),
          color: context.onGlass.withValues(
            alpha: context.isDark ? 0.07 : 0.05,
          ),
          border: Border.all(color: context.onGlass.withValues(alpha: 0.12)),
        ),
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

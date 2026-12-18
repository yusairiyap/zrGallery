import 'dart:async';
import 'dart:math' as math;

import 'package:flutter_staggered_grid_view/flutter_staggered_grid_view.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../core/platform.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/edge_scroll.dart';
import '../widgets/expandable_bar.dart';
import '../widgets/file_actions.dart';
import '../widgets/glass.dart';
import '../widgets/glass_menu.dart';
import '../widgets/media.dart';
import '../widgets/pinch_columns.dart';
import '../widgets/sheets.dart';
import '../widgets/shimmer.dart';
import '../widgets/sort_menu.dart';
import 'asset_picker.dart';
import 'collage_screen.dart';
import 'slideshow_screen.dart';
import 'viewer_screen.dart';

/// One folder (or smart album): its custom background, a uniform or masonry
/// grid, and multi-select for collages, slideshows, favourites and hiding.
class AlbumScreen extends StatefulWidget {
  const AlbumScreen({
    super.key,
    required this.source,
    this.embedded = false,
    this.vaultMode = false,
  });

  final AlbumSource source;

  /// True when shown inside the tablet two-pane layout (no back button).
  final bool embedded;

  /// True inside the vault: hidden items are shown and can be unhidden.
  final bool vaultMode;

  @override
  State<AlbumScreen> createState() => _AlbumScreenState();
}

class _AlbumScreenState extends State<AlbumScreen> {
  List<AssetEntity> _all = const [];
  bool _loading = true;
  final Set<String> _selected = {};
  StreamSubscription<List<AssetEntity>>? _sub;
  final ScrollController _scroll = ScrollController();

  // Arrange mode: dragging near the edges scrolls, the "Top" zone jumps up.
  late final _edge = EdgeAutoScroller(
    controller: _scroll,
    onChanged: () {
      if (mounted) setState(() {});
    },
  );

  /// Drag-to-arrange mode, only for albums made in zrGallery.
  bool _arranging = false;
  String? _loadedSignature;

  /// Holding an empty spot fades the items out to show the background.
  bool _peek = false;

  /// How many items the album has, known before they load, so the
  /// placeholder shows about the right number of tiles.
  int? _expected;

  void _setPeek(bool value) {
    if (_peek == value) return;
    if (value && (_selecting || _arranging)) return;
    if (value) HapticFeedback.mediumImpact();
    setState(() => _peek = value);
  }

  bool get _selecting => _selected.isNotEmpty;
  String? get _customId => widget.source.customId;

  @override
  void initState() {
    super.initState();
    MediaRepository.instance.addListener(_load);
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
    widget.source.count().then((n) {
      if (mounted) setState(() => _expected = n);
    }, onError: (_) {});
  }

  @override
  void dispose() {
    MediaRepository.instance.removeListener(_load);
    _sub?.cancel();
    _edge.dispose();
    _scroll.dispose();
    super.dispose();
  }

  void _load() {
    if (!mounted) return;
    _loadedSignature = _signature(AppScope.read(context));
    _sub?.cancel();
    _sub = widget.source
        .load(AppScope.read(context), includeHidden: true)
        .listen(
          (items) {
            if (mounted) setState(() => _all = items);
          },
          onDone: () {
            if (mounted) setState(() => _loading = false);
          },
        );
  }

  /// Which items a custom album holds; when this changes we load again.
  String? _signature(AppSettings settings) {
    final id = _customId;
    if (id == null) return null;
    final ids = settings.customAlbum(id)?.assetIds ?? const <String>[];
    return (List.of(ids)..sort()).join(',');
  }

  List<AssetEntity> _visible(AppSettings settings) {
    final customId = _customId;
    if (customId != null) {
      // Keep the order the user arranged, straight from settings.
      final byId = {for (final a in _all) a.id: a};
      final order = settings.customAlbum(customId)?.assetIds ?? const [];
      return [
        for (final id in order)
          if (byId[id] != null && !settings.hiddenAssets.contains(id))
            byId[id]!,
      ];
    }
    if (widget.source.id == 'smart:favorites') {
      return _all
          .where(
            (a) =>
                settings.favorites.contains(a.id) &&
                (widget.vaultMode || !settings.hiddenAssets.contains(a.id)),
          )
          .toList();
    }
    if (widget.vaultMode) {
      return widget.source.id == 'smart:hidden'
          ? _all.where((a) => settings.hiddenAssets.contains(a.id)).toList()
          : _all;
    }
    return _all.where((a) => !settings.hiddenAssets.contains(a.id)).toList();
  }

  List<AssetEntity> _selectedItems(List<AssetEntity> visible) =>
      visible.where((a) => _selected.contains(a.id)).toList();

  void _toggle(AssetEntity asset) => setState(() {
    if (!_selected.remove(asset.id)) _selected.add(asset.id);
  });

  // Long press selects; keep holding and move the finger to drag the
  // selected items out to another app (browser, chat, split screen).
  bool _pressWasSelected = false;
  bool _draggingOut = false;

  void _pressStart(AssetEntity asset) {
    _draggingOut = false;
    _pressWasSelected = _selected.contains(asset.id);
    if (!_pressWasSelected) setState(() => _selected.add(asset.id));
  }

  void _pressMove(List<AssetEntity> visible, LongPressMoveUpdateDetails d) {
    if (_draggingOut || d.offsetFromOrigin.distance < 24) return;
    _draggingOut = true;
    ScreenControl.dragOut(_selectedItems(visible));
  }

  void _pressEnd(AssetEntity asset) {
    // A plain long press on an item that was already picked un-picks it.
    if (!_draggingOut && _pressWasSelected) _toggle(asset);
    _draggingOut = false;
  }

  Future<void> _pickBackground() async {
    final settings = AppScope.read(context);
    final picked = await AssetPicker.pick(
      context,
      title: 'Folder background',
      sources: [widget.source, AlbumSource.recent()],
    );
    if (picked.isNotEmpty) {
      settings.setBackground(widget.source.id, picked.first.id);
    }
  }

  Future<void> _addItems() async {
    final settings = AppScope.read(context);
    final picked = await AssetPicker.pick(
      context,
      title: 'Add to ${widget.source.name}',
      multiple: true,
      sources: [AlbumSource.recent()],
    );
    if (picked.isEmpty || !mounted) return;
    final added = settings.addToAlbum(_customId!, picked.map((a) => a.id));
    showGlassToast(context, '$added added');
  }

  Future<void> _addSelectionToAlbum(
    List<AssetEntity> items, {
    bool move = false,
  }) async {
    final settings = AppScope.read(context);
    final target = await pickCustomAlbum(
      context,
      title: move ? 'Move to album' : 'Add to album',
      exclude: _customId,
    );
    if (target == null || !mounted) return;
    final ids = items.map((a) => a.id).toList();
    final added = settings.addToAlbum(target, ids);
    if (move && _customId != null) settings.removeFromAlbum(_customId!, ids);
    final name = settings.customAlbum(target)?.name ?? 'album';
    showGlassToast(
      context,
      move ? 'Moved ${ids.length} to $name' : '$added added to $name',
    );
    setState(_selected.clear);
  }

  /// Moves or copies the real files to another phone folder.
  Future<void> _fileAction(
    List<AssetEntity> items, {
    required bool move,
  }) async {
    final source = widget.source;
    final done = await moveOrCopyFiles(
      context,
      items,
      move: move,
      currentFolderId: source.isSmart || source.isCustom ? null : source.id,
    );
    if (done > 0 && mounted) setState(_selected.clear);
  }

  List<GlassMenuEntry> _menuEntries() {
    final settings = AppScope.read(context);
    final hasBg = settings.backgroundFor(widget.source.id) != null;
    final custom = _customId != null;
    return [
      if (custom) ...[
        GlassMenuItem(
          icon: Icons.add_photo_alternate_rounded,
          label: 'Add items',
          onTap: _addItems,
        ),
        GlassMenuItem(
          icon: Icons.swap_horiz_rounded,
          label: 'Arrange items',
          subtitle: 'Hold and drag to a new spot',
          onTap: () => setState(() {
            _selected.clear();
            _arranging = true;
          }),
        ),
      ],
      GlassMenuItem(
        icon: Icons.checklist_rounded,
        label: 'Select items',
        subtitle: 'Or long-press any item',
        onTap: () {
          final visible = _visible(settings);
          if (visible.isNotEmpty) {
            setState(() => _selected.add(visible.first.id));
          }
        },
      ),
      GlassMenuItem(
        icon: Icons.wallpaper_rounded,
        label: custom ? 'Album background' : 'Folder background',
        subtitle: 'Any photo or video, it loops',
        onTap: _pickBackground,
      ),
      if (hasBg)
        GlassMenuItem(
          icon: Icons.hide_image_outlined,
          label: 'Remove background',
          onTap: () => settings.setBackground(widget.source.id, null),
        ),
      if (!widget.source.isSmart && !widget.vaultMode && !custom)
        GlassMenuItem(
          icon: Icons.lock_outline_rounded,
          label: 'Move folder to vault',
          onTap: () {
            settings.setAlbumHidden(widget.source.id, true);
            if (!widget.embedded) Navigator.maybePop(context);
          },
        ),
      if (widget.vaultMode && !widget.source.isSmart)
        GlassMenuItem(
          icon: Icons.lock_open_rounded,
          label: 'Take folder out of vault',
          onTap: () {
            settings.setAlbumHidden(widget.source.id, false);
            Navigator.maybePop(context);
          },
        ),
      // Albums made here keep the order the user arranged.
      if (!custom) ...[const GlassMenuDivider(), ...itemSortEntries(settings)],
    ];
  }

  void _openViewer(List<AssetEntity> items, int index) {
    Navigator.of(context).push(
      PageRouteBuilder(
        opaque: false,
        transitionDuration: const Duration(milliseconds: 280),
        pageBuilder: (_, _, _) => ViewerScreen(
          items: items,
          initialIndex: index,
          albumId: widget.source.id,
          vaultMode: widget.vaultMode,
        ),
        transitionsBuilder: (_, anim, _, child) => FadeTransition(
          opacity: anim,
          child: ScaleTransition(
            scale: Tween(
              begin: 0.94,
              end: 1.0,
            ).animate(CurvedAnimation(parent: anim, curve: Curves.easeOut)),
            child: child,
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final background = settings.backgroundFor(widget.source.id);
    return FolderAccent(
      assetId: background,
      child: Builder(
        builder: (context) => _buildBody(context, settings, background),
      ),
    );
  }

  Widget _buildBody(
    BuildContext context,
    AppSettings settings,
    String? background,
  ) {
    if (_customId != null && _signature(settings) != _loadedSignature) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _load());
    }
    final visible = _visible(settings);
    final top = MediaQuery.paddingOf(context).top;
    final bottom = MediaQuery.paddingOf(context).bottom;

    final grid = LayoutBuilder(
      builder: (context, box) {
        final columns = context.gridColumns(settings.columns, box.maxWidth);
        final masonry = settings.masonry;
        final flat = settings.flatGrid;
        final sidePad = flat ? 0.0 : (masonry ? 10.0 : 6.0);
        final gap = flat ? 0.0 : 4.0;
        final cell = ((box.maxWidth - sidePad * 2) / columns).clamp(
          60.0,
          400.0,
        );
        final thumb = thumbSizeFor(
          cell,
          MediaQuery.devicePixelRatioOf(context),
        );
        Widget tile(int i) {
          final asset = visible[i];
          final plain = AssetTile(
            asset: asset,
            keepShape: masonry,
            selecting: _selecting,
            selected: _selected.contains(asset.id),
            radius: flat ? 0 : 12,
            thumbSize: thumb,
            onTap: _arranging
                ? null
                : () => _selecting ? _toggle(asset) : _openViewer(visible, i),
            onLongPress: _arranging ? null : () => _pressStart(asset),
            onLongPressMove: _arranging ? null : (d) => _pressMove(visible, d),
            onLongPressEnd: _arranging ? null : (_) => _pressEnd(asset),
          );
          if (!_arranging) return plain;
          return _ArrangeTile(
            key: ValueKey(asset.id),
            assetId: asset.id,
            size: cell,
            feedback: AssetTile(asset: asset, radius: 14),
            onHover: (dragged) =>
                settings.moveInAlbum(_customId!, dragged, asset.id),
            onDragStarted: _edge.start,
            onDragMoved: (g) => _edge.move(g, topInset: top + 60),
            onDragEnded: _edge.stop,
            child: plain,
          );
        }

        Widget holdToPeek(Widget child) => GestureDetector(
          behavior: HitTestBehavior.opaque,
          onLongPressStart: (_) => _setPeek(true),
          onLongPressEnd: (_) => _setPeek(false),
          onLongPressCancel: () => _setPeek(false),
          child: child,
        );
        // Before the items arrive: as many soft tiles as the album will
        // have (up to a few rows), appearing in a gentle wave.
        final skeleton = math.min(_expected ?? columns * 2, columns * 6);
        Widget view(bool pinching) => CustomScrollView(
          key: _edge.viewKey,
          controller: _scroll,
          scrollCacheExtent: const ScrollCacheExtent.pixels(600),
          physics: pinching ? const NeverScrollableScrollPhysics() : null,
          slivers: [
            SliverToBoxAdapter(child: holdToPeek(SizedBox(height: top + 76))),
            SliverToBoxAdapter(
              child: holdToPeek(
                Padding(
                  padding: EdgeInsets.fromLTRB(
                    20,
                    background == null ? 8 : 120,
                    20,
                    16,
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        widget.source.name,
                        style: Theme.of(context).textTheme.displaySmall
                            ?.copyWith(
                              fontWeight: FontWeight.w800,
                              letterSpacing: -1,
                              color: context.onGlass,
                            ),
                      ),
                      Text(
                        _loading && visible.isEmpty
                            ? 'Loading…'
                            : '${visible.length} items',
                        style: TextStyle(color: context.onGlassMuted),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            SliverPadding(
              padding: EdgeInsets.symmetric(horizontal: sidePad),
              sliver: PinchScaled(
                sliver: _loading && visible.isEmpty
                    ? SliverGrid.builder(
                        gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: columns,
                          mainAxisSpacing: gap,
                          crossAxisSpacing: gap,
                        ),
                        itemCount: skeleton,
                        itemBuilder: (context, i) => _SkeletonTile(
                          delay: Duration(
                            milliseconds: 40 * (i ~/ columns + i % columns),
                          ),
                          radius: flat ? 0 : 12,
                        ),
                      )
                    : masonry
                    ? SliverMasonryGrid.count(
                        crossAxisCount: columns,
                        mainAxisSpacing: gap,
                        crossAxisSpacing: gap,
                        childCount: visible.length,
                        itemBuilder: (context, i) => tile(i),
                      )
                    : SliverGrid.builder(
                        gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: columns,
                          mainAxisSpacing: gap,
                          crossAxisSpacing: gap,
                        ),
                        itemCount: visible.length,
                        itemBuilder: (context, i) => tile(i),
                      ),
              ),
            ),
            // The empty space under the last row: hold it to peek too.
            SliverFillRemaining(
              hasScrollBody: false,
              child: holdToPeek(SizedBox(height: bottom + 110)),
            ),
          ],
        );
        return PinchColumns(
          columns: settings.columns,
          max: 8,
          enabled: !_arranging,
          onColumns: settings.setColumns,
          builder: (context, pinching) => AnimatedOpacity(
            opacity: _peek ? 0 : 1,
            duration: const Duration(milliseconds: 220),
            curve: Curves.easeOut,
            child: view(pinching),
          ),
        );
      },
    );

    final selectedItems = _selectedItems(visible);
    return PopScope(
      canPop: !_selecting && !_arranging,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          setState(() {
            _selected.clear();
            _arranging = false;
          });
        }
      },
      child: Scaffold(
        backgroundColor: Colors.transparent,
        body: Stack(
          fit: StackFit.expand,
          children: [
            if (!widget.embedded) const AppBackdrop(),
            Positioned.fill(child: FolderBackground(assetId: background)),
            grid,
            DragTopZone(scroller: _edge, top: 66),
            // Floating glass top bar.
            Positioned(
              left: 12,
              right: 12,
              top: top + 10,
              child: AnimatedOpacity(
                opacity: _peek ? 0 : 1,
                duration: const Duration(milliseconds: 220),
                child: GlassGroup(
                  child: Row(
                    children: [
                      if (_arranging)
                        GlassIconButton(
                          icon: Icons.check_rounded,
                          tooltip: 'Done',
                          active: true,
                          onPressed: () => setState(() => _arranging = false),
                        )
                      else if (_selecting)
                        GlassIconButton(
                          icon: Icons.close_rounded,
                          onPressed: () => setState(_selected.clear),
                        )
                      else if (!widget.embedded)
                        GlassIconButton(
                          icon: Icons.arrow_back_rounded,
                          onPressed: () => Navigator.maybePop(context),
                        ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: AnimatedOpacity(
                          opacity: _selecting || _arranging ? 1 : 0,
                          duration: const Duration(milliseconds: 200),
                          child: Text(
                            _arranging
                                ? 'Hold and drag to arrange'
                                : '${_selected.length} selected',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: context.onGlass,
                              fontWeight: FontWeight.w700,
                              fontSize: 17,
                            ),
                          ),
                        ),
                      ),
                      if (_arranging)
                        const SizedBox.shrink()
                      else if (_selecting)
                        GlassIconButton(
                          icon: Icons.select_all_rounded,
                          tooltip: 'Select all',
                          onPressed: () => setState(
                            () => _selected.addAll(visible.map((a) => a.id)),
                          ),
                        )
                      else ...[
                        GlassIconButton(
                          icon: settings.masonry
                              ? Icons.grid_view_rounded
                              : Icons.dashboard_rounded,
                          tooltip: settings.masonry
                              ? 'Uniform grid'
                              : 'Masonry grid',
                          onPressed: () =>
                              settings.setMasonry(!settings.masonry),
                        ),
                        const SizedBox(width: 8),
                        GlassIconButton(
                          icon: Icons.slideshow_rounded,
                          tooltip: 'Slideshow',
                          onPressed: visible.isEmpty
                              ? null
                              : () => SlideshowScreen.open(context, visible),
                        ),
                        const SizedBox(width: 8),
                        GlassMenuButton(entries: _menuEntries),
                      ],
                    ],
                  ),
                ),
              ),
            ),
            // Selection actions.
            AnimatedPositioned(
              duration: const Duration(milliseconds: 260),
              curve: Curves.easeOutCubic,
              left: 0,
              right: 0,
              bottom: _selecting ? bottom + 16 : -120,
              child: Center(
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  child: Glass(
                    radius: 32,
                    strong: true,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 6,
                    ),
                    child: ExpandableBar(
                      children: [
                        _ActionButton(
                          icon: Icons.dashboard_customize_rounded,
                          label: 'Collage',
                          onTap: () {
                            final ids = selectedItems.map((a) => a.id).toList();
                            setState(_selected.clear);
                            CollageScreen.open(context, ids: ids);
                          },
                        ),
                        _ActionButton(
                          icon: Icons.slideshow_rounded,
                          label: 'Slideshow',
                          onTap: () =>
                              SlideshowScreen.open(context, selectedItems),
                        ),
                        _ActionButton(
                          icon: Icons.favorite_rounded,
                          label: 'Favorite',
                          onTap: () {
                            final ids = selectedItems.map((a) => a.id);
                            final allFav = ids.every(settings.isFavorite);
                            settings.setFavorites(ids, !allFav);
                            setState(_selected.clear);
                          },
                        ),
                        if (!widget.vaultMode)
                          _ActionButton(
                            icon: Icons.photo_album_rounded,
                            label: 'Album',
                            onTap: () => _addSelectionToAlbum(selectedItems),
                          ),
                        if (_customId != null) ...[
                          _ActionButton(
                            icon: Icons.drive_file_move_rounded,
                            label: 'Move',
                            onTap: () =>
                                _addSelectionToAlbum(selectedItems, move: true),
                          ),
                          _ActionButton(
                            icon: Icons.remove_circle_outline_rounded,
                            label: 'Remove',
                            onTap: () {
                              settings.removeFromAlbum(
                                _customId!,
                                selectedItems.map((a) => a.id),
                              );
                              showGlassToast(
                                context,
                                'Removed from album. The files are untouched.',
                              );
                              setState(_selected.clear);
                            },
                          ),
                        ],
                        _ActionButton(
                          icon: Icons.drive_file_move_outline,
                          label: 'Move file',
                          onTap: () => _fileAction(selectedItems, move: true),
                        ),
                        _ActionButton(
                          icon: Icons.file_copy_rounded,
                          label: 'Copy file',
                          onTap: () => _fileAction(selectedItems, move: false),
                        ),
                        _ActionButton(
                          icon: Icons.delete_rounded,
                          label: 'Delete',
                          onTap: () async {
                            final gone = await deleteFiles(
                              context,
                              selectedItems,
                            );
                            if (gone.isNotEmpty && mounted) {
                              setState(_selected.clear);
                            }
                          },
                        ),
                        if (selectedItems.length == 1)
                          _ActionButton(
                            icon: Icons.wallpaper_rounded,
                            label: 'Background',
                            onTap: () {
                              settings.setBackground(
                                widget.source.id,
                                selectedItems.first.id,
                              );
                              setState(_selected.clear);
                            },
                          ),
                        _ActionButton(
                          icon: widget.vaultMode
                              ? Icons.lock_open_rounded
                              : Icons.lock_rounded,
                          label: widget.vaultMode ? 'Unhide' : 'Hide',
                          onTap: () {
                            settings.setAssetsHidden(
                              selectedItems.map((a) => a.id),
                              !widget.vaultMode,
                            );
                            showGlassToast(
                              context,
                              widget.vaultMode
                                  ? 'Moved out of the vault'
                                  : 'Moved to the vault',
                            );
                            setState(_selected.clear);
                          },
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// A tile that can be held and dragged in arrange mode. While another
/// tile hovers over it, the two swap places right away so the grid moves
/// live under the finger.
class _ArrangeTile extends StatelessWidget {
  const _ArrangeTile({
    super.key,
    required this.assetId,
    required this.size,
    required this.feedback,
    required this.onHover,
    required this.onDragStarted,
    required this.onDragMoved,
    required this.onDragEnded,
    required this.child,
  });

  final String assetId;
  final double size;
  final Widget feedback;
  final ValueChanged<String> onHover;
  final VoidCallback onDragStarted;
  final ValueChanged<Offset> onDragMoved;
  final VoidCallback onDragEnded;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return DragTarget<String>(
      onWillAcceptWithDetails: (details) {
        if (details.data != assetId) onHover(details.data);
        return details.data != assetId;
      },
      builder: (context, candidates, _) => LongPressDraggable<String>(
        data: assetId,
        delay: const Duration(milliseconds: 220),
        hapticFeedbackOnStart: true,
        onDragStarted: onDragStarted,
        onDragUpdate: (d) => onDragMoved(d.globalPosition),
        onDragEnd: (_) => onDragEnded(),
        feedback: SizedBox.square(
          dimension: size * 1.08,
          child: Material(
            type: MaterialType.transparency,
            child: DecoratedBox(
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(14),
                boxShadow: const [
                  BoxShadow(color: Colors.black45, blurRadius: 18),
                ],
              ),
              child: feedback,
            ),
          ),
        ),
        childWhenDragging: Opacity(opacity: 0.25, child: child),
        child: AnimatedScale(
          duration: const Duration(milliseconds: 160),
          scale: candidates.isNotEmpty ? 0.92 : 1,
          child: child,
        ),
      ),
    );
  }
}

/// A loading tile that fades in a moment after the one before it, so the
/// placeholder grid arrives as a soft wave instead of all at once.
class _SkeletonTile extends StatelessWidget {
  const _SkeletonTile({required this.delay, required this.radius});

  final Duration delay;
  final double radius;

  @override
  Widget build(BuildContext context) {
    final total = delay + const Duration(milliseconds: 260);
    final start = delay.inMilliseconds / total.inMilliseconds;
    return TweenAnimationBuilder<double>(
      tween: Tween(begin: 0, end: 1),
      duration: total,
      curve: Interval(start, 1, curve: Curves.easeOut),
      builder: (context, t, child) => Transform.scale(
        scale: 0.94 + 0.06 * t,
        child: Opacity(opacity: t, child: child),
      ),
      child: Shimmer(radius: radius),
    );
  }
}

class _ActionButton extends StatelessWidget {
  const _ActionButton({
    required this.icon,
    required this.label,
    required this.onTap,
  });
  final IconData icon;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      borderRadius: BorderRadius.circular(24),
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, color: context.accent),
            const SizedBox(height: 2),
            Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w600,
                color: context.onGlass,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

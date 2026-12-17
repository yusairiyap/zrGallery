import 'dart:async';

import 'package:flutter_staggered_grid_view/flutter_staggered_grid_view.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/glass.dart';
import '../widgets/media.dart';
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

  bool get _selecting => _selected.isNotEmpty;

  @override
  void initState() {
    super.initState();
    MediaRepository.instance.addListener(_load);
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  @override
  void dispose() {
    MediaRepository.instance.removeListener(_load);
    _sub?.cancel();
    _scroll.dispose();
    super.dispose();
  }

  void _load() {
    if (!mounted) return;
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

  List<AssetEntity> _visible(AppSettings settings) {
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

  void _openMenu() {
    final settings = AppScope.read(context);
    final hasBg = settings.backgroundFor(widget.source.id) != null;
    showModalBottomSheet(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (sheet) => SafeArea(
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
                  leading: const Icon(Icons.wallpaper_rounded),
                  title: const Text('Set folder background'),
                  subtitle: const Text('Any photo or video, it loops'),
                  onTap: () {
                    Navigator.pop(sheet);
                    _pickBackground();
                  },
                ),
                if (hasBg)
                  ListTile(
                    leading: const Icon(Icons.hide_image_outlined),
                    title: const Text('Remove background'),
                    onTap: () {
                      settings.setBackground(widget.source.id, null);
                      Navigator.pop(sheet);
                    },
                  ),
                ListTile(
                  leading: const Icon(Icons.checklist_rounded),
                  title: const Text('Select items'),
                  subtitle: const Text('Or long-press any item'),
                  onTap: () {
                    Navigator.pop(sheet);
                    final visible = _visible(settings);
                    if (visible.isNotEmpty) {
                      setState(() => _selected.add(visible.first.id));
                    }
                  },
                ),
                if (!widget.source.isSmart && !widget.vaultMode)
                  ListTile(
                    leading: const Icon(Icons.lock_outline_rounded),
                    title: const Text('Move folder to vault'),
                    onTap: () {
                      settings.setAlbumHidden(widget.source.id, true);
                      Navigator.pop(sheet);
                      if (!widget.embedded) Navigator.maybePop(context);
                    },
                  ),
                if (widget.vaultMode && !widget.source.isSmart)
                  ListTile(
                    leading: const Icon(Icons.lock_open_rounded),
                    title: const Text('Take folder out of vault'),
                    onTap: () {
                      settings.setAlbumHidden(widget.source.id, false);
                      Navigator.pop(sheet);
                      Navigator.maybePop(context);
                    },
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _openViewer(List<AssetEntity> items, int index) {
    Navigator.of(context).push(
      PageRouteBuilder(
        opaque: true,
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
    final visible = _visible(settings);
    final top = MediaQuery.paddingOf(context).top;
    final bottom = MediaQuery.paddingOf(context).bottom;

    final grid = LayoutBuilder(
      builder: (context, box) {
        final columns = context.gridColumns(settings.columns, box.maxWidth);
        final masonry = settings.masonry;
        Widget tile(int i) => AssetTile(
          asset: visible[i],
          keepShape: masonry,
          selecting: _selecting,
          selected: _selected.contains(visible[i].id),
          radius: masonry ? 14 : 8,
          onTap: () =>
              _selecting ? _toggle(visible[i]) : _openViewer(visible, i),
          onLongPress: () => _toggle(visible[i]),
        );
        final gap = masonry ? 8.0 : 3.0;
        return CustomScrollView(
          controller: _scroll,
          slivers: [
            SliverToBoxAdapter(child: SizedBox(height: top + 76)),
            SliverToBoxAdapter(
              child: Padding(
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
                      style: Theme.of(context).textTheme.displaySmall?.copyWith(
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
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                masonry ? 10 : 4,
                0,
                masonry ? 10 : 4,
                bottom + 110,
              ),
              sliver: masonry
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
          ],
        );
      },
    );

    final selectedItems = _selectedItems(visible);
    return PopScope(
      canPop: !_selecting,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) setState(_selected.clear);
      },
      child: Scaffold(
        backgroundColor: Colors.transparent,
        body: Stack(
          fit: StackFit.expand,
          children: [
            if (!widget.embedded) const AppBackdrop(),
            Positioned.fill(child: FolderBackground(assetId: background)),
            grid,
            // Floating glass top bar.
            Positioned(
              left: 12,
              right: 12,
              top: top + 10,
              child: Row(
                children: [
                  if (_selecting)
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
                      opacity: _selecting ? 1 : 0,
                      duration: const Duration(milliseconds: 200),
                      child: Text(
                        '${_selected.length} selected',
                        style: TextStyle(
                          color: context.onGlass,
                          fontWeight: FontWeight.w700,
                          fontSize: 17,
                        ),
                      ),
                    ),
                  ),
                  if (_selecting)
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
                      onPressed: () => settings.setMasonry(!settings.masonry),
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
                    GlassIconButton(
                      icon: Icons.more_horiz_rounded,
                      onPressed: _openMenu,
                    ),
                  ],
                ],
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
                child: Glass(
                  radius: 32,
                  strong: true,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 6,
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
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
          ],
        ),
      ),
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

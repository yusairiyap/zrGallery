import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import '../widgets/glass_menu.dart';
import '../widgets/pinch_columns.dart';
import '../widgets/sort_menu.dart';
import 'album_screen.dart';
import 'home_shell.dart';

/// Second tab: albums the app builds for you, in a few groups. Groups
/// other than the library hide albums that have nothing in them.
class SmartAlbumsScreen extends StatefulWidget {
  const SmartAlbumsScreen({super.key});

  @override
  State<SmartAlbumsScreen> createState() => _SmartAlbumsScreenState();
}

class _Group {
  const _Group(this.title, this.albums, {this.hideEmpty = true});
  final String title;
  final List<AlbumSource> albums;
  final bool hideEmpty;
}

class _SmartAlbumsScreenState extends State<SmartAlbumsScreen> {
  final Map<String, int> _counts = {};
  List<_Group> _groups = const [];
  String _day = '';
  bool _peek = false;

  @override
  void initState() {
    super.initState();
    MediaRepository.instance.addListener(_countAll);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final settings = AppScope.of(context);
    final now = DateTime.now();
    final day = '${now.year}-${now.month}-${now.day}';
    // Built again each new day, for "On this day".
    if (_groups.isEmpty || day != _day) {
      _day = day;
      _groups = [
        _Group('Library', [
          AlbumSource.recent(),
          AlbumSource.photos(),
          AlbumSource.videos(),
          AlbumSource.favorites(settings),
        ], hideEmpty: false),
        _Group('Moments', [AlbumSource.onThisDay(now)]),
        _Group('Kinds', [
          AlbumSource.screenshots(),
          AlbumSource.camera(),
          AlbumSource.downloads(),
          AlbumSource.panoramas(),
          AlbumSource.gifs(),
          AlbumSource.longVideos(),
          AlbumSource.bigFiles(),
        ]),
        _Group('Made in zrGallery', [
          AlbumSource.collages(settings),
          AlbumSource.snaps(settings),
        ], hideEmpty: false),
      ];
      _countAll();
    }
  }

  @override
  void dispose() {
    MediaRepository.instance.removeListener(_countAll);
    super.dispose();
  }

  Future<void> _countAll() async {
    for (final g in _groups) {
      if (!g.hideEmpty) continue;
      for (final a in g.albums) {
        try {
          _counts[a.id] = await a.count();
        } catch (_) {
          _counts[a.id] = 0;
        }
      }
    }
    if (mounted) setState(() {});
  }

  void _setPeek(bool value) {
    if (_peek == value) return;
    if (value) HapticFeedback.mediumImpact();
    setState(() => _peek = value);
  }

  Widget _holdToPeek(Widget child) => GestureDetector(
    behavior: HitTestBehavior.opaque,
    onLongPressStart: (_) => _setPeek(true),
    onLongPressEnd: (_) => _setPeek(false),
    onLongPressCancel: () => _setPeek(false),
    child: child,
  );

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    return LayoutBuilder(
      builder: (context, box) {
        final flat = settings.flatGrid;
        final columns = albumColumns(
          box.maxWidth,
          flat: flat,
          preferred: settings.albumColumns,
        );
        final slivers = <Widget>[
          SliverToBoxAdapter(
            child: _holdToPeek(
              PageTitle(
                title: 'Smart albums',
                subtitle: itemSortLabels[settings.itemSort],
                actions: [
                  GlassMenuButton(
                    icon: Icons.sort_rounded,
                    tooltip: 'Sort',
                    entries: () => itemSortEntries(settings),
                  ),
                ],
              ),
            ),
          ),
        ];
        for (final g in _groups) {
          final shown = g.hideEmpty
              ? g.albums.where((a) => (_counts[a.id] ?? 0) > 0).toList()
              : g.albums;
          if (shown.isEmpty) continue;
          slivers
            ..add(
              SliverToBoxAdapter(
                child: _holdToPeek(
                  Padding(
                    padding: const EdgeInsets.fromLTRB(22, 6, 16, 10),
                    child: Text(
                      g.title,
                      style: TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 16,
                        color: context.onGlass,
                      ),
                    ),
                  ),
                ),
              ),
            )
            ..add(
              SliverPadding(
                padding: albumGridPadding(flat: flat),
                sliver: SliverGrid.builder(
                  gridDelegate: albumGridDelegate(
                    flat: flat,
                    columns: columns,
                    width: box.maxWidth,
                  ),
                  itemCount: shown.length,
                  itemBuilder: (context, i) => AlbumCard(
                    // A new key when these change refreshes the count.
                    key: ValueKey(
                      '${shown[i].id}-${settings.favorites.length}-'
                      '${settings.collageFolderId}-${settings.snapFolderId}-'
                      '${settings.itemSort}',
                    ),
                    source: shown[i],
                    onTap: () => Navigator.of(context).push(
                      MaterialPageRoute(
                        builder: (_) => AlbumScreen(source: shown[i]),
                      ),
                    ),
                  ),
                ),
              ),
            );
        }
        slivers.add(
          SliverFillRemaining(
            hasScrollBody: false,
            child: _holdToPeek(SizedBox(height: navClearance(context))),
          ),
        );
        return PinchColumns(
          columns: columns,
          max: maxAlbumColumns(box.maxWidth, flat: flat),
          onColumns: settings.setAlbumColumns,
          builder: (context, pinching) => AnimatedOpacity(
            opacity: _peek ? 0 : 1,
            duration: const Duration(milliseconds: 220),
            curve: Curves.easeOut,
            child: CustomScrollView(
              physics: pinching ? const NeverScrollableScrollPhysics() : null,
              slivers: slivers,
            ),
          ),
        );
      },
    );
  }
}

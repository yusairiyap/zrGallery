import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import 'glass.dart';
import 'media.dart';
import 'shimmer.dart';

/// A big rounded card for an album: its custom background (or newest photo)
/// with a glass label showing the name and item count.
class AlbumCard extends StatefulWidget {
  const AlbumCard({
    super.key,
    required this.source,
    required this.onTap,
    this.onLongPress,
    this.selected = false,
  });

  final AlbumSource source;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;
  final bool selected;

  @override
  State<AlbumCard> createState() => _AlbumCardState();
}

const _textShadow = [
  Shadow(blurRadius: 6, color: Color(0xB3000000)),
  Shadow(blurRadius: 2, color: Color(0x80000000)),
];

class _AlbumCardState extends State<AlbumCard> {
  late Future<(int, AssetEntity?)> _preview;
  int _revision = -1;

  void _refresh() {
    _revision = MediaRepository.instance.revision;
    _preview = widget.source.preview();
  }

  @override
  void initState() {
    super.initState();
    _refresh();
  }

  @override
  void didUpdateWidget(AlbumCard old) {
    super.didUpdateWidget(old);
    if (old.source.id != widget.source.id ||
        _revision != MediaRepository.instance.revision) {
      _refresh();
    }
  }

  Widget _cover(BuildContext context, String? background, double radius) =>
      FutureBuilder<(int, AssetEntity?)>(
        future: _preview,
        builder: (context, snap) {
          final first = snap.data?.$2;
          if (background != null) {
            return AssetFill(
              assetId: background,
              animateVideo: false,
              size: 600,
            );
          }
          if (first != null) {
            return SoftImage(
              image: thumbProvider(first, size: 384),
              filterQuality: FilterQuality.medium,
            );
          }
          if (snap.connectionState != ConnectionState.done) {
            return Shimmer(radius: radius);
          }
          return DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: [
                  context.accent.withValues(alpha: 0.5),
                  Theme.of(context).colorScheme.tertiary.withValues(alpha: 0.4),
                ],
              ),
            ),
            child: Center(
              child: Icon(widget.source.icon, size: 42, color: Colors.white70),
            ),
          );
        },
      );

  Widget _count(TextStyle style) => FutureBuilder<(int, AssetEntity?)>(
    future: _preview,
    builder: (context, snap) =>
        Text(snap.hasData ? '${snap.data!.$1}' : '', style: style),
  );

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final background = settings.backgroundFor(widget.source.id);
    final wallpaperMark = background == null
        ? null
        : Icon(
            Icons.wallpaper_rounded,
            size: 18,
            color: Colors.white.withValues(alpha: 0.9),
            shadows: const [Shadow(blurRadius: 8, color: Colors.black54)],
          );

    // A rounded card with the name and count stacked in the middle of a
    // soft dark fade, so the whole name fits even three to a row on a phone.
    // Edge to edge only changes photo and video grids, not album cards.
    return GestureDetector(
      onTap: widget.onTap,
      onLongPress: widget.onLongPress,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(26),
          border: Border.all(
            color: widget.selected ? context.accent : Colors.transparent,
            width: 2.5,
          ),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withValues(
                alpha: context.isDark ? 0.28 : 0.08,
              ),
              blurRadius: 10,
              offset: const Offset(0, 5),
            ),
          ],
        ),
        child: ClipRRect(
          borderRadius: BorderRadius.circular(24),
          child: Stack(
            fit: StackFit.expand,
            children: [
              RepaintBoundary(child: _cover(context, background, 24)),
              const Positioned(
                left: 0,
                right: 0,
                bottom: 0,
                height: 96,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [Color(0x00000000), Color(0xB3000000)],
                    ),
                  ),
                ),
              ),
              Positioned(
                left: 8,
                right: 8,
                bottom: 10,
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    _Name(widget.source.name),
                    _count(
                      const TextStyle(
                        color: Color(0xD9FFFFFF),
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        shadows: _textShadow,
                      ),
                    ),
                  ],
                ),
              ),
              if (wallpaperMark != null)
                Positioned(right: 10, top: 10, child: wallpaperMark),
            ],
          ),
        ),
      ),
    );
  }
}

/// An album name on one line, shrunk a little to fit if needed; long
/// names wrap to two lines instead of shrinking too far.
class _Name extends StatelessWidget {
  const _Name(this.name);
  final String name;

  static const _style = TextStyle(
    color: Colors.white,
    fontWeight: FontWeight.w700,
    fontSize: 15,
    height: 1.15,
    shadows: _textShadow,
  );

  @override
  Widget build(BuildContext context) {
    if (name.length > 16) {
      return Text(
        name,
        maxLines: 2,
        textAlign: TextAlign.center,
        overflow: TextOverflow.ellipsis,
        style: _style.copyWith(fontSize: 13.5),
      );
    }
    return FittedBox(
      fit: BoxFit.scaleDown,
      child: Text(name, maxLines: 1, softWrap: false, style: _style),
    );
  }
}

/// Large title used at the top of each tab.
class PageTitle extends StatelessWidget {
  const PageTitle({
    super.key,
    required this.title,
    this.subtitle,
    this.actions = const [],
  });
  final String title;
  final String? subtitle;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(
        20,
        MediaQuery.paddingOf(context).top + 18,
        16,
        14,
      ),
      child: LayoutBuilder(
        builder: (context, box) {
          // Narrow window: smaller one-line title, no subtitle, and the
          // buttons shrink to fit instead of pushing the title off.
          final narrow = box.maxWidth < 140 + actions.length * 52;
          final tiny = box.maxWidth < 220;
          return Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style:
                          (narrow
                                  ? Theme.of(context).textTheme.titleLarge
                                  : Theme.of(context).textTheme.headlineMedium)
                              ?.copyWith(
                                fontWeight: FontWeight.w800,
                                letterSpacing: -0.5,
                              ),
                    ),
                    if (subtitle != null && !tiny)
                      Text(
                        subtitle!,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(color: context.onGlassMuted),
                      ),
                  ],
                ),
              ),
              // Sized to the buttons and pinned to the right edge. (A
              // Flexible here took half the row and left the buttons
              // floating in the middle of the screen.)
              if (actions.isNotEmpty)
                ConstrainedBox(
                  constraints: BoxConstraints(maxWidth: box.maxWidth * 0.6),
                  child: FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: Alignment.bottomRight,
                    child: GlassGroup(
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          for (final a in actions)
                            Padding(
                              padding: const EdgeInsets.only(left: 8),
                              child: a,
                            ),
                        ],
                      ),
                    ),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

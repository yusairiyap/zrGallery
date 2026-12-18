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

    if (settings.flatGrid) {
      // Edge to edge: a square cover with no gaps, the name and count on
      // the picture over a soft dark fade.
      return GestureDetector(
        onTap: widget.onTap,
        onLongPress: widget.onLongPress,
        behavior: HitTestBehavior.opaque,
        child: Stack(
          fit: StackFit.expand,
          children: [
            RepaintBoundary(child: _cover(context, background, 0)),
            const Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              height: 72,
              child: DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [Color(0x00000000), Color(0x99000000)],
                  ),
                ),
              ),
            ),
            Positioned(
              left: 9,
              right: 9,
              bottom: 7,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    widget.source.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w700,
                      fontSize: 13.5,
                      shadows: _textShadow,
                    ),
                  ),
                  _count(
                    const TextStyle(
                      color: Color(0xE6FFFFFF),
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      shadows: _textShadow,
                    ),
                  ),
                ],
              ),
            ),
            if (widget.selected)
              DecoratedBox(
                decoration: BoxDecoration(
                  border: Border.all(color: context.accent, width: 3),
                ),
              ),
            if (wallpaperMark != null)
              Positioned(right: 8, top: 8, child: wallpaperMark),
          ],
        ),
      );
    }

    // Glass style: a rounded card with the name on a soft dark fade. The
    // label used to be frosted glass, but one blur per card made scrolling
    // the album list heavy, so it is now a plain gradient.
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
                height: 86,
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
                left: 14,
                right: 14,
                bottom: 12,
                child: Row(
                  children: [
                    Icon(widget.source.icon, size: 17, color: Colors.white),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        widget.source.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    _count(
                      const TextStyle(
                        color: Colors.white70,
                        fontWeight: FontWeight.w600,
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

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

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final background = settings.backgroundFor(widget.source.id);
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
                alpha: context.isDark ? 0.4 : 0.12,
              ),
              blurRadius: 18,
              offset: const Offset(0, 8),
            ),
          ],
        ),
        child: ClipRRect(
          borderRadius: BorderRadius.circular(24),
          child: FutureBuilder<(int, AssetEntity?)>(
            future: _preview,
            builder: (context, snap) {
              final (count, first) = snap.data ?? (0, null);
              Widget cover;
              if (background != null) {
                cover = AssetFill(
                  assetId: background,
                  animateVideo: false,
                  size: 600,
                );
              } else if (first != null) {
                cover = SoftImage(
                  image: thumbProvider(first, size: 600),
                  radius: 24,
                );
              } else if (snap.connectionState != ConnectionState.done) {
                cover = const Shimmer(radius: 24);
              } else {
                cover = DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [
                        context.accent.withValues(alpha: 0.5),
                        Theme.of(context).colorScheme.tertiary
                            .withValues(alpha: 0.4),
                      ],
                    ),
                  ),
                  child: Center(
                    child: Icon(
                      widget.source.icon,
                      size: 42,
                      color: Colors.white70,
                    ),
                  ),
                );
              }
              return Stack(
                fit: StackFit.expand,
                children: [
                  cover,
                  Positioned(
                    left: 8,
                    right: 8,
                    bottom: 8,
                    child: Glass(
                      radius: 18,
                      blur: 16,
                      padding: const EdgeInsets.fromLTRB(12, 9, 12, 9),
                      child: Row(
                        children: [
                          Icon(
                            widget.source.icon,
                            size: 18,
                            color: context.onGlass,
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              widget.source.name,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: context.onGlass,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          Text(
                            '$count',
                            style: TextStyle(
                              color: context.onGlassMuted,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  if (background != null)
                    Positioned(
                      right: 10,
                      top: 10,
                      child: Icon(
                        Icons.wallpaper_rounded,
                        size: 18,
                        color: Colors.white.withValues(alpha: 0.9),
                        shadows: const [
                          Shadow(blurRadius: 8, color: Colors.black54),
                        ],
                      ),
                    ),
                ],
              );
            },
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
            crossAxisAlignment: CrossAxisAlignment.end,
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
              if (actions.isNotEmpty)
                Flexible(
                  child: FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: Alignment.bottomRight,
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
            ],
          );
        },
      ),
    );
  }
}

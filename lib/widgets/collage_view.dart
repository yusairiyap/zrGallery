import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../models/collage.dart';
import '../data/media_repository.dart';
import 'media.dart';

/// A tap on a collage tile; [isVideo] says whether the tile shows a video.
typedef CollageTileTap = void Function(CollageNode leaf, bool isVideo);

/// Draws a [CollageNode] tree. Each split gets a draggable divider; each
/// leaf is a tile you can pinch-zoom, long-press-drag onto another tile to
/// swap, and remove.
class CollageView extends StatelessWidget {
  const CollageView({
    super.key,
    required this.node,
    required this.style,
    required this.onChanged,
    this.onRemove,
    this.onTileTap,
    this.editing = false,
    this.interactive = true,
    this.stillFrames = false,
    this.unmuted,
    this.controlsFor,
    this.onMuteTap,
    this.onControlsTouch,
  });

  final CollageNode node;
  final CollageStyle style;

  /// Called after a divider drag or swap so the parent can setState.
  final VoidCallback onChanged;
  final ValueChanged<CollageNode>? onRemove;
  final CollageTileTap? onTileTap;
  final bool editing;

  /// False for small previews: no gestures, no video playback.
  final bool interactive;

  /// Show video thumbnails instead of playing them (used for export).
  final bool stillFrames;

  /// The tile whose video plays with sound.
  final CollageNode? unmuted;

  /// The video tile that shows its seek bar.
  final CollageNode? controlsFor;
  final ValueChanged<CollageNode>? onMuteTap;
  final VoidCallback? onControlsTouch;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) {
        if (node.isLeaf) {
          return _CollageTile(
            leaf: node,
            style: style,
            editing: editing,
            interactive: interactive,
            stillFrames: stillFrames || !interactive,
            muted: !identical(unmuted, node),
            showControls: identical(controlsFor, node),
            onChanged: onChanged,
            onRemove: onRemove,
            onTap: onTileTap,
            onMuteTap: onMuteTap,
            onControlsTouch: onControlsTouch,
          );
        }
        final horizontal = node.axis == Axis.horizontal;
        final total = horizontal ? box.maxWidth : box.maxHeight;
        final gap = style.gap;
        final available = (total - gap).clamp(1.0, double.infinity);
        final firstSize = available * node.ratio;

        Widget child(CollageNode n) => CollageView(
          node: n,
          style: style,
          onChanged: onChanged,
          onRemove: onRemove,
          onTileTap: onTileTap,
          editing: editing,
          interactive: interactive,
          stillFrames: stillFrames,
          unmuted: unmuted,
          controlsFor: controlsFor,
          onMuteTap: onMuteTap,
          onControlsTouch: onControlsTouch,
        );

        const handleTouch = 28.0;
        return Stack(
          children: [
            Positioned(
              left: 0,
              top: 0,
              width: horizontal ? firstSize : box.maxWidth,
              height: horizontal ? box.maxHeight : firstSize,
              child: child(node.first!),
            ),
            Positioned(
              left: horizontal ? firstSize + gap : 0,
              top: horizontal ? 0 : firstSize + gap,
              right: 0,
              bottom: 0,
              child: child(node.second!),
            ),
            if (interactive)
              Positioned(
                left: horizontal ? firstSize + gap / 2 - handleTouch / 2 : 0,
                top: horizontal ? 0 : firstSize + gap / 2 - handleTouch / 2,
                width: horizontal ? handleTouch : box.maxWidth,
                height: horizontal ? box.maxHeight : handleTouch,
                child: MouseRegion(
                  cursor: horizontal
                      ? SystemMouseCursors.resizeColumn
                      : SystemMouseCursors.resizeRow,
                  child: GestureDetector(
                    behavior: HitTestBehavior.translucent,
                    onHorizontalDragUpdate: horizontal
                        ? (d) {
                            node.ratio = ((firstSize + d.delta.dx) / available)
                                .clamp(0.12, 0.88);
                            onChanged();
                          }
                        : null,
                    onVerticalDragUpdate: horizontal
                        ? null
                        : (d) {
                            node.ratio = ((firstSize + d.delta.dy) / available)
                                .clamp(0.12, 0.88);
                            onChanged();
                          },
                    child: Center(
                      child: AnimatedOpacity(
                        opacity: editing ? 1 : 0,
                        duration: const Duration(milliseconds: 200),
                        child: Container(
                          width: horizontal ? 6 : 44,
                          height: horizontal ? 44 : 6,
                          decoration: BoxDecoration(
                            color: Colors.white,
                            borderRadius: BorderRadius.circular(6),
                            boxShadow: const [
                              BoxShadow(blurRadius: 8, color: Colors.black38),
                            ],
                          ),
                        ),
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

class _CollageTile extends StatelessWidget {
  const _CollageTile({
    required this.leaf,
    required this.style,
    required this.editing,
    required this.interactive,
    required this.stillFrames,
    required this.muted,
    required this.showControls,
    required this.onChanged,
    this.onRemove,
    this.onTap,
    this.onMuteTap,
    this.onControlsTouch,
  });

  final CollageNode leaf;
  final CollageStyle style;
  final bool editing;
  final bool interactive;
  final bool stillFrames;
  final bool muted;
  final bool showControls;
  final VoidCallback onChanged;
  final ValueChanged<CollageNode>? onRemove;
  final CollageTileTap? onTap;
  final ValueChanged<CollageNode>? onMuteTap;
  final VoidCallback? onControlsTouch;

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(style.radius);
    final media = AssetFill(
      key: ValueKey('${leaf.assetId}-$stillFrames'),
      assetId: leaf.assetId!,
      animateVideo: !stillFrames,
      muted: muted,
      size: interactive ? 1400 : 360,
      showControls: showControls && !stillFrames,
      onMuteTap: onMuteTap == null ? null : () => onMuteTap!(leaf),
      onControlsTouch: onControlsTouch,
    );
    if (!interactive) {
      return ClipRRect(borderRadius: radius, child: media);
    }

    return DragTarget<CollageNode>(
      onWillAcceptWithDetails: (d) => !identical(d.data, leaf),
      onAcceptWithDetails: (d) {
        final other = d.data;
        final id = other.assetId;
        other.assetId = leaf.assetId;
        leaf.assetId = id;
        onChanged();
      },
      builder: (context, candidates, _) {
        final tile = ClipRRect(
          borderRadius: radius,
          child: Stack(
            fit: StackFit.expand,
            children: [
              GestureDetector(
                onTap: onTap == null
                    ? null
                    : () => onTap!(
                        leaf,
                        MediaRepository.instance.typeOf(leaf.assetId!) ==
                            AssetType.video,
                      ),
                child: InteractiveViewer(
                  minScale: 1,
                  maxScale: 5,
                  clipBehavior: Clip.hardEdge,
                  child: SizedBox.expand(child: media),
                ),
              ),
              if (candidates.isNotEmpty)
                IgnorePointer(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      borderRadius: radius,
                      border: Border.all(color: context.accent, width: 3),
                      color: context.accent.withValues(alpha: 0.2),
                    ),
                  ),
                ),
              if (editing && onRemove != null)
                Positioned(
                  right: 6,
                  top: 6,
                  child: GestureDetector(
                    onTap: () => onRemove!(leaf),
                    child: Container(
                      width: 28,
                      height: 28,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: Colors.black.withValues(alpha: 0.55),
                        border: Border.all(color: Colors.white70),
                      ),
                      child: const Icon(
                        Icons.close_rounded,
                        size: 18,
                        color: Colors.white,
                      ),
                    ),
                  ),
                ),
              if (editing)
                Positioned(
                  left: 8,
                  bottom: 8,
                  child: Icon(
                    Icons.open_with_rounded,
                    size: 18,
                    color: Colors.white.withValues(alpha: 0.85),
                    shadows: const [
                      Shadow(blurRadius: 6, color: Colors.black54),
                    ],
                  ),
                ),
            ],
          ),
        );
        return LongPressDraggable<CollageNode>(
          data: leaf,
          feedback: Opacity(
            opacity: 0.85,
            child: SizedBox(
              width: 120,
              height: 120,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(16),
                child: AssetFill(
                  assetId: leaf.assetId!,
                  animateVideo: false,
                  size: 300,
                ),
              ),
            ),
          ),
          childWhenDragging: Opacity(opacity: 0.35, child: tile),
          child: tile,
        );
      },
    );
  }
}

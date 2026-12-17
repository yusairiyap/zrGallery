import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import 'media.dart';

/// A photo you can pinch-zoom, pan and double-tap to zoom.
class ZoomImage extends StatefulWidget {
  const ZoomImage({
    super.key,
    required this.asset,
    this.onZoomChanged,
    this.onTap,
  });

  final AssetEntity asset;
  final ValueChanged<bool>? onZoomChanged;
  final VoidCallback? onTap;

  @override
  State<ZoomImage> createState() => _ZoomImageState();
}

class _ZoomImageState extends State<ZoomImage>
    with SingleTickerProviderStateMixin {
  final _transform = TransformationController();
  late final AnimationController _anim = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 260),
  );
  Animation<Matrix4>? _zoomAnimation;
  Offset _doubleTapAt = Offset.zero;
  bool _zoomed = false;

  @override
  void initState() {
    super.initState();
    _anim.addListener(() {
      final a = _zoomAnimation;
      if (a != null) _transform.value = a.value;
    });
  }

  @override
  void dispose() {
    _anim.dispose();
    _transform.dispose();
    super.dispose();
  }

  void _report() {
    final zoomed = _transform.value.getMaxScaleOnAxis() > 1.01;
    if (zoomed != _zoomed) {
      _zoomed = zoomed;
      widget.onZoomChanged?.call(zoomed);
    }
  }

  void _toggleZoom() {
    final Matrix4 end;
    if (_transform.value.getMaxScaleOnAxis() > 1.01) {
      end = Matrix4.identity();
    } else {
      const scale = 2.6;
      final p = _doubleTapAt;
      end = Matrix4.identity()
        ..translateByDouble(-p.dx * (scale - 1), -p.dy * (scale - 1), 0, 1)
        ..scaleByDouble(scale, scale, 1, 1);
    }
    _zoomAnimation = Matrix4Tween(
      begin: _transform.value,
      end: end,
    ).animate(CurvedAnimation(parent: _anim, curve: Curves.easeOutCubic));
    _anim.forward(from: 0).whenComplete(_report);
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: widget.onTap,
      onDoubleTapDown: (d) => _doubleTapAt = d.localPosition,
      onDoubleTap: _toggleZoom,
      child: InteractiveViewer(
        transformationController: _transform,
        minScale: 1,
        maxScale: 8,
        onInteractionEnd: (_) => _report(),
        child: SizedBox.expand(
          child: Stack(
            fit: StackFit.expand,
            children: [
              Image(
                image: thumbProvider(widget.asset, size: 400),
                fit: BoxFit.contain,
                gaplessPlayback: true,
              ),
              Image(
                image: thumbProvider(widget.asset, size: 2600),
                fit: BoxFit.contain,
                gaplessPlayback: true,
                frameBuilder: (context, child, frame, sync) => AnimatedOpacity(
                  opacity: frame == null && !sync ? 0 : 1,
                  duration: const Duration(milliseconds: 200),
                  child: child,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import 'media.dart';
import 'view_rotation.dart';

/// A photo you can pinch-zoom, pan, twist to rotate and double-tap to zoom.
class ZoomImage extends StatefulWidget {
  const ZoomImage({
    super.key,
    required this.asset,
    this.onZoomChanged,
    this.onTap,
    this.onDismissUpdate,
    this.onDismissEnd,
  });

  final AssetEntity asset;
  final ValueChanged<bool>? onZoomChanged;
  final VoidCallback? onTap;

  /// Vertical drag while not zoomed: how far the finger moved since the
  /// drag started, so the viewer can follow it and close.
  final ValueChanged<double>? onDismissUpdate;

  /// End of that drag, with the vertical speed in pixels per second.
  final ValueChanged<double>? onDismissEnd;

  @override
  State<ZoomImage> createState() => _ZoomImageState();
}

class _ZoomImageState extends State<ZoomImage> with TickerProviderStateMixin {
  final _transform = TransformationController();
  late final _rotation = ViewRotation(this);
  late final AnimationController _anim = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 260),
  );
  Animation<Matrix4>? _zoomAnimation;
  Offset _doubleTapAt = Offset.zero;
  bool _zoomed = false;

  // Swipe-to-close tracking (one finger, not zoomed, mostly vertical).
  Offset _drag = Offset.zero;
  bool? _dismissing;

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
    _rotation.dispose();
    super.dispose();
  }

  void _report() {
    final zoomed = _transform.value.getMaxScaleOnAxis() > 1.01;
    if (zoomed != _zoomed) {
      _zoomed = zoomed;
      widget.onZoomChanged?.call(zoomed);
    }
  }

  void _start(ScaleStartDetails d) {
    _drag = Offset.zero;
    _dismissing = null;
    _rotation.start();
  }

  void _update(ScaleUpdateDetails d) {
    _rotation.update(d);
    if (d.pointerCount != 1 || _zoomed) {
      if (_dismissing == true) widget.onDismissUpdate?.call(0);
      _dismissing = false;
      return;
    }
    _drag += d.focalPointDelta;
    if (_dismissing == null && _drag.distance > 12) {
      _dismissing = _drag.dy.abs() > _drag.dx.abs() * 1.2;
    }
    if (_dismissing == true) widget.onDismissUpdate?.call(_drag.dy);
  }

  void _end(ScaleEndDetails d) {
    if (_dismissing == true) {
      widget.onDismissEnd?.call(d.velocity.pixelsPerSecond.dy);
    }
    _dismissing = null;
    _rotation.end();
    _report();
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
        onInteractionStart: _start,
        onInteractionUpdate: _update,
        onInteractionEnd: _end,
        child: SizedBox.expand(
          child: _rotation.wrap(
            Stack(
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
                  frameBuilder: (context, child, frame, sync) =>
                      AnimatedOpacity(
                        opacity: frame == null && !sync ? 0 : 1,
                        duration: const Duration(milliseconds: 200),
                        child: child,
                      ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

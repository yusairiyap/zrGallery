import 'dart:math' as math;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// Pinch with two fingers to change how many columns a grid has.
///
/// While the fingers move, the grids are scaled smoothly around the point
/// between them; each time it passes a step the column count changes and
/// the scale is matched, so the tiles never jump. On release the grids
/// settle back to their real size.
///
/// Only slivers wrapped in [PinchScaled] move. Titles, headers and buttons
/// in the same scroll view stay still.
class PinchColumns extends StatefulWidget {
  const PinchColumns({
    super.key,
    required this.columns,
    required this.onColumns,
    required this.builder,
    this.min = 1,
    this.max = 8,
    this.enabled = true,
  });

  /// Columns shown right now.
  final int columns;
  final ValueChanged<int> onColumns;
  final int min;
  final int max;
  final bool enabled;

  /// Builds the grid. `pinching` is true while two fingers are down, so the
  /// grid can stop scrolling for that time.
  final Widget Function(BuildContext context, bool pinching) builder;

  /// The column count for a pinch that started at [base] columns and has
  /// spread the fingers by [ratio] (new distance / start distance), and the
  /// scale to draw the grid at so the tiles stay under the fingers.
  static (int, double) step(int base, double ratio, int min, int max) {
    // One column step for every 35% the fingers spread or close.
    final cont = (base - math.log(ratio) / math.log(1.35)).clamp(
      min - 0.45,
      max + 0.45,
    );
    final target = cont.round().clamp(min, max);
    return (target, (target / cont).clamp(0.75, 1.35));
  }

  @override
  State<PinchColumns> createState() => _PinchColumnsState();
}

class _PinchColumnsState extends State<PinchColumns>
    with SingleTickerProviderStateMixin {
  final Map<int, Offset> _touches = {};
  double? _startSpread;
  int _base = 3;
  final _focal = ValueNotifier<Offset>(Offset.zero);
  final _scale = ValueNotifier<double>(1);
  late final AnimationController _settle = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 260),
  )..addListener(() => _scale.value = _settleTween.evaluate(_settleCurve));
  late final _settleCurve = CurvedAnimation(
    parent: _settle,
    curve: Curves.easeOutCubic,
  );
  Tween<double> _settleTween = Tween(begin: 1, end: 1);

  bool get _pinching => _startSpread != null;

  @override
  void dispose() {
    _settle.dispose();
    _scale.dispose();
    _focal.dispose();
    super.dispose();
  }

  double _spread() {
    final p = _touches.values.take(2).toList();
    return (p[0] - p[1]).distance;
  }

  void _down(PointerDownEvent e) {
    _touches[e.pointer] = e.position;
    if (_touches.length == 2 && widget.enabled) {
      _settle.stop();
      final p = _touches.values.toList();
      _focal.value = (p[0] + p[1]) / 2;
      setState(() {
        _startSpread = math.max(_spread(), 1);
        _base = widget.columns;
      });
    }
  }

  void _move(PointerMoveEvent e) {
    if (!_touches.containsKey(e.pointer)) return;
    _touches[e.pointer] = e.position;
    final start = _startSpread;
    if (start == null || _touches.length < 2) return;
    final (target, scale) = PinchColumns.step(
      _base,
      _spread() / start,
      widget.min,
      widget.max,
    );
    if (target != widget.columns) {
      HapticFeedback.selectionClick();
      widget.onColumns(target);
    }
    _scale.value = scale;
  }

  void _up(PointerEvent e) {
    _touches.remove(e.pointer);
    if (_touches.length < 2 && _pinching) {
      setState(() => _startSpread = null);
      _settleTween = Tween(begin: _scale.value, end: 1);
      _settle.forward(from: 0);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Listener(
      onPointerDown: _down,
      onPointerMove: _move,
      onPointerUp: _up,
      onPointerCancel: _up,
      child: _PinchScope(
        scale: _scale,
        focal: _focal,
        child: widget.builder(context, _pinching),
      ),
    );
  }
}

class _PinchScope extends InheritedWidget {
  const _PinchScope({
    required this.scale,
    required this.focal,
    required super.child,
  });

  final ValueNotifier<double> scale;

  /// The point between the fingers, in screen coordinates.
  final ValueNotifier<Offset> focal;

  @override
  bool updateShouldNotify(_PinchScope old) =>
      old.scale != scale || old.focal != focal;
}

/// Wrap a grid sliver inside [PinchColumns] with this so it zooms while the
/// fingers move. It stays inside its own area, so it never covers the
/// title or the section above it.
class PinchScaled extends StatelessWidget {
  const PinchScaled({super.key, required this.sliver});

  final Widget sliver;

  @override
  Widget build(BuildContext context) {
    final scope = context.dependOnInheritedWidgetOfExactType<_PinchScope>();
    if (scope == null) return sliver;
    return ValueListenableBuilder<double>(
      valueListenable: scope.scale,
      builder: (context, scale, child) => _SliverPinchScale(
        scale: scale,
        focal: scope.focal.value,
        sliver: child!,
      ),
      child: sliver,
    );
  }
}

class _SliverPinchScale extends SingleChildRenderObjectWidget {
  const _SliverPinchScale({
    required this.scale,
    required this.focal,
    required Widget sliver,
  }) : super(child: sliver);

  final double scale;
  final Offset focal;

  @override
  _RenderSliverPinchScale createRenderObject(BuildContext context) =>
      _RenderSliverPinchScale(scale, focal);

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderSliverPinchScale renderObject,
  ) {
    renderObject
      ..scale = scale
      ..focal = focal;
  }
}

class _RenderSliverPinchScale extends RenderProxySliver {
  _RenderSliverPinchScale(this._scale, this._focal);

  double _scale;
  set scale(double v) {
    if (v == _scale) return;
    _scale = v;
    markNeedsPaint();
  }

  Offset _focal;
  set focal(Offset v) {
    if (v == _focal) return;
    _focal = v;
    markNeedsPaint();
  }

  final _clip = LayerHandle<ClipRectLayer>();
  final _transform = LayerHandle<TransformLayer>();

  @override
  void dispose() {
    _clip.layer = null;
    _transform.layer = null;
    super.dispose();
  }

  @override
  void paint(PaintingContext context, Offset offset) {
    final g = geometry;
    if ((_scale - 1).abs() < 0.001 || g == null || g.paintExtent <= 0) {
      _clip.layer = null;
      _transform.layer = null;
      super.paint(context, offset);
      return;
    }
    final vertical = constraints.axis == Axis.vertical;
    final area = vertical
        ? Rect.fromLTWH(0, 0, constraints.crossAxisExtent, g.paintExtent)
        : Rect.fromLTWH(0, 0, g.paintExtent, constraints.crossAxisExtent);
    // The fingers' point in this sliver's own coordinates, kept inside the
    // part of the sliver that is on screen.
    var pivot = MatrixUtils.transformPoint(
      Matrix4.tryInvert(getTransformTo(null)) ?? Matrix4.identity(),
      _focal,
    );
    pivot = Offset(
      pivot.dx.clamp(area.left, area.right),
      pivot.dy.clamp(area.top, area.bottom),
    );
    final matrix = Matrix4.identity()
      ..translateByDouble(pivot.dx, pivot.dy, 0, 1)
      ..scaleByDouble(_scale, _scale, 1, 1)
      ..translateByDouble(-pivot.dx, -pivot.dy, 0, 1);
    _clip.layer = context.pushClipRect(needsCompositing, offset, area, (
      context,
      offset,
    ) {
      _transform.layer = context.pushTransform(
        needsCompositing,
        offset,
        matrix,
        super.paint,
        oldLayer: _transform.layer,
      );
    }, oldLayer: _clip.layer);
  }
}

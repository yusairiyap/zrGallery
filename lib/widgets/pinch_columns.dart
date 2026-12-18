import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// Pinch with two fingers to change how many columns a grid has.
///
/// While the fingers move, the grid is scaled smoothly around the point
/// between them; each time it passes a step the column count changes and
/// the scale is matched, so the tiles never jump. On release the grid
/// settles back to its real size.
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
  Offset _focal = Offset.zero;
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
      final box = context.findRenderObject() as RenderBox;
      setState(() {
        _startSpread = math.max(_spread(), 1);
        _base = widget.columns;
        _focal = box.globalToLocal((p[0] + p[1]) / 2);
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
      child: ValueListenableBuilder<double>(
        valueListenable: _scale,
        // Always the same Transform, even at 1, so the grid below keeps its
        // scroll position when a pinch starts and ends.
        builder: (context, scale, child) => Transform.scale(
          scale: scale,
          alignment: Alignment.topLeft,
          origin: _focal,
          child: child,
        ),
        child: RepaintBoundary(child: widget.builder(context, _pinching)),
      ),
    );
  }
}

import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

/// Two-finger rotate for the photo and video viewers.
///
/// Twist with two fingers to turn the picture; on release it settles on the
/// nearest quarter turn. Nothing is saved: the turn is forgotten when the
/// page closes.
class ViewRotation extends ChangeNotifier {
  ViewRotation(TickerProvider vsync)
    : _settle = AnimationController(
        vsync: vsync,
        duration: const Duration(milliseconds: 220),
      ) {
    _settle.addListener(() {
      live = _from * (1 - Curves.easeOutCubic.transform(_settle.value));
      notifyListeners();
    });
  }

  final AnimationController _settle;

  /// Settled quarter turns (0 to 3).
  int quarter = 0;

  /// Extra angle in radians while twisting or settling.
  double live = 0;

  bool _active = false;
  double _offset = 0;
  double _from = 0;

  /// A twist smaller than this is taken as part of a pinch, not a rotate.
  static const double threshold = 0.2;

  /// True while a twist is turning the picture.
  bool get rotating => _active;

  void start() => _active = false;

  void update(ScaleUpdateDetails d) {
    if (d.pointerCount < 2) return;
    if (!_active) {
      if (d.rotation.abs() < threshold) return;
      _active = true;
      _offset = d.rotation;
      _settle.stop();
      _from = live;
    }
    live = _from + d.rotation - _offset;
    notifyListeners();
  }

  void end() {
    if (!_active) return;
    _active = false;
    const step = math.pi / 2;
    final total = quarter * step + live;
    final turns = (total / step).round();
    quarter = turns % 4;
    _from = total - turns * step;
    live = _from;
    _settle.forward(from: 0);
    notifyListeners();
  }

  void reset() {
    _settle.stop();
    quarter = 0;
    live = 0;
    _from = 0;
    notifyListeners();
  }

  /// Wraps [child] so it shows the current turn. A quarter turn lays the
  /// picture out again, so a sideways photo still fits the screen.
  Widget wrap(Widget child) => AnimatedBuilder(
    animation: this,
    builder: (context, child) => Transform.rotate(
      angle: live,
      child: RotatedBox(quarterTurns: quarter, child: child),
    ),
    child: child,
  );

  @override
  void dispose() {
    _settle.dispose();
    super.dispose();
  }
}

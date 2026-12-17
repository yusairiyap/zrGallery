import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import 'glass.dart';

/// Scrolls a list while something is dragged near its top or bottom edge,
/// and jumps to the top when the finger rests on the "Top" zone.
///
/// Give the scroll view [viewKey] and [controller], then call [start],
/// [move] (with the finger's global position) and [stop] from the drag.
class EdgeAutoScroller {
  EdgeAutoScroller({required this.controller, required this.onChanged});

  final ScrollController controller;

  /// Called when [dragging] or [overTop] changes, so the screen can redraw
  /// the zone.
  final VoidCallback onChanged;
  final viewKey = GlobalKey();

  bool dragging = false;
  bool overTop = false;
  double _speed = 0;
  Timer? _tick;
  Timer? _topHold;

  static const _edge = 110.0;
  static const _zone = 64.0;

  void start() {
    dragging = true;
    onChanged();
  }

  void move(Offset global, {double topInset = 0}) {
    final box = viewKey.currentContext?.findRenderObject() as RenderBox?;
    if (box == null || !controller.hasClients) return;
    final y = box.globalToLocal(global).dy;
    final h = box.size.height;

    final top = y < topInset + _zone;
    if (top != overTop) {
      overTop = top;
      onChanged();
      _topHold?.cancel();
      if (top) {
        _topHold = Timer(const Duration(milliseconds: 450), () {
          if (!controller.hasClients) return;
          controller.animateTo(
            0,
            duration: const Duration(milliseconds: 420),
            curve: Curves.easeOutCubic,
          );
        });
      }
    }

    if (y < topInset + _edge) {
      _speed = -4 - 18 * (1 - ((y - topInset) / _edge).clamp(0.0, 1.0));
    } else if (y > h - _edge) {
      _speed = 4 + 18 * (1 - ((h - y) / _edge).clamp(0.0, 1.0));
    } else {
      _speed = 0;
    }
    if (_speed == 0) {
      _tick?.cancel();
      _tick = null;
    } else {
      _tick ??= Timer.periodic(const Duration(milliseconds: 16), (_) {
        if (!controller.hasClients || _speed == 0) return;
        final p = controller.position;
        final next = (p.pixels + _speed).clamp(
          p.minScrollExtent,
          p.maxScrollExtent,
        );
        if (next != p.pixels) controller.jumpTo(next);
      });
    }
  }

  void stop() {
    _tick?.cancel();
    _tick = null;
    _topHold?.cancel();
    _speed = 0;
    dragging = false;
    overTop = false;
    onChanged();
  }

  void dispose() {
    _tick?.cancel();
    _topHold?.cancel();
  }
}

/// The "Hold here for top" pill shown while something is being dragged.
class DragTopZone extends StatelessWidget {
  const DragTopZone({super.key, required this.scroller, this.top = 8});

  final EdgeAutoScroller scroller;
  final double top;

  @override
  Widget build(BuildContext context) {
    final active = scroller.overTop;
    return Positioned(
      top: MediaQuery.paddingOf(context).top + top,
      left: 0,
      right: 0,
      child: IgnorePointer(
        child: AnimatedOpacity(
          duration: const Duration(milliseconds: 200),
          opacity: scroller.dragging ? 1 : 0,
          child: Center(
            child: AnimatedScale(
              duration: const Duration(milliseconds: 180),
              scale: active ? 1.12 : 1,
              child: Glass(
                strong: true,
                radius: 20,
                padding: const EdgeInsets.symmetric(
                  horizontal: 16,
                  vertical: 9,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.vertical_align_top_rounded,
                      size: 18,
                      color: active ? context.accent : context.onGlass,
                    ),
                    const SizedBox(width: 6),
                    Text(
                      active ? 'Going to the top' : 'Hold here for top',
                      style: TextStyle(
                        color: context.onGlass,
                        fontWeight: FontWeight.w600,
                        fontSize: 13,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

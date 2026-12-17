import 'dart:math' as math;

import 'package:flutter/gestures.dart' show DragStartBehavior;
import 'package:material_ui/material_ui.dart';
import 'package:video_player/video_player.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';

/// A slim timeline seek bar for a video.
///
/// * A thin rounded track that grows thicker while you scrub.
/// * The played part glows in the accent colour, the buffered part is shown
///   faintly behind it.
/// * A time bubble follows your finger while you scrub.
/// * Elapsed time on the left, time left on the right (when [showTimes]).
///
/// It listens to [controller] itself, so the parent doesn't need to rebuild.
class SleekSeekBar extends StatefulWidget {
  const SleekSeekBar({
    super.key,
    required this.controller,
    this.showTimes = true,
    this.compact = false,
    this.onScrubStart,
    this.onScrubEnd,
  });

  final VideoPlayerController controller;
  final bool showTimes;

  /// Smaller text and padding, for small collage tiles.
  final bool compact;
  final VoidCallback? onScrubStart;
  final VoidCallback? onScrubEnd;

  @override
  State<SleekSeekBar> createState() => _SleekSeekBarState();
}

class _SleekSeekBarState extends State<SleekSeekBar> {
  bool _scrubbing = false;
  bool _wasPlaying = false;
  double _fraction = 0;
  DateTime _lastSeek = DateTime.fromMillisecondsSinceEpoch(0);

  Duration get _total => widget.controller.value.duration;

  void _begin(double dx, double width) {
    _wasPlaying = widget.controller.value.isPlaying;
    if (_wasPlaying) widget.controller.pause();
    widget.onScrubStart?.call();
    setState(() => _scrubbing = true);
    _update(dx, width, force: true);
  }

  void _update(double dx, double width, {bool force = false}) {
    if (width <= 0) return;
    final f = (dx / width).clamp(0.0, 1.0);
    setState(() => _fraction = f);
    // Seeking on every pixel is heavy for the decoder, so seek at most
    // ~20 times a second while the finger moves.
    final now = DateTime.now();
    if (force || now.difference(_lastSeek).inMilliseconds > 50) {
      _lastSeek = now;
      widget.controller.seekTo(_total * f);
    }
  }

  void _end() {
    widget.controller.seekTo(_total * _fraction);
    if (_wasPlaying) widget.controller.play();
    widget.onScrubEnd?.call();
    setState(() => _scrubbing = false);
  }

  @override
  Widget build(BuildContext context) {
    final accent = context.accent;
    final onGlass = context.onGlass;
    final timeStyle = TextStyle(
      color: context.onGlassMuted,
      fontSize: widget.compact ? 10 : 11.5,
      fontFeatures: const [FontFeature.tabularFigures()],
      fontWeight: FontWeight.w600,
    );

    return ValueListenableBuilder<VideoPlayerValue>(
      valueListenable: widget.controller,
      builder: (context, v, _) {
        final totalMs = v.duration.inMilliseconds;
        final played = _scrubbing
            ? _fraction
            : totalMs <= 0
            ? 0.0
            : (v.position.inMilliseconds / totalMs).clamp(0.0, 1.0);
        final buffered = [
          for (final r in v.buffered)
            if (totalMs > 0)
              (
                r.start.inMilliseconds / totalMs,
                r.end.inMilliseconds / totalMs,
              ),
        ];
        final shown = _scrubbing ? v.duration * _fraction : v.position;
        final left = v.duration - shown;

        final bar = LayoutBuilder(
          builder: (context, box) {
            final width = box.maxWidth;
            return GestureDetector(
              behavior: HitTestBehavior.opaque,
              // A tap jumps straight there, a drag scrubs.
              onTapUp: (d) {
                if (width <= 0) return;
                final f = (d.localPosition.dx / width).clamp(0.0, 1.0);
                widget.controller.seekTo(_total * f);
              },
              dragStartBehavior: DragStartBehavior.down,
              onHorizontalDragStart: (d) => _begin(d.localPosition.dx, width),
              onHorizontalDragUpdate: (d) => _update(d.localPosition.dx, width),
              onHorizontalDragEnd: (_) => _end(),
              onHorizontalDragCancel: () {
                if (_scrubbing) _end();
              },
              child: SizedBox(
                height: widget.compact ? 28 : 34,
                child: CustomPaint(
                  painter: _TrackPainter(
                    played: played,
                    buffered: buffered,
                    active: _scrubbing,
                    accent: accent,
                    track: onGlass,
                  ),
                  child: _scrubbing
                      ? _Bubble(
                          fraction: played,
                          width: width,
                          text: formatDuration(shown),
                          compact: widget.compact,
                        )
                      : null,
                ),
              ),
            );
          },
        );

        if (!widget.showTimes) return bar;
        return Row(
          children: [
            SizedBox(
              width: widget.compact ? 34 : 44,
              child: Text(
                formatDuration(shown),
                style: timeStyle,
                textAlign: TextAlign.center,
              ),
            ),
            Expanded(child: bar),
            SizedBox(
              width: widget.compact ? 38 : 48,
              child: Text(
                '-${formatDuration(left.isNegative ? Duration.zero : left)}',
                style: timeStyle,
                textAlign: TextAlign.center,
              ),
            ),
          ],
        );
      },
    );
  }
}

class _Bubble extends StatelessWidget {
  const _Bubble({
    required this.fraction,
    required this.width,
    required this.text,
    required this.compact,
  });

  final double fraction;
  final double width;
  final String text;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    const bubbleWidth = 64.0;
    final double x = (fraction * width - bubbleWidth / 2)
        .clamp(0.0, math.max(0.0, width - bubbleWidth))
        .toDouble();
    return Stack(
      clipBehavior: Clip.none,
      children: [
        Positioned(
          left: x,
          bottom: compact ? 26 : 32,
          width: bubbleWidth,
          child: IgnorePointer(
            child: Container(
              padding: const EdgeInsets.symmetric(vertical: 4),
              decoration: BoxDecoration(
                color: Colors.black.withValues(alpha: 0.72),
                borderRadius: BorderRadius.circular(10),
                border: Border.all(
                  color: context.accent.withValues(alpha: 0.6),
                ),
              ),
              child: Text(
                text,
                textAlign: TextAlign.center,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  fontFeatures: [FontFeature.tabularFigures()],
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _TrackPainter extends CustomPainter {
  _TrackPainter({
    required this.played,
    required this.buffered,
    required this.active,
    required this.accent,
    required this.track,
  });

  final double played;
  final List<(double, double)> buffered;
  final bool active;
  final Color accent;
  final Color track;

  @override
  void paint(Canvas canvas, Size size) {
    final h = active ? 7.0 : 3.5;
    final cy = size.height / 2;
    final r = Radius.circular(h / 2);
    final full = RRect.fromLTRBR(0, cy - h / 2, size.width, cy + h / 2, r);

    canvas.drawRRect(full, Paint()..color = track.withValues(alpha: 0.18));

    canvas.save();
    canvas.clipRRect(full);
    final bufferPaint = Paint()..color = track.withValues(alpha: 0.22);
    for (final (s, e) in buffered) {
      canvas.drawRect(
        Rect.fromLTRB(s * size.width, cy - h, e * size.width, cy + h),
        bufferPaint,
      );
    }
    final x = played * size.width;
    final fill = Rect.fromLTRB(0, cy - h, x, cy + h);
    canvas.drawRect(
      fill,
      Paint()
        ..shader = LinearGradient(
          colors: [accent.withValues(alpha: 0.75), accent],
        ).createShader(Rect.fromLTRB(0, 0, math.max(x, 1), size.height)),
    );
    canvas.restore();

    // Thumb with a soft glow.
    final thumb = active ? 8.0 : 5.5;
    canvas.drawCircle(
      Offset(x, cy),
      thumb + 6,
      Paint()
        ..color = accent.withValues(alpha: active ? 0.35 : 0.22)
        ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 6),
    );
    canvas.drawCircle(Offset(x, cy), thumb, Paint()..color = Colors.white);
    canvas.drawCircle(Offset(x, cy), thumb - 2.5, Paint()..color = accent);
  }

  @override
  bool shouldRepaint(_TrackPainter old) =>
      old.played != played ||
      old.active != active ||
      old.accent != accent ||
      old.track != track ||
      old.buffered.length != buffered.length ||
      !_same(old.buffered, buffered);

  static bool _same(List<(double, double)> a, List<(double, double)> b) {
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }
}

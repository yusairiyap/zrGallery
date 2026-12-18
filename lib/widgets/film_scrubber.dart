import 'dart:async';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:flutter/gestures.dart' show DragStartBehavior;
import 'package:material_ui/material_ui.dart';
import 'package:video_player/video_player.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';

/// A slim film strip of the video's frames that works as its timeline.
///
/// Drag along it (or tap) to scrub: a floating preview above your finger
/// shows the frame at that spot, and the video jumps there too.
class FilmScrubber extends StatefulWidget {
  const FilmScrubber({
    super.key,
    required this.controller,
    required this.assetId,
    this.height = 40,
  });

  final VideoPlayerController controller;
  final String assetId;
  final double height;

  @override
  State<FilmScrubber> createState() => _FilmScrubberState();
}

class _FilmScrubberState extends State<FilmScrubber> {
  static const _stripFrames = 14;

  // A few videos' strips are kept so going back and forth is instant.
  static final Map<String, List<Uint8List?>> _stripCache = {};

  List<Uint8List?> _strip = const [];
  bool _scrubbing = false;
  bool _wasPlaying = false;
  double _fraction = 0;
  DateTime _lastSeek = DateTime.fromMillisecondsSinceEpoch(0);

  // The exact frame under the finger, fetched a moment after it stops.
  Uint8List? _preview;
  double _previewFraction = -1;
  Timer? _previewTimer;
  bool _previewBusy = false;

  Duration get _total => widget.controller.value.duration;

  @override
  void initState() {
    super.initState();
    _loadStrip();
  }

  @override
  void dispose() {
    _previewTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadStrip() async {
    final cached = _stripCache[widget.assetId];
    if (cached != null) {
      _strip = cached;
      return;
    }
    // Wait for the duration so the frames are spread over the whole video.
    var total = _total;
    for (var i = 0; i < 20 && total == Duration.zero; i++) {
      await Future<void>.delayed(const Duration(milliseconds: 100));
      if (!mounted) return;
      total = _total;
    }
    if (total == Duration.zero) return;
    final times = [
      for (var i = 0; i < _stripFrames; i++) total * ((i + 0.5) / _stripFrames),
    ];
    final frames = await ScreenControl.frames(
      widget.assetId,
      times,
      height: 96,
    );
    if (frames.isEmpty) return;
    if (_stripCache.length > 6) _stripCache.remove(_stripCache.keys.first);
    _stripCache[widget.assetId] = frames;
    if (mounted) setState(() => _strip = frames);
  }

  void _begin(double dx, double width) {
    _wasPlaying = widget.controller.value.isPlaying;
    if (_wasPlaying) widget.controller.pause();
    setState(() {
      _scrubbing = true;
      _preview = null;
      _previewFraction = -1;
    });
    _update(dx, width, force: true);
  }

  void _update(double dx, double width, {bool force = false}) {
    if (width <= 0) return;
    final f = (dx / width).clamp(0.0, 1.0);
    setState(() => _fraction = f);
    final now = DateTime.now();
    if (force || now.difference(_lastSeek).inMilliseconds > 80) {
      _lastSeek = now;
      widget.controller.seekTo(_total * f);
    }
    _previewTimer?.cancel();
    _previewTimer = Timer(const Duration(milliseconds: 90), _fetchPreview);
  }

  Future<void> _fetchPreview() async {
    if (_previewBusy || !_scrubbing) return;
    final f = _fraction;
    _previewBusy = true;
    final got = await ScreenControl.frames(
      widget.assetId,
      [_total * f],
      height: 220,
      exact: true,
    );
    _previewBusy = false;
    if (!mounted || !_scrubbing) return;
    if (got.isNotEmpty && got.first != null) {
      setState(() {
        _preview = got.first;
        _previewFraction = f;
      });
    }
    // The finger moved on while this frame was read: fetch again.
    if ((f - _fraction).abs() > 0.004) _fetchPreview();
  }

  void _end() {
    _previewTimer?.cancel();
    widget.controller.seekTo(_total * _fraction);
    if (_wasPlaying) widget.controller.play();
    setState(() => _scrubbing = false);
  }

  /// The strip frame nearest to [f], shown until the exact one arrives.
  Uint8List? _nearest(double f) {
    if (_strip.isEmpty) return null;
    final i = (f * _strip.length).floor().clamp(0, _strip.length - 1);
    return _strip[i];
  }

  @override
  Widget build(BuildContext context) {
    final accent = context.accent;
    return ValueListenableBuilder<VideoPlayerValue>(
      valueListenable: widget.controller,
      builder: (context, v, _) {
        final totalMs = v.duration.inMilliseconds;
        final played = _scrubbing
            ? _fraction
            : totalMs <= 0
            ? 0.0
            : (v.position.inMilliseconds / totalMs).clamp(0.0, 1.0);
        return LayoutBuilder(
          builder: (context, box) {
            final width = box.maxWidth;
            final aspect = v.aspectRatio <= 0 ? 16 / 9 : v.aspectRatio;
            return GestureDetector(
              behavior: HitTestBehavior.opaque,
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
                height: widget.height,
                child: Stack(
                  clipBehavior: Clip.none,
                  children: [
                    Positioned.fill(
                      child: _Strip(
                        frames: _strip,
                        played: played,
                        active: _scrubbing,
                        accent: accent,
                      ),
                    ),
                    // Playhead.
                    Positioned(
                      left: (played * width - 1.5).clamp(0.0, width - 3),
                      top: -3,
                      bottom: -3,
                      width: 3,
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          color: Colors.white,
                          borderRadius: BorderRadius.circular(2),
                          boxShadow: [
                            BoxShadow(
                              color: accent.withValues(alpha: 0.8),
                              blurRadius: 8,
                            ),
                          ],
                        ),
                      ),
                    ),
                    if (_scrubbing)
                      _Preview(
                        width: width,
                        fraction: _fraction,
                        aspect: aspect,
                        image:
                            _preview != null &&
                                (_previewFraction - _fraction).abs() < 0.03
                            ? _preview
                            : _nearest(_fraction),
                        time: formatDuration(_total * _fraction),
                        accent: accent,
                        lift: widget.height + 10,
                      ),
                  ],
                ),
              ),
            );
          },
        );
      },
    );
  }
}

class _Strip extends StatelessWidget {
  const _Strip({
    required this.frames,
    required this.played,
    required this.active,
    required this.accent,
  });

  final List<Uint8List?> frames;
  final double played;
  final bool active;
  final Color accent;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(9),
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (frames.isEmpty)
            ColoredBox(color: context.onGlass.withValues(alpha: 0.12))
          else
            // Stretched so every frame fills the strip's full height.
            Row(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final f in frames)
                  Expanded(
                    child: f == null
                        ? const ColoredBox(color: Colors.black26)
                        : Image.memory(
                            f,
                            fit: BoxFit.cover,
                            gaplessPlayback: true,
                            filterQuality: FilterQuality.low,
                          ),
                  ),
              ],
            ),
          // The part still to play is dimmed so the playhead reads at once.
          FractionallySizedBox(
            alignment: Alignment.centerRight,
            widthFactor: (1 - played).clamp(0.0, 1.0),
            child: ColoredBox(
              color: Colors.black.withValues(alpha: active ? 0.5 : 0.42),
            ),
          ),
          // A thin accent line along the bottom for the played part.
          Align(
            alignment: Alignment.bottomLeft,
            child: FractionallySizedBox(
              widthFactor: played.clamp(0.0, 1.0),
              child: SizedBox(height: 2.5, child: ColoredBox(color: accent)),
            ),
          ),
        ],
      ),
    );
  }
}

class _Preview extends StatelessWidget {
  const _Preview({
    required this.width,
    required this.fraction,
    required this.aspect,
    required this.image,
    required this.time,
    required this.accent,
    required this.lift,
  });

  final double width;
  final double fraction;
  final double aspect;
  final Uint8List? image;
  final String time;
  final Color accent;
  final double lift;

  @override
  Widget build(BuildContext context) {
    // Landscape videos get a wide card, portrait ones a tall one.
    final w = aspect >= 1 ? 168.0 : 96.0;
    final h = w / aspect;
    final double left = (fraction * width - w / 2)
        .clamp(math.min(0.0, width - w), math.max(0.0, width - w))
        .toDouble();
    return Positioned(
      left: left,
      bottom: lift,
      width: w,
      child: IgnorePointer(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            // Shadow outside, then the picture clipped to the same corner
            // as a thin light rim drawn on top, so the edges line up.
            DecoratedBox(
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(14),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.4),
                    blurRadius: 18,
                    offset: const Offset(0, 6),
                  ),
                ],
              ),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: Container(
                  width: w,
                  height: h,
                  color: Colors.black,
                  foregroundDecoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(
                      color: Colors.white.withValues(alpha: 0.35),
                      width: 1,
                    ),
                  ),
                  child: image == null
                      ? const Center(
                          child: SizedBox(
                            width: 18,
                            height: 18,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          ),
                        )
                      : Image.memory(
                          image!,
                          fit: BoxFit.cover,
                          gaplessPlayback: true,
                        ),
                ),
              ),
            ),
            const SizedBox(height: 6),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
              decoration: BoxDecoration(
                color: Colors.black.withValues(alpha: 0.7),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                time,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  fontFeatures: [FontFeature.tabularFigures()],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

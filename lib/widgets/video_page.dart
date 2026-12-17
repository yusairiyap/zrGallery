import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';
import 'package:screen_brightness/screen_brightness.dart';
import 'package:video_player/video_player.dart';
import 'package:volume_controller/volume_controller.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';
import '../data/app_settings.dart';
import '../data/own_folders.dart';
import 'glass.dart';
import 'seek_bar.dart';
import 'media.dart';

enum _Drag { none, seek, volume, brightness, dismiss }

/// Full video player:
/// * pinch to zoom, drag to pan when zoomed (the video is inside an
///   InteractiveViewer, just like photos)
/// * swipe left/right to seek, up/down on the right edge for volume and on
///   the left edge for brightness, and down in the middle to close
/// * double-tap the sides to jump 10 s, the middle to zoom
/// * speed and loop controls
class VideoPage extends StatefulWidget {
  const VideoPage({
    super.key,
    required this.asset,
    required this.active,
    this.onLockChanged,
    this.chromeVisible = true,
    this.onToggleChrome,
    this.controlsLift = 0,
    this.onDismissUpdate,
    this.onDismissEnd,
  });

  final AssetEntity asset;

  /// Only the page on screen plays.
  final bool active;

  /// Tells the pager to stop swiping (while playing or zoomed) so
  /// horizontal swipes can seek instead.
  final ValueChanged<bool>? onLockChanged;
  final bool chromeVisible;
  final VoidCallback? onToggleChrome;

  /// Extra space under the controls (the viewer's timeline strip).
  final double controlsLift;

  /// Same as on ZoomImage: a vertical drag in the middle closes the viewer.
  final ValueChanged<double>? onDismissUpdate;
  final ValueChanged<double>? onDismissEnd;

  @override
  State<VideoPage> createState() => _VideoPageState();
}

class _VideoPageState extends State<VideoPage>
    with SingleTickerProviderStateMixin {
  VideoPlayerController? _c;
  final _transform = TransformationController();
  late final AnimationController _zoomAnim = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 260),
  );
  Animation<Matrix4>? _zoomTween;

  bool _zoomed = false;
  bool _loop = false;
  double _speed = 1;
  bool _locked = false;

  // Gesture state.
  _Drag _drag = _Drag.none;
  Offset _dragTotal = Offset.zero;
  Offset _dragStart = Offset.zero;
  Duration _seekTarget = Duration.zero;
  double _volume = 0.5;
  double _brightness = 0.5;
  String? _hint;
  IconData? _hintIcon;
  Timer? _hintTimer;
  Offset _doubleTapAt = Offset.zero;

  @override
  void initState() {
    super.initState();
    _zoomAnim.addListener(() {
      final t = _zoomTween;
      if (t != null) _transform.value = t.value;
    });
    VolumeController.instance.showSystemUI = false;
    if (widget.active) _open();
  }

  @override
  void didUpdateWidget(VideoPage old) {
    super.didUpdateWidget(old);
    if (widget.active && _c == null) _open();
    if (!widget.active && old.active) {
      _c?.pause();
      ScreenControl.keepOn(false);
    }
  }

  Future<void> _open() async {
    final file = await widget.asset.file;
    if (file == null || !mounted) return;
    final c = VideoPlayerController.file(file);
    try {
      await c.initialize();
    } catch (_) {
      await c.dispose();
      return;
    }
    if (!mounted) {
      await c.dispose();
      return;
    }
    c.addListener(_onTick);
    await c.setLooping(_loop);
    setState(() => _c = c);
    if (widget.active) await c.play();
    _volume = await VolumeController.instance.getVolume();
    try {
      _brightness = await ScreenBrightness.instance.application;
    } catch (_) {}
  }

  void _onTick() {
    final c = _c;
    if (c == null) return;
    final playing = c.value.isPlaying;
    ScreenControl.keepOn(playing);
    _setLocked(playing || _zoomed);
    if (mounted) setState(() {});
  }

  void _setLocked(bool locked) {
    if (locked == _locked) return;
    _locked = locked;
    widget.onLockChanged?.call(locked);
  }

  @override
  void dispose() {
    _hintTimer?.cancel();
    _c?.removeListener(_onTick);
    _c?.dispose();
    _zoomAnim.dispose();
    _transform.dispose();
    ScreenControl.keepOn(false);
    super.dispose();
  }

  void _showHint(IconData icon, String text) {
    _hintTimer?.cancel();
    setState(() {
      _hintIcon = icon;
      _hint = text;
    });
    _hintTimer = Timer(const Duration(milliseconds: 700), () {
      if (mounted) setState(() => _hint = null);
    });
  }

  bool _snapping = false;
  bool _flash = false;

  /// Saves the frame on screen as a photo in the Snaps folder.
  Future<void> _snap() async {
    final c = _c;
    if (c == null || _snapping) return;
    final settings = AppScope.read(context);
    final at = c.value.position;
    setState(() {
      _snapping = true;
      _flash = true;
    });
    Future<void>.delayed(const Duration(milliseconds: 140), () {
      if (mounted) setState(() => _flash = false);
    });
    try {
      final bytes = await ScreenControl.snapFrame(widget.asset.id, at);
      if (bytes == null) throw StateError('frame not readable');
      await OwnFolders.save(
        settings,
        bytes,
        filename: 'zrGallery_snap_${DateTime.now().millisecondsSinceEpoch}.jpg',
        collage: false,
      );
      if (mounted) {
        showGlassToast(context, 'Saved ${formatDuration(at)} to Video snaps');
      }
    } catch (_) {
      if (mounted) showGlassToast(context, 'Could not save this frame');
    } finally {
      if (mounted) setState(() => _snapping = false);
    }
  }

  void _togglePlay() {
    final c = _c;
    if (c == null) return;
    c.value.isPlaying ? c.pause() : c.play();
  }

  void _jump(int seconds) {
    final c = _c;
    if (c == null) return;
    final target = c.value.position + Duration(seconds: seconds);
    c.seekTo(target < Duration.zero ? Duration.zero : target);
    _showHint(
      seconds > 0 ? Icons.forward_10_rounded : Icons.replay_10_rounded,
      '${seconds > 0 ? '+' : ''}${seconds}s',
    );
  }

  void _onDoubleTap() {
    final width = context.size?.width ?? 1;
    final x = _doubleTapAt.dx / width;
    if (_zoomed || (x > 0.33 && x < 0.67)) {
      _toggleZoom();
    } else {
      _jump(x < 0.33 ? -10 : 10);
    }
  }

  void _toggleZoom() {
    final Matrix4 end;
    if (_transform.value.getMaxScaleOnAxis() > 1.01) {
      end = Matrix4.identity();
    } else {
      const s = 2.2;
      final p = _doubleTapAt;
      end = Matrix4.identity()
        ..translateByDouble(-p.dx * (s - 1), -p.dy * (s - 1), 0, 1)
        ..scaleByDouble(s, s, 1, 1);
    }
    _zoomTween = Matrix4Tween(
      begin: _transform.value,
      end: end,
    ).animate(CurvedAnimation(parent: _zoomAnim, curve: Curves.easeOutCubic));
    _zoomAnim.forward(from: 0).whenComplete(_updateZoomed);
  }

  void _updateZoomed() {
    final zoomed = _transform.value.getMaxScaleOnAxis() > 1.01;
    if (zoomed != _zoomed) {
      setState(() => _zoomed = zoomed);
      _setLocked((_c?.value.isPlaying ?? false) || zoomed);
    }
  }

  // ---- Swipe gestures (only when not zoomed, one finger) ----
  void _gestureStart(ScaleStartDetails d) {
    _drag = _Drag.none;
    _dragTotal = Offset.zero;
    _dragStart = d.localFocalPoint;
  }

  void _gestureUpdate(ScaleUpdateDetails d) {
    final c = _c;
    if (c == null || _zoomed || d.pointerCount != 1) return;
    _dragTotal += d.focalPointDelta;
    final size = context.size ?? const Size(1, 1);
    if (_drag == _Drag.none) {
      if (_dragTotal.distance < 14) return;
      if (_dragTotal.dx.abs() > _dragTotal.dy.abs()) {
        _drag = _Drag.seek;
      } else {
        final x = _dragStart.dx / size.width;
        _drag = x > 0.65
            ? _Drag.volume
            : x < 0.35
            ? _Drag.brightness
            : _Drag.dismiss;
      }
    }
    switch (_drag) {
      case _Drag.seek:
        final total = c.value.duration;
        final range = total.inSeconds < 90 ? total.inSeconds : 90;
        final delta = (_dragTotal.dx / size.width * range * 1000).round();
        var target = c.value.position + Duration(milliseconds: delta);
        if (target < Duration.zero) target = Duration.zero;
        if (target > total) target = total;
        _seekTarget = target;
        _showHint(
          delta >= 0 ? Icons.fast_forward_rounded : Icons.fast_rewind_rounded,
          '${formatDuration(target)} / ${formatDuration(total)}',
        );
      case _Drag.volume:
        _volume = (_volume - d.focalPointDelta.dy / (size.height * 0.7)).clamp(
          0.0,
          1.0,
        );
        VolumeController.instance.setVolume(_volume);
        _showHint(
          _volume == 0 ? Icons.volume_off_rounded : Icons.volume_up_rounded,
          '${(_volume * 100).round()}%',
        );
      case _Drag.brightness:
        _brightness = (_brightness - d.focalPointDelta.dy / (size.height * 0.7))
            .clamp(0.02, 1.0);
        ScreenBrightness.instance.setApplicationScreenBrightness(_brightness);
        _showHint(
          Icons.brightness_6_rounded,
          '${(_brightness * 100).round()}%',
        );
      case _Drag.dismiss:
        widget.onDismissUpdate?.call(_dragTotal.dy);
      case _Drag.none:
        break;
    }
  }

  void _gestureEnd(ScaleEndDetails d) {
    if (_drag == _Drag.seek) _c?.seekTo(_seekTarget);
    if (_drag == _Drag.dismiss) {
      widget.onDismissEnd?.call(d.velocity.pixelsPerSecond.dy);
    }
    _drag = _Drag.none;
    _updateZoomed();
  }

  @override
  Widget build(BuildContext context) {
    final c = _c;
    final ready = c != null && c.value.isInitialized;
    final media = ready
        ? Center(
            child: AspectRatio(
              aspectRatio: c.value.aspectRatio,
              child: VideoPlayer(c),
            ),
          )
        : Image(
            image: thumbProvider(widget.asset, size: 1200),
            fit: BoxFit.contain,
          );

    return Stack(
      fit: StackFit.expand,
      children: [
        GestureDetector(
          onTap: widget.onToggleChrome,
          onDoubleTapDown: (d) => _doubleTapAt = d.localPosition,
          onDoubleTap: _onDoubleTap,
          child: InteractiveViewer(
            transformationController: _transform,
            minScale: 1,
            maxScale: 6,
            panEnabled: _zoomed,
            onInteractionStart: _gestureStart,
            onInteractionUpdate: _gestureUpdate,
            onInteractionEnd: _gestureEnd,
            child: SizedBox.expand(child: media),
          ),
        ),
        if (_hint != null)
          Center(
            child: IgnorePointer(
              child: Glass(
                radius: 22,
                padding: const EdgeInsets.symmetric(
                  horizontal: 20,
                  vertical: 14,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(_hintIcon, color: context.onGlass),
                    const SizedBox(width: 10),
                    Text(
                      _hint!,
                      style: TextStyle(
                        color: context.onGlass,
                        fontWeight: FontWeight.w700,
                        fontSize: 16,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        // A quick white flash, like a camera shutter, when a frame is saved.
        IgnorePointer(
          child: AnimatedOpacity(
            duration: Duration(milliseconds: _flash ? 40 : 260),
            opacity: _flash ? 0.55 : 0,
            child: const ColoredBox(color: Colors.white),
          ),
        ),
        if (ready)
          AnimatedPositioned(
            duration: const Duration(milliseconds: 220),
            left: 12,
            right: 12,
            bottom: widget.chromeVisible
                ? MediaQuery.paddingOf(context).bottom +
                      14 +
                      widget.controlsLift
                : -220,
            child: _Controls(
              controller: c,
              speed: _speed,
              loop: _loop,
              onPlay: _togglePlay,
              onSnap: _snap,
              snapping: _snapping,
              onSpeed: (s) {
                setState(() => _speed = s);
                c.setPlaybackSpeed(s);
              },
              onLoop: () {
                setState(() => _loop = !_loop);
                c.setLooping(_loop);
              },
            ),
          ),
      ],
    );
  }
}

class _Controls extends StatelessWidget {
  const _Controls({
    required this.controller,
    required this.speed,
    required this.loop,
    required this.onPlay,
    required this.onSnap,
    required this.snapping,
    required this.onSpeed,
    required this.onLoop,
  });

  final VideoPlayerController controller;
  final double speed;
  final bool loop;
  final VoidCallback onPlay;
  final VoidCallback onSnap;
  final bool snapping;
  final ValueChanged<double> onSpeed;
  final VoidCallback onLoop;

  @override
  Widget build(BuildContext context) {
    final v = controller.value;
    return Glass(
      radius: 28,
      strong: true,
      padding: const EdgeInsets.fromLTRB(6, 2, 10, 6),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(4, 6, 0, 0),
            child: SleekSeekBar(controller: controller),
          ),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
            children: [
              IconButton(
                tooltip: 'Back 10 s',
                icon: Icon(Icons.replay_10_rounded, color: context.onGlass),
                onPressed: () =>
                    controller.seekTo(v.position - const Duration(seconds: 10)),
              ),
              IconButton.filled(
                iconSize: 30,
                icon: Icon(
                  v.isPlaying ? Icons.pause_rounded : Icons.play_arrow_rounded,
                ),
                onPressed: onPlay,
              ),
              IconButton(
                tooltip: 'Forward 10 s',
                icon: Icon(Icons.forward_10_rounded, color: context.onGlass),
                onPressed: () =>
                    controller.seekTo(v.position + const Duration(seconds: 10)),
              ),
              PopupMenuButton<double>(
                tooltip: 'Speed',
                initialValue: speed,
                onSelected: onSpeed,
                itemBuilder: (_) => [
                  for (final s in const [
                    0.25,
                    0.5,
                    0.75,
                    1.0,
                    1.25,
                    1.5,
                    2.0,
                    3.0,
                  ])
                    PopupMenuItem(value: s, child: Text('${s}x')),
                ],
                child: Padding(
                  padding: const EdgeInsets.all(8),
                  child: Text(
                    '${speed}x',
                    style: TextStyle(
                      color: context.onGlass,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
              IconButton(
                tooltip: 'Save this frame as a photo',
                icon: snapping
                    ? SizedBox(
                        width: 20,
                        height: 20,
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          color: context.onGlass,
                        ),
                      )
                    : Icon(Icons.photo_camera_rounded, color: context.onGlass),
                onPressed: snapping ? null : onSnap,
              ),
              IconButton(
                tooltip: 'Loop',
                icon: Icon(
                  Icons.repeat_rounded,
                  color: loop ? context.accent : context.onGlassMuted,
                ),
                onPressed: onLoop,
              ),
            ],
          ),
        ],
      ),
    );
  }
}

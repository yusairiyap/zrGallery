import 'dart:async';
import 'dart:math';

import 'package:audioplayers/audioplayers.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/glass.dart';
import '../widgets/media.dart';

/// Full-screen slideshow with a Ken Burns pan/zoom on photos, videos
/// played through, crossfades and optional background music.
class SlideshowScreen extends StatefulWidget {
  const SlideshowScreen({super.key, required this.items});
  final List<AssetEntity> items;

  static Future<void> open(BuildContext context, List<AssetEntity> items) {
    if (items.isEmpty) return Future.value();
    return Navigator.of(context).push(
      PageRouteBuilder(
        pageBuilder: (_, _, _) => SlideshowScreen(items: items),
        transitionsBuilder: (_, anim, _, child) =>
            FadeTransition(opacity: anim, child: child),
      ),
    );
  }

  @override
  State<SlideshowScreen> createState() => _SlideshowScreenState();
}

class _SlideshowScreenState extends State<SlideshowScreen> {
  int _index = 0;
  bool _paused = false;
  bool _chrome = false;
  Timer? _timer;
  final AudioPlayer _music = AudioPlayer();
  bool _hasMusic = false;

  @override
  void initState() {
    super.initState();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
    ScreenControl.keepOn(true);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _startMusic();
      _schedule();
    });
  }

  Future<void> _startMusic() async {
    final id = AppScope.read(context).musicId;
    if (id == null) return;
    final song = await MediaRepository.instance.byId(id);
    final file = await song?.file;
    if (file == null || !mounted) return;
    await _music.setReleaseMode(ReleaseMode.loop);
    await _music.play(DeviceFileSource(file.path));
    if (mounted) setState(() => _hasMusic = true);
  }

  @override
  void dispose() {
    _timer?.cancel();
    _music.dispose();
    ScreenControl.keepOn(false);
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  AssetEntity get _current => widget.items[_index];

  /// Photos advance on a timer; videos advance when they finish.
  void _schedule() {
    _timer?.cancel();
    if (_paused || _current.type == AssetType.video) return;
    final seconds = AppScope.read(context).slideSeconds;
    _timer = Timer(Duration(milliseconds: (seconds * 1000).round()), _next);
  }

  void _next() {
    if (!mounted) return;
    setState(() => _index = (_index + 1) % widget.items.length);
    _schedule();
  }

  void _previous() {
    setState(
      () => _index = (_index - 1 + widget.items.length) % widget.items.length,
    );
    _schedule();
  }

  void _togglePause() {
    setState(() => _paused = !_paused);
    _paused ? _music.pause() : _music.resume();
    _schedule();
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final asset = _current;
    final seconds = settings.slideSeconds;
    final Widget slide = asset.type == AssetType.video
        ? LoopingVideo(
            key: ValueKey('v$_index-${asset.id}'),
            asset: asset,
            loop: false,
            muted: _hasMusic,
            fit: BoxFit.contain,
            onEnded: _next,
          )
        : _KenBurns(
            key: ValueKey('i$_index-${asset.id}'),
            asset: asset,
            seed: _index,
            enabled: settings.kenBurns && !_paused,
            duration: Duration(milliseconds: (seconds * 1000).round() + 900),
          );

    return Scaffold(
      backgroundColor: Colors.black,
      body: GestureDetector(
        onTap: () => setState(() => _chrome = !_chrome),
        child: Stack(
          fit: StackFit.expand,
          children: [
            AnimatedSwitcher(
              duration: const Duration(milliseconds: 900),
              child: slide,
            ),
            AnimatedOpacity(
              opacity: _chrome ? 1 : 0,
              duration: const Duration(milliseconds: 200),
              child: IgnorePointer(
                ignoring: !_chrome,
                child: SafeArea(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            GlassIconButton(
                              icon: Icons.close_rounded,
                              onPressed: () => Navigator.pop(context),
                            ),
                            const Spacer(),
                            Glass(
                              radius: 20,
                              padding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 10,
                              ),
                              child: Text(
                                '${_index + 1} / ${widget.items.length}',
                                style: TextStyle(
                                  color: context.onGlass,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ],
                        ),
                        const Spacer(),
                        Glass(
                          radius: 32,
                          strong: true,
                          padding: const EdgeInsets.all(6),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              IconButton(
                                icon: Icon(
                                  Icons.skip_previous_rounded,
                                  color: context.onGlass,
                                ),
                                onPressed: _previous,
                              ),
                              IconButton.filled(
                                iconSize: 30,
                                icon: Icon(
                                  _paused
                                      ? Icons.play_arrow_rounded
                                      : Icons.pause_rounded,
                                ),
                                onPressed: _togglePause,
                              ),
                              IconButton(
                                icon: Icon(
                                  Icons.skip_next_rounded,
                                  color: context.onGlass,
                                ),
                                onPressed: _next,
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// A photo that slowly zooms and drifts from one corner toward another.
class _KenBurns extends StatefulWidget {
  const _KenBurns({
    super.key,
    required this.asset,
    required this.seed,
    required this.enabled,
    required this.duration,
  });

  final AssetEntity asset;
  final int seed;
  final bool enabled;
  final Duration duration;

  @override
  State<_KenBurns> createState() => _KenBurnsState();
}

class _KenBurnsState extends State<_KenBurns>
    with SingleTickerProviderStateMixin {
  late final AnimationController _c = AnimationController(
    vsync: this,
    duration: widget.duration,
  );
  late final Alignment _from;
  late final Alignment _to;
  late final bool _zoomIn;

  @override
  void initState() {
    super.initState();
    final r = Random(widget.seed * 7919 + widget.asset.id.hashCode);
    Alignment pick() =>
        Alignment(r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1);
    _from = pick();
    _to = pick();
    _zoomIn = r.nextBool();
    if (widget.enabled) _c.forward();
  }

  @override
  void didUpdateWidget(_KenBurns old) {
    super.didUpdateWidget(old);
    if (widget.enabled && !_c.isAnimating && !_c.isCompleted) _c.forward();
    if (!widget.enabled) _c.stop();
  }

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final image = Image(
      image: thumbProvider(widget.asset, size: 2200),
      fit: BoxFit.cover,
      width: double.infinity,
      height: double.infinity,
      gaplessPlayback: true,
    );
    return AnimatedBuilder(
      animation: _c,
      builder: (context, child) {
        final t = Curves.easeInOut.transform(_c.value);
        final scale = _zoomIn ? 1.0 + 0.22 * t : 1.22 - 0.22 * t;
        return Transform.scale(
          scale: scale,
          alignment: Alignment.lerp(_from, _to, t)!,
          child: child,
        );
      },
      child: image,
    );
  }
}

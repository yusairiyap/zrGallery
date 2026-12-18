import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';
import 'package:photo_manager_image_provider/photo_manager_image_provider.dart';
import 'package:video_player/video_player.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import 'glass.dart';
import 'seek_bar.dart';
import 'shimmer.dart';

/// Image provider for a thumbnail of a photo or video, sized [size] px.
ImageProvider thumbProvider(AssetEntity asset, {int size = 360}) {
  final w = asset.orientatedWidth == 0 ? 1 : asset.orientatedWidth;
  final h = asset.orientatedHeight == 0 ? 1 : asset.orientatedHeight;
  final scale = size / (w > h ? w : h);
  final tw = (w * scale).round().clamp(1, size);
  final th = (h * scale).round().clamp(1, size);
  return AssetEntityImageProvider(
    asset,
    isOriginal: false,
    thumbnailSize: ThumbnailSize(tw, th),
  );
}

/// Square thumbnail used for uniform grids.
ImageProvider squareThumb(AssetEntity asset, {int size = 300}) =>
    AssetEntityImageProvider(
      asset,
      isOriginal: false,
      thumbnailSize: ThumbnailSize.square(size),
    );

/// One cell in a grid: thumbnail, video length, favourite heart and the
/// selection tick.
class AssetTile extends StatelessWidget {
  const AssetTile({
    super.key,
    required this.asset,
    this.selected = false,
    this.selecting = false,
    this.onTap,
    this.onLongPress,
    this.onLongPressMove,
    this.onLongPressEnd,
    this.radius = 10,
    this.keepShape = false,
    this.thumbSize,
  });

  final AssetEntity asset;
  final bool selected;
  final bool selecting;
  final VoidCallback? onTap;
  final VoidCallback? onLongPress;

  /// Finger moves while still held after a long press (used to drag the
  /// item out to another app).
  final GestureLongPressMoveUpdateCallback? onLongPressMove;
  final GestureLongPressEndCallback? onLongPressEnd;
  final double radius;
  final bool keepShape;

  /// Thumbnail size in pixels, picked by the grid from its cell size (see
  /// [thumbSizeFor]). Smaller cells load and decode smaller pictures.
  final int? thumbSize;

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final isVideo = asset.type == AssetType.video;
    final fav = settings.isFavorite(asset.id);
    Widget image = SoftImage(
      image: keepShape
          ? thumbProvider(asset, size: thumbSize ?? 420)
          : squareThumb(asset, size: thumbSize ?? 300),
      radius: radius,
    );
    if (keepShape) {
      final ratio = asset.orientatedHeight == 0
          ? 1.0
          : asset.orientatedWidth / asset.orientatedHeight;
      image = AspectRatio(aspectRatio: ratio.clamp(0.4, 2.5), child: image);
    }
    return GestureDetector(
      onTap: onTap,
      onLongPress: onLongPress,
      onLongPressMoveUpdate: onLongPressMove,
      onLongPressEnd: onLongPressEnd,
      child: AnimatedScale(
        scale: selected ? 0.88 : 1,
        duration: const Duration(milliseconds: 160),
        curve: Curves.easeOut,
        child: _clip(
          selected ? (radius == 0 ? 6 : radius + 8) : radius,
          Stack(
            fit: keepShape ? StackFit.loose : StackFit.expand,
            children: [
              if (keepShape) image else Positioned.fill(child: image),
              if (isVideo)
                Positioned(
                  left: 6,
                  bottom: 6,
                  child: _Badge(
                    icon: Icons.play_arrow_rounded,
                    text: formatDuration(asset.videoDuration),
                  ),
                ),
              if (fav)
                const Positioned(
                  right: 6,
                  bottom: 6,
                  child: Icon(
                    Icons.favorite_rounded,
                    size: 16,
                    color: Colors.white,
                    shadows: [Shadow(blurRadius: 6, color: Colors.black54)],
                  ),
                ),
              if (selecting)
                Positioned(
                  right: 6,
                  top: 6,
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 160),
                    width: 24,
                    height: 24,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: selected
                          ? context.accent
                          : Colors.black.withValues(alpha: 0.25),
                      border: Border.all(color: Colors.white, width: 2),
                    ),
                    child: selected
                        ? const Icon(
                            Icons.check_rounded,
                            size: 16,
                            color: Colors.white,
                          )
                        : null,
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  /// Square-cornered tiles skip clipping, which is cheaper to draw.
  static Widget _clip(double r, Widget child) => r <= 0
      ? child
      : ClipRRect(borderRadius: BorderRadius.circular(r), child: child);
}

/// Thumbnail size for a grid cell [cellWidth] logical pixels wide, rounded
/// up to a few fixed steps so scrolling reuses cached pictures.
int thumbSizeFor(double cellWidth, double pixelRatio) {
  // A little under the cell's real pixels: thumbnails are soft photos, and
  // smaller ones decode faster and keep more of them in memory.
  const steps = [128, 176, 224, 288, 384, 512];
  final want = cellWidth * pixelRatio * 0.85;
  for (final s in steps) {
    if (s >= want) return s;
  }
  return steps.last;
}

class _Badge extends StatelessWidget {
  const _Badge({required this.icon, required this.text});
  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.fromLTRB(3, 2, 7, 2),
      decoration: BoxDecoration(
        color: Colors.black.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: Colors.white),
          Text(
            text,
            style: const TextStyle(
              color: Colors.white,
              fontSize: 11,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

/// A muted, looping video that fills its box (like CSS `object-fit: cover`).
class LoopingVideo extends StatefulWidget {
  const LoopingVideo({
    super.key,
    required this.asset,
    this.muted = true,
    this.fit = BoxFit.cover,
    this.loop = true,
    this.onEnded,
    this.showControls = false,
    this.onMuteTap,
    this.onControlsTouch,
  });

  final AssetEntity asset;
  final bool muted;
  final BoxFit fit;
  final bool loop;
  final VoidCallback? onEnded;

  /// Shows a small seek bar with play/pause and sound over the video
  /// (used by collage tiles).
  final bool showControls;
  final VoidCallback? onMuteTap;

  /// Called when a finger lands on the controls, so the page can tell
  /// that tap apart from a tap on the picture.
  final VoidCallback? onControlsTouch;

  @override
  State<LoopingVideo> createState() => _LoopingVideoState();
}

class _LoopingVideoState extends State<LoopingVideo> {
  VideoPlayerController? _controller;
  bool _ended = false;
  bool _visible = true;

  /// Plays only while this video can be seen: not on a hidden tab
  /// (TickerMode off) and not under another page, sheet or the viewer.
  /// A video that keeps decoding off screen keeps the GPU and the
  /// decoder busy and drains the battery.
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final visible =
        TickerMode.valuesOf(context).enabled &&
        (ModalRoute.of(context)?.isCurrent ?? true);
    if (visible == _visible) return;
    _visible = visible;
    final c = _controller;
    if (c == null || _ended) return;
    visible ? c.play() : c.pause();
  }

  @override
  void initState() {
    super.initState();
    _open();
  }

  Future<void> _open() async {
    final File? file = await widget.asset.file;
    if (file == null || !mounted) return;
    final controller = VideoPlayerController.file(
      file,
      videoPlayerOptions: VideoPlayerOptions(mixWithOthers: true),
    );
    try {
      await controller.initialize();
    } catch (_) {
      await controller.dispose();
      return;
    }
    if (!mounted) {
      await controller.dispose();
      return;
    }
    await controller.setLooping(widget.loop);
    await controller.setVolume(widget.muted ? 0 : 1);
    controller.addListener(_tick);
    if (_visible) await controller.play();
    setState(() => _controller = controller);
  }

  void _tick() {
    final c = _controller;
    if (c == null || widget.loop || _ended) return;
    final v = c.value;
    if (v.isInitialized &&
        v.duration > Duration.zero &&
        v.position >= v.duration) {
      _ended = true;
      widget.onEnded?.call();
    }
  }

  @override
  void didUpdateWidget(LoopingVideo old) {
    super.didUpdateWidget(old);
    if (old.muted != widget.muted) {
      _controller?.setVolume(widget.muted ? 0 : 1);
    }
  }

  @override
  void dispose() {
    _controller?.removeListener(_tick);
    _controller?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final c = _controller;
    final thumb = Image(
      image: thumbProvider(widget.asset, size: 720),
      fit: widget.fit,
      gaplessPlayback: true,
      width: double.infinity,
      height: double.infinity,
    );
    if (c == null || !c.value.isInitialized) return thumb;
    return Stack(
      fit: StackFit.expand,
      children: [
        thumb,
        FittedBox(
          fit: widget.fit,
          clipBehavior: Clip.hardEdge,
          child: SizedBox(
            width: c.value.size.width,
            height: c.value.size.height,
            child: VideoPlayer(c),
          ),
        ),
        Positioned(
          left: 6,
          right: 6,
          bottom: 6,
          child: IgnorePointer(
            ignoring: !widget.showControls,
            child: AnimatedSlide(
              duration: const Duration(milliseconds: 220),
              curve: Curves.easeOutCubic,
              offset: widget.showControls ? Offset.zero : const Offset(0, 0.4),
              child: AnimatedOpacity(
                duration: const Duration(milliseconds: 200),
                opacity: widget.showControls ? 1 : 0,
                child: Listener(
                  onPointerDown: (_) => widget.onControlsTouch?.call(),
                  child: _TileControls(
                    controller: c,
                    muted: widget.muted,
                    onMuteTap: widget.onMuteTap,
                  ),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

/// Play/pause, seek bar and sound, sized for a collage tile.
class _TileControls extends StatelessWidget {
  const _TileControls({
    required this.controller,
    required this.muted,
    this.onMuteTap,
  });

  final VideoPlayerController controller;
  final bool muted;
  final VoidCallback? onMuteTap;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) {
        final roomy = box.maxWidth >= 220;
        return Glass(
          radius: 18,
          strong: true,
          padding: const EdgeInsets.symmetric(horizontal: 2),
          child: Row(
            children: [
              ValueListenableBuilder<VideoPlayerValue>(
                valueListenable: controller,
                builder: (context, v, _) => _MiniButton(
                  icon: v.isPlaying
                      ? Icons.pause_rounded
                      : Icons.play_arrow_rounded,
                  onTap: () =>
                      v.isPlaying ? controller.pause() : controller.play(),
                ),
              ),
              Expanded(
                child: SleekSeekBar(
                  controller: controller,
                  compact: true,
                  showTimes: roomy,
                ),
              ),
              if (onMuteTap != null)
                _MiniButton(
                  icon: muted
                      ? Icons.volume_off_rounded
                      : Icons.volume_up_rounded,
                  onTap: onMuteTap!,
                ),
            ],
          ),
        );
      },
    );
  }
}

class _MiniButton extends StatelessWidget {
  const _MiniButton({required this.icon, required this.onTap});

  final IconData icon;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => GestureDetector(
    behavior: HitTestBehavior.opaque,
    onTap: onTap,
    child: SizedBox(
      width: 34,
      height: 34,
      child: Icon(icon, size: 20, color: context.onGlass),
    ),
  );
}

/// Shows a photo, or a looping video, by asset id. Used for folder
/// backgrounds and collage tiles.
class AssetFill extends StatefulWidget {
  const AssetFill({
    super.key,
    required this.assetId,
    this.animateVideo = true,
    this.muted = true,
    this.size = 1400,
    this.showControls = false,
    this.onMuteTap,
    this.onControlsTouch,
  });

  final String assetId;
  final bool animateVideo;
  final bool muted;
  final int size;
  final bool showControls;
  final VoidCallback? onMuteTap;
  final VoidCallback? onControlsTouch;

  @override
  State<AssetFill> createState() => _AssetFillState();
}

class _AssetFillState extends State<AssetFill> {
  // Looked up once, not on every rebuild of the parent.
  late Future<AssetEntity?> _asset = MediaRepository.instance.byId(
    widget.assetId,
  );

  @override
  void didUpdateWidget(AssetFill old) {
    super.didUpdateWidget(old);
    if (old.assetId != widget.assetId) {
      _asset = MediaRepository.instance.byId(widget.assetId);
    }
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<AssetEntity?>(
      future: _asset,
      builder: (context, snap) {
        final asset = snap.data;
        if (asset == null) {
          return snap.connectionState == ConnectionState.done
              ? const ColoredBox(
                  color: Colors.black26,
                  child: Center(
                    child: Icon(
                      Icons.image_not_supported_outlined,
                      color: Colors.white54,
                    ),
                  ),
                )
              : const Shimmer(radius: 0);
        }
        if (asset.type == AssetType.video && widget.animateVideo) {
          return LoopingVideo(
            asset: asset,
            muted: widget.muted,
            showControls: widget.showControls,
            onMuteTap: widget.onMuteTap,
            onControlsTouch: widget.onControlsTouch,
          );
        }
        return SoftImage(
          image: thumbProvider(asset, size: widget.size),
          radius: 0,
          filterQuality: FilterQuality.medium,
        );
      },
    );
  }
}

/// A folder's custom background (photo or looping video) with a soft scrim
/// so text stays readable in light and dark mode.
class FolderBackground extends StatelessWidget {
  const FolderBackground({super.key, required this.assetId});
  final String? assetId;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    final id = assetId;
    return RepaintBoundary(
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (id == null)
            const ColoredBox(color: Colors.transparent)
          else
            AnimatedSwitcher(
              duration: const Duration(milliseconds: 500),
              child: AssetFill(key: ValueKey(id), assetId: id),
            ),
          DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                stops: const [0, 0.35, 1],
                colors: dark
                    ? [
                        Colors.black.withValues(alpha: 0.15),
                        Colors.black.withValues(alpha: 0.45),
                        Colors.black.withValues(alpha: 0.82),
                      ]
                    : [
                        Colors.white.withValues(alpha: 0.05),
                        Colors.white.withValues(alpha: 0.35),
                        Colors.white.withValues(alpha: 0.78),
                      ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Re-themes everything below it with an accent colour taken from the
/// folder's background (Material You style).
class FolderAccent extends StatefulWidget {
  const FolderAccent({super.key, required this.assetId, required this.child});
  final String? assetId;
  final Widget child;

  @override
  State<FolderAccent> createState() => _FolderAccentState();
}

class _FolderAccentState extends State<FolderAccent> {
  static final Map<String, ColorScheme> _cache = {};
  ColorScheme? _scheme;
  String? _key;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _resolve();
  }

  @override
  void didUpdateWidget(FolderAccent old) {
    super.didUpdateWidget(old);
    if (old.assetId != widget.assetId) _resolve();
  }

  Future<void> _resolve() async {
    final id = widget.assetId;
    final brightness = Theme.of(context).brightness;
    final key = '$id/${brightness.name}';
    if (key == _key) return;
    _key = key;
    if (id == null) {
      setState(() => _scheme = null);
      return;
    }
    final cached = _cache[key];
    if (cached != null) {
      setState(() => _scheme = cached);
      return;
    }
    final asset = await MediaRepository.instance.byId(id);
    if (asset == null || !mounted) return;
    try {
      final scheme = await ColorScheme.fromImageProvider(
        provider: squareThumb(asset, size: 160),
        brightness: brightness,
      );
      _cache[key] = scheme;
      if (mounted && _key == key) setState(() => _scheme = scheme);
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    final scheme = _scheme;
    // A colour the user picked in Settings wins over the folder's own.
    if (scheme == null || AppScope.of(context).accentColor != null) {
      return widget.child;
    }
    final base = Theme.of(context);
    return AnimatedTheme(
      data: base.brightness == Brightness.dark
          ? AppTheme.dark(scheme)
          : AppTheme.light(scheme),
      child: widget.child,
    );
  }
}

import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';

/// One clock shared by every [Shimmer] on screen, so a whole grid of
/// placeholders breathes together and costs one ticker instead of one per
/// tile. It stops as soon as the last placeholder leaves the screen.
class _PulseClock {
  static final ValueNotifier<double> value = ValueNotifier(0);
  static Ticker? _ticker;
  static int _users = 0;

  static void add() {
    if (_users++ == 0) {
      _ticker = Ticker((elapsed) {
        // 0 → 1 → 0 over 1.6 s, eased so it feels like slow breathing.
        final t = (elapsed.inMilliseconds % 1600) / 1600;
        final wave = t < 0.5 ? t * 2 : (1 - t) * 2;
        value.value = Curves.easeInOut.transform(wave);
      })..start();
    }
  }

  static void remove() {
    if (--_users == 0) {
      _ticker?.dispose();
      _ticker = null;
    }
  }
}

/// The calm tint a thumbnail shows before its picture arrives.
Color placeholderColor(BuildContext context, {double lift = 0}) {
  final dark = context.isDark;
  final accent = context.accent;
  final base = dark ? const Color(0xFF1C1B24) : const Color(0xFFE9E8F0);
  return Color.lerp(
    Color.alphaBlend(accent.withValues(alpha: dark ? 0.07 : 0.06), base),
    Color.alphaBlend(accent.withValues(alpha: dark ? 0.16 : 0.13), base),
    lift,
  )!;
}

/// A soft placeholder that gently pulses while a list is still loading.
/// Every placeholder pulses in step with the others.
class Shimmer extends StatefulWidget {
  const Shimmer({super.key, this.radius = 14, this.child});

  final double radius;
  final Widget? child;

  @override
  State<Shimmer> createState() => _ShimmerState();
}

class _ShimmerState extends State<Shimmer> {
  @override
  void initState() {
    super.initState();
    _PulseClock.add();
  }

  @override
  void dispose() {
    _PulseClock.remove();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return RepaintBoundary(
      child: ValueListenableBuilder<double>(
        valueListenable: _PulseClock.value,
        builder: (context, t, child) => DecoratedBox(
          decoration: BoxDecoration(
            color: placeholderColor(context, lift: t),
            borderRadius: widget.radius == 0
                ? null
                : BorderRadius.circular(widget.radius),
          ),
          child: child,
        ),
        child: widget.child ?? const SizedBox.expand(),
      ),
    );
  }
}

/// An image that shows a still, softly tinted tile until it has loaded,
/// then fades in. Pictures already in memory show at once with no fade.
///
/// The fade is drawn by the image itself with a changing alpha, so it
/// needs no extra layer. (An Opacity widget per tile used to cost an
/// offscreen pass for every new tile while scrolling.)
class SoftImage extends StatefulWidget {
  const SoftImage({
    super.key,
    required this.image,
    this.fit = BoxFit.cover,
    this.radius = 14,
    this.filterQuality = FilterQuality.low,
  });

  final ImageProvider image;
  final BoxFit fit;
  final double radius;
  final FilterQuality filterQuality;

  @override
  State<SoftImage> createState() => _SoftImageState();
}

final ValueNotifier<double> _still = ValueNotifier(0);

class _SoftImageState extends State<SoftImage>
    with SingleTickerProviderStateMixin {
  late final AnimationController _fade = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 170),
  );
  bool _shown = false;

  /// True while the tile waits for its picture and breathes with the
  /// shared pulse, so a page of new tiles reads as loading.
  bool _waiting = false;

  @override
  void initState() {
    super.initState();
    // Start breathing only if the picture isn't ready within a frame, so
    // tiles already in memory never flicker.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !_shown) _wait(true);
    });
  }

  void _wait(bool on) {
    if (on == _waiting) return;
    _waiting = on;
    on ? _PulseClock.add() : _PulseClock.remove();
    setState(() {});
  }

  @override
  void didUpdateWidget(SoftImage old) {
    super.didUpdateWidget(old);
    // A new picture in the same tile (recycled while scrolling) starts
    // hidden again; the old one stays until the new one is ready.
    if (old.image != widget.image) _shown = false;
  }

  @override
  void dispose() {
    if (_waiting) _PulseClock.remove();
    _fade.dispose();
    super.dispose();
  }

  void _arrived(bool sync) {
    if (_shown) return;
    _shown = true;
    if (sync || _fade.value >= 1) {
      _fade.value = 1;
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _fade.forward();
      _wait(false);
    });
  }

  @override
  Widget build(BuildContext context) {
    final image = Image(
      image: widget.image,
      fit: widget.fit,
      gaplessPlayback: true,
      filterQuality: widget.filterQuality,
      opacity: _fade,
      width: double.infinity,
      height: double.infinity,
      frameBuilder: (context, child, frame, sync) {
        if (frame != null) _arrived(sync);
        return child;
      },
      errorBuilder: (_, _, _) => Icon(
        Icons.broken_image_outlined,
        color: context.isDark ? Colors.white38 : Colors.black26,
      ),
    );
    // The same tree either way, so the image is never rebuilt from scratch
    // when the breathing stops.
    return ValueListenableBuilder<double>(
      valueListenable: _waiting ? _PulseClock.value : _still,
      builder: (context, t, child) => ColoredBox(
        color: placeholderColor(context, lift: t),
        child: child,
      ),
      child: image,
    );
  }
}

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
class SoftImage extends StatelessWidget {
  const SoftImage({
    super.key,
    required this.image,
    this.fit = BoxFit.cover,
    this.radius = 14,
  });

  final ImageProvider image;
  final BoxFit fit;
  final double radius;

  @override
  Widget build(BuildContext context) {
    return Image(
      image: image,
      fit: fit,
      gaplessPlayback: true,
      filterQuality: FilterQuality.medium,
      width: double.infinity,
      height: double.infinity,
      frameBuilder: (context, child, frame, sync) {
        if (sync) return child;
        // No animation while waiting: a grid flung fast only paints flat
        // tiles, which keeps scrolling smooth.
        if (frame == null) {
          return ColoredBox(color: placeholderColor(context));
        }
        return TweenAnimationBuilder<double>(
          tween: Tween(begin: 0, end: 1),
          duration: const Duration(milliseconds: 180),
          curve: Curves.easeOut,
          builder: (context, t, child) => t >= 1
              ? child!
              : Stack(
                  fit: StackFit.expand,
                  children: [
                    ColoredBox(color: placeholderColor(context)),
                    Opacity(opacity: t, child: child),
                  ],
                ),
          child: child,
        );
      },
      errorBuilder: (_, _, _) => ColoredBox(
        color: placeholderColor(context),
        child: Icon(
          Icons.broken_image_outlined,
          color: context.isDark ? Colors.white38 : Colors.black26,
        ),
      ),
    );
  }
}

import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';

/// A soft placeholder with a light sweeping across it, shown while a
/// thumbnail or a list is still loading.
class Shimmer extends StatefulWidget {
  const Shimmer({super.key, this.radius = 14, this.child});

  final double radius;
  final Widget? child;

  @override
  State<Shimmer> createState() => _ShimmerState();
}

class _ShimmerState extends State<Shimmer> with SingleTickerProviderStateMixin {
  late final AnimationController _c = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1400),
  )..repeat();

  @override
  void dispose() {
    _c.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    final base = dark
        ? Colors.white.withValues(alpha: 0.06)
        : Colors.black.withValues(alpha: 0.05);
    final glow = dark
        ? Colors.white.withValues(alpha: 0.14)
        : Colors.white.withValues(alpha: 0.7);
    return RepaintBoundary(
      child: AnimatedBuilder(
        animation: _c,
        builder: (context, child) {
          final t = _c.value * 2.4 - 1.2;
          return DecoratedBox(
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(widget.radius),
              gradient: LinearGradient(
                begin: Alignment(t - 1, -0.3),
                end: Alignment(t + 1, 0.3),
                colors: [base, glow, base],
                stops: const [0.25, 0.5, 0.75],
              ),
            ),
            child: child,
          );
        },
        child: widget.child ?? const SizedBox.expand(),
      ),
    );
  }
}

/// An image that shows [Shimmer] until it has loaded, then fades in.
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
      width: double.infinity,
      height: double.infinity,
      frameBuilder: (context, child, frame, sync) {
        if (sync) return child;
        return Stack(
          fit: StackFit.expand,
          children: [
            AnimatedOpacity(
              opacity: frame == null ? 1 : 0,
              duration: const Duration(milliseconds: 300),
              child: Shimmer(radius: radius),
            ),
            AnimatedOpacity(
              opacity: frame == null ? 0 : 1,
              duration: const Duration(milliseconds: 320),
              curve: Curves.easeOut,
              child: AnimatedScale(
                scale: frame == null ? 1.04 : 1,
                duration: const Duration(milliseconds: 420),
                curve: Curves.easeOutCubic,
                child: child,
              ),
            ),
          ],
        );
      },
      errorBuilder: (_, _, _) => ColoredBox(
        color: Colors.black26,
        child: Icon(
          Icons.broken_image_outlined,
          color: Colors.white.withValues(alpha: 0.5),
        ),
      ),
    );
  }
}

import 'dart:ui' as ui;

import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../core/backgrounds.dart';
import '../data/app_settings.dart';
import 'media.dart';

/// A frosted-glass panel: blurs what is behind it and adds a soft tint,
/// a thin bright border and a gentle shadow.
class Glass extends StatelessWidget {
  const Glass({
    super.key,
    required this.child,
    this.radius = 24,
    this.blur = 22,
    this.padding = EdgeInsets.zero,
    this.strong = false,
    this.shape = BoxShape.rectangle,
  });

  final Widget child;
  final double radius;
  final double blur;
  final EdgeInsetsGeometry padding;

  /// A slightly more opaque tint, for panels that hold a lot of text.
  final bool strong;
  final BoxShape shape;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    final borderRadius = shape == BoxShape.circle
        ? null
        : BorderRadius.circular(radius);
    // Settings > Glass blur. Off swaps the blur for a plain tint.
    final blurOn =
        context
            .dependOnInheritedWidgetOfExactType<AppScope>()
            ?.notifier
            ?.glassBlur ??
        true;
    final Color tintTop;
    final Color tintBottom;
    if (blurOn) {
      tintTop = dark
          ? Colors.white.withValues(alpha: strong ? 0.16 : 0.12)
          : Colors.white.withValues(alpha: strong ? 0.82 : 0.62);
      tintBottom = dark
          ? Colors.white.withValues(alpha: strong ? 0.08 : 0.04)
          : Colors.white.withValues(alpha: strong ? 0.62 : 0.38);
    } else {
      tintTop = dark ? const Color(0xE62A2A35) : const Color(0xF2FFFFFF);
      tintBottom = dark ? const Color(0xE61C1C24) : const Color(0xE6F1F1F6);
    }
    final decoration = BoxDecoration(
      shape: shape,
      borderRadius: borderRadius,
      gradient: LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [tintTop, tintBottom],
      ),
      border: Border.all(
        color: dark
            ? Colors.white.withValues(alpha: 0.14)
            : Colors.white.withValues(alpha: 0.85),
        width: 1,
      ),
    );
    final panel = DecoratedBox(
      decoration: decoration,
      child: Padding(padding: padding, child: child),
    );
    final content = blurOn
        ? BackdropFilter(
            filter: ui.ImageFilter.blur(sigmaX: blur, sigmaY: blur),
            child: panel,
          )
        : panel;
    return DecoratedBox(
      decoration: BoxDecoration(
        shape: shape,
        borderRadius: borderRadius,
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: dark ? 0.35 : 0.08),
            blurRadius: 24,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: shape == BoxShape.circle
          ? ClipOval(child: content)
          : ClipRRect(borderRadius: borderRadius!, child: content),
    );
  }
}

/// Round glass button with an icon.
class GlassIconButton extends StatelessWidget {
  const GlassIconButton({
    super.key,
    required this.icon,
    required this.onPressed,
    this.tooltip,
    this.size = 44,
    this.active = false,
  });

  final IconData icon;
  final VoidCallback? onPressed;
  final String? tooltip;
  final double size;
  final bool active;

  @override
  Widget build(BuildContext context) {
    final button = Glass(
      shape: BoxShape.circle,
      blur: 18,
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          customBorder: const CircleBorder(),
          onTap: onPressed,
          child: SizedBox.square(
            dimension: size,
            child: Icon(
              icon,
              size: size * 0.5,
              color: active ? context.accent : context.onGlass,
            ),
          ),
        ),
      ),
    );
    return tooltip == null ? button : Tooltip(message: tooltip!, child: button);
  }
}

/// The background behind the main screens. By default a soft, colourful
/// glow (the glass panels need something behind them to look like glass);
/// in Settings it can be a gradient preset, a plain colour, or a photo or
/// video from the gallery.
class AppBackdrop extends StatelessWidget {
  const AppBackdrop({super.key});

  // Kept on its own layer so scrolling the grid on top never repaints it.
  @override
  Widget build(BuildContext context) => RepaintBoundary(child: _build(context));

  Widget _build(BuildContext context) {
    final dark = context.isDark;
    final scheme = Theme.of(context).colorScheme;
    final choice = AppScope.of(context).appBackground;

    if (choice.startsWith('asset:')) {
      return ColoredBox(
        color: dark ? const Color(0xFF06060A) : const Color(0xFFF3F2FA),
        child: FolderBackground(assetId: choice.substring(6)),
      );
    }

    List<Color> base = dark
        ? const [Color(0xFF0B0A14), Color(0xFF06060A)]
        : const [Color(0xFFF6F3FF), Color(0xFFEEF3FB)];
    var glow = 1.0;
    if (choice.startsWith('grad:')) {
      final preset = presetById(choice.substring(5));
      if (preset != null) {
        base = preset.colors(dark);
        glow = 0.45;
      }
    } else if (choice.startsWith('color:')) {
      final argb = int.tryParse(choice.substring(6));
      if (argb != null) {
        final c = Color(argb);
        // Keep text readable: darken in dark mode, lighten in light mode.
        final soft = dark
            ? Color.lerp(c, Colors.black, 0.55)!
            : Color.lerp(c, Colors.white, 0.72)!;
        base = [soft, soft];
        glow = 0;
      }
    }

    return Stack(
      fit: StackFit.expand,
      children: [
        DecoratedBox(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: base,
            ),
          ),
        ),
        if (glow > 0) ...[
          _Blob(
            alignment: const Alignment(-1.1, -0.9),
            color: scheme.primary.withValues(
              alpha: (dark ? 0.35 : 0.30) * glow,
            ),
            size: 360,
          ),
          _Blob(
            alignment: const Alignment(1.2, -0.2),
            color: scheme.tertiary.withValues(
              alpha: (dark ? 0.28 : 0.24) * glow,
            ),
            size: 320,
          ),
          _Blob(
            alignment: const Alignment(-0.4, 1.2),
            color: scheme.secondary.withValues(
              alpha: (dark ? 0.22 : 0.20) * glow,
            ),
            size: 380,
          ),
        ],
      ],
    );
  }
}

/// A small picture of the default glow, for the background chooser.
class AppBackdropPreview extends StatelessWidget {
  const AppBackdropPreview({super.key});

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    final scheme = Theme.of(context).colorScheme;
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: RadialGradient(
          center: const Alignment(-0.8, -0.8),
          radius: 1.4,
          colors: [
            scheme.primary.withValues(alpha: dark ? 0.55 : 0.4),
            dark ? const Color(0xFF0B0A14) : const Color(0xFFF6F3FF),
          ],
        ),
      ),
    );
  }
}

class _Blob extends StatelessWidget {
  const _Blob({
    required this.alignment,
    required this.color,
    required this.size,
  });
  final Alignment alignment;
  final Color color;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: alignment,
      child: IgnorePointer(
        child: Container(
          width: size,
          height: size,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            gradient: RadialGradient(
              colors: [color, color.withValues(alpha: 0)],
            ),
          ),
        ),
      ),
    );
  }
}

/// Simple glass toast at the bottom of the screen.
void showGlassToast(BuildContext context, String message) {
  final messenger = ScaffoldMessenger.maybeOf(context);
  messenger?.hideCurrentSnackBar();
  messenger?.showSnackBar(
    SnackBar(
      behavior: SnackBarBehavior.floating,
      backgroundColor: Colors.transparent,
      elevation: 0,
      margin: const EdgeInsets.fromLTRB(24, 0, 24, 110),
      padding: EdgeInsets.zero,
      content: Glass(
        strong: true,
        radius: 18,
        padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 14),
        child: Text(message, style: TextStyle(color: context.onGlass)),
      ),
    ),
  );
}

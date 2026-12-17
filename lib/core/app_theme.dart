import 'package:material_ui/material_ui.dart';

/// Light and dark themes. Both use the same "glass" idea: translucent panels
/// over a colourful background. Only the tints change.
class AppTheme {
  static const Color seed = Color(0xFF7C5CFF);

  /// The colour scheme for a chosen accent. A picked colour keeps close to
  /// what the user chose instead of being toned down.
  static ColorScheme schemeFor(int? argb, Brightness brightness) => argb == null
      ? ColorScheme.fromSeed(seedColor: seed, brightness: brightness)
      : ColorScheme.fromSeed(
          seedColor: Color(argb),
          brightness: brightness,
          dynamicSchemeVariant: DynamicSchemeVariant.fidelity,
        );

  static ThemeData light([ColorScheme? scheme]) => _build(
    scheme ??
        ColorScheme.fromSeed(seedColor: seed, brightness: Brightness.light),
  );

  static ThemeData dark([ColorScheme? scheme]) => _build(
    scheme ??
        ColorScheme.fromSeed(seedColor: seed, brightness: Brightness.dark),
  );

  static ThemeData _build(ColorScheme scheme) {
    final isDark = scheme.brightness == Brightness.dark;
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: isDark
          ? const Color(0xFF07070C)
          : const Color(0xFFF3F2FA),
      splashFactory: InkSparkle.splashFactory,
      pageTransitionsTheme: const PageTransitionsTheme(
        builders: {
          TargetPlatform.android: PredictiveBackPageTransitionsBuilder(),
        },
      ),
      sliderTheme: const SliderThemeData(trackHeight: 3),
      textTheme: Typography.material2021(platform: TargetPlatform.android)
          .englishLike
          .merge(
            isDark
                ? Typography.material2021().white
                : Typography.material2021().black,
          )
          .apply(
            bodyColor: isDark ? Colors.white : const Color(0xFF15131F),
            displayColor: isDark ? Colors.white : const Color(0xFF15131F),
          ),
    );
  }
}

/// Handy colours for glass surfaces, computed from the current theme.
extension GlassColors on BuildContext {
  bool get isDark => Theme.of(this).brightness == Brightness.dark;
  Color get onGlass => isDark ? Colors.white : const Color(0xFF15131F);
  Color get onGlassMuted => onGlass.withValues(alpha: isDark ? 0.62 : 0.6);
  Color get accent => Theme.of(this).colorScheme.primary;
}

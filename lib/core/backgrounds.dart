import 'package:material_ui/material_ui.dart';

/// A ready-made app background: a gradient for dark mode and one for light.
class BackgroundPreset {
  const BackgroundPreset(this.id, this.name, this.dark, this.light);
  final String id;
  final String name;
  final List<Color> dark;
  final List<Color> light;

  List<Color> colors(bool isDark) => isDark ? dark : light;
}

const backgroundPresets = <BackgroundPreset>[
  BackgroundPreset(
    'aurora',
    'Aurora',
    [Color(0xFF071A24), Color(0xFF10233F), Color(0xFF2A1240)],
    [Color(0xFFDDF6F1), Color(0xFFE3E9FF), Color(0xFFF3E2FF)],
  ),
  BackgroundPreset(
    'sunset',
    'Sunset',
    [Color(0xFF2A0F1E), Color(0xFF3A1622), Color(0xFF14090F)],
    [Color(0xFFFFE6D6), Color(0xFFFFD9E4), Color(0xFFFFF4E8)],
  ),
  BackgroundPreset(
    'ocean',
    'Ocean',
    [Color(0xFF041527), Color(0xFF072B44), Color(0xFF03101C)],
    [Color(0xFFDDEFFF), Color(0xFFD5F2FA), Color(0xFFEFF7FF)],
  ),
  BackgroundPreset(
    'forest',
    'Forest',
    [Color(0xFF07170F), Color(0xFF0E2618), Color(0xFF050D08)],
    [Color(0xFFE4F4E6), Color(0xFFEDF6DE), Color(0xFFF5FAF0)],
  ),
  BackgroundPreset(
    'ember',
    'Ember',
    [Color(0xFF1C0B04), Color(0xFF341306), Color(0xFF0E0603)],
    [Color(0xFFFFEBD9), Color(0xFFFFE0CC), Color(0xFFFFF6EC)],
  ),
  BackgroundPreset(
    'mono',
    'Graphite',
    [Color(0xFF121214), Color(0xFF1B1B1F), Color(0xFF09090A)],
    [Color(0xFFF2F2F4), Color(0xFFE8E8EC), Color(0xFFFAFAFB)],
  ),
];

BackgroundPreset? presetById(String id) {
  for (final p in backgroundPresets) {
    if (p.id == id) return p;
  }
  return null;
}

/// Ready-made accent colours shown in Settings.
const accentPresets = <Color>[
  Color(0xFF7C5CFF), // violet (default look)
  Color(0xFF3D7BFF), // blue
  Color(0xFF00B3C7), // teal
  Color(0xFF18B36B), // green
  Color(0xFFF2B01E), // amber
  Color(0xFFFF7A2F), // orange
  Color(0xFFFF4D6A), // coral red
  Color(0xFFE94BC2), // pink
  Color(0xFF8E8E9A), // graphite
];

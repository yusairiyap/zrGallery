import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/core/app_theme.dart';
import 'package:zr_gallery/core/backgrounds.dart';
import 'package:zr_gallery/data/app_settings.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('accent, background and video swipe are saved and reloaded', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    expect(s.accentColor, isNull);
    expect(s.appBackground, 'default');
    expect(s.videoSwipeCloses, isFalse);

    s.setAccentColor(0xFF18B36B);
    s.setAppBackground('grad:ocean');
    s.setVideoSwipeCloses(true);

    final again = AppSettings();
    await again.load();
    expect(again.accentColor, 0xFF18B36B);
    expect(again.appBackground, 'grad:ocean');
    expect(again.videoSwipeCloses, isTrue);

    again.setAccentColor(null);
    final third = AppSettings();
    await third.load();
    expect(third.accentColor, isNull);
  });

  test('backup carries the new look settings', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    s.setAccentColor(0xFFFF4D6A);
    s.setAppBackground('color:4278190335');
    s.setVideoSwipeCloses(true);
    final backup = s.exportValues();

    SharedPreferences.setMockInitialValues({});
    final fresh = AppSettings();
    await fresh.load();
    await fresh.importValues(backup);
    expect(fresh.accentColor, 0xFFFF4D6A);
    expect(fresh.appBackground, 'color:4278190335');
    expect(fresh.videoSwipeCloses, isTrue);
  });

  test('a picked accent keeps close to the chosen colour', () {
    const picked = Color(0xFF18B36B);
    final scheme = AppTheme.schemeFor(picked.toARGB32(), Brightness.dark);
    final hue = HSVColor.fromColor(scheme.primary).hue;
    expect((hue - HSVColor.fromColor(picked).hue).abs(), lessThan(25));
    expect(
      AppTheme.schemeFor(null, Brightness.light).brightness,
      Brightness.light,
    );
  });

  test('every background preset can be found by its id', () {
    for (final p in backgroundPresets) {
      expect(presetById(p.id), same(p));
      expect(p.dark, isNotEmpty);
      expect(p.light, isNotEmpty);
    }
    expect(presetById('nope'), isNull);
  });
}

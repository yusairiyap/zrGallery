import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/core/layout.dart';
import 'package:zr_gallery/data/app_settings.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('phones keep the chosen number of columns', () {
    for (final n in [1, 2, 3, 4, 5, 6]) {
      expect(gridColumnsFor(n, 360), n);
      expect(gridColumnsFor(n, 412), n);
    }
  });

  test('a narrow window drops columns, down to one', () {
    expect(gridColumnsFor(3, 240), 2);
    expect(gridColumnsFor(3, 150), 1);
    expect(gridColumnsFor(4, 100), 1);
  });

  test('wide screens still add columns', () {
    expect(gridColumnsFor(3, 1000), greaterThan(3));
  });

  test('album cards go to one column in a narrow window', () {
    expect(cardColumns(280), 1);
    expect(cardColumns(360), 2);
    expect(cardColumns(1200), 6);
  });

  test(
    'pinch range is 1 to 8 columns and the video swipe setting saves',
    () async {
      SharedPreferences.setMockInitialValues({});
      final s = AppSettings();
      await s.load();
      s.setColumns(0);
      expect(s.columns, 1);
      s.setColumns(12);
      expect(s.columns, 8);
      expect(s.videoSwipePages, isTrue);
      s.setVideoSwipePages(false);
      final again = AppSettings();
      await again.load();
      expect(again.videoSwipePages, isFalse);
      expect(again.exportValues().containsKey('videoSwipePages'), isTrue);
    },
  );
}

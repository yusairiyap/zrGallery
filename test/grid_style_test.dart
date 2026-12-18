import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/core/layout.dart';
import 'package:zr_gallery/data/app_settings.dart';
import 'package:zr_gallery/data/media_repository.dart';
import 'package:zr_gallery/widgets/media.dart';
import 'package:zr_gallery/widgets/pinch_columns.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('grid style and lock button default off, save, and back up', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    expect(s.flatGrid, isFalse);
    expect(s.showVaultButton, isFalse);
    s.setGridStyle('flat');
    s.setShowVaultButton(true);
    final again = AppSettings();
    await again.load();
    expect(again.flatGrid, isTrue);
    expect(again.showVaultButton, isTrue);
    final backup = again.exportValues();
    expect(backup['gridStyle'], 'flat');
    expect(backup['showVaultButton'], isTrue);
    again.setGridStyle('anything else');
    expect(again.gridStyle, 'glass');
  });

  test('flat album grid is square covers with no gaps', () {
    final d = albumGridDelegate(
      flat: true,
      columns: 3,
      width: 360,
    ) as SliverGridDelegateWithFixedCrossAxisCount;
    expect(d.crossAxisSpacing, 0);
    expect(d.mainAxisExtent, 120);
    expect(d.mainAxisSpacing, 0);
    expect(albumGridPadding(flat: true).left, 0);
    expect(albumGridPadding(flat: false).left, 16);
    expect(albumColumns(360, flat: true), greaterThan(cardColumns(360)));
  });

  test('pinched album columns are kept but fit the window', () {
    expect(albumColumns(360, flat: true, preferred: 2), 2);
    expect(albumColumns(360, flat: true, preferred: 9), 5);
    expect(albumColumns(200, flat: true, preferred: 4), 1);
    expect(albumColumns(360, flat: false), cardColumns(360));
  });

  test('thumbnail size follows the cell size in fixed steps', () {
    expect(thumbSizeFor(40, 3), 128);
    expect(thumbSizeFor(100, 2.6), 224);
    expect(thumbSizeFor(400, 3), 512);
  });

  test('pinching one way steps the columns by one and stays in range', () {
    expect(PinchColumns.step(3, 1.0, 1, 8).$1, 3);
    expect(PinchColumns.step(3, 1.4, 1, 8).$1, 2);
    expect(PinchColumns.step(3, 1 / 1.4, 1, 8).$1, 4);
    expect(PinchColumns.step(2, 20, 1, 8).$1, 1);
    expect(PinchColumns.step(7, 0.01, 1, 8).$1, 8);
  });

  test('on this day looks at the same date in earlier years', () {
    final where = AlbumSource.onThisDayWhere(DateTime(2026, 12, 18));
    final start = DateTime(2025, 12, 18).millisecondsSinceEpoch;
    expect(where, contains('$start'));
    expect(
      where,
      isNot(contains('${DateTime(2026, 12, 18).millisecondsSinceEpoch}')),
    );
    // 29 February only exists in leap years.
    final leap = AlbumSource.onThisDayWhere(DateTime(2028, 2, 29));
    expect(leap, contains('${DateTime(2024, 2, 29).millisecondsSinceEpoch}'));
    expect(
      leap,
      isNot(contains('${DateTime(2027, 3, 1).millisecondsSinceEpoch}')),
    );
  });
}

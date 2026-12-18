import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/core/layout.dart';
import 'package:zr_gallery/data/app_settings.dart';
import 'package:zr_gallery/widgets/media.dart';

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

  test('flat album grid has no side gaps and room for the name', () {
    final d = albumGridDelegate(
      flat: true,
      columns: 3,
      width: 360,
    ) as SliverGridDelegateWithFixedCrossAxisCount;
    expect(d.crossAxisSpacing, 0);
    expect(d.mainAxisExtent, 120 + flatAlbumLabelHeight);
    expect(albumGridPadding(flat: true).left, 0);
    expect(albumGridPadding(flat: false).left, 16);
    expect(albumColumns(360, flat: true), greaterThan(cardColumns(360)));
  });

  test('thumbnail size follows the cell size in fixed steps', () {
    expect(thumbSizeFor(40, 3), 128);
    expect(thumbSizeFor(100, 2.6), 320);
    expect(thumbSizeFor(400, 3), 640);
  });
}

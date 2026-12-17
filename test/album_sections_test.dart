import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/data/app_settings.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('pinned albums go first and keep their drag order', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    String id(String x) => x;

    s.setPinned('c', true);
    expect(s.sortByOrder(['a', 'b', 'c'], id, mine: false), ['c', 'a', 'b']);
    s.setPinned('b', true);
    expect(s.sortByOrder(['a', 'b', 'c'], id, mine: false), ['b', 'c', 'a']);
    s.setPinned('c', false);
    expect(s.sortByOrder(['a', 'b', 'c'], id, mine: false), ['b', 'a', 'c']);
  });

  test('My albums keeps its own order apart from Folders', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    String id(String x) => x;

    s.setInMyAlbums('cam', true);
    expect(s.isInMyAlbums('cam'), isTrue);
    s.moveInSection(['x', 'cam'], 'cam', 'x', mine: true);
    expect(s.sortByOrder(['x', 'cam'], id, mine: true), ['cam', 'x']);
    // The Folders order is untouched.
    expect(s.sortByOrder(['p', 'q'], id, mine: false), ['p', 'q']);
    s.setInMyAlbums('cam', false);
    expect(s.isInMyAlbums('cam'), isFalse);
  });

  test('glass blur setting is saved', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    expect(s.glassBlur, isTrue);
    s.setGlassBlur(false);
    final again = AppSettings();
    await again.load();
    expect(again.glassBlur, isFalse);
  });

  test(
    'the collage folder joins My albums once, then stays where moved',
    () async {
      SharedPreferences.setMockInitialValues({});
      final s = AppSettings();
      await s.load();

      s.setOwnFolder(collage: true, id: 'bucket1');
      expect(s.collageFolderId, 'bucket1');
      expect(s.isInMyAlbums('bucket1'), isTrue);

      // Moved back to Folders by hand: saving again doesn't undo that.
      s.setInMyAlbums('bucket1', false);
      s.setOwnFolder(collage: true, id: 'bucket1');
      expect(s.isInMyAlbums('bucket1'), isFalse);

      s.setOwnFolder(collage: false, id: 'bucket2');
      expect(s.snapFolderId, 'bucket2');
      expect(s.isInMyAlbums('bucket2'), isTrue);
    },
  );
}

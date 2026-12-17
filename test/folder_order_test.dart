import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/data/app_settings.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('dragged folder order is kept and new folders go last', () async {
    SharedPreferences.setMockInitialValues({});
    final s = AppSettings();
    await s.load();
    String id(String x) => x;

    expect(s.sortFolders(['a', 'b', 'c'], id), ['a', 'b', 'c']);
    s.moveFolder(['a', 'b', 'c'], 'c', 'a');
    expect(s.sortFolders(['a', 'b', 'c'], id), ['c', 'a', 'b']);
    // A folder that appears later lands after the ordered ones.
    expect(s.sortFolders(['d', 'a', 'b', 'c'], id), ['c', 'a', 'b', 'd']);
    // Hidden folders keep their place in the saved order.
    s.moveFolder(['c', 'b'], 'b', 'c');
    expect(s.sortFolders(['a', 'b', 'c'], id), ['b', 'c', 'a']);
  });
}

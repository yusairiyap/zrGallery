import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:zr_gallery/models/collage.dart';
import 'package:zr_gallery/models/collage_layouts.dart';
import 'package:zr_gallery/models/custom_album.dart';

void main() {
  test('balanced layout keeps every item in order', () {
    final root = CollageNode.balanced(['a', 'b', 'c', 'd', 'e'], Axis.vertical);
    expect(root.ids, ['a', 'b', 'c', 'd', 'e']);
    expect(root.axis, Axis.vertical);
    expect(root.ratio, closeTo(3 / 5, 0.001));
  });

  test('remove gives the space to the sibling', () {
    final root = CollageNode.balanced(['a', 'b', 'c'], Axis.horizontal);
    final b = root.leaves[1];
    final after = CollageNode.remove(root, b)!;
    expect(after.ids, ['a', 'c']);
  });

  test('add splits the shallowest tile', () {
    var root = CollageNode.add(null, 'a', Axis.vertical);
    root = CollageNode.add(root, 'b', Axis.vertical);
    root = CollageNode.add(root, 'c', Axis.vertical);
    expect(root.ids.toSet(), {'a', 'b', 'c'});
  });

  test('json round trip', () {
    final root = CollageNode.balanced(['x', 'y', 'z'], Axis.horizontal)
      ..ratio = 0.3;
    final copy = CollageNode.fromJson(root.toJson());
    expect(copy.ids, root.ids);
    expect(copy.ratio, 0.3);
  });

  test('layout presets keep every item exactly once', () {
    for (var n = 1; n <= 9; n++) {
      final ids = [for (var i = 0; i < n; i++) 'a$i'];
      final layouts = CollageLayouts.forItems(ids);
      expect(layouts, isNotEmpty);
      for (final layout in layouts) {
        expect(layout.ids.toSet(), ids.toSet());
        expect(layout.ids.length, n);
      }
      if (n >= 3) expect(layouts.length, greaterThanOrEqualTo(5));
    }
  });

  test('moveItem reorders like a drag', () {
    final list = ['a', 'b', 'c', 'd'];
    moveItem(list, 0, 2);
    expect(list, ['b', 'c', 'a', 'd']);
    moveItem(list, 3, 0);
    expect(list, ['d', 'b', 'c', 'a']);
  });

  test('custom album keeps its order through json', () {
    final album = CustomAlbum(
      id: 'a1',
      name: 'Trip',
      assetIds: ['x', 'y', 'z'],
    );
    final back = CustomAlbum.fromJson(album.toJson());
    expect(back.name, 'Trip');
    expect(back.assetIds, ['x', 'y', 'z']);
    expect(back.sourceId, 'custom:a1');
  });
}

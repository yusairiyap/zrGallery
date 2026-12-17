import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:zr_gallery/models/collage.dart';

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
}

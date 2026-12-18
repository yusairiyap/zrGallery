import 'dart:convert';

import 'package:flutter/widgets.dart';

import 'collage.dart';

/// Ready-made collage layouts for a given number of items, like the layout
/// picker in phone gallery apps. Each layout is built as a [CollageNode] tree,
/// so after picking one the dividers can still be dragged.
class CollageLayouts {
  CollageLayouts._();

  /// Every distinct layout for [ids] (at least one, at most about a dozen).
  static List<CollageNode> forItems(List<String> ids) {
    assert(ids.isNotEmpty);
    final n = ids.length;
    if (n == 1) return [CollageNode.leaf(ids.first)];
    final candidates = <CollageNode Function()>[
      // Straight lines.
      () => _chain(Axis.horizontal, ids.map(CollageNode.leaf).toList()),
      () => _chain(Axis.vertical, ids.map(CollageNode.leaf).toList()),
      // One big item with the rest beside / under it.
      () => _hero(ids, Axis.horizontal, first: true),
      () => _hero(ids, Axis.vertical, first: true),
      () => _hero(ids, Axis.horizontal, first: false),
      () => _hero(ids, Axis.vertical, first: false),
      // Grids made of rows or of columns.
      if (n >= 4) () => _grid(ids, 2, Axis.vertical),
      if (n >= 4) () => _grid(ids, 2, Axis.horizontal),
      if (n >= 5) () => _grid(ids, 3, Axis.vertical),
      if (n >= 5) () => _grid(ids, 3, Axis.horizontal),
      // Mosaics: a hero with the rest as a two-column grid.
      if (n >= 5) () => _heroGrid(ids, Axis.horizontal),
      if (n >= 5) () => _heroGrid(ids, Axis.vertical),
      // Alternating splits.
      () => CollageNode.balanced(ids, Axis.vertical),
      () => CollageNode.balanced(ids, Axis.horizontal),
    ];
    final seen = <String>{};
    final layouts = <CollageNode>[];
    for (final build in candidates) {
      final node = build();
      if (seen.add(jsonEncode(node.toJson()))) layouts.add(node);
    }
    return layouts;
  }

  static Axis _other(Axis a) =>
      a == Axis.horizontal ? Axis.vertical : Axis.horizontal;

  /// Equal shares along [axis].
  static CollageNode _chain(Axis axis, List<CollageNode> nodes) {
    if (nodes.length == 1) return nodes.first;
    return CollageNode.split(
      axis,
      nodes.first,
      _chain(axis, nodes.sublist(1)),
      ratio: 1 / nodes.length,
    );
  }

  /// One large tile (60%) next to the others stacked the other way.
  static CollageNode _hero(List<String> ids, Axis axis, {required bool first}) {
    final big = CollageNode.leaf(ids.first);
    final rest = _chain(
      _other(axis),
      ids.sublist(1).map(CollageNode.leaf).toList(),
    );
    return first
        ? CollageNode.split(axis, big, rest, ratio: 0.6)
        : CollageNode.split(axis, rest, big, ratio: 0.4);
  }

  /// Lines of [per] items. With [lines] vertical the lines are rows.
  static CollageNode _grid(List<String> ids, int per, Axis lines) {
    final groups = <CollageNode>[];
    for (var i = 0; i < ids.length; i += per) {
      final end = (i + per).clamp(0, ids.length);
      groups.add(
        _chain(
          _other(lines),
          ids.sublist(i, end).map(CollageNode.leaf).toList(),
        ),
      );
    }
    return _chain(lines, groups);
  }

  static CollageNode _heroGrid(List<String> ids, Axis axis) =>
      CollageNode.split(
        axis,
        CollageNode.leaf(ids.first),
        _grid(ids.sublist(1), 2, _other(axis)),
        ratio: 0.5,
      );
}

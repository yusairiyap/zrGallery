import 'dart:math';

import 'package:flutter/widgets.dart';

/// A live collage is a binary tree of splits, like nested Grid rows/columns.
///
/// * A **leaf** holds one photo or video ([assetId]).
/// * A **split** divides its space between [first] and [second] along [axis].
///   [ratio] is how much space [first] gets (0..1). Dragging a divider just
///   changes this number, which is why the sizing is "live".
class CollageNode {
  CollageNode.leaf(String this.assetId)
    : axis = null,
      first = null,
      second = null,
      ratio = 1;

  CollageNode.split(
    Axis this.axis,
    CollageNode this.first,
    CollageNode this.second, {
    this.ratio = 0.5,
  }) : assetId = null;

  String? assetId;
  Axis? axis;
  CollageNode? first;
  CollageNode? second;
  double ratio;

  bool get isLeaf => assetId != null;

  /// All asset ids from left/top to right/bottom.
  List<String> get ids => isLeaf ? [assetId!] : [...first!.ids, ...second!.ids];

  List<CollageNode> get leaves =>
      isLeaf ? [this] : [...first!.leaves, ...second!.leaves];

  /// Builds a balanced layout for [ids], alternating split direction.
  static CollageNode balanced(List<String> ids, Axis axis) {
    assert(ids.isNotEmpty);
    if (ids.length == 1) return CollageNode.leaf(ids.first);
    final mid = (ids.length / 2).ceil();
    final other = axis == Axis.horizontal ? Axis.vertical : Axis.horizontal;
    return CollageNode.split(
      axis,
      balanced(ids.sublist(0, mid), other),
      balanced(ids.sublist(mid), other),
      ratio: mid / ids.length,
    );
  }

  /// Returns the tree with [leaf] removed (its sibling takes the space),
  /// or null when the tree becomes empty.
  static CollageNode? remove(CollageNode root, CollageNode leaf) {
    if (identical(root, leaf)) return null;
    if (root.isLeaf) return root;
    if (identical(root.first, leaf)) return root.second;
    if (identical(root.second, leaf)) return root.first;
    root.first = remove(root.first!, leaf);
    root.second = remove(root.second!, leaf);
    return root;
  }

  /// Adds [id] by splitting the shallowest leaf, so new items get a fair
  /// share of space instead of a sliver.
  static CollageNode add(CollageNode? root, String id, Axis rootAxis) {
    if (root == null) return CollageNode.leaf(id);
    final queue = <(CollageNode node, CollageNode? parent, int depth)>[
      (root, null, 0),
    ];
    while (queue.isNotEmpty) {
      final (node, parent, depth) = queue.removeAt(0);
      if (node.isLeaf) {
        final axis = depth.isEven
            ? rootAxis
            : (rootAxis == Axis.horizontal ? Axis.vertical : Axis.horizontal);
        final replacement = CollageNode.split(axis, node, CollageNode.leaf(id));
        if (parent == null) return replacement;
        if (identical(parent.first, node)) {
          parent.first = replacement;
        } else {
          parent.second = replacement;
        }
        return root;
      }
      queue.add((node.first!, node, depth + 1));
      queue.add((node.second!, node, depth + 1));
    }
    return root;
  }

  Map<String, dynamic> toJson() => isLeaf
      ? {'id': assetId}
      : {
          'axis': axis == Axis.horizontal ? 'h' : 'v',
          'ratio': ratio,
          'a': first!.toJson(),
          'b': second!.toJson(),
        };

  static CollageNode fromJson(Map<String, dynamic> json) {
    if (json.containsKey('id')) return CollageNode.leaf(json['id'] as String);
    return CollageNode.split(
      json['axis'] == 'h' ? Axis.horizontal : Axis.vertical,
      fromJson(Map<String, dynamic>.from(json['a'] as Map)),
      fromJson(Map<String, dynamic>.from(json['b'] as Map)),
      ratio: (json['ratio'] as num).toDouble(),
    );
  }

  CollageNode clone() => fromJson(toJson());

  /// Puts [ids] into the existing tiles in order, keeping the layout shape.
  void fillWith(List<String> ids) {
    final tiles = leaves;
    for (var i = 0; i < tiles.length && i < ids.length; i++) {
      tiles[i].assetId = ids[i];
    }
  }
}

/// Look-and-feel options of a collage.
class CollageStyle {
  const CollageStyle({
    this.gap = 6,
    this.radius = 14,
    this.aspect = 0,
    this.background = 0,
  });

  /// Space between tiles in logical pixels.
  final double gap;

  /// Corner radius of each tile.
  final double radius;

  /// Width / height of the canvas. 0 means "fill the screen".
  final double aspect;

  /// 0 = glass (follows theme), 1 = black, 2 = white, 3 = accent.
  final int background;

  CollageStyle copyWith({
    double? gap,
    double? radius,
    double? aspect,
    int? background,
  }) => CollageStyle(
    gap: gap ?? this.gap,
    radius: radius ?? this.radius,
    aspect: aspect ?? this.aspect,
    background: background ?? this.background,
  );

  Map<String, dynamic> toJson() => {
    'gap': gap,
    'radius': radius,
    'aspect': aspect,
    'bg': background,
  };

  static CollageStyle fromJson(Map<String, dynamic> j) => CollageStyle(
    gap: (j['gap'] as num?)?.toDouble() ?? 6,
    radius: (j['radius'] as num?)?.toDouble() ?? 14,
    aspect: (j['aspect'] as num?)?.toDouble() ?? 0,
    background: (j['bg'] as num?)?.toInt() ?? 0,
  );
}

/// A saved collage ("preset") that can be reopened later.
class CollagePreset {
  CollagePreset({
    required this.id,
    required this.name,
    required this.root,
    required this.style,
    required this.createdAt,
    this.folderId,
  });

  factory CollagePreset.create(
    String name,
    CollageNode root,
    CollageStyle style,
  ) => CollagePreset(
    id: '${DateTime.now().microsecondsSinceEpoch}${Random().nextInt(999)}',
    name: name,
    root: root.clone(),
    style: style,
    createdAt: DateTime.now(),
  );

  final String id;
  String name;
  CollageNode root;
  CollageStyle style;
  final DateTime createdAt;

  /// The Collages-tab folder this preset sits in, or null for the top level.
  String? folderId;

  Map<String, dynamic> toJson() => {
    'id': id,
    'name': name,
    'root': root.toJson(),
    'style': style.toJson(),
    'createdAt': createdAt.millisecondsSinceEpoch,
    if (folderId != null) 'folder': folderId,
  };

  static CollagePreset fromJson(Map<String, dynamic> j) => CollagePreset(
    id: j['id'] as String,
    name: j['name'] as String,
    root: CollageNode.fromJson(Map<String, dynamic>.from(j['root'] as Map)),
    style: CollageStyle.fromJson(Map<String, dynamic>.from(j['style'] as Map)),
    createdAt: DateTime.fromMillisecondsSinceEpoch(j['createdAt'] as int),
    folderId: j['folder'] as String?,
  );
}

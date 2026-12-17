import 'dart:math';

String newId() =>
    '${DateTime.now().microsecondsSinceEpoch}${Random().nextInt(9999)}';

/// An album made inside zrGallery. It only lists photo and video ids in the
/// order the user chose, so creating one or adding to it never moves files.
class CustomAlbum {
  CustomAlbum({
    required this.id,
    required this.name,
    List<String>? assetIds,
    DateTime? createdAt,
  }) : assetIds = assetIds ?? [],
       createdAt = createdAt ?? DateTime.now();

  factory CustomAlbum.create(String name) =>
      CustomAlbum(id: newId(), name: name);

  final String id;
  String name;
  final List<String> assetIds;
  final DateTime createdAt;

  /// Id used for backgrounds and "hide from list", next to real folder ids.
  String get sourceId => 'custom:$id';

  Map<String, dynamic> toJson() => {
    'id': id,
    'name': name,
    'items': assetIds,
    'createdAt': createdAt.millisecondsSinceEpoch,
  };

  static CustomAlbum fromJson(Map<String, dynamic> j) => CustomAlbum(
    id: j['id'] as String,
    name: j['name'] as String,
    assetIds: List<String>.from(j['items'] as List? ?? const []),
    createdAt: DateTime.fromMillisecondsSinceEpoch(
      (j['createdAt'] as num?)?.toInt() ?? 0,
    ),
  );
}

/// A folder on the Collages tab that groups saved collages.
class CollageFolder {
  CollageFolder({required this.id, required this.name});

  factory CollageFolder.create(String name) =>
      CollageFolder(id: newId(), name: name);

  final String id;
  String name;

  Map<String, dynamic> toJson() => {'id': id, 'name': name};

  static CollageFolder fromJson(Map<String, dynamic> j) =>
      CollageFolder(id: j['id'] as String, name: j['name'] as String);
}

/// Moves [item] in [list] from [from] to the slot [to] (indexes in the list
/// before the move), like dragging a card to a new spot.
void moveItem<T>(List<T> list, int from, int to) {
  if (from == to || from < 0 || from >= list.length) return;
  final item = list.removeAt(from);
  list.insert(to.clamp(0, list.length), item);
}

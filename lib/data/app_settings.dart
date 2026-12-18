import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../core/platform.dart';
import '../models/collage.dart';
import '../models/custom_album.dart';

/// Everything the user can customise, saved on the phone.
///
/// Think of it as a small view-model: it extends [ChangeNotifier] (similar to
/// INotifyPropertyChanged in .NET), and widgets that read it rebuild when
/// [notifyListeners] is called.
class AppSettings extends ChangeNotifier {
  late final SharedPreferences _prefs;

  ThemeMode themeMode = ThemeMode.system;
  bool masonry = false;

  /// 'glass' (rounded tiles with gaps) or 'flat' (edge to edge squares
  /// with no gaps or borders).
  String gridStyle = 'glass';
  bool get flatGrid => gridStyle == 'flat';

  /// Shows the vault's lock button next to the title on the Albums page.
  /// Off by default; the vault is always in Settings > Privacy.
  bool showVaultButton = false;
  int columns = 3;

  /// Columns for album cards on the Albums and Smart tabs. 0 picks a
  /// number from the screen width; pinching the list sets it.
  int albumColumns = 0;

  /// Item order inside albums: 'newest', 'oldest', 'edited' or 'name'.
  String itemSort = 'newest';

  /// Album order on the Albums tab: 'custom' (as dragged), 'name',
  /// 'count' or 'newest' (newest item first).
  String albumSort = 'custom';

  /// Order of saved collages: 'newest', 'oldest' or 'name'.
  String collageSort = 'newest';

  /// Overall size of the interface: 'small', 'medium' or 'large'.
  String uiSize = 'medium';
  double get uiScale => switch (uiSize) {
    'small' => 0.88,
    'large' => 1.12,
    _ => 1.0,
  };
  double slideSeconds = 4;
  bool kenBurns = true;
  bool highRefresh = true;
  String? musicId;
  String? musicTitle;

  /// Album id -> asset id used as that folder's background.
  Map<String, String> backgrounds = {};
  Set<String> favorites = {};
  Set<String> hiddenAlbums = {};
  Set<String> hiddenAssets = {};
  List<CollagePreset> collages = [];

  /// Albums made in zrGallery, in the order shown.
  List<CustomAlbum> customAlbums = [];

  /// Folders on the Collages tab.
  List<CollageFolder> collageFolders = [];

  /// Albums (folders or custom) the user chose not to show in the list.
  /// Unlike the vault, no fingerprint is needed to show them again.
  Set<String> listHiddenAlbums = {};

  /// Device folder ids in the order the user dragged them into. Folders not
  /// listed keep the phone's own order after these.
  List<String> folderOrder = [];

  /// Order of the "My albums" section: custom albums and device folders the
  /// user moved there, by album id.
  List<String> myOrder = [];

  /// Device folder ids shown under "My albums" instead of "Folders".
  List<String> myFolders = [];

  /// Album ids pinned to the top of their section.
  List<String> pinnedAlbums = [];

  /// Frosted-glass blur behind panels. Off draws plain tinted panels,
  /// which is lighter for the GPU.
  bool glassBlur = true;

  /// The phone folders zrGallery saves into (Pictures/zrGallery/Collages
  /// and Pictures/zrGallery/Snaps), once they exist.
  String? collageFolderId;
  String? snapFolderId;

  /// Width of the album list next to an open album on wide screens.
  double albumPaneWidth = 420;

  /// The app's accent colour as ARGB, or null for the built-in violet.
  int? accentColor;

  /// What sits behind the main screens: `default`, `grad:NAME`,
  /// `color:ARGB` or `asset:ID` for a photo or video.
  String appBackground = 'default';

  /// When on, swiping up or down on a video closes it, like a photo,
  /// instead of changing brightness and volume.
  bool videoSwipeCloses = false;

  /// When on, swiping left or right on a video goes to the next or previous
  /// file, like photos. Off keeps the old swipe-to-seek.
  bool videoSwipePages = true;

  Future<void> load() async {
    _prefs = await SharedPreferences.getInstance();
    _read();
  }

  void _read() {
    themeMode = ThemeMode.values[_prefs.getInt('themeMode') ?? 0];
    masonry = _prefs.getBool('masonry') ?? false;
    gridStyle = _prefs.getString('gridStyle') == 'flat' ? 'flat' : 'glass';
    showVaultButton = _prefs.getBool('showVaultButton') ?? false;
    columns = _prefs.getInt('columns') ?? 3;
    albumColumns = (_prefs.getInt('albumColumns') ?? 0).clamp(0, 10);
    itemSort = _pick(_prefs.getString('itemSort'), itemSorts, 'newest');
    albumSort = _pick(_prefs.getString('albumSort'), albumSorts, 'custom');
    collageSort = _pick(
      _prefs.getString('collageSort'),
      collageSorts,
      'newest',
    );
    uiSize = _pick(_prefs.getString('uiSize'), uiSizes, 'medium');
    slideSeconds = _prefs.getDouble('slideSeconds') ?? 4;
    kenBurns = _prefs.getBool('kenBurns') ?? true;
    highRefresh = _prefs.getBool('highRefresh') ?? true;
    ScreenControl.highRefresh(highRefresh);
    musicId = _prefs.getString('musicId');
    musicTitle = _prefs.getString('musicTitle');
    backgrounds = Map<String, String>.from(
      jsonDecode(_prefs.getString('backgrounds') ?? '{}') as Map,
    );
    favorites = (_prefs.getStringList('favorites') ?? []).toSet();
    hiddenAlbums = (_prefs.getStringList('hiddenAlbums') ?? []).toSet();
    hiddenAssets = (_prefs.getStringList('hiddenAssets') ?? []).toSet();
    final raw = jsonDecode(_prefs.getString('collages') ?? '[]') as List;
    collages = [];
    for (final item in raw) {
      try {
        collages.add(
          CollagePreset.fromJson(Map<String, dynamic>.from(item as Map)),
        );
      } catch (_) {
        // Skip a damaged preset instead of failing the whole app.
      }
    }
    customAlbums = _list('customAlbums', (j) => CustomAlbum.fromJson(j));
    collageFolders = _list('collageFolders', (j) => CollageFolder.fromJson(j));
    listHiddenAlbums = (_prefs.getStringList('listHiddenAlbums') ?? []).toSet();
    folderOrder = _prefs.getStringList('folderOrder') ?? [];
    myOrder = _prefs.getStringList('myOrder') ?? [];
    myFolders = _prefs.getStringList('myFolders') ?? [];
    pinnedAlbums = _prefs.getStringList('pinnedAlbums') ?? [];
    glassBlur = _prefs.getBool('glassBlur') ?? true;
    collageFolderId = _prefs.getString('collageFolderId');
    snapFolderId = _prefs.getString('snapFolderId');
    albumPaneWidth = _prefs.getDouble('albumPaneWidth') ?? 420;
    accentColor = _prefs.getInt('accentColor');
    appBackground = _prefs.getString('appBackground') ?? 'default';
    videoSwipeCloses = _prefs.getBool('videoSwipeCloses') ?? false;
    videoSwipePages = _prefs.getBool('videoSwipePages') ?? true;
  }

  List<T> _list<T>(String key, T Function(Map<String, dynamic>) parse) {
    final out = <T>[];
    try {
      for (final item in jsonDecode(_prefs.getString(key) ?? '[]') as List) {
        try {
          out.add(parse(Map<String, dynamic>.from(item as Map)));
        } catch (_) {
          // Skip one damaged entry.
        }
      }
    } catch (_) {
      // Damaged list: start empty.
    }
    return out;
  }

  void _changed() => notifyListeners();

  void setThemeMode(ThemeMode mode) {
    themeMode = mode;
    _prefs.setInt('themeMode', mode.index);
    _changed();
  }

  void setMasonry(bool value) {
    masonry = value;
    _prefs.setBool('masonry', value);
    _changed();
  }

  void setGridStyle(String value) {
    gridStyle = value == 'flat' ? 'flat' : 'glass';
    _prefs.setString('gridStyle', gridStyle);
    _changed();
  }

  void setShowVaultButton(bool value) {
    showVaultButton = value;
    _prefs.setBool('showVaultButton', value);
    _changed();
  }

  static const itemSorts = ['newest', 'oldest', 'edited', 'name'];
  static const albumSorts = ['custom', 'name', 'count', 'newest'];
  static const collageSorts = ['newest', 'oldest', 'name'];
  static const uiSizes = ['small', 'medium', 'large'];

  static String _pick(String? value, List<String> allowed, String fallback) =>
      allowed.contains(value) ? value! : fallback;

  void setAlbumColumns(int value) {
    albumColumns = value.clamp(0, 10);
    _prefs.setInt('albumColumns', albumColumns);
    _changed();
  }

  void setItemSort(String value) {
    itemSort = _pick(value, itemSorts, 'newest');
    _prefs.setString('itemSort', itemSort);
    _changed();
  }

  void setAlbumSort(String value) {
    albumSort = _pick(value, albumSorts, 'custom');
    _prefs.setString('albumSort', albumSort);
    _changed();
  }

  void setCollageSort(String value) {
    collageSort = _pick(value, collageSorts, 'newest');
    _prefs.setString('collageSort', collageSort);
    _changed();
  }

  void setUiSize(String value) {
    uiSize = _pick(value, uiSizes, 'medium');
    _prefs.setString('uiSize', uiSize);
    _changed();
  }

  void setColumns(int value) {
    columns = value.clamp(1, 8);
    _prefs.setInt('columns', columns);
    _changed();
  }

  void setSlideSeconds(double value) {
    slideSeconds = value;
    _prefs.setDouble('slideSeconds', value);
    _changed();
  }

  void setHighRefresh(bool value) {
    highRefresh = value;
    _prefs.setBool('highRefresh', value);
    ScreenControl.highRefresh(value);
    _changed();
  }

  void setKenBurns(bool value) {
    kenBurns = value;
    _prefs.setBool('kenBurns', value);
    _changed();
  }

  void setMusic(String? id, String? title) {
    musicId = id;
    musicTitle = title;
    if (id == null) {
      _prefs.remove('musicId');
      _prefs.remove('musicTitle');
    } else {
      _prefs.setString('musicId', id);
      _prefs.setString('musicTitle', title ?? 'Music');
    }
    _changed();
  }

  String? backgroundFor(String albumId) => backgrounds[albumId];

  void setBackground(String albumId, String? assetId) {
    if (assetId == null) {
      backgrounds.remove(albumId);
    } else {
      backgrounds[albumId] = assetId;
    }
    _prefs.setString('backgrounds', jsonEncode(backgrounds));
    _changed();
  }

  bool isFavorite(String assetId) => favorites.contains(assetId);

  void toggleFavorite(String assetId) =>
      setFavorites([assetId], !isFavorite(assetId));

  void setFavorites(Iterable<String> ids, bool favorite) {
    if (favorite) {
      favorites.addAll(ids);
    } else {
      favorites.removeAll(ids);
    }
    _prefs.setStringList('favorites', favorites.toList());
    _changed();
  }

  void setAssetsHidden(Iterable<String> ids, bool hidden) {
    if (hidden) {
      hiddenAssets.addAll(ids);
    } else {
      hiddenAssets.removeAll(ids);
    }
    _prefs.setStringList('hiddenAssets', hiddenAssets.toList());
    _changed();
  }

  void setAlbumHidden(String albumId, bool hidden) {
    if (hidden) {
      hiddenAlbums.add(albumId);
    } else {
      hiddenAlbums.remove(albumId);
    }
    _prefs.setStringList('hiddenAlbums', hiddenAlbums.toList());
    _changed();
  }

  void saveCollage(CollagePreset preset) {
    final index = collages.indexWhere((c) => c.id == preset.id);
    if (index >= 0) {
      collages[index] = preset;
    } else {
      collages.insert(0, preset);
    }
    _saveCollages();
  }

  void deleteCollage(String id) {
    collages.removeWhere((c) => c.id == id);
    _saveCollages();
  }

  void _saveCollages() {
    _prefs.setString(
      'collages',
      jsonEncode(collages.map((c) => c.toJson()).toList()),
    );
    _changed();
  }

  void moveCollageToFolder(String presetId, String? folderId) {
    for (final c in collages) {
      if (c.id == presetId) c.folderId = folderId;
    }
    _saveCollages();
  }

  void renameCollage(String presetId, String name) {
    for (final c in collages) {
      if (c.id == presetId) c.name = name;
    }
    _saveCollages();
  }

  // Collage folders.

  CollageFolder createCollageFolder(String name) {
    final folder = CollageFolder.create(name);
    collageFolders.add(folder);
    _saveCollageFolders();
    return folder;
  }

  void renameCollageFolder(String id, String name) {
    for (final f in collageFolders) {
      if (f.id == id) f.name = name;
    }
    _saveCollageFolders();
  }

  /// Deletes the folder; its collages move back to the top level.
  void deleteCollageFolder(String id) {
    collageFolders.removeWhere((f) => f.id == id);
    for (final c in collages) {
      if (c.folderId == id) c.folderId = null;
    }
    _saveCollageFolders();
    _saveCollages();
  }

  void _saveCollageFolders() {
    _prefs.setString(
      'collageFolders',
      jsonEncode(collageFolders.map((f) => f.toJson()).toList()),
    );
    _changed();
  }

  // Custom albums.

  CustomAlbum? customAlbum(String id) {
    for (final a in customAlbums) {
      if (a.id == id) return a;
    }
    return null;
  }

  CustomAlbum createAlbum(String name, [Iterable<String> ids = const []]) {
    final album = CustomAlbum.create(name)..assetIds.addAll(ids);
    customAlbums.add(album);
    _saveAlbums();
    return album;
  }

  void renameAlbum(String id, String name) {
    customAlbum(id)?.name = name;
    _saveAlbums();
  }

  void deleteAlbum(String id) {
    customAlbums.removeWhere((a) => a.id == id);
    backgrounds.remove('custom:$id');
    listHiddenAlbums.remove('custom:$id');
    _prefs.setString('backgrounds', jsonEncode(backgrounds));
    _prefs.setStringList('listHiddenAlbums', listHiddenAlbums.toList());
    _saveAlbums();
  }

  /// Adds items to the end of an album, skipping ones already in it.
  /// Returns how many were added.
  int addToAlbum(String id, Iterable<String> ids) {
    final album = customAlbum(id);
    if (album == null) return 0;
    var added = 0;
    for (final assetId in ids) {
      if (!album.assetIds.contains(assetId)) {
        album.assetIds.add(assetId);
        added++;
      }
    }
    _saveAlbums();
    return added;
  }

  void removeFromAlbum(String id, Iterable<String> ids) {
    final remove = ids.toSet();
    customAlbum(id)?.assetIds.removeWhere(remove.contains);
    _saveAlbums();
  }

  /// Moves one item inside an album to the place of [toAssetId].
  void moveInAlbum(String id, String assetId, String toAssetId) {
    final album = customAlbum(id);
    if (album == null) return;
    final from = album.assetIds.indexOf(assetId);
    final to = album.assetIds.indexOf(toAssetId);
    if (from < 0 || to < 0) return;
    moveItem(album.assetIds, from, to);
    _saveAlbums();
  }

  /// [items] in the saved [order] (folderOrder or myOrder); items not in
  /// it keep their own order after the ordered ones. Pinned items come first.
  List<T> sortByOrder<T>(
    List<T> items,
    String Function(T) id, {
    required bool mine,
  }) {
    final order = mine ? myOrder : folderOrder;
    final rank = {for (var i = 0; i < order.length; i++) order[i]: i};
    final indexed = [for (var i = 0; i < items.length; i++) (i, items[i])];
    int score((int, T) e) {
      final r = rank[id(e.$2)] ?? order.length + e.$1;
      return isPinned(id(e.$2)) ? r - 1000000 : r;
    }

    indexed.sort((a, b) => score(a).compareTo(score(b)));
    return [for (final e in indexed) e.$2];
  }

  /// Old name kept for the folders section.
  List<T> sortFolders<T>(List<T> folders, String Function(T) id) =>
      sortByOrder(folders, id, mine: false);

  /// Moves album [fromId] to where [toId] is. [shownIds] is the section's
  /// order on screen right now.
  void moveInSection(
    List<String> shownIds,
    String fromId,
    String toId, {
    required bool mine,
  }) {
    final order = [...shownIds];
    final from = order.indexOf(fromId);
    final to = order.indexOf(toId);
    if (from < 0 || to < 0 || from == to) return;
    moveItem(order, from, to);
    final old = mine ? myOrder : folderOrder;
    // Keep the place of albums that are hidden right now.
    final merged = [
      ...order,
      for (final id in old)
        if (!order.contains(id)) id,
    ];
    if (mine) {
      myOrder = merged;
      _prefs.setStringList('myOrder', merged);
    } else {
      folderOrder = merged;
      _prefs.setStringList('folderOrder', merged);
    }
    _changed();
  }

  void moveFolder(List<String> shownIds, String fromId, String toId) =>
      moveInSection(shownIds, fromId, toId, mine: false);

  bool isPinned(String albumId) => pinnedAlbums.contains(albumId);

  void setPinned(String albumId, bool pinned) {
    pinnedAlbums.remove(albumId);
    if (pinned) pinnedAlbums.add(albumId);
    _prefs.setStringList('pinnedAlbums', pinnedAlbums);
    _changed();
  }

  bool isInMyAlbums(String folderId) => myFolders.contains(folderId);

  /// Shows a device folder under "My albums" (or back under "Folders").
  void setInMyAlbums(String folderId, bool mine) {
    myFolders.remove(folderId);
    if (mine) myFolders.add(folderId);
    _prefs.setStringList('myFolders', myFolders);
    _changed();
  }

  /// Remembers the folder zrGallery saved collages ([collage]) or video
  /// snaps into. The first time a folder is found it is also shown under
  /// My albums; after that the user's own choice is kept.
  void setOwnFolder({required bool collage, required String id}) {
    final old = collage ? collageFolderId : snapFolderId;
    if (old == id) return;
    if (collage) {
      collageFolderId = id;
      _prefs.setString('collageFolderId', id);
    } else {
      snapFolderId = id;
      _prefs.setString('snapFolderId', id);
    }
    if (!myFolders.contains(id)) {
      myFolders.add(id);
      _prefs.setStringList('myFolders', myFolders);
    }
    _changed();
  }

  void setAccentColor(int? argb) {
    accentColor = argb;
    if (argb == null) {
      _prefs.remove('accentColor');
    } else {
      _prefs.setInt('accentColor', argb);
    }
    _changed();
  }

  void setAppBackground(String value) {
    appBackground = value;
    _prefs.setString('appBackground', value);
    _changed();
  }

  void setVideoSwipeCloses(bool value) {
    videoSwipeCloses = value;
    _prefs.setBool('videoSwipeCloses', value);
    _changed();
  }

  void setVideoSwipePages(bool value) {
    videoSwipePages = value;
    _prefs.setBool('videoSwipePages', value);
    _changed();
  }

  void setGlassBlur(bool value) {
    glassBlur = value;
    _prefs.setBool('glassBlur', value);
    _changed();
  }

  /// Moves custom album [fromId] to where [toId] is.
  void moveAlbumById(String fromId, String toId) {
    final from = customAlbums.indexWhere((a) => a.id == fromId);
    final to = customAlbums.indexWhere((a) => a.id == toId);
    if (from < 0 || to < 0 || from == to) return;
    moveAlbum(from, to);
  }

  void moveAlbum(int from, int to) {
    moveItem(customAlbums, from, to);
    _saveAlbums();
  }

  void _saveAlbums() {
    _prefs.setString(
      'customAlbums',
      jsonEncode(customAlbums.map((a) => a.toJson()).toList()),
    );
    _changed();
  }

  // Hide from list (no lock).

  bool isListHidden(String albumId) => listHiddenAlbums.contains(albumId);

  void setListHidden(String albumId, bool hidden) {
    if (hidden) {
      listHiddenAlbums.add(albumId);
    } else {
      listHiddenAlbums.remove(albumId);
    }
    _prefs.setStringList('listHiddenAlbums', listHiddenAlbums.toList());
    _changed();
  }

  void setAlbumPaneWidth(double value) {
    albumPaneWidth = value;
    _prefs.setDouble('albumPaneWidth', value);
    _changed();
  }

  // Backup and restore.

  static const _backupKeys = <String>[
    'themeMode',
    'masonry',
    'gridStyle',
    'showVaultButton',
    'columns',
    'albumColumns',
    'itemSort',
    'albumSort',
    'collageSort',
    'uiSize',
    'slideSeconds',
    'kenBurns',
    'highRefresh',
    'musicId',
    'musicTitle',
    'backgrounds',
    'favorites',
    'hiddenAlbums',
    'hiddenAssets',
    'collages',
    'customAlbums',
    'collageFolders',
    'listHiddenAlbums',
    'folderOrder',
    'myOrder',
    'myFolders',
    'pinnedAlbums',
    'glassBlur',
    'collageFolderId',
    'snapFolderId',
    'albumPaneWidth',
    'accentColor',
    'appBackground',
    'videoSwipeCloses',
    'videoSwipePages',
  ];

  /// Every saved setting as one JSON-ready map.
  Map<String, Object?> exportValues() => {
    for (final key in _backupKeys)
      if (_prefs.containsKey(key)) key: _prefs.get(key),
  };

  /// Replaces the saved settings with [values] from a backup, then reloads.
  Future<void> importValues(Map<String, Object?> values) async {
    for (final key in _backupKeys) {
      final value = values[key];
      if (value == null) {
        await _prefs.remove(key);
      } else if (value is bool) {
        await _prefs.setBool(key, value);
      } else if (value is int) {
        // Old backups may store whole numbers for double settings.
        if (key == 'slideSeconds' || key == 'albumPaneWidth') {
          await _prefs.setDouble(key, value.toDouble());
        } else {
          await _prefs.setInt(key, value);
        }
      } else if (value is double) {
        await _prefs.setDouble(key, value);
      } else if (value is String) {
        await _prefs.setString(key, value);
      } else if (value is List) {
        await _prefs.setStringList(key, value.map((e) => '$e').toList());
      }
    }
    _read();
    _changed();
  }
}

/// Makes [AppSettings] available to every widget below it.
///
/// `AppScope.of(context)` reads it AND rebuilds the widget when it changes.
/// `AppScope.read(context)` only reads it (use inside button callbacks).
class AppScope extends InheritedNotifier<AppSettings> {
  const AppScope({
    super.key,
    required AppSettings settings,
    required super.child,
  }) : super(notifier: settings);

  static AppSettings of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<AppScope>()!.notifier!;

  static AppSettings read(BuildContext context) =>
      context.getInheritedWidgetOfExactType<AppScope>()!.notifier!;
}

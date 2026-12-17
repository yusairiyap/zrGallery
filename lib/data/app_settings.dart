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
  int columns = 3;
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

  /// Width of the album list next to an open album on wide screens.
  double albumPaneWidth = 420;

  Future<void> load() async {
    _prefs = await SharedPreferences.getInstance();
    _read();
  }

  void _read() {
    themeMode = ThemeMode.values[_prefs.getInt('themeMode') ?? 0];
    masonry = _prefs.getBool('masonry') ?? false;
    columns = _prefs.getInt('columns') ?? 3;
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
    albumPaneWidth = _prefs.getDouble('albumPaneWidth') ?? 420;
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

  void setColumns(int value) {
    columns = value.clamp(2, 6);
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
    'columns',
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
    'albumPaneWidth',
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

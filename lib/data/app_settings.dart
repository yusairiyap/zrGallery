import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../models/collage.dart';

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
  String? musicId;
  String? musicTitle;

  /// Album id -> asset id used as that folder's background.
  Map<String, String> backgrounds = {};
  Set<String> favorites = {};
  Set<String> hiddenAlbums = {};
  Set<String> hiddenAssets = {};
  List<CollagePreset> collages = [];

  Future<void> load() async {
    _prefs = await SharedPreferences.getInstance();
    themeMode = ThemeMode.values[_prefs.getInt('themeMode') ?? 0];
    masonry = _prefs.getBool('masonry') ?? false;
    columns = _prefs.getInt('columns') ?? 3;
    slideSeconds = _prefs.getDouble('slideSeconds') ?? 4;
    kenBurns = _prefs.getBool('kenBurns') ?? true;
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

import 'dart:async';
import 'dart:math';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../models/custom_album.dart';
import 'app_settings.dart';

/// Thin wrapper around `photo_manager`, the plugin that reads Android's
/// MediaStore (the phone's photo and video index).
class MediaRepository extends ChangeNotifier {
  MediaRepository._();
  static final MediaRepository instance = MediaRepository._();

  /// Newest first everywhere.
  ///
  /// The date filter is switched off on purpose: by default it only lets
  /// through files made before the moment the filter was created (app
  /// start), which hid every photo or video added while the app was open.
  final FilterOptionGroup filter = FilterOptionGroup(
    orders: const [OrderOption(type: OrderOptionType.createDate, asc: false)],
    createTimeCond: DateTimeCond.def().copyWith(ignore: true),
  );

  /// Bumped whenever the phone's library changes, so screens can reload.
  int revision = 0;
  Timer? _debounce;
  final Map<String, Future<AssetEntity?>> _entityCache = {};
  final Map<String, AssetType> _types = {};

  Future<PermissionState> requestAccess() =>
      PhotoManager.requestPermissionExtend(
        requestOption: const PermissionRequestOption(
          androidPermission: AndroidPermission(
            type: RequestType.common,
            mediaLocation: false,
          ),
        ),
      );

  Future<bool> requestAudioAccess() async {
    final state = await PhotoManager.requestPermissionExtend(
      requestOption: const PermissionRequestOption(
        androidPermission: AndroidPermission(
          type: RequestType.audio,
          mediaLocation: false,
        ),
      ),
    );
    return state.hasAccess;
  }

  void startWatching() {
    _readSignature().then((v) => _signature ??= v, onError: (_) {});
    PhotoManager.addChangeCallback(_onChange);
    PhotoManager.startChangeNotify();
  }

  // The phone sends a change notice for many small things (a thumbnail
  // being cached, a file touched), so check first and reload only when
  // something visible really changed.
  void _onChange(MethodCall call) => refresh(onlyIfChanged: true);

  /// What the library looks like now: total items, the newest one, and
  /// each folder's count. Cheap to read compared with reloading screens.
  String? _signature;

  Future<String> _readSignature() async {
    final all = await allOf(RequestType.common);
    final total = all == null ? 0 : await all.assetCountAsync;
    final newest = all == null || total == 0
        ? const <AssetEntity>[]
        : await all.getAssetListRange(start: 0, end: 1);
    final parts = <String>['$total', newest.isEmpty ? '' : newest.first.id];
    for (final folder in await folders()) {
      parts.add('${folder.id}=${await folder.assetCountAsync}');
    }
    return parts.join('|');
  }

  /// Reloads every screen that shows the library, a moment from now so a
  /// burst of changes (a copy of 50 files) reloads only once.
  ///
  /// With [onlyIfChanged] it first compares the library with how it was
  /// last time and skips the reload when nothing moved.
  void refresh({
    Duration delay = const Duration(milliseconds: 800),
    bool onlyIfChanged = false,
  }) {
    _debounce?.cancel();
    _debounce = Timer(delay, () async {
      if (onlyIfChanged) {
        try {
          final now = await _readSignature();
          final same = now == _signature;
          _signature = now;
          if (same) return;
        } catch (_) {
          // If the check fails, reload to be safe.
        }
      } else {
        unawaited(
          _readSignature().then((v) => _signature = v, onError: (_) {}),
        );
      }
      _entityCache.clear();
      _types.clear();
      revision++;
      notifyListeners();
    });
  }

  /// Every folder that holds photos or videos.
  Future<List<AssetPathEntity>> folders() => PhotoManager.getAssetPathList(
    type: RequestType.common,
    hasAll: false,
    filterOption: filter,
  );

  Future<AssetPathEntity?> allOf(RequestType type) async {
    final list = await PhotoManager.getAssetPathList(
      type: type,
      onlyAll: true,
      filterOption: filter,
    );
    return list.isEmpty ? null : list.first;
  }

  Future<AssetEntity?> byId(String id) => _entityCache.putIfAbsent(
    id,
    () => AssetEntity.fromId(id).then((a) {
      if (a != null) _types[id] = a.type;
      return a;
    }),
  );

  /// The type of an item that was already loaded, or null if it wasn't.
  AssetType? typeOf(String id) => _types[id];

  Future<List<AssetEntity>> audio() async {
    final path = await allOf(RequestType.audio);
    if (path == null) return [];
    final count = await path.assetCountAsync;
    return path.getAssetListRange(start: 0, end: min(count, 500));
  }
}

/// Anything that can be shown as an album: a real folder or a smart album.
class AlbumSource {
  AlbumSource({
    required this.id,
    required this.name,
    required this.icon,
    required Stream<List<AssetEntity>> Function() load,
    Future<(int, AssetEntity?)> Function()? preview,
    this.isSmart = false,
    this.customId,
  }) : _load = load, // ignore: prefer_initializing_formals
       _preview = preview; // ignore: prefer_initializing_formals

  final String id;
  final String name;
  final IconData icon;
  final bool isSmart;

  /// Set for albums made in zrGallery (see [CustomAlbum]).
  final String? customId;
  bool get isCustom => customId != null;
  final Stream<List<AssetEntity>> Function() _load;
  final Future<(int, AssetEntity?)> Function()? _preview;

  /// Item count and newest item, for album cards.
  Future<(int, AssetEntity?)> preview() async {
    final custom = _preview;
    if (custom != null) return custom();
    var last = const <AssetEntity>[];
    await for (final items in _load()) {
      last = items;
    }
    return (last.length, last.isEmpty ? null : last.first);
  }

  static Future<(int, AssetEntity?)> _pathPreview(AssetPathEntity? path) async {
    if (path == null) return (0, null);
    final count = await path.assetCountAsync;
    if (count == 0) return (0, null);
    final first = await path.getAssetListRange(start: 0, end: 1);
    return (count, first.isEmpty ? null : first.first);
  }

  /// Emits the growing list of items while they load in pages, so the grid
  /// appears quickly even in folders with thousands of photos.
  Stream<List<AssetEntity>> load(
    AppSettings settings, {
    bool includeHidden = false,
  }) {
    return _load().map(
      (items) => includeHidden
          ? items
          : items.where((a) => !settings.hiddenAssets.contains(a.id)).toList(),
    );
  }

  static Stream<List<AssetEntity>> _streamPath(AssetPathEntity path) async* {
    final total = await path.assetCountAsync;
    final all = <AssetEntity>[];
    if (total == 0) {
      yield all;
      return;
    }
    const page = 400;
    for (var start = 0; start < total; start += page) {
      all.addAll(
        await path.getAssetListRange(
          start: start,
          end: min(start + page, total),
        ),
      );
      yield List.unmodifiable(all);
    }
  }

  factory AlbumSource.folder(AssetPathEntity path) => AlbumSource(
    id: path.id,
    name: path.name.isEmpty ? 'Folder' : path.name,
    icon: Icons.folder_rounded,
    load: () => _streamPath(path),
    preview: () => _pathPreview(path),
  );

  static AlbumSource recent() => AlbumSource(
    id: 'smart:recent',
    name: 'Recent',
    icon: Icons.schedule_rounded,
    isSmart: true,
    preview: () async =>
        _pathPreview(await MediaRepository.instance.allOf(RequestType.common)),
    load: () async* {
      final path = await MediaRepository.instance.allOf(RequestType.common);
      if (path == null) {
        yield const [];
      } else {
        yield* _streamPath(path);
      }
    },
  );

  static AlbumSource videos() => AlbumSource(
    id: 'smart:videos',
    name: 'Videos',
    icon: Icons.movie_rounded,
    isSmart: true,
    preview: () async =>
        _pathPreview(await MediaRepository.instance.allOf(RequestType.video)),
    load: () async* {
      final path = await MediaRepository.instance.allOf(RequestType.video);
      if (path == null) {
        yield const [];
      } else {
        yield* _streamPath(path);
      }
    },
  );

  static AlbumSource screenshots() => AlbumSource(
    id: 'smart:screenshots',
    name: 'Screenshots',
    icon: Icons.screenshot_rounded,
    isSmart: true,
    load: () async* {
      final folders = await MediaRepository.instance.folders();
      final shots = folders
          .where((f) => f.name.toLowerCase().contains('screenshot'))
          .toList();
      final all = <AssetEntity>[];
      for (final folder in shots) {
        var latest = const <AssetEntity>[];
        await for (final items in _streamPath(folder)) {
          latest = items;
          yield _newestFirst([...all, ...items]);
        }
        all.addAll(latest);
      }
      if (shots.isEmpty) yield const [];
    },
  );

  /// One of the folders zrGallery saves into, found by its id.
  static AlbumSource ownFolder({
    required String id,
    required String name,
    required IconData icon,
    required String? folderId,
  }) {
    Future<AssetPathEntity?> find() async {
      if (folderId == null) return null;
      final folders = await MediaRepository.instance.folders();
      for (final f in folders) {
        if (f.id == folderId) return f;
      }
      return null;
    }

    return AlbumSource(
      id: id,
      name: name,
      icon: icon,
      isSmart: true,
      preview: () async => _pathPreview(await find()),
      load: () async* {
        final path = await find();
        if (path == null) {
          yield const [];
        } else {
          yield* _streamPath(path);
        }
      },
    );
  }

  static AlbumSource collages(AppSettings settings) => ownFolder(
    id: 'smart:collages',
    name: 'Collages',
    icon: Icons.dashboard_rounded,
    folderId: settings.collageFolderId,
  );

  static AlbumSource snaps(AppSettings settings) => ownFolder(
    id: 'smart:snaps',
    name: 'Video snaps',
    icon: Icons.photo_camera_rounded,
    folderId: settings.snapFolderId,
  );

  /// An album made in zrGallery: its items in the order the user set.
  static AlbumSource custom(CustomAlbum album) => AlbumSource(
    id: album.sourceId,
    name: album.name,
    icon: Icons.photo_album_rounded,
    customId: album.id,
    preview: () async {
      AssetEntity? first;
      for (final id in album.assetIds) {
        first = await MediaRepository.instance.byId(id);
        if (first != null) break;
      }
      return (album.assetIds.length, first);
    },
    load: () async* {
      final found = await Future.wait(
        List.of(album.assetIds).map(MediaRepository.instance.byId),
      );
      yield found.whereType<AssetEntity>().toList();
    },
  );

  static List<AssetEntity> _newestFirst(List<AssetEntity> items) =>
      items..sort((a, b) => b.createDateTime.compareTo(a.createDateTime));

  static AlbumSource favorites(AppSettings settings) => AlbumSource(
    id: 'smart:favorites',
    name: 'Favorites',
    icon: Icons.favorite_rounded,
    isSmart: true,
    load: () async* {
      final found = await Future.wait(
        settings.favorites.map(MediaRepository.instance.byId),
      );
      yield _newestFirst(found.whereType<AssetEntity>().toList());
    },
  );

  /// Items the user hid; only shown inside the vault.
  static AlbumSource hiddenItems(AppSettings settings) => AlbumSource(
    id: 'smart:hidden',
    name: 'Hidden items',
    icon: Icons.lock_rounded,
    isSmart: true,
    load: () async* {
      final found = await Future.wait(
        settings.hiddenAssets.map(MediaRepository.instance.byId),
      );
      yield _newestFirst(found.whereType<AssetEntity>().toList());
    },
  );
}

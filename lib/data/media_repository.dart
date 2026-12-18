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

  /// The item order chosen in Settings ('newest', 'oldest', 'edited' or
  /// 'name'). Every folder query uses it.
  String sort = 'newest';

  /// Changes the item order and reloads every screen.
  void setSort(String value) {
    if (value == sort) return;
    sort = value;
    refresh(delay: Duration.zero);
  }

  /// Query options for the current order.
  ///
  /// The date filter is switched off on purpose: by default it only lets
  /// through files made before the moment the filter was created (app
  /// start), which hid every photo or video added while the app was open.
  FilterOptionGroup get filter => filterFor(sort);

  static FilterOptionGroup filterFor(String sort) => FilterOptionGroup(
    imageOption: const FilterOption(needTitle: true),
    videoOption: const FilterOption(needTitle: true),
    orders: [
      switch (sort) {
        'oldest' => const OrderOption(
          type: OrderOptionType.createDate,
          asc: true,
        ),
        'edited' => const OrderOption(type: OrderOptionType.updateDate),
        _ => const OrderOption(type: OrderOptionType.createDate),
      },
    ],
    createTimeCond: DateTimeCond.def().copyWith(ignore: true),
  );

  /// Newest first whatever the chosen order: used for album covers and
  /// for sorting albums by their newest item.
  static final FilterOptionGroup newestFirst = filterFor('newest');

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
    Future<int> Function()? count,
    this.isSmart = false,
    this.customId,
    this.group = '',
  }) : _load = load, // ignore: prefer_initializing_formals
       _preview = preview, // ignore: prefer_initializing_formals
       _count = count; // ignore: prefer_initializing_formals

  final String id;
  final String name;
  final IconData icon;
  final bool isSmart;

  /// Set for albums made in zrGallery (see [CustomAlbum]).
  final String? customId;
  bool get isCustom => customId != null;
  final Stream<List<AssetEntity>> Function() _load;
  final Future<(int, AssetEntity?)> Function()? _preview;
  final Future<int> Function()? _count;

  /// Section on the Smart tab.
  final String group;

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
    if (path.filterOption is FilterOptionGroup) {
      path = path.copyWith(filterOption: MediaRepository.newestFirst);
    }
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
    // Folder queries follow the order picked in Settings. Smart albums built
    // from a custom query already carry their own order.
    final custom = path.filterOption is CustomFilter;
    if (!custom) {
      path = path.copyWith(filterOption: MediaRepository.instance.filter);
    }
    final byName = !custom && MediaRepository.instance.sort == 'name';
    final total = await path.assetCountAsync;
    final all = <AssetEntity>[];
    if (total == 0) {
      yield all;
      return;
    }
    // A small first page so the first rows show at once, then big pages.
    var start = 0;
    var page = 60;
    while (start < total) {
      final end = min(start + page, total);
      all.addAll(await path.getAssetListRange(start: start, end: end));
      start = end;
      page = 600;
      yield List.unmodifiable(byName ? _byName(all) : all);
    }
  }

  static List<AssetEntity> _byName(List<AssetEntity> items) => List.of(items)
    ..sort(
      (a, b) => (a.title ?? '').toLowerCase().compareTo(
        (b.title ?? '').toLowerCase(),
      ),
    );

  /// How many items there are, without loading them. Used to size the
  /// loading placeholder.
  Future<int> count() async {
    final custom = _count;
    if (custom != null) return custom();
    return (await preview()).$1;
  }

  /// Item count and the date of the newest item, for sorting albums.
  Future<(int, DateTime?)> stats() async {
    final (n, first) = await preview();
    return (n, first?.createDateTime);
  }

  factory AlbumSource.folder(AssetPathEntity path) => AlbumSource(
    id: path.id,
    name: path.name.isEmpty ? 'Folder' : path.name,
    icon: Icons.folder_rounded,
    load: () => _streamPath(path),
    preview: () => _pathPreview(path),
    count: () => path.assetCountAsync,
  );

  static AlbumSource _allOf({
    required String id,
    required String name,
    required IconData icon,
    required RequestType type,
    String group = 'library',
  }) => AlbumSource(
    id: id,
    name: name,
    icon: icon,
    isSmart: true,
    group: group,
    preview: () async =>
        _pathPreview(await MediaRepository.instance.allOf(type)),
    count: () async {
      final path = await MediaRepository.instance.allOf(type);
      return path == null ? 0 : path.assetCountAsync;
    },
    load: () async* {
      final path = await MediaRepository.instance.allOf(type);
      if (path == null) {
        yield const [];
      } else {
        yield* _streamPath(path);
      }
    },
  );

  static AlbumSource recent() => _allOf(
    id: 'smart:recent',
    name: 'Recent',
    icon: Icons.schedule_rounded,
    type: RequestType.common,
  );

  static AlbumSource photos() => _allOf(
    id: 'smart:photos',
    name: 'Photos',
    icon: Icons.photo_rounded,
    type: RequestType.image,
  );

  static AlbumSource videos() => _allOf(
    id: 'smart:videos',
    name: 'Videos',
    icon: Icons.movie_rounded,
    type: RequestType.video,
  );

  // MediaStore column values: media_type 1 is a photo, 3 is a video.
  static const _anyMedia = 'media_type IN (1, 3)';

  /// A smart album backed by a MediaStore query, sorted the way Settings
  /// says. [where] must name the media type itself.
  static AlbumSource query({
    required String id,
    required String name,
    required IconData icon,
    required String where,
    String group = 'kinds',
  }) {
    Future<AssetPathEntity?> path() async {
      try {
        final list = await PhotoManager.getAssetPathList(
          type: RequestType.common,
          onlyAll: true,
          filterOption: _custom(where),
        );
        return list.isEmpty ? null : list.first;
      } catch (_) {
        return null;
      }
    }

    return AlbumSource(
      id: id,
      name: name,
      icon: icon,
      isSmart: true,
      group: group,
      preview: () async => _pathPreview(await path()),
      count: () async {
        final p = await path();
        return p == null ? 0 : p.assetCountAsync;
      },
      load: () async* {
        final p = await path();
        if (p == null) {
          yield const [];
          return;
        }
        try {
          yield* _streamPath(p);
        } catch (_) {
          yield const [];
        }
      },
    );
  }

  static CustomFilter _custom(String where) {
    final order = switch (MediaRepository.instance.sort) {
      'oldest' => const [
        OrderByItem.asc('datetaken'),
        OrderByItem.asc('date_added'),
      ],
      'edited' => const [OrderByItem.desc('date_modified')],
      'name' => const [OrderByItem.asc('_display_name')],
      _ => const [
        OrderByItem.desc('datetaken'),
        OrderByItem.desc('date_added'),
      ],
    };
    return CustomFilter.sql(where: where, orderBy: order)..needTitle = true;
  }

  static AlbumSource screenshots() => query(
    id: 'smart:screenshots',
    name: 'Screenshots',
    icon: Icons.screenshot_rounded,
    where: "$_anyMedia AND bucket_display_name LIKE '%screenshot%'",
  );

  static AlbumSource camera() => query(
    id: 'smart:camera',
    name: 'Camera',
    icon: Icons.photo_camera_back_rounded,
    where: "$_anyMedia AND bucket_display_name = 'Camera'",
  );

  static AlbumSource downloads() => query(
    id: 'smart:downloads',
    name: 'Downloads',
    icon: Icons.download_rounded,
    where: "$_anyMedia AND bucket_display_name IN ('Download', 'Downloads')",
  );

  static AlbumSource panoramas() => query(
    id: 'smart:panoramas',
    name: 'Panoramas',
    icon: Icons.panorama_horizontal_rounded,
    where: 'media_type = 1 AND height > 0 AND width >= height * 2',
  );

  static AlbumSource gifs() => query(
    id: 'smart:gifs',
    name: 'GIFs',
    icon: Icons.gif_box_rounded,
    where: "mime_type = 'image/gif'",
  );

  static AlbumSource longVideos() => query(
    id: 'smart:long',
    name: 'Long videos',
    icon: Icons.movie_filter_rounded,
    where: 'media_type = 3 AND duration >= 60000',
  );

  static AlbumSource bigFiles() => query(
    id: 'smart:big',
    name: 'Large files',
    icon: Icons.sd_storage_rounded,
    where: '$_anyMedia AND _size >= 52428800',
  );

  /// Photos and videos taken on today's date in earlier years.
  static AlbumSource onThisDay([DateTime? today]) {
    final now = today ?? DateTime.now();
    return query(
      id: 'smart:onthisday',
      name: 'On this day',
      icon: Icons.history_rounded,
      group: 'moments',
      where: onThisDayWhere(now),
    );
  }

  /// The MediaStore condition for [onThisDay]: the same calendar day in
  /// each of the past 25 years, by the time the picture was taken.
  static String onThisDayWhere(DateTime now) {
    final ranges = <String>[];
    for (var back = 1; back <= 25; back++) {
      final start = DateTime(now.year - back, now.month, now.day);
      // Skip 29 February in years that don't have one.
      if (start.month != now.month) continue;
      final end = DateTime(start.year, start.month, start.day + 1);
      ranges.add(
        '(datetaken >= ${start.millisecondsSinceEpoch} '
        'AND datetaken < ${end.millisecondsSinceEpoch})',
      );
    }
    return '$_anyMedia AND (${ranges.join(' OR ')})';
  }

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
      group: 'made',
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
    count: () async => album.assetIds.length,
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

  /// Sorts a list held in memory the way Settings says.
  static List<AssetEntity> _sorted(List<AssetEntity> items) {
    switch (MediaRepository.instance.sort) {
      case 'oldest':
        items.sort((a, b) => a.createDateTime.compareTo(b.createDateTime));
      case 'edited':
        items.sort((a, b) => b.modifiedDateTime.compareTo(a.modifiedDateTime));
      case 'name':
        return _byName(items);
      default:
        items.sort((a, b) => b.createDateTime.compareTo(a.createDateTime));
    }
    return items;
  }

  static AlbumSource favorites(AppSettings settings) => AlbumSource(
    id: 'smart:favorites',
    name: 'Favorites',
    icon: Icons.favorite_rounded,
    isSmart: true,
    group: 'library',
    count: () async => settings.favorites.length,
    load: () async* {
      final found = await Future.wait(
        settings.favorites.map(MediaRepository.instance.byId),
      );
      yield _sorted(found.whereType<AssetEntity>().toList());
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
      yield _sorted(found.whereType<AssetEntity>().toList());
    },
  );
}

import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
import 'package:photo_manager/photo_manager.dart';

import 'app_settings.dart';
import 'media_repository.dart';

/// What happened during a restore, for the message shown afterwards.
class RestoreReport {
  const RestoreReport({required this.items, required this.missing});

  /// Photos and videos the backup refers to.
  final int items;

  /// Of those, how many could not be found on this phone.
  final int missing;
}

/// Saves all of zrGallery's own data (albums, collages, folder backgrounds,
/// favourites, vault list and settings) to a JSON file the user picks, and
/// reads it back. Photos and videos themselves are not in the file.
///
/// Each referenced photo or video is saved with a short fingerprint (name,
/// size and date). On a new phone, or after the media index is rebuilt, the
/// ids change, so restore finds each item again by its fingerprint.
class BackupService {
  BackupService._();

  static const _format = 'zrGallery-backup';

  static Future<bool> export(AppSettings settings) async {
    final values = settings.exportValues();
    final ids = _referencedIds(values);
    final fingerprints = <String, String>{};
    for (final id in ids) {
      final asset = await MediaRepository.instance.byId(id);
      if (asset != null) fingerprints[id] = _fingerprint(asset);
    }
    final now = DateTime.now();
    final json = jsonEncode({
      'format': _format,
      'version': 1,
      'createdAt': now.toIso8601String(),
      'values': values,
      'assets': fingerprints,
    });
    String two(int v) => v.toString().padLeft(2, '0');
    final name =
        'zrGallery-backup-${now.year}${two(now.month)}${two(now.day)}-${two(now.hour)}${two(now.minute)}.json';
    final uri = await FilePicker.saveFile(
      fileName: name,
      bytes: Uint8List.fromList(utf8.encode(json)),
      mimeType: 'application/json',
      dialogTitle: 'Save zrGallery backup',
    );
    return uri != null;
  }

  /// Returns null when the user cancelled. Throws [FormatException] when the
  /// file is not a zrGallery backup.
  static Future<RestoreReport?> restore(AppSettings settings) async {
    final files = await FilePicker.pickFiles(
      dialogTitle: 'Pick a zrGallery backup',
    );
    if (files.isEmpty) return null;
    final text = utf8.decode(await files.first.readAsBytes());
    final Object? decoded;
    try {
      decoded = jsonDecode(text);
    } catch (_) {
      throw const FormatException('This file is not a zrGallery backup.');
    }
    if (decoded is! Map || decoded['format'] != _format) {
      throw const FormatException('This file is not a zrGallery backup.');
    }
    final values = Map<String, Object?>.from(decoded['values'] as Map);
    final fingerprints = Map<String, String>.from(
      (decoded['assets'] as Map?) ?? const {},
    );

    final ids = _referencedIds(values);
    final remap = <String, String>{};
    Map<String, String>? index; // fingerprint -> id on this phone, built lazily
    var missing = 0;
    for (final id in ids) {
      final want = fingerprints[id];
      final here = await AssetEntity.fromId(id);
      if (here != null && (want == null || _fingerprint(here) == want)) {
        continue; // Same item, same id.
      }
      if (want == null) {
        missing++;
        continue;
      }
      index ??= await _buildIndex();
      final found = index[want];
      if (found == null) {
        missing++;
      } else {
        remap[id] = found;
      }
    }
    if (remap.isNotEmpty) _applyRemap(values, remap);
    await settings.importValues(values);
    return RestoreReport(items: ids.length, missing: missing);
  }

  static String _fingerprint(AssetEntity a) =>
      '${a.title ?? ''}|${a.width}x${a.height}|${a.createDateSecond ?? 0}';

  static Future<Map<String, String>> _buildIndex() async {
    final index = <String, String>{};
    final path = await MediaRepository.instance.allOf(RequestType.common);
    if (path == null) return index;
    final total = await path.assetCountAsync;
    const page = 1000;
    for (var start = 0; start < total; start += page) {
      final items = await path.getAssetListRange(
        start: start,
        end: min(start + page, total),
      );
      for (final a in items) {
        index.putIfAbsent(_fingerprint(a), () => a.id);
      }
    }
    return index;
  }

  // --- Where photo and video ids live inside the saved values. ---

  static Set<String> _referencedIds(Map<String, Object?> v) {
    final ids = <String>{};
    ids.addAll(_stringList(v['favorites']));
    ids.addAll(_stringList(v['hiddenAssets']));
    ids.addAll(_decodeMap(v['backgrounds']).values.map((e) => '$e'));
    for (final album in _decodeList(v['customAlbums'])) {
      ids.addAll(_stringList((album as Map)['items']));
    }
    for (final preset in _decodeList(v['collages'])) {
      _treeIds((preset as Map)['root'], ids);
    }
    return ids;
  }

  static void _applyRemap(Map<String, Object?> v, Map<String, String> remap) {
    String m(Object? id) => remap['$id'] ?? '$id';
    for (final key in ['favorites', 'hiddenAssets']) {
      if (v[key] != null) v[key] = _stringList(v[key]).map(m).toList();
    }
    if (v['backgrounds'] != null) {
      v['backgrounds'] = jsonEncode(
        _decodeMap(v['backgrounds']).map((k, id) => MapEntry(k, m(id))),
      );
    }
    if (v['customAlbums'] != null) {
      final albums = _decodeList(v['customAlbums']);
      for (final album in albums) {
        final a = album as Map;
        a['items'] = _stringList(a['items']).map(m).toList();
      }
      v['customAlbums'] = jsonEncode(albums);
    }
    if (v['collages'] != null) {
      final presets = _decodeList(v['collages']);
      for (final preset in presets) {
        _treeRemap((preset as Map)['root'], m);
      }
      v['collages'] = jsonEncode(presets);
    }
  }

  static void _treeIds(Object? node, Set<String> out) {
    if (node is! Map) return;
    if (node['id'] != null) {
      out.add('${node['id']}');
    } else {
      _treeIds(node['a'], out);
      _treeIds(node['b'], out);
    }
  }

  static void _treeRemap(Object? node, String Function(Object?) m) {
    if (node is! Map) return;
    if (node['id'] != null) {
      node['id'] = m(node['id']);
    } else {
      _treeRemap(node['a'], m);
      _treeRemap(node['b'], m);
    }
  }

  static List<String> _stringList(Object? v) =>
      v is List ? v.map((e) => '$e').toList() : const [];

  static Map<String, Object?> _decodeMap(Object? v) {
    if (v is! String) return {};
    try {
      return Map<String, Object?>.from(jsonDecode(v) as Map);
    } catch (_) {
      return {};
    }
  }

  static List<Object?> _decodeList(Object? v) {
    if (v is! String) return [];
    try {
      return List<Object?>.from(jsonDecode(v) as List);
    } catch (_) {
      return [];
    }
  }
}

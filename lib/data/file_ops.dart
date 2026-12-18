import 'package:flutter/services.dart';
import 'package:photo_manager/photo_manager.dart';

import 'media_repository.dart';

/// A phone folder that files can be moved or copied into.
class FolderTarget {
  const FolderTarget({
    required this.name,
    required this.relativePath,
    this.id,
    this.count = 0,
    this.cover,
  });

  /// Null for a folder that doesn't exist yet.
  final String? id;
  final String name;

  /// Where the folder lives, like "Pictures/Trips/".
  final String relativePath;
  final int count;
  final AssetEntity? cover;
}

/// Real file changes: move, copy and delete files on the phone. Android asks
/// the user to allow each batch with its own dialog.
class FileOps {
  /// Every phone folder with its path, biggest first.
  static Future<List<FolderTarget>> folders() async {
    final paths = await MediaRepository.instance.folders();
    final out = <FolderTarget>[];
    for (final p in paths) {
      final count = await p.assetCountAsync;
      if (count == 0) continue;
      final first = await p.getAssetListRange(start: 0, end: 1);
      if (first.isEmpty) continue;
      final a = first.first;
      final rel = a.relativePath ?? await p.relativePathAsync;
      if (rel == null || rel.isEmpty) continue;
      out.add(
        FolderTarget(
          id: p.id,
          name: p.name,
          relativePath: rel,
          count: count,
          cover: a,
        ),
      );
    }
    out.sort((a, b) => b.count.compareTo(a.count));
    return out;
  }

  /// Moves [items] into [relativePath]. Returns how many moved.
  static Future<int> move(List<AssetEntity> items, String relativePath) async {
    if (items.isEmpty) return 0;
    try {
      // Android 11 and newer: one system dialog for the whole batch.
      final ok = await PhotoManager.editor.android.moveAssetsToPath(
        entities: items,
        targetPath: relativePath,
      );
      return ok ? items.length : 0;
    } on PlatformException {
      // Older Android: copy, then remove the originals.
      final copied = await copy(items, relativePath);
      if (copied < items.length) return 0;
      final gone = await PhotoManager.editor.deleteWithIds([
        for (final a in items) a.id,
      ]);
      return gone.length;
    }
  }

  /// Copies [items] into [relativePath]. Returns how many were copied.
  static Future<int> copy(List<AssetEntity> items, String relativePath) async {
    var done = 0;
    for (final a in items) {
      final file = await a.originFile;
      if (file == null) continue;
      try {
        if (a.type == AssetType.video) {
          await PhotoManager.editor.saveVideo(
            file,
            title: a.title,
            relativePath: relativePath,
          );
        } else {
          await PhotoManager.editor.saveImageWithPath(
            file.path,
            title: a.title,
            relativePath: relativePath,
          );
        }
        done++;
      } catch (_) {
        // Skip a file that can't be copied and carry on with the rest.
      }
    }
    return done;
  }

  /// Sends [items] to the phone's trash (Android 11 and newer, can be
  /// restored for about 30 days), or deletes them on older phones.
  /// Returns the ids that are gone.
  static Future<List<String>> delete(List<AssetEntity> items) async {
    if (items.isEmpty) return const [];
    try {
      return await PhotoManager.editor.android.moveToTrash(items);
    } catch (_) {
      return PhotoManager.editor.deleteWithIds([for (final a in items) a.id]);
    }
  }
}

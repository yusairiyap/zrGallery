import 'package:flutter/foundation.dart';
import 'package:photo_manager/photo_manager.dart';

import 'app_settings.dart';
import 'media_repository.dart';

/// Saves pictures zrGallery makes (collages, video snaps) into its own
/// phone folders, and makes sure those folders show under My albums and
/// in Smart albums.
class OwnFolders {
  static const collagePath = 'Pictures/zrGallery/Collages';
  static const snapPath = 'Pictures/zrGallery/Snaps';

  /// The name Android gives each folder (its last part).
  static const collageName = 'Collages';
  static const snapName = 'Snaps';

  static Future<AssetEntity> save(
    AppSettings settings,
    Uint8List bytes, {
    required String filename,
    required bool collage,
  }) async {
    final saved = await PhotoManager.editor.saveImage(
      bytes,
      filename: filename,
      relativePath: collage ? collagePath : snapPath,
    );
    try {
      final id = await _findFolder(saved, collage ? collageName : snapName);
      if (id != null) settings.setOwnFolder(collage: collage, id: id);
    } catch (_) {
      // The picture is saved either way; the folder shows up later.
    }
    MediaRepository.instance.refresh(delay: const Duration(milliseconds: 300));
    return saved;
  }

  /// The folder that holds [saved]: among folders with [name], the one
  /// whose newest item is the picture just saved.
  static Future<String?> _findFolder(AssetEntity saved, String name) async {
    final folders = (await MediaRepository.instance.folders())
        .where((f) => f.name == name)
        .toList();
    for (final f in folders) {
      final first = await f.getAssetListRange(start: 0, end: 1);
      if (first.isNotEmpty && first.first.id == saved.id) return f.id;
    }
    return folders.length == 1 ? folders.first.id : null;
  }
}

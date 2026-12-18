import 'package:flutter/services.dart';
import 'package:photo_manager/photo_manager.dart';

/// Talks to the small bit of Kotlin in MainActivity.kt.
class ScreenControl {
  static const _channel = MethodChannel('com.zr.zr_gallery/screen');

  /// Stops the screen from sleeping (videos, slideshows).
  static Future<void> keepOn(bool on) async {
    try {
      await _channel.invokeMethod('keepOn', on);
    } catch (_) {}
  }

  /// Starts an Android drag of [assets] that other apps can take, like a
  /// browser upload box or a chat in split screen. Must be called while the
  /// finger is still on the screen. Returns false if Android refused.
  static Future<bool> dragOut(List<AssetEntity> assets) async {
    if (assets.isEmpty) return false;
    try {
      final thumb = await assets.first.thumbnailDataWithSize(
        const ThumbnailSize.square(240),
      );
      final ok = await _channel.invokeMethod<bool>('dragOut', {
        'ids': [for (final a in assets) a.id],
        'videos': [for (final a in assets) a.type == AssetType.video],
        'mimes': [
          for (final a in assets)
            a.mimeType ?? (a.type == AssetType.video ? 'video/*' : 'image/*'),
        ],
        'thumb': thumb,
      });
      return ok ?? false;
    } catch (_) {
      return false;
    }
  }

  /// Small frames of video [assetId] at each of [times], [height] pixels
  /// tall, as JPEG bytes (null where a frame couldn't be read). [exact]
  /// finds the precise frame, which is slower than the nearest key frame.
  static Future<List<Uint8List?>> frames(
    String assetId,
    List<Duration> times, {
    int height = 120,
    bool exact = false,
  }) async {
    try {
      final list = await _channel.invokeMethod<List<Object?>>('frames', {
        'id': assetId,
        'ms': [for (final t in times) t.inMilliseconds],
        'height': height,
        'exact': exact,
      });
      return [for (final f in list ?? const []) f as Uint8List?];
    } catch (_) {
      return const [];
    }
  }

  /// The frame of video [assetId] at [at], full size, as JPEG bytes.
  /// Null if Android couldn't read it.
  static Future<Uint8List?> snapFrame(String assetId, Duration at) async {
    try {
      return await _channel.invokeMethod<Uint8List>('snapFrame', {
        'id': assetId,
        'ms': at.inMilliseconds,
      });
    } catch (_) {
      return null;
    }
  }

  /// Asks for the screen's fastest refresh rate (on) or leaves it to the
  /// system (off, saves battery).
  static Future<void> highRefresh(bool on) async {
    try {
      await _channel.invokeMethod('highRefresh', on);
    } catch (_) {}
  }
}

String formatDuration(Duration d) {
  final h = d.inHours;
  final m = d.inMinutes.remainder(60).toString().padLeft(2, '0');
  final s = d.inSeconds.remainder(60).toString().padLeft(2, '0');
  return h > 0 ? '$h:$m:$s' : '$m:$s';
}

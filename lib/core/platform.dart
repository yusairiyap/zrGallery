import 'package:flutter/services.dart';

/// Talks to the small bit of Kotlin in MainActivity.kt.
class ScreenControl {
  static const _channel = MethodChannel('com.zr.zr_gallery/screen');

  /// Stops the screen from sleeping (videos, slideshows).
  static Future<void> keepOn(bool on) async {
    try {
      await _channel.invokeMethod('keepOn', on);
    } catch (_) {}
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

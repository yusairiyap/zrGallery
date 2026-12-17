import 'package:material_ui/material_ui.dart';

/// Screen-size helpers. A "tablet" layout kicks in on wide screens
/// (tablets, foldables opened, phones in landscape).
extension Layout on BuildContext {
  double get screenWidth => MediaQuery.sizeOf(this).width;
  bool get isTablet => screenWidth >= 720;
  bool get isWide => screenWidth >= 980;

  /// How many grid columns fit, based on the user's preferred density.
  int gridColumns(int preferred, double width) {
    if (width < 600) return preferred;
    final perColumn = 560 / preferred; // keep tiles about the same size
    return (width / perColumn).floor().clamp(preferred, 12);
  }
}

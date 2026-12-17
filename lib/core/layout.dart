import 'package:material_ui/material_ui.dart';

/// Screen-size helpers. A "tablet" layout kicks in on wide screens
/// (tablets, foldables opened, phones in landscape).
extension Layout on BuildContext {
  double get screenWidth => MediaQuery.sizeOf(this).width;
  bool get isTablet => screenWidth >= 720;
  bool get isWide => screenWidth >= 980;

  /// How many grid columns fit, based on the user's preferred density.
  /// On phones the preferred count is kept; a narrower window (split
  /// screen, pop-up view) drops columns so tiles never get tiny, down to one.
  int gridColumns(int preferred, double width) =>
      gridColumnsFor(preferred, width);
}

int gridColumnsFor(int preferred, double width) {
  if (width >= 600) {
    final perColumn = 560 / preferred; // keep tiles about the same size
    return (width / perColumn).floor().clamp(preferred, 12);
  }
  final fit = (width / (360 / preferred) + 0.3).floor();
  return fit.clamp(1, preferred);
}

/// Columns for album and collage cards: one card per row in a narrow
/// window, otherwise as many as fit at about [cardWidth] each.
int cardColumns(double width, {double cardWidth = 190}) =>
    width < 320 ? 1 : (width / cardWidth).floor().clamp(2, 6);

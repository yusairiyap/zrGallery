import 'package:material_ui/material_ui.dart';

import '../data/app_settings.dart';
import 'glass_menu.dart';

/// Names for the item orders, as shown in menus.
const itemSortLabels = {
  'newest': 'Newest first',
  'oldest': 'Oldest first',
  'edited': 'Recently changed',
  'name': 'File name',
};

const _itemSortIcons = {
  'newest': Icons.south_rounded,
  'oldest': Icons.north_rounded,
  'edited': Icons.edit_calendar_rounded,
  'name': Icons.sort_by_alpha_rounded,
};

const albumSortLabels = {
  'custom': 'My order',
  'name': 'Name',
  'count': 'Most items',
  'newest': 'Newest photo',
};

const _albumSortIcons = {
  'custom': Icons.drag_indicator_rounded,
  'name': Icons.sort_by_alpha_rounded,
  'count': Icons.format_list_numbered_rounded,
  'newest': Icons.schedule_rounded,
};

const collageSortLabels = {
  'newest': 'Newest first',
  'oldest': 'Oldest first',
  'name': 'Name',
};

/// Menu rows to pick the order of photos and videos inside albums.
List<GlassMenuEntry> itemSortEntries(AppSettings settings) => [
  const GlassMenuHeader('Photos and videos'),
  for (final id in AppSettings.itemSorts)
    GlassMenuItem(
      icon: _itemSortIcons[id]!,
      label: itemSortLabels[id]!,
      checked: settings.itemSort == id,
      onTap: () => settings.setItemSort(id),
    ),
];

/// Menu rows to pick the order of albums and folders.
List<GlassMenuEntry> albumSortEntries(AppSettings settings) => [
  const GlassMenuHeader('Albums'),
  for (final id in AppSettings.albumSorts)
    GlassMenuItem(
      icon: _albumSortIcons[id]!,
      label: albumSortLabels[id]!,
      subtitle: id == 'custom' ? 'Hold a card and drag it' : null,
      checked: settings.albumSort == id,
      onTap: () => settings.setAlbumSort(id),
    ),
];

/// Menu rows to pick the order of saved collages.
List<GlassMenuEntry> collageSortEntries(AppSettings settings) => [
  const GlassMenuHeader('Collages'),
  for (final id in AppSettings.collageSorts)
    GlassMenuItem(
      icon: _itemSortIcons[id]!,
      label: collageSortLabels[id]!,
      checked: settings.collageSort == id,
      onTap: () => settings.setCollageSort(id),
    ),
];

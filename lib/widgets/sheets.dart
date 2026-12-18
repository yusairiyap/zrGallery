import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import 'glass.dart';

/// One row in a glass action sheet.
class SheetAction {
  const SheetAction(this.icon, this.label, this.onTap, {this.subtitle});

  final IconData icon;
  final String label;
  final String? subtitle;
  final VoidCallback onTap;
}

/// A glass bottom sheet with a title and a list of actions. Tapping an
/// action closes the sheet first, then runs it.
Future<void> showActionSheet(
  BuildContext context, {
  required String title,
  required List<SheetAction> actions,
}) {
  return showModalBottomSheet<void>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    builder: (sheet) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Glass(
          strong: true,
          radius: 28,
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              maxHeight: MediaQuery.sizeOf(sheet).height * 0.7,
            ),
            child: ListView(
              shrinkWrap: true,
              children: [
                ListTile(
                  title: Text(
                    title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                ),
                for (final a in actions)
                  ListTile(
                    leading: Icon(a.icon),
                    title: Text(a.label),
                    subtitle: a.subtitle == null ? null : Text(a.subtitle!),
                    onTap: () {
                      Navigator.pop(sheet);
                      a.onTap();
                    },
                  ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}

/// Asks for a short name (album, folder, collage). Returns null on cancel.
Future<String?> askName(
  BuildContext context, {
  required String title,
  String initial = '',
  String action = 'Save',
}) async {
  final controller = TextEditingController(text: initial);
  final result = await showDialog<String>(
    context: context,
    builder: (dialog) => AlertDialog(
      title: Text(title),
      content: TextField(
        controller: controller,
        autofocus: true,
        textCapitalization: TextCapitalization.sentences,
        decoration: const InputDecoration(hintText: 'Name'),
        onSubmitted: (v) => Navigator.pop(dialog, v),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(dialog),
          child: const Text('Cancel'),
        ),
        FilledButton(
          onPressed: () => Navigator.pop(dialog, controller.text),
          child: Text(action),
        ),
      ],
    ),
  );
  controller.dispose();
  final name = result?.trim() ?? '';
  return name.isEmpty ? null : name;
}

/// Lets the user pick one of their custom albums, or make a new one.
/// Returns the album id, or null if they backed out.
Future<String?> pickCustomAlbum(
  BuildContext context, {
  String title = 'Add to album',
  String? exclude,
}) async {
  final settings = AppScope.read(context);
  final albums = settings.customAlbums.where((a) => a.id != exclude).toList();
  const newAlbum = '__new__';
  final picked = await showModalBottomSheet<String>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    builder: (sheet) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Glass(
          strong: true,
          radius: 28,
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              maxHeight: MediaQuery.sizeOf(sheet).height * 0.7,
            ),
            child: ListView(
              shrinkWrap: true,
              children: [
                ListTile(
                  title: Text(
                    title,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                ),
                ListTile(
                  leading: Icon(Icons.add_rounded, color: sheet.accent),
                  title: const Text('New album'),
                  onTap: () => Navigator.pop(sheet, newAlbum),
                ),
                for (final a in albums)
                  ListTile(
                    leading: const Icon(Icons.photo_album_rounded),
                    title: Text(a.name),
                    subtitle: Text('${a.assetIds.length} items'),
                    onTap: () => Navigator.pop(sheet, a.id),
                  ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
  if (picked == null || !context.mounted) return null;
  if (picked != newAlbum) return picked;
  final name = await askName(context, title: 'New album', action: 'Create');
  if (name == null) return null;
  return settings.createAlbum(name).id;
}

/// Yes / no question with a destructive-looking confirm button.
Future<bool> confirm(
  BuildContext context, {
  required String title,
  String? message,
  String action = 'Delete',
}) async {
  final ok = await showDialog<bool>(
    context: context,
    builder: (dialog) => AlertDialog(
      title: Text(title),
      content: message == null ? null : Text(message),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(dialog, false),
          child: const Text('Cancel'),
        ),
        FilledButton(
          onPressed: () => Navigator.pop(dialog, true),
          child: Text(action),
        ),
      ],
    ),
  );
  return ok ?? false;
}

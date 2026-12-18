import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/file_ops.dart';
import '../data/media_repository.dart';
import 'glass.dart';
import 'media.dart';
import 'sheets.dart';

/// Lets the user pick a phone folder (or make a new one) and moves or
/// copies [items] there. Returns how many files were moved or copied.
Future<int> moveOrCopyFiles(
  BuildContext context,
  List<AssetEntity> items, {
  required bool move,
  String? currentFolderId,
}) async {
  if (items.isEmpty) return 0;
  final verb = move ? 'Move' : 'Copy';
  final count = items.length == 1 ? '1 item' : '${items.length} items';
  final target = await showModalBottomSheet<FolderTarget>(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    builder: (sheet) => _FolderSheet(
      title: '$verb $count to',
      currentFolderId: currentFolderId,
    ),
  );
  if (target == null || !context.mounted) return 0;

  final done = move
      ? await FileOps.move(items, target.relativePath)
      : await FileOps.copy(items, target.relativePath);
  MediaRepository.instance.refresh(delay: const Duration(milliseconds: 300));
  if (context.mounted) {
    showGlassToast(
      context,
      done == 0
          ? 'Nothing was ${move ? 'moved' : 'copied'}'
          : '${move ? 'Moved' : 'Copied'} $done to ${target.name}',
    );
  }
  return done;
}

/// Asks once, then sends [items] to the phone's trash. Returns the ids
/// that are gone.
Future<List<String>> deleteFiles(
  BuildContext context,
  List<AssetEntity> items,
) async {
  if (items.isEmpty) return const [];
  final count = items.length == 1 ? 'this item' : '${items.length} items';
  final ok = await confirm(
    context,
    title: 'Delete $count?',
    message:
        'The files go to your phone\'s trash, where you can restore them '
        'for about 30 days. Android will ask you to allow it.',
  );
  if (!ok || !context.mounted) return const [];
  final gone = await FileOps.delete(items);
  MediaRepository.instance.refresh(delay: const Duration(milliseconds: 300));
  if (context.mounted) {
    showGlassToast(
      context,
      gone.isEmpty ? 'Nothing was deleted' : 'Deleted ${gone.length}',
    );
  }
  return gone;
}

class _FolderSheet extends StatefulWidget {
  const _FolderSheet({required this.title, this.currentFolderId});

  final String title;
  final String? currentFolderId;

  @override
  State<_FolderSheet> createState() => _FolderSheetState();
}

class _FolderSheetState extends State<_FolderSheet> {
  late final Future<List<FolderTarget>> _folders = FileOps.folders();

  Future<void> _newFolder() async {
    final name = await askName(context, title: 'New folder', action: 'Create');
    if (name == null || !mounted) return;
    final clean = name.replaceAll(RegExp(r'[\\/:*?"<>|]'), '').trim();
    if (clean.isEmpty) return;
    Navigator.pop(
      context,
      FolderTarget(name: clean, relativePath: 'Pictures/$clean/'),
    );
  }

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Glass(
          strong: true,
          radius: 28,
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              maxHeight: MediaQuery.sizeOf(context).height * 0.72,
            ),
            child: FutureBuilder<List<FolderTarget>>(
              future: _folders,
              builder: (context, snap) {
                final folders = (snap.data ?? const <FolderTarget>[])
                    .where((f) => f.id != widget.currentFolderId)
                    .toList();
                return ListView(
                  shrinkWrap: true,
                  children: [
                    ListTile(
                      title: Text(
                        widget.title,
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                    ),
                    ListTile(
                      leading: CircleAvatar(
                        backgroundColor: context.accent.withValues(alpha: 0.18),
                        child: Icon(
                          Icons.create_new_folder_rounded,
                          color: context.accent,
                        ),
                      ),
                      title: const Text('New folder'),
                      subtitle: const Text('Made in Pictures'),
                      onTap: _newFolder,
                    ),
                    if (snap.connectionState != ConnectionState.done)
                      const Padding(
                        padding: EdgeInsets.all(24),
                        child: Center(child: CircularProgressIndicator()),
                      ),
                    for (final f in folders)
                      ListTile(
                        leading: ClipRRect(
                          borderRadius: BorderRadius.circular(10),
                          child: SizedBox(
                            width: 44,
                            height: 44,
                            child: f.cover == null
                                ? const ColoredBox(color: Colors.black26)
                                : Image(
                                    image: thumbProvider(f.cover!, size: 120),
                                    fit: BoxFit.cover,
                                  ),
                          ),
                        ),
                        title: Text(f.name),
                        subtitle: Text(
                          '${f.count} · ${f.relativePath}',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(color: context.onGlassMuted),
                        ),
                        onTap: () => Navigator.pop(context, f),
                      ),
                  ],
                );
              },
            ),
          ),
        ),
      ),
    );
  }
}

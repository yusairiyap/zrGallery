import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/glass.dart';
import '../widgets/media.dart';

/// Bottom sheet that lets the user pick one or more photos/videos.
class AssetPicker {
  static Future<List<AssetEntity>> pick(
    BuildContext context, {
    required String title,
    bool multiple = false,
    List<AlbumSource>? sources,
  }) async {
    final result = await showModalBottomSheet<List<AssetEntity>>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: Colors.transparent,
      builder: (_) => _PickerSheet(
        title: title,
        multiple: multiple,
        sources: sources ?? [AlbumSource.recent()],
      ),
    );
    return result ?? const [];
  }
}

class _PickerSheet extends StatefulWidget {
  const _PickerSheet({
    required this.title,
    required this.multiple,
    required this.sources,
  });
  final String title;
  final bool multiple;
  final List<AlbumSource> sources;

  @override
  State<_PickerSheet> createState() => _PickerSheetState();
}

class _PickerSheetState extends State<_PickerSheet> {
  int _sourceIndex = 0;
  List<AssetEntity> _items = const [];
  final List<AssetEntity> _picked = [];
  StreamSubscription<List<AssetEntity>>? _sub;

  @override
  void initState() {
    super.initState();
    _load();
  }

  void _load() {
    _sub?.cancel();
    _sub = widget.sources[_sourceIndex]
        .load(AppScope.read(context))
        .listen((items) => setState(() => _items = items));
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  void _tap(AssetEntity asset) {
    if (!widget.multiple) {
      Navigator.pop(context, [asset]);
      return;
    }
    setState(() {
      final i = _picked.indexWhere((a) => a.id == asset.id);
      if (i >= 0) {
        _picked.removeAt(i);
      } else {
        _picked.add(asset);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.85,
      maxChildSize: 0.95,
      builder: (context, controller) => Padding(
        padding: const EdgeInsets.fromLTRB(8, 0, 8, 8),
        child: Glass(
          strong: true,
          radius: 30,
          child: Column(
            children: [
              const SizedBox(height: 10),
              Container(
                width: 40,
                height: 4,
                decoration: BoxDecoration(
                  color: context.onGlassMuted,
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 12, 12, 6),
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        widget.title,
                        style: Theme.of(context).textTheme.titleMedium
                            ?.copyWith(fontWeight: FontWeight.w700),
                      ),
                    ),
                    if (widget.multiple)
                      FilledButton(
                        onPressed: _picked.isEmpty
                            ? null
                            : () => Navigator.pop(context, _picked),
                        child: Text('Add ${_picked.length}'),
                      ),
                  ],
                ),
              ),
              if (widget.sources.length > 1)
                SizedBox(
                  height: 44,
                  child: ListView(
                    scrollDirection: Axis.horizontal,
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    children: [
                      for (var i = 0; i < widget.sources.length; i++)
                        Padding(
                          padding: const EdgeInsets.only(right: 8),
                          child: ChoiceChip(
                            label: Text(widget.sources[i].name),
                            selected: i == _sourceIndex,
                            onSelected: (_) {
                              setState(() {
                                _sourceIndex = i;
                                _items = const [];
                              });
                              _load();
                            },
                          ),
                        ),
                    ],
                  ),
                ),
              Expanded(
                child: GridView.builder(
                  controller: controller,
                  padding: const EdgeInsets.all(10),
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 120,
                    mainAxisSpacing: 4,
                    crossAxisSpacing: 4,
                  ),
                  itemCount: _items.length,
                  itemBuilder: (context, i) {
                    final asset = _items[i];
                    final order = _picked.indexWhere((a) => a.id == asset.id);
                    return AssetTile(
                      asset: asset,
                      selecting: widget.multiple,
                      selected: order >= 0,
                      thumbSize: 256,
                      onTap: () => _tap(asset),
                    );
                  },
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';
import 'package:screen_brightness/screen_brightness.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../widgets/glass.dart';
import '../widgets/video_page.dart';
import '../widgets/zoom_image.dart';
import 'collage_screen.dart';

/// Full-screen swipeable viewer for photos and videos.
class ViewerScreen extends StatefulWidget {
  const ViewerScreen({
    super.key,
    required this.items,
    required this.initialIndex,
    this.albumId,
    this.vaultMode = false,
  });

  final List<AssetEntity> items;
  final int initialIndex;
  final String? albumId;
  final bool vaultMode;

  @override
  State<ViewerScreen> createState() => _ViewerScreenState();
}

class _ViewerScreenState extends State<ViewerScreen> {
  late final PageController _pages = PageController(
    initialPage: widget.initialIndex,
  );
  late int _index = widget.initialIndex;
  bool _chrome = true;
  bool _locked = false;
  late final List<AssetEntity> _items = List.of(widget.items);

  @override
  void dispose() {
    _pages.dispose();
    ScreenBrightness.instance.resetApplicationScreenBrightness();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  void _toggleChrome() {
    setState(() => _chrome = !_chrome);
    SystemChrome.setEnabledSystemUIMode(
      _chrome ? SystemUiMode.edgeToEdge : SystemUiMode.immersiveSticky,
    );
  }

  AssetEntity get _current => _items[_index];

  void _hideCurrent(AppSettings settings) {
    settings.setAssetsHidden([_current.id], !widget.vaultMode);
    showGlassToast(
      context,
      widget.vaultMode ? 'Moved out of the vault' : 'Moved to the vault',
    );
    setState(() {
      _items.removeAt(_index);
      if (_items.isEmpty) {
        Navigator.pop(context);
        return;
      }
      _index = _index.clamp(0, _items.length - 1);
    });
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    if (_items.isEmpty) return const SizedBox.shrink();
    final asset = _current;
    final dark = context.isDark;
    final top = MediaQuery.paddingOf(context).top;
    final date = asset.createDateTime;
    final title =
        '${date.day}/${date.month}/${date.year}  ${date.hour.toString().padLeft(2, '0')}:${date.minute.toString().padLeft(2, '0')}';

    return Scaffold(
      backgroundColor: dark ? Colors.black : const Color(0xFFF2F1F7),
      body: Stack(
        fit: StackFit.expand,
        children: [
          PageView.builder(
            controller: _pages,
            physics: _locked
                ? const NeverScrollableScrollPhysics()
                : const BouncingScrollPhysics(),
            itemCount: _items.length,
            onPageChanged: (i) => setState(() {
              _index = i;
              _locked = false;
            }),
            itemBuilder: (context, i) {
              final item = _items[i];
              if (item.type == AssetType.video) {
                return VideoPage(
                  key: ValueKey(item.id),
                  asset: item,
                  active: i == _index,
                  chromeVisible: _chrome,
                  onToggleChrome: _toggleChrome,
                  onLockChanged: (locked) {
                    if (i == _index) setState(() => _locked = locked);
                  },
                );
              }
              return ZoomImage(
                key: ValueKey(item.id),
                asset: item,
                onTap: _toggleChrome,
                onZoomChanged: (zoomed) {
                  if (i == _index) setState(() => _locked = zoomed);
                },
              );
            },
          ),
          AnimatedPositioned(
            duration: const Duration(milliseconds: 220),
            left: 12,
            right: 12,
            top: _chrome ? top + 10 : -80,
            child: Row(
              children: [
                GlassIconButton(
                  icon: Icons.arrow_back_rounded,
                  onPressed: () => Navigator.pop(context),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Glass(
                    radius: 22,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 14,
                      vertical: 11,
                    ),
                    child: Text(
                      '$title   ${_index + 1}/${_items.length}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: context.onGlass,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 10),
                GlassIconButton(
                  icon: settings.isFavorite(asset.id)
                      ? Icons.favorite_rounded
                      : Icons.favorite_border_rounded,
                  active: settings.isFavorite(asset.id),
                  tooltip: 'Favorite',
                  onPressed: () => settings.toggleFavorite(asset.id),
                ),
                const SizedBox(width: 8),
                PopupMenuButton<String>(
                  onSelected: (value) {
                    switch (value) {
                      case 'bg':
                        settings.setBackground(widget.albumId!, asset.id);
                        showGlassToast(context, 'Set as folder background');
                      case 'collage':
                        CollageScreen.open(context, ids: [asset.id]);
                      case 'hide':
                        _hideCurrent(settings);
                    }
                  },
                  itemBuilder: (_) => [
                    if (widget.albumId != null)
                      const PopupMenuItem(
                        value: 'bg',
                        child: ListTile(
                          leading: Icon(Icons.wallpaper_rounded),
                          title: Text('Use as folder background'),
                        ),
                      ),
                    const PopupMenuItem(
                      value: 'collage',
                      child: ListTile(
                        leading: Icon(Icons.dashboard_customize_rounded),
                        title: Text('Start a collage'),
                      ),
                    ),
                    PopupMenuItem(
                      value: 'hide',
                      child: ListTile(
                        leading: Icon(
                          widget.vaultMode
                              ? Icons.lock_open_rounded
                              : Icons.lock_rounded,
                        ),
                        title: Text(
                          widget.vaultMode
                              ? 'Take out of vault'
                              : 'Move to vault',
                        ),
                      ),
                    ),
                  ],
                  child: const IgnorePointer(
                    child: GlassIconButton(
                      icon: Icons.more_vert_rounded,
                      onPressed: null,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

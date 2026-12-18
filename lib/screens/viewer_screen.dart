import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';
import 'package:screen_brightness/screen_brightness.dart';

import '../core/app_theme.dart';
import '../core/platform.dart';
import '../data/app_settings.dart';
import '../widgets/file_actions.dart';
import '../widgets/glass.dart';
import '../widgets/glass_menu.dart';
import '../widgets/media.dart';
import '../widgets/sheets.dart';
import '../widgets/video_page.dart';
import '../widgets/zoom_image.dart';
import 'collage_screen.dart';

const _months = [
  'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', //
  'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
];

/// Height of the floating timeline strip, plus its gap.
const _stripHeight = 64.0;

/// Full-screen swipeable viewer for photos and videos.
///
/// * title first, then date, time and size with icons
/// * floating timeline strip of every item, tap to jump
/// * swipe down (or up) to close, the page follows the finger
/// * Android predictive back: the page shrinks with the back swipe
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

class _ViewerScreenState extends State<ViewerScreen>
    with TickerProviderStateMixin, WidgetsBindingObserver {
  late final PageController _pages = PageController(
    initialPage: widget.initialIndex,
  );
  late int _index = widget.initialIndex;
  bool _chrome = true;
  bool _locked = false;
  late final List<AssetEntity> _items = List.of(widget.items);

  // Swipe-to-close.
  double _dismissDy = 0;
  bool _dragging = false;
  late final AnimationController _settle = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 240),
  );
  double _settleFrom = 0;

  // Predictive back.
  double _backProgress = 0;
  bool _backFromLeft = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _settle.addListener(() {
      final t = Curves.easeOutCubic.transform(_settle.value);
      setState(() => _dismissDy = _settleFrom * (1 - t));
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _settle.dispose();
    _pages.dispose();
    ScreenBrightness.instance.resetApplicationScreenBrightness();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  // ---- Predictive back (Android 14+) ----

  bool get _isCurrent => ModalRoute.of(context)?.isCurrent ?? false;

  @override
  bool handleStartBackGesture(PredictiveBackEvent backEvent) {
    if (!mounted || !_isCurrent) return false;
    setState(() {
      _backFromLeft = backEvent.swipeEdge == SwipeEdge.left;
      _backProgress = 0;
    });
    return true;
  }

  @override
  void handleUpdateBackGestureProgress(PredictiveBackEvent backEvent) {
    if (!mounted) return;
    setState(() => _backProgress = backEvent.progress);
  }

  @override
  void handleCancelBackGesture() {
    if (!mounted) return;
    setState(() => _backProgress = 0);
  }

  @override
  void handleCommitBackGesture() {
    if (!mounted) return;
    Navigator.maybePop(context);
  }

  // ---- Swipe to close ----

  void _onDismissUpdate(double dy) {
    _settle.stop();
    setState(() {
      _dragging = dy != 0;
      _dismissDy = dy;
    });
  }

  void _onDismissEnd(double velocity) {
    final height = MediaQuery.sizeOf(context).height;
    final far = _dismissDy.abs() > math.min(140, height * 0.16);
    final fast = velocity.abs() > 900 && velocity.sign == _dismissDy.sign;
    setState(() => _dragging = false);
    if (far || fast) {
      Navigator.maybePop(context);
      return;
    }
    _settleFrom = _dismissDy;
    _settle.forward(from: 0);
  }

  void _toggleChrome() {
    setState(() => _chrome = !_chrome);
    SystemChrome.setEnabledSystemUIMode(
      _chrome ? SystemUiMode.edgeToEdge : SystemUiMode.immersiveSticky,
    );
  }

  AssetEntity get _current => _items[_index];

  void _jumpTo(int i) {
    if (i == _index) return;
    final far = (i - _index).abs() > 3;
    if (far) {
      _pages.jumpToPage(i);
    } else {
      _pages.animateToPage(
        i,
        duration: const Duration(milliseconds: 320),
        curve: Curves.easeOutCubic,
      );
    }
  }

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

  /// Takes the current item out of the pager (after a move or delete).
  void _dropCurrent() {
    setState(() {
      _items.removeAt(_index);
      if (_items.isEmpty) {
        Navigator.pop(context);
        return;
      }
      _index = _index.clamp(0, _items.length - 1);
    });
  }

  Future<void> _fileAction({required bool move}) async {
    final done = await moveOrCopyFiles(
      context,
      [_current],
      move: move,
      currentFolderId: widget.albumId,
    );
    // A moved file leaves this folder, unless this is a smart or custom
    // album that still lists it.
    if (move &&
        done > 0 &&
        mounted &&
        widget.albumId != null &&
        !widget.albumId!.startsWith('smart:') &&
        !widget.albumId!.startsWith('custom:')) {
      _dropCurrent();
    }
  }

  Future<void> _deleteCurrent() async {
    final gone = await deleteFiles(context, [_current]);
    if (gone.isNotEmpty && mounted) _dropCurrent();
  }

  Future<void> _addToAlbum(AppSettings settings) async {
    final target = await pickCustomAlbum(context);
    if (target == null || !mounted) return;
    final added = settings.addToAlbum(target, [_current.id]);
    final name = settings.customAlbum(target)?.name ?? 'album';
    showGlassToast(context, added == 0 ? 'Already in $name' : 'Added to $name');
  }

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    if (_items.isEmpty) return const SizedBox.shrink();
    final asset = _current;
    final dark = context.isDark;
    final size = MediaQuery.sizeOf(context);
    final top = MediaQuery.paddingOf(context).top;
    final bottom = MediaQuery.paddingOf(context).bottom;

    // How far "away" the page is: a swipe down or a back swipe both shrink
    // it a little and let the album show through behind.
    final dragAmount = (_dismissDy.abs() / (size.height * 0.5)).clamp(0.0, 1.0);
    final away = math.max(dragAmount, _backProgress);
    final scale = 1 - away * 0.14;
    final backShift = (_backFromLeft ? 1 : -1) * _backProgress * 24;
    final chromeShown = _chrome && !_dragging && _backProgress == 0;
    final base = dark ? Colors.black : const Color(0xFFF2F1F7);

    final pager = PageView.builder(
      controller: _pages,
      physics: _locked || _dragging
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
            chromeVisible: chromeShown,
            onToggleChrome: _toggleChrome,
            controlsLift: _items.length > 1 ? _stripHeight : 0,
            onDismissUpdate: _onDismissUpdate,
            onDismissEnd: _onDismissEnd,
            onLockChanged: (locked) {
              if (i == _index) setState(() => _locked = locked);
            },
          );
        }
        return ZoomImage(
          key: ValueKey(item.id),
          asset: item,
          onTap: _toggleChrome,
          onDismissUpdate: _onDismissUpdate,
          onDismissEnd: _onDismissEnd,
          onZoomChanged: (zoomed) {
            if (i == _index) setState(() => _locked = zoomed);
          },
        );
      },
    );

    return Scaffold(
      backgroundColor: Colors.transparent,
      body: Stack(
        fit: StackFit.expand,
        children: [
          ColoredBox(
            color: base.withValues(alpha: (1 - away * 1.2).clamp(0, 1)),
          ),
          Transform.translate(
            offset: Offset(backShift, _dismissDy),
            child: Transform.scale(
              scale: scale,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(away > 0 ? 28 * away : 0),
                child: pager,
              ),
            ),
          ),
          // Top bar: title first, then date, time and size with icons.
          AnimatedPositioned(
            duration: const Duration(milliseconds: 240),
            curve: Curves.easeOutCubic,
            left: 12,
            right: 12,
            top: chromeShown ? top + 10 : -120,
            child: AnimatedOpacity(
              duration: const Duration(milliseconds: 200),
              opacity: chromeShown ? 1 : 0,
              child: _TopBar(
                asset: asset,
                position: '${_index + 1} / ${_items.length}',
                favorite: settings.isFavorite(asset.id),
                onBack: () => Navigator.maybePop(context),
                onFavorite: () => settings.toggleFavorite(asset.id),
                menu: _menu(settings, asset),
              ),
            ),
          ),
          // Floating timeline strip.
          if (_items.length > 1)
            AnimatedPositioned(
              duration: const Duration(milliseconds: 260),
              curve: Curves.easeOutCubic,
              left: 12,
              right: 12,
              bottom: chromeShown ? bottom + 10 : -_stripHeight - 40,
              child: AnimatedOpacity(
                duration: const Duration(milliseconds: 200),
                opacity: chromeShown ? 1 : 0,
                child: _TimelineStrip(
                  items: _items,
                  index: _index,
                  onTap: _jumpTo,
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _menu(AppSettings settings, AssetEntity asset) {
    return GlassMenuButton(
      icon: Icons.more_vert_rounded,
      entries: () => [
        if (widget.albumId != null)
          GlassMenuItem(
            icon: Icons.wallpaper_rounded,
            label: 'Use as album background',
            onTap: () {
              settings.setBackground(widget.albumId!, asset.id);
              showGlassToast(context, 'Set as album background');
            },
          ),
        if (!widget.vaultMode)
          GlassMenuItem(
            icon: Icons.photo_album_rounded,
            label: 'Add to album',
            onTap: () => _addToAlbum(settings),
          ),
        GlassMenuItem(
          icon: Icons.dashboard_customize_rounded,
          label: 'Start a collage',
          onTap: () => CollageScreen.open(context, ids: [asset.id]),
        ),
        const GlassMenuDivider(),
        GlassMenuItem(
          icon: Icons.drive_file_move_outline,
          label: 'Move to folder',
          onTap: () => _fileAction(move: true),
        ),
        GlassMenuItem(
          icon: Icons.file_copy_rounded,
          label: 'Copy to folder',
          onTap: () => _fileAction(move: false),
        ),
        GlassMenuItem(
          icon: widget.vaultMode ? Icons.lock_open_rounded : Icons.lock_rounded,
          label: widget.vaultMode ? 'Take out of vault' : 'Move to vault',
          onTap: () => _hideCurrent(settings),
        ),
        const GlassMenuDivider(),
        GlassMenuItem(
          icon: Icons.delete_rounded,
          label: 'Delete',
          danger: true,
          onTap: _deleteCurrent,
        ),
      ],
    );
  }
}

class _TopBar extends StatelessWidget {
  const _TopBar({
    required this.asset,
    required this.position,
    required this.favorite,
    required this.onBack,
    required this.onFavorite,
    required this.menu,
  });

  final AssetEntity asset;
  final String position;
  final bool favorite;
  final VoidCallback onBack;
  final VoidCallback onFavorite;
  final Widget menu;

  @override
  Widget build(BuildContext context) {
    final d = asset.createDateTime;
    final date = '${d.day} ${_months[d.month - 1]} ${d.year}';
    final time =
        '${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';
    final isVideo = asset.type == AssetType.video;
    final muted = context.onGlassMuted;
    final info = TextStyle(color: muted, fontSize: 12.5);

    Widget chip(IconData icon, String text) => Padding(
      padding: const EdgeInsets.only(left: 12),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: muted),
          const SizedBox(width: 4),
          Text(text, style: info, maxLines: 1),
        ],
      ),
    );

    // Details sit at the right end of the same row as the title, so the
    // bar is as tall as the round buttons beside it. On a narrow screen
    // the less useful ones drop off first.
    final details = <(double, Widget)>[
      (110, chip(Icons.calendar_today_rounded, date)),
      (66, chip(Icons.schedule_rounded, time)),
      if (isVideo)
        (
          70,
          chip(
            Icons.timer_outlined,
            formatDuration(Duration(seconds: asset.duration)),
          ),
        ),
      if (asset.width > 0)
        (
          118,
          chip(
            Icons.aspect_ratio_rounded,
            '${asset.orientatedWidth} × ${asset.orientatedHeight}',
          ),
        ),
    ];

    // Smaller round buttons in a narrow window, so the title keeps room.
    final small = MediaQuery.sizeOf(context).width < 360;
    final buttonSize = small ? 38.0 : 44.0;
    // One shared blur for the whole bar.
    return GlassGroup(
      child: Row(
        children: [
          GlassIconButton(
            icon: Icons.arrow_back_rounded,
            size: buttonSize,
            onPressed: onBack,
          ),
          SizedBox(width: small ? 6 : 10),
          Expanded(
            child: Glass(
              radius: 22,
              padding: const EdgeInsets.symmetric(horizontal: 14),
              child: LayoutBuilder(
                builder: (context, box) {
                  // Keep about 140 px for the title and 64 for the counter.
                  // In a very narrow window the counter goes too.
                  final showPosition = box.maxWidth >= 200;
                  var budget = box.maxWidth - 140 - (showPosition ? 64 : 0);
                  final shown = <Widget>[];
                  for (final (width, widget) in details) {
                    if (width > budget) break;
                    budget -= width;
                    shown.add(widget);
                  }
                  return SizedBox(
                    height: 44,
                    child: Row(
                      children: [
                        Icon(
                          isVideo
                              ? Icons.play_circle_outline_rounded
                              : Icons.image_outlined,
                          size: 17,
                          color: context.accent,
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: FutureBuilder<String>(
                            future: asset.titleAsync,
                            initialData: asset.title,
                            builder: (context, snap) => Text(
                              (snap.data?.isNotEmpty ?? false)
                                  ? snap.data!
                                  : (isVideo ? 'Video' : 'Photo'),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                color: context.onGlass,
                                fontWeight: FontWeight.w700,
                                fontSize: 15,
                              ),
                            ),
                          ),
                        ),
                        ...shown,
                        if (showPosition)
                          Container(
                            margin: const EdgeInsets.only(left: 12),
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: context.accent.withValues(alpha: 0.18),
                              borderRadius: BorderRadius.circular(10),
                            ),
                            child: Text(
                              position,
                              style: TextStyle(
                                color: context.onGlass,
                                fontSize: 11.5,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                      ],
                    ),
                  );
                },
              ),
            ),
          ),
          SizedBox(width: small ? 6 : 10),
          Column(
            children: [
              GlassIconButton(
                icon: favorite
                    ? Icons.favorite_rounded
                    : Icons.favorite_border_rounded,
                active: favorite,
                tooltip: 'Favorite',
                size: buttonSize,
                onPressed: onFavorite,
              ),
            ],
          ),
          SizedBox(width: small ? 4 : 8),
          menu,
        ],
      ),
    );
  }
}

/// Floating glass strip of every item; the current one is wider and
/// highlighted, and the strip keeps it in the middle.
class _TimelineStrip extends StatefulWidget {
  const _TimelineStrip({
    required this.items,
    required this.index,
    required this.onTap,
  });

  final List<AssetEntity> items;
  final int index;
  final ValueChanged<int> onTap;

  @override
  State<_TimelineStrip> createState() => _TimelineStripState();
}

class _TimelineStripState extends State<_TimelineStrip> {
  static const _thumb = 40.0;
  static const _current = 58.0;
  static const _gap = 4.0;
  final _scroll = ScrollController();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _center(jump: true));
  }

  @override
  void didUpdateWidget(_TimelineStrip old) {
    super.didUpdateWidget(old);
    if (old.index != widget.index) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _center());
    }
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  void _center({bool jump = false}) {
    if (!_scroll.hasClients) return;
    final view = _scroll.position.viewportDimension;
    final target = (widget.index * (_thumb + _gap) + _current / 2 - view / 2)
        .clamp(0.0, _scroll.position.maxScrollExtent);
    if (jump) {
      _scroll.jumpTo(target);
    } else {
      _scroll.animateTo(
        target,
        duration: const Duration(milliseconds: 280),
        curve: Curves.easeOutCubic,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return Glass(
      radius: 20,
      padding: const EdgeInsets.all(6),
      child: SizedBox(
        height: _stripHeight - 16,
        child: LayoutBuilder(
          builder: (context, box) {
            final side = (box.maxWidth / 2 - _current / 2).clamp(0.0, 9999.0);
            return ListView.builder(
              controller: _scroll,
              scrollDirection: Axis.horizontal,
              padding: EdgeInsets.symmetric(horizontal: side),
              itemCount: widget.items.length,
              itemBuilder: (context, i) {
                final selected = i == widget.index;
                final asset = widget.items[i];
                return GestureDetector(
                  onTap: () => widget.onTap(i),
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 220),
                    curve: Curves.easeOutCubic,
                    width: selected ? _current : _thumb,
                    margin: const EdgeInsets.only(right: _gap),
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        // The picture shrinks a little inside an accent
                        // ring when selected; the radii match the ring.
                        AnimatedPadding(
                          duration: const Duration(milliseconds: 220),
                          curve: Curves.easeOutCubic,
                          padding: EdgeInsets.all(selected ? 3.5 : 0),
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(
                              selected ? 8 : 10,
                            ),
                            child: Image(
                              image: squareThumb(asset, size: 160),
                              fit: BoxFit.cover,
                              gaplessPlayback: true,
                            ),
                          ),
                        ),
                        IgnorePointer(
                          child: AnimatedOpacity(
                            duration: const Duration(milliseconds: 220),
                            opacity: selected ? 1 : 0,
                            child: DecoratedBox(
                              decoration: BoxDecoration(
                                borderRadius: BorderRadius.circular(11.5),
                                border: Border.all(
                                  color: context.accent,
                                  width: 2,
                                ),
                              ),
                            ),
                          ),
                        ),
                        if (asset.type == AssetType.video)
                          const Align(
                            alignment: Alignment.bottomRight,
                            child: Padding(
                              padding: EdgeInsets.all(5),
                              child: Icon(
                                Icons.play_arrow_rounded,
                                size: 14,
                                color: Colors.white,
                                shadows: [
                                  Shadow(blurRadius: 4, color: Colors.black54),
                                ],
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                );
              },
            );
          },
        ),
      ),
    );
  }
}

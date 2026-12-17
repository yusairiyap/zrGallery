import 'dart:async';
import 'dart:math';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../data/own_folders.dart';
import '../models/collage.dart';
import '../models/collage_layouts.dart';
import '../widgets/collage_view.dart';
import '../widgets/glass.dart';
import '../widgets/media.dart';
import 'asset_picker.dart';

/// The live collage: photos and videos side by side, playing at the same
/// time. Drag the white handles to resize, long-press a tile and drop it on
/// another to swap, pinch inside a tile to zoom, tap a video to hear it.
///
/// The screen is immersive: the collage fills the screen edge to edge and
/// the top bar and the floating tools fade away after a few idle seconds.
/// Any touch brings them back.
class CollageScreen extends StatefulWidget {
  const CollageScreen({super.key, this.ids = const [], this.preset});

  final List<String> ids;
  final CollagePreset? preset;

  static Future<void> open(
    BuildContext context, {
    List<String> ids = const [],
    CollagePreset? preset,
  }) {
    return Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => CollageScreen(ids: ids, preset: preset),
      ),
    );
  }

  @override
  State<CollageScreen> createState() => _CollageScreenState();
}

class _CollageScreenState extends State<CollageScreen> {
  CollageNode? _root;
  CollageStyle _style = const CollageStyle();
  bool _editing = true;
  bool _stillFrames = false;
  bool _exporting = false;
  CollageNode? _unmuted;

  /// The video tile showing its seek bar. A tap on it again, or anywhere
  /// else on the collage, hides it.
  CollageNode? _controls;

  /// Set when a tap on the collage was already used by a video tile or its
  /// controls, so the same tap doesn't also show or hide the bars.
  bool _tapUsed = false;
  String? _presetId;
  String _name = 'New collage';
  String? _folderId;
  final _canvasKey = GlobalKey();

  bool _bars = true;
  Timer? _idle;
  static const _idleDelay = Duration(seconds: 3);

  @override
  void initState() {
    super.initState();
    final preset = widget.preset;
    if (preset != null) {
      _root = preset.root.clone();
      _style = preset.style;
      _presetId = preset.id;
      _name = preset.name;
      _folderId = preset.folderId;
      _editing = false;
    } else if (widget.ids.isNotEmpty) {
      _root = CollageNode.balanced(widget.ids, Axis.vertical);
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _poke();
    });
  }

  @override
  void dispose() {
    _idle?.cancel();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  /// Shows the bars and restarts the idle timer.
  void _poke() {
    _idle?.cancel();
    if (!_bars) {
      setState(() => _bars = true);
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    }
    _idle = Timer(_idleDelay, () {
      if (!mounted || _root == null || _exporting) return;
      // Sheets and dialogs keep the bars up.
      if (!(ModalRoute.of(context)?.isCurrent ?? true)) return _poke();
      setState(() => _bars = false);
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
    });
  }

  /// Hides the bars at once and keeps them hidden until the next tap.
  void _hideBars() {
    _idle?.cancel();
    if (!_bars) return;
    setState(() => _bars = false);
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  }

  // A quick touch on the collage (not a drag or pinch) toggles the bars.
  final Map<int, Offset> _downs = {};
  bool _wasGesture = false;
  DateTime _downAt = DateTime.now();

  void _canvasDown(PointerDownEvent e) {
    if (_downs.isEmpty) {
      _wasGesture = false;
      _tapUsed = false;
      _downAt = DateTime.now();
    } else {
      _wasGesture = true; // second finger: a pinch, not a tap
    }
    _downs[e.pointer] = e.position;
  }

  void _canvasMove(PointerMoveEvent e) {
    final start = _downs[e.pointer];
    if (start != null && (e.position - start).distance > 12) {
      _wasGesture = true;
    }
  }

  void _canvasUp(PointerUpEvent e) {
    _downs.remove(e.pointer);
    if (_downs.isNotEmpty || _wasGesture || _root == null) return;
    if (DateTime.now().difference(_downAt) >
        const Duration(milliseconds: 350)) {
      return;
    }
    // A tile's own tap runs after this pointer event, so decide once the
    // event has been handled.
    scheduleMicrotask(() {
      if (!mounted || _tapUsed) return;
      if (_controls != null) {
        setState(() => _controls = null);
        return;
      }
      _bars ? _hideBars() : _poke();
    });
  }

  void _onTileTap(CollageNode leaf, bool isVideo) {
    if (!isVideo) return;
    _tapUsed = true;
    setState(() {
      if (identical(_controls, leaf)) {
        _controls = null;
      } else {
        _controls = leaf;
        _unmuted = leaf;
      }
    });
  }

  void _canvasCancel(PointerCancelEvent e) {
    _downs.remove(e.pointer);
    _wasGesture = true;
  }

  Axis get _rootAxis {
    final size = MediaQuery.sizeOf(context);
    final aspect = _style.aspect == 0
        ? size.width / size.height
        : _style.aspect;
    return aspect >= 1 ? Axis.horizontal : Axis.vertical;
  }

  Future<void> _add() async {
    final picked = await AssetPicker.pick(
      context,
      title: 'Add to collage',
      multiple: true,
    );
    if (picked.isEmpty || !mounted) return;
    setState(() {
      for (final a in picked) {
        _root = CollageNode.add(_root, a.id, _rootAxis);
      }
    });
  }

  void _remove(CollageNode leaf) {
    setState(() {
      if (identical(_unmuted, leaf)) _unmuted = null;
      if (identical(_controls, leaf)) _controls = null;
      _root = CollageNode.remove(_root!, leaf);
    });
  }

  /// Shuffles which item sits in which tile, keeping the layout.
  void _shuffle() {
    final root = _root;
    if (root == null) return;
    final ids = root.ids..shuffle(Random());
    setState(() {
      _unmuted = null;
      _controls = null;
      root.fillWith(ids);
    });
  }

  void _openLayouts() {
    final root = _root;
    if (root == null) return;
    final ids = root.ids;
    final layouts = CollageLayouts.forItems(ids);
    showModalBottomSheet(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (sheet) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Glass(
            strong: true,
            radius: 28,
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Layouts for ${ids.length} items',
                  style: Theme.of(sheet).textTheme.titleMedium
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 4),
                Text(
                  'You can still drag the lines after picking one',
                  style: TextStyle(color: sheet.onGlassMuted, fontSize: 12),
                ),
                const SizedBox(height: 12),
                SizedBox(
                  height: 112,
                  child: ListView.separated(
                    scrollDirection: Axis.horizontal,
                    itemCount: layouts.length,
                    separatorBuilder: (_, _) => const SizedBox(width: 10),
                    itemBuilder: (context, i) => GestureDetector(
                      onTap: () {
                        Navigator.pop(sheet);
                        setState(() {
                          _unmuted = null;
                          _controls = null;
                          _root = layouts[i];
                        });
                      },
                      child: _LayoutThumb(
                        node: layouts[i],
                        aspect: _style.aspect == 0 ? 0.62 : _style.aspect,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _rotate() {
    void flip(CollageNode n) {
      if (n.isLeaf) return;
      n.axis = n.axis == Axis.horizontal ? Axis.vertical : Axis.horizontal;
      flip(n.first!);
      flip(n.second!);
    }

    final root = _root;
    if (root == null) return;
    setState(() => flip(root));
  }

  /// Saves the collage. A collage that was opened from the saved list
  /// offers to update it, keep a copy as a new collage, or save an image.
  Future<void> _save() async {
    if (_root == null) return;
    if (_presetId == null) {
      final name = await _askName(_name);
      if (name != null) _store(name: name, asNew: true);
      return;
    }
    final choice = await showModalBottomSheet<String>(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (sheet) {
        Widget option(String id, IconData icon, String title, String sub) =>
            ListTile(
              leading: Icon(icon),
              title: Text(title),
              subtitle: Text(
                sub,
                style: TextStyle(color: sheet.onGlassMuted, fontSize: 12),
              ),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(16),
              ),
              onTap: () => Navigator.pop(sheet, id),
            );
        return SafeArea(
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Glass(
              strong: true,
              radius: 28,
              padding: const EdgeInsets.fromLTRB(8, 16, 8, 8),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    child: Text(
                      'Save "$_name"',
                      style: Theme.of(sheet).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ),
                  const SizedBox(height: 8),
                  option(
                    'update',
                    Icons.save_rounded,
                    'Save changes',
                    'Update this collage',
                  ),
                  option(
                    'copy',
                    Icons.library_add_rounded,
                    'Save as a new collage',
                    'Keep the original as it was',
                  ),
                  option(
                    'image',
                    Icons.image_rounded,
                    'Save as image',
                    'PNG in your Collages album',
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
    if (!mounted || choice == null) return;
    switch (choice) {
      case 'update':
        _store(name: _name, asNew: false);
      case 'copy':
        final name = await _askName('$_name copy');
        if (name != null) _store(name: name, asNew: true);
      case 'image':
        await _export();
    }
  }

  Future<String?> _askName(String initial) async {
    final controller = TextEditingController(text: initial);
    final name = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Save collage'),
        content: TextField(
          controller: controller,
          autofocus: true,
          decoration: const InputDecoration(labelText: 'Name'),
          onSubmitted: (v) => Navigator.pop(context, v),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, controller.text),
            child: const Text('Save'),
          ),
        ],
      ),
    );
    if (name == null || !mounted) return null;
    return name.trim().isEmpty ? 'Collage' : name.trim();
  }

  void _store({required String name, required bool asNew}) {
    final root = _root;
    if (root == null || !mounted) return;
    final settings = AppScope.read(context);
    final preset = CollagePreset.create(name, root, _style);
    final saved = asNew || _presetId == null
        ? CollagePreset(
            id: preset.id,
            name: preset.name,
            root: preset.root,
            style: preset.style,
            createdAt: preset.createdAt,
            folderId: _folderId,
          )
        : CollagePreset(
            id: _presetId!,
            name: preset.name,
            root: preset.root,
            style: preset.style,
            createdAt: DateTime.now(),
            folderId: _folderId,
          );
    settings.saveCollage(saved);
    setState(() {
      _presetId = saved.id;
      _name = saved.name;
    });
    showGlassToast(context, 'Saved "${saved.name}"');
  }

  /// Renders the collage to a PNG and saves it to the Collages folder
  /// (Pictures/zrGallery/Collages), which also shows under My albums.
  /// Videos are exported as their cover frame.
  Future<void> _export() async {
    final root = _root;
    if (root == null || _exporting) return;
    final settings = AppScope.read(context);
    setState(() => _exporting = true);
    try {
      // Make sure every tile's still image is decoded before the snapshot.
      for (final id in root.ids) {
        final asset = await MediaRepository.instance.byId(id);
        if (asset != null && mounted) {
          await precacheImage(thumbProvider(asset, size: 1400), context);
        }
      }
      setState(() => _stillFrames = true);
      await WidgetsBinding.instance.endOfFrame;
      await Future<void>.delayed(const Duration(milliseconds: 120));
      final boundary =
          _canvasKey.currentContext!.findRenderObject()
              as RenderRepaintBoundary;
      final image = await boundary.toImage(pixelRatio: 3);
      final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
      image.dispose();
      if (bytes == null) throw StateError('No image data');
      await OwnFolders.save(
        settings,
        bytes.buffer.asUint8List(),
        filename:
            'zrGallery_collage_${DateTime.now().millisecondsSinceEpoch}.png',
        collage: true,
      );
      if (mounted) showGlassToast(context, 'Saved to the Collages album');
    } catch (e) {
      if (mounted) showGlassToast(context, 'Could not export: $e');
    } finally {
      if (mounted) {
        setState(() {
          _stillFrames = false;
          _exporting = false;
        });
      }
    }
  }

  void _openStyle() {
    showModalBottomSheet(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (sheet) => StatefulBuilder(
        builder: (sheet, setSheet) {
          void update(CollageStyle s) {
            setState(() => _style = s);
            setSheet(() {});
          }

          return SafeArea(
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Glass(
                strong: true,
                radius: 28,
                padding: const EdgeInsets.fromLTRB(20, 18, 20, 12),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Collage style',
                      style: Theme.of(sheet).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 10),
                    Text('Shape', style: TextStyle(color: sheet.onGlassMuted)),
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final (label, value) in const [
                          ('Fill', 0.0),
                          ('1:1', 1.0),
                          ('4:5', 0.8),
                          ('9:16', 9 / 16),
                          ('16:9', 16 / 9),
                        ])
                          ChoiceChip(
                            label: Text(label),
                            selected: _style.aspect == value,
                            onSelected: (_) =>
                                update(_style.copyWith(aspect: value)),
                          ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Background',
                      style: TextStyle(color: sheet.onGlassMuted),
                    ),
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final (label, value) in const [
                          ('Glass', 0),
                          ('Black', 1),
                          ('White', 2),
                          ('Accent', 3),
                        ])
                          ChoiceChip(
                            label: Text(label),
                            selected: _style.background == value,
                            onSelected: (_) =>
                                update(_style.copyWith(background: value)),
                          ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Spacing ${_style.gap.round()}',
                      style: TextStyle(color: sheet.onGlassMuted),
                    ),
                    Slider(
                      value: _style.gap,
                      max: 24,
                      onChanged: (v) => update(_style.copyWith(gap: v)),
                    ),
                    Text(
                      'Corners ${_style.radius.round()}',
                      style: TextStyle(color: sheet.onGlassMuted),
                    ),
                    Slider(
                      value: _style.radius,
                      max: 40,
                      onChanged: (v) => update(_style.copyWith(radius: v)),
                    ),
                  ],
                ),
              ),
            ),
          );
        },
      ),
    );
  }

  Color? _canvasColor(BuildContext context) => switch (_style.background) {
    1 => Colors.black,
    2 => Colors.white,
    3 => Theme.of(context).colorScheme.primaryContainer,
    _ => null,
  };

  @override
  Widget build(BuildContext context) {
    final padding = MediaQuery.paddingOf(context);
    final root = _root;
    final canvasColor = _canvasColor(context);

    Widget canvas = root == null
        ? Center(
            child: Glass(
              radius: 28,
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.dashboard_customize_rounded,
                    size: 48,
                    color: context.accent,
                  ),
                  const SizedBox(height: 10),
                  const Text('Add photos and videos to start'),
                  const SizedBox(height: 12),
                  FilledButton.icon(
                    onPressed: _add,
                    icon: const Icon(Icons.add_rounded),
                    label: const Text('Add items'),
                  ),
                ],
              ),
            ),
          )
        : RepaintBoundary(
            key: _canvasKey,
            child: Container(
              color:
                  canvasColor ??
                  (_stillFrames
                      ? Theme.of(context).scaffoldBackgroundColor
                      : Colors.transparent),
              padding: EdgeInsets.all(_style.gap),
              child: CollageView(
                node: root,
                style: _style,
                editing: _editing,
                stillFrames: _stillFrames,
                unmuted: _unmuted,
                onChanged: () => setState(() {}),
                onRemove: _remove,
                controlsFor: _controls,
                onTileTap: _onTileTap,
                onMuteTap: (leaf) => setState(
                  () => _unmuted = identical(_unmuted, leaf) ? null : leaf,
                ),
                onControlsTouch: () => _tapUsed = true,
              ),
            ),
          );
    if (root != null && _style.aspect > 0) {
      canvas = Center(
        child: AspectRatio(aspectRatio: _style.aspect, child: canvas),
      );
    }

    const fade = Duration(milliseconds: 320);
    final bars = _bars || root == null;
    // Any touch while the bars are up keeps them up a little longer.
    return Listener(
      behavior: HitTestBehavior.translucent,
      onPointerDown: (_) {
        if (_bars) _poke();
      },
      child: Scaffold(
        body: Stack(
          fit: StackFit.expand,
          children: [
            const AppBackdrop(),
            if (canvasColor != null) ColoredBox(color: canvasColor),
            // Edge to edge: the collage uses the whole screen and the bars
            // float over it.
            AnimatedPadding(
              duration: fade,
              curve: Curves.easeOutCubic,
              padding: root == null
                  ? EdgeInsets.fromLTRB(
                      8,
                      padding.top + 70,
                      8,
                      padding.bottom + 96,
                    )
                  : EdgeInsets.zero,
              child: Listener(
                behavior: HitTestBehavior.translucent,
                onPointerDown: _canvasDown,
                onPointerMove: _canvasMove,
                onPointerUp: _canvasUp,
                onPointerCancel: _canvasCancel,
                child: canvas,
              ),
            ),
            // Soft shade under the top bar so it reads on any photo.
            IgnorePointer(
              child: AnimatedOpacity(
                duration: fade,
                opacity: bars && root != null ? 1 : 0,
                child: Align(
                  alignment: Alignment.topCenter,
                  child: Container(
                    height: padding.top + 90,
                    decoration: const BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [Color(0x66000000), Color(0x00000000)],
                      ),
                    ),
                  ),
                ),
              ),
            ),
            AnimatedPositioned(
              duration: fade,
              curve: Curves.easeOutCubic,
              left: 12,
              right: 12,
              top: bars ? padding.top + 10 : -80,
              child: AnimatedOpacity(
                duration: fade,
                opacity: bars ? 1 : 0,
                child: IgnorePointer(
                  ignoring: !bars,
                  child: Row(
                    children: [
                      GlassIconButton(
                        icon: Icons.arrow_back_rounded,
                        onPressed: () => Navigator.maybePop(context),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          _name,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: root != null || canvasColor == Colors.black
                                ? Colors.white
                                : context.onGlass,
                            shadows: const [
                              Shadow(color: Colors.black54, blurRadius: 8),
                            ],
                            fontWeight: FontWeight.w800,
                            fontSize: 18,
                          ),
                        ),
                      ),
                      GlassIconButton(
                        icon: Icons.bookmark_add_rounded,
                        tooltip: 'Save collage',
                        onPressed: root == null ? null : _save,
                      ),
                      const SizedBox(width: 8),
                      GlassIconButton(
                        icon: _exporting
                            ? Icons.hourglass_top_rounded
                            : Icons.ios_share_rounded,
                        tooltip: 'Export as image',
                        onPressed: root == null ? null : _export,
                      ),
                    ],
                  ),
                ),
              ),
            ),
            AnimatedPositioned(
              duration: fade,
              curve: Curves.easeOutCubic,
              left: 0,
              right: 0,
              bottom: bars ? padding.bottom + 16 : -110,
              child: AnimatedOpacity(
                duration: fade,
                opacity: bars ? 1 : 0,
                child: IgnorePointer(
                  ignoring: !bars,
                  child: Center(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 10),
                      // Shrinks the whole bar a little if it still can't fit.
                      child: FittedBox(
                        fit: BoxFit.scaleDown,
                        child: Glass(
                          radius: 32,
                          strong: true,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 6,
                            vertical: 6,
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              _Tool(
                                icon: Icons.add_photo_alternate_rounded,
                                label: 'Add',
                                onTap: _add,
                              ),
                              _Tool(
                                icon: Icons.auto_awesome_mosaic_rounded,
                                label: 'Layout',
                                onTap: _openLayouts,
                              ),
                              _Tool(
                                icon: Icons.shuffle_rounded,
                                label: 'Shuffle',
                                onTap: _shuffle,
                              ),
                              _Tool(
                                icon: Icons.screen_rotation_alt_rounded,
                                label: 'Rotate',
                                onTap: _rotate,
                              ),
                              _Tool(
                                icon: Icons.palette_rounded,
                                label: 'Style',
                                onTap: _openStyle,
                              ),
                              _Tool(
                                icon: _editing
                                    ? Icons.check_rounded
                                    : Icons.edit_rounded,
                                label: _editing ? 'Done' : 'Edit',
                                active: _editing,
                                onTap: () =>
                                    setState(() => _editing = !_editing),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Small preview of a layout: one rounded box per tile.
class _LayoutThumb extends StatelessWidget {
  const _LayoutThumb({required this.node, required this.aspect});

  final CollageNode node;
  final double aspect;

  @override
  Widget build(BuildContext context) {
    return AspectRatio(
      aspectRatio: aspect.clamp(0.5, 1.8),
      child: Container(
        padding: const EdgeInsets.all(3),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(12),
          color: context.onGlass.withValues(alpha: 0.08),
          border: Border.all(
            color: context.onGlassMuted.withValues(alpha: 0.4),
          ),
        ),
        child: _box(context, node),
      ),
    );
  }

  Widget _box(BuildContext context, CollageNode n) {
    if (n.isLeaf) {
      return Padding(
        padding: const EdgeInsets.all(1.5),
        child: DecoratedBox(
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(5),
            gradient: LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [
                context.accent.withValues(alpha: 0.75),
                context.accent.withValues(alpha: 0.4),
              ],
            ),
          ),
        ),
      );
    }
    final a = (n.ratio * 1000).round().clamp(1, 999);
    return Flex(
      direction: n.axis!,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(flex: a, child: _box(context, n.first!)),
        Expanded(flex: 1000 - a, child: _box(context, n.second!)),
      ],
    );
  }
}

class _Tool extends StatelessWidget {
  const _Tool({
    required this.icon,
    required this.label,
    required this.onTap,
    this.active = false,
  });
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool active;

  @override
  Widget build(BuildContext context) {
    // In a narrow window the labels go and the buttons get tighter, so the
    // whole bar still fits on one line.
    final width = MediaQuery.sizeOf(context).width;
    final showLabel = width >= 430;
    final tool = InkWell(
      borderRadius: BorderRadius.circular(24),
      onTap: onTap,
      child: Container(
        padding: EdgeInsets.symmetric(
          horizontal: width < 330 ? 7 : 10,
          vertical: showLabel ? 6 : 10,
        ),
        decoration: BoxDecoration(
          color: active
              ? context.accent.withValues(alpha: 0.18)
              : Colors.transparent,
          borderRadius: BorderRadius.circular(24),
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, color: context.accent),
            if (showLabel) ...[
              const SizedBox(height: 2),
              Text(
                label,
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                  color: context.onGlass,
                ),
              ),
            ],
          ],
        ),
      ),
    );
    return showLabel ? tool : Tooltip(message: label, child: tool);
  }
}

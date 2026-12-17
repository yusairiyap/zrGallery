import 'dart:math';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';
import 'package:photo_manager/photo_manager.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../models/collage.dart';
import '../widgets/collage_view.dart';
import '../widgets/glass.dart';
import '../widgets/media.dart';
import 'asset_picker.dart';

/// The live collage: photos and videos side by side, playing at the same
/// time. Drag the white handles to resize, long-press a tile and drop it on
/// another to swap, pinch inside a tile to zoom, tap a video to hear it.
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
  String? _presetId;
  String _name = 'New collage';
  final _canvasKey = GlobalKey();

  @override
  void initState() {
    super.initState();
    final preset = widget.preset;
    if (preset != null) {
      _root = preset.root.clone();
      _style = preset.style;
      _presetId = preset.id;
      _name = preset.name;
      _editing = false;
    } else if (widget.ids.isNotEmpty) {
      _root = CollageNode.balanced(widget.ids, Axis.vertical);
    }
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
      _root = CollageNode.remove(_root!, leaf);
    });
  }

  void _shuffle() {
    final ids = _root?.ids ?? const <String>[];
    if (ids.isEmpty) return;
    final random = Random();
    ids.shuffle(random);
    setState(() {
      _unmuted = null;
      _root = CollageNode.balanced(
        ids,
        random.nextBool() ? Axis.horizontal : Axis.vertical,
      );
    });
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

  Future<void> _save() async {
    final root = _root;
    if (root == null) return;
    final controller = TextEditingController(text: _name);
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
    if (name == null || !mounted) return;
    final settings = AppScope.read(context);
    final preset = CollagePreset.create(
      name.trim().isEmpty ? 'Collage' : name.trim(),
      root,
      _style,
    );
    final saved = _presetId == null
        ? preset
        : CollagePreset(
            id: _presetId!,
            name: preset.name,
            root: preset.root,
            style: preset.style,
            createdAt: DateTime.now(),
          );
    settings.saveCollage(saved);
    setState(() {
      _presetId = saved.id;
      _name = saved.name;
    });
    showGlassToast(context, 'Saved "${saved.name}"');
  }

  /// Renders the collage to a PNG and saves it to Pictures/zrGallery.
  /// Videos are exported as their cover frame.
  Future<void> _export() async {
    final root = _root;
    if (root == null || _exporting) return;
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
      await PhotoManager.editor.saveImage(
        bytes.buffer.asUint8List(),
        filename:
            'zrGallery_collage_${DateTime.now().millisecondsSinceEpoch}.png',
        relativePath: 'Pictures/zrGallery',
      );
      if (mounted) showGlassToast(context, 'Saved to Pictures/zrGallery');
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
                onTileTap: (leaf) => setState(
                  () => _unmuted = identical(_unmuted, leaf) ? null : leaf,
                ),
              ),
            ),
          );
    if (root != null && _style.aspect > 0) {
      canvas = Center(
        child: AspectRatio(aspectRatio: _style.aspect, child: canvas),
      );
    }

    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          const AppBackdrop(),
          if (canvasColor != null) ColoredBox(color: canvasColor),
          Padding(
            padding: EdgeInsets.fromLTRB(
              8,
              padding.top + 70,
              8,
              padding.bottom + 96,
            ),
            child: canvas,
          ),
          Positioned(
            left: 12,
            right: 12,
            top: padding.top + 10,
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
                      color: canvasColor == Colors.black
                          ? Colors.white
                          : context.onGlass,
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
          Positioned(
            left: 0,
            right: 0,
            bottom: padding.bottom + 16,
            child: Center(
              child: Glass(
                radius: 32,
                strong: true,
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 6),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    _Tool(
                      icon: Icons.add_photo_alternate_rounded,
                      label: 'Add',
                      onTap: _add,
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
                      icon: _editing ? Icons.check_rounded : Icons.edit_rounded,
                      label: _editing ? 'Done' : 'Edit',
                      active: _editing,
                      onTap: () => setState(() => _editing = !_editing),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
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
    return InkWell(
      borderRadius: BorderRadius.circular(24),
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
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
        ),
      ),
    );
  }
}

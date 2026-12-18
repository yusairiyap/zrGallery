import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import 'glass.dart';

/// One line in a [showGlassMenu] menu.
sealed class GlassMenuEntry {
  const GlassMenuEntry();
}

/// A tappable row: a tinted icon tile, a label and an optional tick.
class GlassMenuItem extends GlassMenuEntry {
  const GlassMenuItem({
    required this.icon,
    required this.label,
    required this.onTap,
    this.subtitle,
    this.checked = false,
    this.danger = false,
    this.enabled = true,
  });

  final IconData icon;
  final String label;
  final String? subtitle;
  final VoidCallback onTap;
  final bool checked;
  final bool danger;
  final bool enabled;
}

/// A thin line between groups of rows.
class GlassMenuDivider extends GlassMenuEntry {
  const GlassMenuDivider();
}

/// A small heading over a group of rows.
class GlassMenuHeader extends GlassMenuEntry {
  const GlassMenuHeader(this.label);
  final String label;
}

/// A row of pill choices, like playback speed. Picking one keeps the menu
/// open so the change can be seen.
class GlassMenuChoices extends GlassMenuEntry {
  const GlassMenuChoices({
    required this.icon,
    required this.label,
    required this.options,
    required this.selected,
    required this.onSelect,
  });

  final IconData icon;
  final String label;
  final List<String> options;
  final int selected;
  final ValueChanged<int> onSelect;
}

/// Opens a frosted menu that grows out of [anchor]'s corner. [anchor] is
/// the context of the button that opened it.
Future<void> showGlassMenu(
  BuildContext anchor, {
  required List<GlassMenuEntry> entries,
}) {
  final box = anchor.findRenderObject() as RenderBox?;
  final overlay =
      Navigator.of(anchor).overlay?.context.findRenderObject() as RenderBox?;
  var rect = Rect.zero;
  if (box != null && box.hasSize) {
    final topLeft = box.localToGlobal(Offset.zero, ancestor: overlay);
    rect = topLeft & box.size;
  }
  return Navigator.of(anchor).push(
    _GlassMenuRoute(
      anchor: rect,
      entries: entries,
      barrierLabel: MaterialLocalizations.of(anchor).modalBarrierDismissLabel,
      capturedThemes: InheritedTheme.capture(
        from: anchor,
        to: Navigator.of(anchor).context,
      ),
    ),
  );
}

/// A round glass button that opens a [showGlassMenu] menu.
class GlassMenuButton extends StatelessWidget {
  const GlassMenuButton({
    super.key,
    required this.entries,
    this.icon = Icons.more_horiz_rounded,
    this.tooltip,
    this.size = 44,
  });

  final List<GlassMenuEntry> Function() entries;
  final IconData icon;
  final String? tooltip;
  final double size;

  @override
  Widget build(BuildContext context) => Builder(
    builder: (button) => GlassIconButton(
      icon: icon,
      tooltip: tooltip,
      size: size,
      onPressed: () => showGlassMenu(button, entries: entries()),
    ),
  );
}

class _GlassMenuRoute extends PopupRoute<void> {
  _GlassMenuRoute({
    required this.anchor,
    required this.entries,
    required this.barrierLabel,
    required this.capturedThemes,
  });

  final Rect anchor;
  final List<GlassMenuEntry> entries;
  final CapturedThemes capturedThemes;

  @override
  final String barrierLabel;

  @override
  Color? get barrierColor => const Color(0x14000000);

  @override
  bool get barrierDismissible => true;

  @override
  Duration get transitionDuration => const Duration(milliseconds: 220);

  @override
  Duration get reverseTransitionDuration => const Duration(milliseconds: 150);

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    final media = MediaQuery.of(context);
    final size = media.size;
    final pad = media.padding;
    const width = 264.0;
    // Open on the side of the screen the button is on, below it if there
    // is room, otherwise above.
    final right = anchor.center.dx > size.width / 2;
    final below = anchor.center.dy < size.height * 0.55;
    final left = right
        ? (anchor.right - width).clamp(8.0, size.width - width - 8)
        : anchor.left.clamp(8.0, size.width - width - 8);
    final maxHeight = below
        ? size.height - anchor.bottom - pad.bottom - 16
        : anchor.top - pad.top - 16;
    final alignment = switch ((right, below)) {
      (true, true) => Alignment.topRight,
      (false, true) => Alignment.topLeft,
      (true, false) => Alignment.bottomRight,
      (false, false) => Alignment.bottomLeft,
    };
    final curved = CurvedAnimation(
      parent: animation,
      curve: Curves.easeOutCubic,
      reverseCurve: Curves.easeInCubic,
    );
    // The blur is full strength from the first frame and the panel grows
    // out of the button; only the rows fade in. Fading the whole panel
    // showed it clear first and frosted a moment later.
    final panel = ScaleTransition(
      alignment: alignment,
      scale: Tween(begin: 0.6, end: 1.0).animate(curved),
      child: FadeTransition(
        // Opening: solid within the first few milliseconds. Closing: a
        // normal fade out.
        opacity: CurvedAnimation(
          parent: animation,
          curve: const Interval(0, 0.08),
          reverseCurve: Curves.easeInCubic,
        ),
        child: SizedBox(
          width: width,
          child: ConstrainedBox(
            constraints: BoxConstraints(maxHeight: maxHeight.clamp(160, 640)),
            child: Glass(
              strong: true,
              radius: 22,
              // A denser tint than other glass, so the menu reads clearly
              // over busy photos.
              child: Material(
                color: Theme.of(context).brightness == Brightness.dark
                    ? const Color(0x8C16151E)
                    : const Color(0x4DFFFFFF),
                child: FadeTransition(
                  opacity: CurvedAnimation(
                    parent: animation,
                    curve: const Interval(0.25, 1, curve: Curves.easeOut),
                    reverseCurve: const Interval(0.99, 1),
                  ),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.symmetric(vertical: 6),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        for (final e in entries) _GlassMenuRow(entry: e),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    return capturedThemes.wrap(
      Stack(
        children: [
          Positioned(
            left: left,
            top: below ? anchor.bottom + 8 : null,
            bottom: below ? null : size.height - anchor.top + 8,
            child: panel,
          ),
        ],
      ),
    );
  }
}

class _GlassMenuRow extends StatefulWidget {
  const _GlassMenuRow({required this.entry});

  final GlassMenuEntry entry;

  @override
  State<_GlassMenuRow> createState() => _GlassMenuRowState();
}

class _GlassMenuRowState extends State<_GlassMenuRow> {
  int? _picked;

  @override
  Widget build(BuildContext context) {
    final e = widget.entry;
    return switch (e) {
      GlassMenuDivider() => Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 5),
        child: Divider(
          height: 1,
          thickness: 1,
          color: context.onGlassMuted.withValues(alpha: 0.18),
        ),
      ),
      GlassMenuHeader(:final label) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
        child: Text(
          label.toUpperCase(),
          style: TextStyle(
            fontSize: 11,
            letterSpacing: 0.8,
            fontWeight: FontWeight.w700,
            color: context.onGlassMuted,
          ),
        ),
      ),
      GlassMenuItem() => _item(context, e),
      GlassMenuChoices() => _choices(context, e),
    };
  }

  Widget _tile(BuildContext context, IconData icon, Color color) => Container(
    width: 32,
    height: 32,
    decoration: BoxDecoration(
      color: color.withValues(alpha: 0.16),
      borderRadius: BorderRadius.circular(10),
    ),
    child: Icon(icon, size: 18, color: color),
  );

  Widget _item(BuildContext context, GlassMenuItem e) {
    final color = e.danger ? const Color(0xFFFF5A5F) : context.accent;
    final text = e.danger ? color : context.onGlass;
    return Opacity(
      opacity: e.enabled ? 1 : 0.4,
      child: InkWell(
        onTap: e.enabled
            ? () {
                Navigator.of(context).pop();
                e.onTap();
              }
            : null,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(12, 7, 14, 7),
          child: Row(
            children: [
              _tile(context, e.icon, color),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      e.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: text,
                        fontWeight: FontWeight.w600,
                        fontSize: 14.5,
                      ),
                    ),
                    if (e.subtitle != null)
                      Text(
                        e.subtitle!,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: context.onGlassMuted,
                          fontSize: 12,
                        ),
                      ),
                  ],
                ),
              ),
              AnimatedOpacity(
                opacity: e.checked ? 1 : 0,
                duration: const Duration(milliseconds: 150),
                child: Icon(
                  Icons.check_rounded,
                  size: 20,
                  color: context.accent,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _choices(BuildContext context, GlassMenuChoices e) {
    final picked = _picked ?? e.selected;
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 7, 12, 9),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              _tile(context, e.icon, context.accent),
              const SizedBox(width: 12),
              Text(
                e.label,
                style: TextStyle(
                  color: context.onGlass,
                  fontWeight: FontWeight.w600,
                  fontSize: 14.5,
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (var i = 0; i < e.options.length; i++)
                GestureDetector(
                  onTap: () {
                    setState(() => _picked = i);
                    e.onSelect(i);
                  },
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 160),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 6,
                    ),
                    decoration: BoxDecoration(
                      color: i == picked
                          ? context.accent
                          : context.onGlassMuted.withValues(alpha: 0.12),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Text(
                      e.options[i],
                      style: TextStyle(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w700,
                        color: i == picked ? Colors.white : context.onGlass,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

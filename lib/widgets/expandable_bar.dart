import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';

/// A row of tool buttons for a floating panel. When they don't all fit,
/// the row shows what fits plus an arrow; tapping the arrow grows the
/// panel upward to show the rest, instead of making the row scroll.
class ExpandableBar extends StatefulWidget {
  const ExpandableBar({super.key, required this.children, this.itemWidth = 68});

  final List<Widget> children;

  /// Width given to each button, so rows line up.
  final double itemWidth;

  @override
  State<ExpandableBar> createState() => _ExpandableBarState();
}

class _ExpandableBarState extends State<ExpandableBar> {
  bool _open = false;

  Widget _slot(Widget child) => SizedBox(width: widget.itemWidth, child: child);

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) {
        final items = widget.children;
        final perRow = (box.maxWidth / widget.itemWidth).floor().clamp(
          2,
          items.length + 1,
        );
        if (items.length <= perRow) {
          return Row(
            mainAxisSize: MainAxisSize.min,
            children: [for (final c in items) _slot(c)],
          );
        }
        final first = items.take(perRow - 1).toList();
        final rest = items.skip(perRow - 1).toList();
        final toggle = _slot(
          _ToggleButton(
            open: _open,
            onTap: () => setState(() => _open = !_open),
          ),
        );
        final firstRow = Row(
          mainAxisSize: MainAxisSize.min,
          children: [for (final c in first) _slot(c), toggle],
        );
        return AnimatedSize(
          duration: const Duration(milliseconds: 280),
          curve: Curves.easeOutCubic,
          alignment: Alignment.bottomCenter,
          child: _open
              ? Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    SizedBox(
                      width: widget.itemWidth * perRow,
                      child: Wrap(
                        alignment: WrapAlignment.center,
                        runSpacing: 2,
                        children: [for (final c in rest) _slot(c)],
                      ),
                    ),
                    const SizedBox(height: 2),
                    firstRow,
                  ],
                )
              : firstRow,
        );
      },
    );
  }
}

class _ToggleButton extends StatelessWidget {
  const _ToggleButton({required this.open, required this.onTap});

  final bool open;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      borderRadius: BorderRadius.circular(24),
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 6),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            AnimatedRotation(
              turns: open ? 0.5 : 0,
              duration: const Duration(milliseconds: 260),
              curve: Curves.easeOutCubic,
              child: Icon(
                Icons.keyboard_arrow_up_rounded,
                color: context.accent,
              ),
            ),
            const SizedBox(height: 2),
            Text(
              open ? 'Less' : 'More',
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

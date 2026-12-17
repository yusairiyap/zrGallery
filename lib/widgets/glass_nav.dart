import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import 'glass.dart';

class NavItem {
  const NavItem(this.icon, this.selectedIcon, this.label);
  final IconData icon;
  final IconData selectedIcon;
  final String label;
}

/// Floating pill-shaped glass navigation. Horizontal on phones (bottom),
/// vertical on tablets (left side). The selected item grows to show its label.
class GlassNav extends StatelessWidget {
  const GlassNav({
    super.key,
    required this.items,
    required this.index,
    required this.onChanged,
    this.vertical = false,
  });

  final List<NavItem> items;
  final int index;
  final ValueChanged<int> onChanged;
  final bool vertical;

  @override
  Widget build(BuildContext context) {
    // In a narrow window the selected label hides and the buttons tighten.
    final width = MediaQuery.sizeOf(context).width;
    final compact = !vertical && width < 340;
    final children = [
      for (var i = 0; i < items.length; i++)
        _NavButton(
          item: items[i],
          selected: i == index,
          vertical: vertical,
          compact: compact,
          onTap: () => onChanged(i),
        ),
    ];
    return Glass(
      radius: 34,
      blur: 26,
      strong: true,
      padding: const EdgeInsets.all(6),
      child: vertical
          ? Column(mainAxisSize: MainAxisSize.min, children: children)
          : Row(mainAxisSize: MainAxisSize.min, children: children),
    );
  }
}

class _NavButton extends StatelessWidget {
  const _NavButton({
    required this.item,
    required this.selected,
    required this.vertical,
    required this.onTap,
    this.compact = false,
  });

  final NavItem item;
  final bool selected;
  final bool vertical;
  final bool compact;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final accent = context.accent;
    final color = selected ? accent : context.onGlassMuted;
    final label = Text(
      item.label,
      maxLines: 1,
      overflow: TextOverflow.fade,
      softWrap: false,
      style: TextStyle(
        color: color,
        fontWeight: FontWeight.w700,
        fontSize: vertical ? 11 : 13,
      ),
    );
    return Semantics(
      selected: selected,
      button: true,
      label: item.label,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 280),
          curve: Curves.easeOutCubic,
          margin: const EdgeInsets.all(2),
          padding: vertical
              ? const EdgeInsets.symmetric(horizontal: 10, vertical: 12)
              : EdgeInsets.symmetric(
                  horizontal: compact ? 12 : (selected ? 18 : 14),
                  vertical: 12,
                ),
          decoration: BoxDecoration(
            color: selected
                ? accent.withValues(alpha: context.isDark ? 0.22 : 0.16)
                : Colors.transparent,
            borderRadius: BorderRadius.circular(28),
          ),
          child: vertical
              ? Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      selected ? item.selectedIcon : item.icon,
                      color: color,
                      size: 24,
                    ),
                    const SizedBox(height: 4),
                    label,
                  ],
                )
              : Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      selected ? item.selectedIcon : item.icon,
                      color: color,
                      size: 24,
                    ),
                    AnimatedSize(
                      duration: const Duration(milliseconds: 280),
                      curve: Curves.easeOutCubic,
                      child: selected && !compact
                          ? Padding(
                              padding: const EdgeInsets.only(left: 8),
                              child: label,
                            )
                          : const SizedBox.shrink(),
                    ),
                  ],
                ),
        ),
      ),
    );
  }
}

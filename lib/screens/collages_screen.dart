import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import '../data/app_settings.dart';
import '../models/collage.dart';
import '../widgets/album_card.dart';
import '../widgets/collage_view.dart';
import '../widgets/glass.dart';
import 'collage_screen.dart';
import 'home_shell.dart';

/// Third tab: saved collages ("presets") with live previews.
class CollagesScreen extends StatelessWidget {
  const CollagesScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final presets = settings.collages;
    return LayoutBuilder(
      builder: (context, box) {
        final columns = (box.maxWidth / 200).floor().clamp(2, 6);
        return CustomScrollView(
          slivers: [
            SliverToBoxAdapter(
              child: PageTitle(
                title: 'Collages',
                subtitle: presets.isEmpty
                    ? 'Select items in any album, then tap Collage'
                    : '${presets.length} saved',
                actions: [
                  GlassIconButton(
                    icon: Icons.add_rounded,
                    tooltip: 'New collage',
                    onPressed: () => CollageScreen.open(context),
                  ),
                ],
              ),
            ),
            if (presets.isEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Glass(
                    radius: 28,
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      children: [
                        Icon(
                          Icons.dashboard_customize_rounded,
                          size: 52,
                          color: context.accent,
                        ),
                        const SizedBox(height: 12),
                        const Text(
                          'Live collages play photos and videos together. '
                          'Drag the handles to resize, long-press a tile to swap it, '
                          'and save layouts you like here.',
                          textAlign: TextAlign.center,
                        ),
                        const SizedBox(height: 16),
                        FilledButton.icon(
                          onPressed: () => CollageScreen.open(context),
                          icon: const Icon(Icons.add_rounded),
                          label: const Text('New collage'),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            SliverPadding(
              padding: EdgeInsets.fromLTRB(16, 0, 16, navClearance(context)),
              sliver: SliverGrid.builder(
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: columns,
                  mainAxisSpacing: 14,
                  crossAxisSpacing: 14,
                  childAspectRatio: 0.72,
                ),
                itemCount: presets.length,
                itemBuilder: (context, i) => _PresetCard(preset: presets[i]),
              ),
            ),
          ],
        );
      },
    );
  }
}

class _PresetCard extends StatelessWidget {
  const _PresetCard({required this.preset});
  final CollagePreset preset;

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.read(context);
    final style = preset.style.copyWith(
      gap: preset.style.gap / 2,
      radius: preset.style.radius / 2,
    );
    return GestureDetector(
      onTap: () => CollageScreen.open(context, preset: preset),
      onLongPress: () async {
        final delete = await showDialog<bool>(
          context: context,
          builder: (context) => AlertDialog(
            title: Text('Delete "${preset.name}"?'),
            content: const Text(
              'Only the saved layout is deleted, '
              'not your photos.',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: const Text('Keep'),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(context, true),
                child: const Text('Delete'),
              ),
            ],
          ),
        );
        if (delete == true) settings.deleteCollage(preset.id);
      },
      child: Glass(
        radius: 24,
        padding: const EdgeInsets.all(8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: CollageView(
                node: preset.root,
                style: style,
                interactive: false,
                onChanged: () {},
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(6, 8, 6, 2),
              child: Text(
                preset.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  color: context.onGlass,
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(6, 0, 6, 4),
              child: Text(
                '${preset.root.ids.length} items',
                style: TextStyle(fontSize: 12, color: context.onGlassMuted),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

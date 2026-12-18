import 'package:material_ui/material_ui.dart';

import '../core/layout.dart';
import '../data/app_settings.dart';
import '../data/media_repository.dart';
import '../widgets/album_card.dart';
import 'album_screen.dart';
import 'home_shell.dart';

/// Second tab: albums the app builds for you.
class SmartAlbumsScreen extends StatelessWidget {
  const SmartAlbumsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = AppScope.of(context);
    final albums = [
      AlbumSource.recent(),
      AlbumSource.videos(),
      AlbumSource.screenshots(),
      AlbumSource.favorites(settings),
      AlbumSource.collages(settings),
      AlbumSource.snaps(settings),
    ];
    return LayoutBuilder(
      builder: (context, box) {
        final flat = settings.flatGrid;
        final columns = albumColumns(box.maxWidth, flat: flat);
        return CustomScrollView(
          slivers: [
            const SliverToBoxAdapter(
              child: PageTitle(title: 'Smart albums', subtitle: 'Newest first'),
            ),
            SliverPadding(
              padding: albumGridPadding(
                flat: flat,
                bottom: navClearance(context),
              ),
              sliver: SliverGrid.builder(
                gridDelegate: albumGridDelegate(
                  flat: flat,
                  columns: columns,
                  width: box.maxWidth,
                ),
                itemCount: albums.length,
                itemBuilder: (context, i) => AlbumCard(
                  // A new key when favourites change refreshes the count.
                  key: ValueKey(
                    '${albums[i].id}-${settings.favorites.length}-'
                    '${settings.collageFolderId}-${settings.snapFolderId}',
                  ),
                  source: albums[i],
                  onTap: () => Navigator.of(context).push(
                    MaterialPageRoute(
                      builder: (_) => AlbumScreen(source: albums[i]),
                    ),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

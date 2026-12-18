import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:zr_gallery/core/app_theme.dart';
import 'package:zr_gallery/widgets/glass_nav.dart';

void main() {
  for (final theme in [AppTheme.light(), AppTheme.dark()]) {
    testWidgets('floating nav switches tabs (${theme.brightness.name})', (
      tester,
    ) async {
      var index = 0;
      await tester.pumpWidget(
        MaterialApp(
          theme: theme,
          home: Scaffold(
            body: StatefulBuilder(
              builder: (context, setState) => Center(
                child: GlassNav(
                  items: const [
                    NavItem(Icons.photo_outlined, Icons.photo, 'Albums'),
                    NavItem(Icons.star_outline, Icons.star, 'Smart'),
                  ],
                  index: index,
                  onChanged: (i) => setState(() => index = i),
                ),
              ),
            ),
          ),
        ),
      );
      expect(find.text('Albums'), findsOneWidget);
      await tester.tap(find.byIcon(Icons.star_outline));
      await tester.pumpAndSettle();
      expect(index, 1);
      expect(find.text('Smart'), findsOneWidget);
    });
  }
}

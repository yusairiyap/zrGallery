import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:zr_gallery/core/app_theme.dart';
import 'package:zr_gallery/data/app_settings.dart';
import 'package:zr_gallery/screens/settings_screen.dart';

void main() {
  Future<AppSettings> pump(WidgetTester tester, Size size) async {
    SharedPreferences.setMockInitialValues({});
    final settings = AppSettings();
    await settings.load();
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      AppScope(
        settings: settings,
        child: MaterialApp(
          theme: AppTheme.dark(),
          home: const Scaffold(body: SettingsScreen()),
        ),
      ),
    );
    await tester.pump();
    return settings;
  }

  testWidgets('phone: settings open as groups, each on its own page', (
    tester,
  ) async {
    final settings = await pump(tester, const Size(400, 900));
    for (final group in ['Look', 'Grid and albums', 'Videos', 'Privacy']) {
      expect(find.text(group), findsOneWidget);
    }
    await tester.tap(find.text('Grid and albums'));
    await tester.pumpAndSettle();
    expect(find.text('Edge to edge'), findsWidgets);
    await tester.tap(find.text('Edge to edge').first);
    await tester.pump();
    expect(settings.flatGrid, isTrue);
  });

  testWidgets('tablet: groups and the chosen page side by side', (
    tester,
  ) async {
    await pump(tester, const Size(1200, 900));
    await tester.tap(find.text('Videos'));
    await tester.pump();
    expect(find.text('Swipe up or down to close'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}

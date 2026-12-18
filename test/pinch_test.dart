import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:zr_gallery/widgets/pinch_columns.dart';

void main() {
  testWidgets('pinching zooms only the grid and changes columns', (
    tester,
  ) async {
    var columns = 3;
    await tester.pumpWidget(
      MaterialApp(
        home: StatefulBuilder(
          builder: (context, setState) => PinchColumns(
            columns: columns,
            onColumns: (c) => setState(() => columns = c),
            builder: (context, pinching) => CustomScrollView(
              slivers: [
                const SliverToBoxAdapter(
                  child: SizedBox(height: 80, child: Text('Title')),
                ),
                PinchScaled(
                  sliver: SliverGrid.count(
                    crossAxisCount: columns,
                    children: [
                      for (var i = 0; i < 30; i++)
                        ColoredBox(color: Colors.blue),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
    final titleBefore = tester.getTopLeft(find.text('Title'));
    final a = await tester.startGesture(const Offset(150, 400));
    final b = await tester.startGesture(const Offset(250, 400));
    for (var i = 1; i <= 10; i++) {
      await a.moveTo(Offset(150 - i * 12.0, 400));
      await b.moveTo(Offset(250 + i * 12.0, 400));
      await tester.pump();
    }
    // Fingers spread: fewer, bigger columns, and the title hasn't moved.
    expect(columns, lessThan(3));
    expect(tester.getTopLeft(find.text('Title')), titleBefore);
    await a.up();
    await b.up();
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}

import 'package:material_ui/material_ui.dart';

import '../core/app_theme.dart';
import 'glass.dart';

/// Shows a colour picker in a glass sheet and returns the chosen colour,
/// or null if the user backs out.
Future<Color?> pickColor(
  BuildContext context, {
  required Color initial,
  String title = 'Pick a colour',
}) {
  return showModalBottomSheet<Color>(
    context: context,
    useSafeArea: true,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    builder: (_) => _PickerSheet(initial: initial, title: title),
  );
}

class _PickerSheet extends StatefulWidget {
  const _PickerSheet({required this.initial, required this.title});
  final Color initial;
  final String title;

  @override
  State<_PickerSheet> createState() => _PickerSheetState();
}

class _PickerSheetState extends State<_PickerSheet> {
  late HSVColor _hsv = HSVColor.fromColor(widget.initial);
  late final _hex = TextEditingController(text: _hexOf(widget.initial));

  static String _hexOf(Color c) =>
      (c.toARGB32() & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase();

  void _set(HSVColor hsv, {bool fromHex = false}) {
    setState(() => _hsv = hsv);
    if (!fromHex) _hex.text = _hexOf(hsv.toColor());
  }

  @override
  void dispose() {
    _hex.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final color = _hsv.toColor();
    return Padding(
      padding: EdgeInsets.fromLTRB(
        12,
        0,
        12,
        12 + MediaQuery.viewInsetsOf(context).bottom,
      ),
      child: Glass(
        strong: true,
        radius: 28,
        padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              widget.title,
              style: TextStyle(
                fontSize: 18,
                fontWeight: FontWeight.w700,
                color: context.onGlass,
              ),
            ),
            const SizedBox(height: 16),
            // Saturation (left to right) and brightness (bottom to top).
            AspectRatio(
              aspectRatio: 1.6,
              child: LayoutBuilder(
                builder: (context, box) {
                  void pick(Offset p) => _set(
                    _hsv
                        .withSaturation((p.dx / box.maxWidth).clamp(0.0, 1.0))
                        .withValue((1 - p.dy / box.maxHeight).clamp(0.0, 1.0)),
                  );
                  return GestureDetector(
                    onPanDown: (d) => pick(d.localPosition),
                    onPanUpdate: (d) => pick(d.localPosition),
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(18),
                      child: Stack(
                        children: [
                          Positioned.fill(
                            child: DecoratedBox(
                              decoration: BoxDecoration(
                                gradient: LinearGradient(
                                  colors: [
                                    Colors.white,
                                    HSVColor.fromAHSV(
                                      1,
                                      _hsv.hue,
                                      1,
                                      1,
                                    ).toColor(),
                                  ],
                                ),
                              ),
                            ),
                          ),
                          const Positioned.fill(
                            child: DecoratedBox(
                              decoration: BoxDecoration(
                                gradient: LinearGradient(
                                  begin: Alignment.topCenter,
                                  end: Alignment.bottomCenter,
                                  colors: [Colors.transparent, Colors.black],
                                ),
                              ),
                            ),
                          ),
                          Positioned(
                            left: _hsv.saturation * box.maxWidth - 12,
                            top: (1 - _hsv.value) * box.maxHeight - 12,
                            child: _Knob(color: color),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ),
            const SizedBox(height: 16),
            // Hue.
            SizedBox(
              height: 30,
              child: LayoutBuilder(
                builder: (context, box) {
                  void pick(double x) => _set(
                    _hsv.withHue((x / box.maxWidth).clamp(0.0, 1.0) * 359.9),
                  );
                  return GestureDetector(
                    onHorizontalDragDown: (d) => pick(d.localPosition.dx),
                    onHorizontalDragUpdate: (d) => pick(d.localPosition.dx),
                    child: Stack(
                      clipBehavior: Clip.none,
                      alignment: Alignment.centerLeft,
                      children: [
                        Container(
                          height: 14,
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(7),
                            gradient: LinearGradient(
                              colors: [
                                for (var h = 0; h <= 360; h += 60)
                                  HSVColor.fromAHSV(
                                    1,
                                    h.toDouble() % 360,
                                    1,
                                    1,
                                  ).toColor(),
                              ],
                            ),
                          ),
                        ),
                        Positioned(
                          left: _hsv.hue / 360 * box.maxWidth - 12,
                          child: _Knob(
                            color: HSVColor.fromAHSV(
                              1,
                              _hsv.hue,
                              1,
                              1,
                            ).toColor(),
                          ),
                        ),
                      ],
                    ),
                  );
                },
              ),
            ),
            const SizedBox(height: 16),
            Row(
              children: [
                AnimatedContainer(
                  duration: const Duration(milliseconds: 150),
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: color,
                    shape: BoxShape.circle,
                    border: Border.all(color: context.onGlass, width: 2),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: TextField(
                    controller: _hex,
                    maxLength: 6,
                    textCapitalization: TextCapitalization.characters,
                    decoration: const InputDecoration(
                      prefixText: '#',
                      counterText: '',
                      isDense: true,
                      labelText: 'Hex',
                    ),
                    onChanged: (v) {
                      if (v.length != 6) return;
                      final n = int.tryParse(v, radix: 16);
                      if (n != null) {
                        _set(
                          HSVColor.fromColor(Color(0xFF000000 | n)),
                          fromHex: true,
                        );
                      }
                    },
                  ),
                ),
                const SizedBox(width: 12),
                FilledButton(
                  onPressed: () => Navigator.pop(context, color),
                  child: const Text('Use'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _Knob extends StatelessWidget {
  const _Knob({required this.color});
  final Color color;

  @override
  Widget build(BuildContext context) {
    return IgnorePointer(
      child: Container(
        width: 24,
        height: 24,
        decoration: BoxDecoration(
          color: color,
          shape: BoxShape.circle,
          border: Border.all(color: Colors.white, width: 3),
          boxShadow: const [BoxShadow(color: Colors.black38, blurRadius: 6)],
        ),
      ),
    );
  }
}

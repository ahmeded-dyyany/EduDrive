import 'package:material_ui/material_ui.dart';

const _bleu = Color(0xFF1B4F8F);

ThemeData themeEduDrive(Brightness luminosite) {
  final couleurs = ColorScheme.fromSeed(
    seedColor: _bleu,
    brightness: luminosite,
  );
  return ThemeData(
    colorScheme: couleurs,
    appBarTheme: AppBarTheme(
      backgroundColor: couleurs.primaryContainer,
      foregroundColor: couleurs.onPrimaryContainer,
    ),
    inputDecorationTheme: const InputDecorationTheme(
      border: OutlineInputBorder(),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(minimumSize: const Size(48, 52)),
    ),
  );
}

import 'package:material_ui/material_ui.dart';

import 'app.dart';
import 'commun/data/stockage.dart';
import 'lecons/data/lecon_api.dart';
import 'lecons/presentation/lecons_page.dart';

void main() {
  // Prototype d'origine : flutter run --dart-define=MODE=prototype
  // avec le backend lancé sans profil.
  if (const String.fromEnvironment('MODE') == 'prototype') {
    runApp(
      const MaterialApp(
        title: 'EduDrive',
        debugShowCheckedModeBanner: false,
        home: LeconsPage(charger: chargerLecons),
      ),
    );
    return;
  }
  runApp(EduDriveApp(stockage: StockageSecurise()));
}

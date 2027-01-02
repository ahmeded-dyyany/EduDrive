import 'package:material_ui/material_ui.dart';

import 'app.dart';
import 'commun/data/stockage.dart';
import 'commun/presentation/entrees_p4.dart';
import 'lecons/data/lecon_api.dart';
import 'lecons/presentation/lecons_page.dart';

/// Raccord des écrans de P4. À remplir quand `lib/gestion/` sera dans mobile
/// (remplacer alors `const` par `final`) :
///
///     totp: (defi, valider, annuler) => ...,
///     secretaire: (client, deconnecter) => ...,
///     administrateur: (client, deconnecter) => ...,
const entreesP4 = EntreesP4();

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
  runApp(EduDriveApp(stockage: StockageSecurise(), entreesP4: entreesP4));
}

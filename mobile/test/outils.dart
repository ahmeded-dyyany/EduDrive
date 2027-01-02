import 'package:edudrive/app.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Future<void> lancer(WidgetTester tester, [Services? services]) async {
  final choisis = services ?? Services.fausses();
  await tester.pumpWidget(
    EduDriveApp(
      stockage: StockageMemoire(),
      creerServices: (_, _, _) => choisis,
    ),
  );
  await tester.pumpAndSettle();
}

Future<void> connecter(
  WidgetTester tester,
  String contact, {
  String motDePasse = 'DemoEdu!26',
}) async {
  await tester.enterText(find.byType(TextFormField).at(0), contact);
  await tester.enterText(find.byType(TextFormField).at(1), motDePasse);
  await tester.tap(find.text('Se connecter'));
  await tester.pumpAndSettle();
}

Future<void> appuyer(WidgetTester tester, String texte) async {
  await tester.ensureVisible(find.text(texte));
  await tester.pumpAndSettle();
  await tester.tap(find.text(texte));
  await tester.pumpAndSettle();
}

/// Remplit le champ qui porte ce libellé.
Future<void> saisir(WidgetTester tester, String libelle, String texte) async {
  await tester.enterText(find.widgetWithText(TextFormField, libelle), texte);
  await tester.pumpAndSettle();
}

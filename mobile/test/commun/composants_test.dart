import 'dart:async';

import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/commun/presentation/composants.dart';
import 'package:edudrive/commun/presentation/routes.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  Future<void> afficher(
    WidgetTester tester,
    Future<List<String>> Function() charger,
  ) => tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: Chargeur<List<String>>(
          charger: charger,
          estVide: (liste) => liste.isEmpty,
          messageVide: 'Rien ici',
          construire: (_, liste) => Text(liste.join()),
        ),
      ),
    ),
  );

  testWidgets('Chargement puis succès', (tester) async {
    final attente = Completer<List<String>>();
    await afficher(tester, () => attente.future);
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    attente.complete(['ok']);
    await tester.pumpAndSettle();
    expect(find.text('ok'), findsOneWidget);
  });

  testWidgets('Liste vide', (tester) async {
    await afficher(tester, () async => []);
    await tester.pumpAndSettle();
    expect(find.text('Rien ici'), findsOneWidget);
  });

  testWidgets('Erreur puis nouvel essai réussi', (tester) async {
    var essais = 0;
    await afficher(tester, () async {
      if (++essais == 1) throw const EchecApi.reseau();
      return ['ok'];
    });
    await tester.pumpAndSettle();
    expect(find.textContaining('Serveur injoignable'), findsOneWidget);
    await tester.tap(find.text('Réessayer'));
    await tester.pumpAndSettle();
    expect(find.text('ok'), findsOneWidget);
  });

  test('Chaque rôle a sa page', () {
    expect(Routes.pourRole('ELEVE'), Routes.eleve);
    expect(Routes.pourRole('MONITEUR'), Routes.moniteur);
    expect(Routes.pourRole('SECRETAIRE'), Routes.secretaire);
    expect(Routes.pourRole('ADMINISTRATEUR'), Routes.administrateur);
    expect(Routes.pourRole('INCONNU'), Routes.connexion);
  });
}

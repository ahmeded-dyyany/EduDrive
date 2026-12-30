import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

void main() {
  testWidgets('Le mode fausses données est visible', (tester) async {
    final semantique = tester.ensureSemantics();
    await lancer(tester);
    expect(find.text('MODE FAUSSES DONNÉES'), findsOneWidget);
    expect(find.bySemanticsLabel('MODE FAUSSES DONNÉES'), findsOneWidget);
    semantique.dispose();
  });

  testWidgets('Champs vides : rien n’est envoyé', (tester) async {
    await lancer(tester);
    await tester.tap(find.text('Se connecter'));
    await tester.pumpAndSettle();
    expect(find.text('Saisissez votre contact.'), findsOneWidget);
  });

  testWidgets('Identifiants incorrects', (tester) async {
    await lancer(tester);
    await connecter(tester, 'eleve1@demo.test', motDePasse: 'faux');
    expect(find.text('Identifiants incorrects.'), findsOneWidget);
  });

  testWidgets('Le secrétaire arrive sur sa page', (tester) async {
    await lancer(tester);
    await connecter(tester, 'secretaire@demo.test');
    expect(find.text('Secrétariat'), findsOneWidget);
  });

  testWidgets('L’administrateur doit passer le second facteur', (tester) async {
    await lancer(tester);
    await connecter(tester, 'admin@demo.test');
    expect(find.text('Second facteur'), findsOneWidget);
    expect(find.text('Administration'), findsNothing);
  });

  testWidgets('Après déconnexion, aucun retour possible', (tester) async {
    await lancer(tester);
    await connecter(tester, 'secretaire@demo.test');
    await tester.tap(find.text('Revenir à la connexion'));
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
    final navigation = tester.state<NavigatorState>(
      find.byType(Navigator).first,
    );
    expect(navigation.canPop(), isFalse);
    // Même en demandant la route directement, la page privée reste fermée.
    navigation.pushNamed('/gestion/secretaire');
    await tester.pumpAndSettle();
    expect(find.text('Secrétariat'), findsNothing);
  });
}

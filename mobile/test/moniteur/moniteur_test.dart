import 'package:edudrive/commun/data/faux_serveur.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/livret/domain/evaluation.dart';
import 'package:edudrive/moniteur/data/moniteur_faux.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart' hide Evaluation;
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

void main() {
  Future<void> appuyer(WidgetTester tester, String texte) async {
    await tester.ensureVisible(find.text(texte));
    await tester.tap(find.text(texte));
    await tester.pumpAndSettle();
  }

  testWidgets('Démarrer, terminer puis évaluer', (tester) async {
    final serveur = FauxServeur();
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'moniteur2@demo.test');
    await appuyer(tester, 'Lina · Confirmée');
    await appuyer(tester, 'Démarrer la leçon');
    expect(find.text('En cours'), findsOneWidget);
    await appuyer(tester, 'Terminer la leçon');
    expect(find.text('Terminée'), findsOneWidget);
    await appuyer(tester, 'Évaluer l’élève');

    await appuyer(tester, 'Enregistrer');
    expect(find.textContaining('Choisissez une compétence'), findsOneWidget);
    expect(find.text('5'), findsNothing); // Le niveau 5 n'existe pas.

    await appuyer(tester, 'Freinage');
    await appuyer(tester, '4');
    await tester.enterText(find.byType(TextFormField), 'Bien');
    expect(tester.testTextInput.isVisible, isTrue);
    await appuyer(tester, 'Enregistrer');
    expect(find.text('Enregistré : Freinage · 4 / 4'), findsOneWidget);
    expect(tester.testTextInput.isVisible, isFalse);
    expect(serveur.evaluations.single.niveau, 4);

    // Une seconde note pour la même compétence est refusée par le serveur.
    await appuyer(tester, 'Freinage');
    await appuyer(tester, '0');
    await appuyer(tester, 'Enregistrer');
    expect(find.textContaining('déjà été évaluée'), findsOneWidget);
  });

  testWidgets('Planning vide', (tester) async {
    await lancer(tester);
    await connecter(tester, 'moniteur1@demo.test');
    expect(find.text('Aucune leçon sur cette période.'), findsOneWidget);
  });

  test('0 est accepté et veut dire non abordé, 5 est refusé', () {
    Evaluation noter(int niveau) =>
        Evaluation(leconId: 700, competence: 'Freinage', niveau: niveau);
    expect(noter(0).libelleNiveau, 'Non abordé');
    expect(() => noter(5), throwsArgumentError);
    expect(() => noter(-1), throwsArgumentError);
  });

  test('Impossible de terminer une leçon non démarrée', () async {
    final depot = MoniteurFaux(FauxServeur()..idConnecte = 202);
    await expectLater(
      depot.terminer(700),
      throwsA(isA<EchecApi>().having((e) => e.statut, 'statut', 409)),
    );
  });
}

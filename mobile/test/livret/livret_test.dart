import 'package:edudrive/commun/data/faux_serveur.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/livret/data/livret_faux.dart';
import 'package:edudrive/livret/domain/evaluation.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart' hide Evaluation;

import '../outils.dart';

void main() {
  testWidgets('L’élève voit son livret, 0 = non abordé', (tester) async {
    final serveur = FauxServeur()
      ..evaluations.addAll([
        Evaluation(
          leconId: 700,
          competence: 'Freinage',
          niveau: 4,
          commentaire: 'Freinage progressif',
        ),
        Evaluation(leconId: 700, competence: 'Virages', niveau: 0),
      ]);
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'eleve3@demo.test');
    await tester.tap(find.text('Mon livret'));
    await tester.pumpAndSettle();
    expect(find.text('4 / 4'), findsOneWidget);
    expect(find.text('Freinage progressif'), findsOneWidget);
    expect(find.text('Non abordé'), findsOneWidget);
  });

  testWidgets('Livret vide', (tester) async {
    await lancer(tester);
    await connecter(tester, 'eleve1@demo.test');
    await tester.tap(find.text('Mon livret'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Aucune compétence évaluée'), findsOneWidget);
  });

  test('Un autre élève reçoit 403', () async {
    final depot = LivretFaux(FauxServeur()..idConnecte = 101);
    await expectLater(
      depot.livret(104),
      throwsA(isA<EchecApi>().having((e) => e.statut, 'statut', 403)),
    );
  });
}

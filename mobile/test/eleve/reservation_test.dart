import 'package:edudrive/commun/data/faux_serveur.dart';
import 'package:edudrive/eleve/domain/eleve.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../outils.dart';

void main() {
  late FauxServeur serveur;
  setUp(() => serveur = FauxServeur());

  Future<void> appuyer(WidgetTester tester, String texte) async {
    await tester.ensureVisible(find.text(texte));
    await tester.tap(find.text(texte));
    await tester.pumpAndSettle();
  }

  Future<void> ouvrirCreneau(
    WidgetTester tester,
    String contact,
    String detail,
  ) async {
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, contact);
    expect(find.text('120 min'), findsOneWidget);
    await appuyer(tester, 'Réserver une leçon');
    await tester.tap(find.textContaining(detail).first);
    await tester.pumpAndSettle();
  }

  testWidgets('120 min, leçon de 60, il reste 60', (tester) async {
    await ouvrirCreneau(tester, 'eleve1@demo.test', 'Circuit A');
    expect(find.textContaining('Solde actuel : 120 min'), findsOneWidget);
    expect(find.textContaining('Moniteur Amine'), findsOneWidget);
    await tester.tap(find.text('Confirmer'));
    await tester.pump();
    // Tant que le serveur n'a pas répondu, aucun succès n'est affiché.
    expect(find.text('Leçon confirmée'), findsNothing);
    await tester.pumpAndSettle();
    expect(find.text('Leçon confirmée'), findsOneWidget);
    expect(find.text('Il vous reste 60 min'), findsOneWidget);
    await appuyer(tester, 'Retour à mes leçons');
    expect(find.text('Circuit · Confirmée'), findsOneWidget);
    expect(find.text('60 min'), findsNWidgets(2)); // solde et durée
  });

  testWidgets('409 : message, solde inchangé, autre créneau', (tester) async {
    await ouvrirCreneau(tester, 'eleve2@demo.test', 'Circuit B');
    await appuyer(tester, 'Confirmer');
    expect(find.textContaining('vient d’être pris'), findsOneWidget);
    expect(find.textContaining('Solde actuel : 120 min'), findsOneWidget);
    expect(find.text('Leçon confirmée'), findsNothing);
    expect(serveur.soldes[102], 120);

    await appuyer(tester, 'Choisir ce créneau');
    await appuyer(tester, 'Confirmer');
    expect(find.text('Leçon confirmée'), findsOneWidget);
  });

  testWidgets('Coupure puis nouvel essai : un seul débit', (tester) async {
    await ouvrirCreneau(tester, 'eleve1@demo.test', 'Circuit A');
    serveur.perdreProchaineReponse = true;
    await appuyer(tester, 'Confirmer');
    expect(find.textContaining('n’est pas confirmée'), findsOneWidget);
    await appuyer(tester, 'Réessayer');
    expect(find.text('Il vous reste 60 min'), findsOneWidget);
    expect(serveur.lecons.where((l) => l.eleveId == 101), hasLength(1));
  });

  test('operationId stable par créneau, renouvelé une fois réglé', () {
    final operations = OperationsReservation();
    final premier = operations.idPour(501);
    expect(operations.idPour(501), premier);
    expect(operations.idPour(502), isNot(premier));
    expect(premier, matches(RegExp(r'^[a-zA-Z0-9_-]{1,80}$')));
    operations.terminer(501);
    expect(operations.idPour(501), isNot(premier));
  });
}

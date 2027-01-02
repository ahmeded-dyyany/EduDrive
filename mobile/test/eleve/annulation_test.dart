import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/faux_serveur.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/connexion/domain/session.dart';
import 'package:edudrive/eleve/data/eleve_api.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

void main() {
  late FauxServeur serveur;
  setUp(() => serveur = FauxServeur());

  /// Ouvre l'annulation de la leçon 701, qui commence dans moins de 24 h.
  Future<void> ouvrirProche(WidgetTester tester) async {
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'eleve3@demo.test');
    await appuyer(tester, 'Circuit · Confirmée');
    await appuyer(tester, 'Annuler la leçon');
  }

  final bouton = find.widgetWithText(FilledButton, 'Annuler la leçon');

  testWidgets('Plus de 24 h : minutes rendues, solde du serveur', (
    tester,
  ) async {
    serveur.ajouterLecon(serveur.creneaux.first, 101);
    serveur.soldes[101] = 60;
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'eleve1@demo.test');
    await appuyer(tester, 'Circuit · Confirmée');
    await appuyer(tester, 'Annuler la leçon');
    expect(find.text('Vos 60 minutes seront rendues.'), findsOneWidget);

    await tester.tap(bouton);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Oui, annuler'));
    await tester.pump(const Duration(milliseconds: 50));
    // Pas de succès avant la réponse.
    expect(find.textContaining('Leçon annulée'), findsNothing);
    await tester.pumpAndSettle();
    expect(find.textContaining('60 min rendues'), findsOneWidget);
    expect(find.textContaining('Votre solde : 120 min'), findsOneWidget);

    await appuyer(tester, 'Retour à mes leçons');
    expect(find.text('120 min'), findsOneWidget);
    await appuyer(tester, 'Circuit · Annulée');
    expect(find.text('Annuler la leçon'), findsNothing);
    // La place est de nouveau libre.
    expect(serveur.estPris(serveur.creneaux.first, 101), isFalse);
  });

  testWidgets('Moins de 24 h : avertissement, et on peut garder la leçon', (
    tester,
  ) async {
    await ouvrirProche(tester);
    expect(find.textContaining('moins de 24 h'), findsOneWidget);
    await tester.tap(bouton);
    await tester.pumpAndSettle();
    await appuyer(tester, 'Garder la leçon');
    expect(serveur.lecons.last.statut, 'CONFIRMEE');

    await tester.tap(bouton);
    await tester.pumpAndSettle();
    await appuyer(tester, 'Oui, annuler');
    expect(find.textContaining('Aucune minute rendue'), findsOneWidget);
    expect(find.textContaining('Votre solde : 60 min'), findsOneWidget);
    await appuyer(tester, 'Retour à mes leçons');
    expect(find.text('Circuit · Annulée'), findsOneWidget);
  });

  testWidgets('Refus du serveur : message, aucun succès', (tester) async {
    await ouvrirProche(tester);
    // La leçon commence pendant que l'écran est ouvert.
    serveur.remplacer(701, (l) => l.copie(statut: 'EN_COURS'));
    await tester.tap(bouton);
    await tester.pumpAndSettle();
    await appuyer(tester, 'Oui, annuler');
    expect(find.text('La leçon ne peut plus être annulée.'), findsOneWidget);
    expect(find.textContaining('Votre solde'), findsNothing);
  });

  test('Annulation : routes du contrat et réponse lue', () async {
    final appels = <String>[];
    final client = ClientApi(
      adresse: 'http://test',
      stockage: StockageMemoire(),
      client: MockClient((requete) async {
        appels.add('${requete.method} ${requete.url.path}');
        expect(requete.body, isEmpty);
        return http.Response(
          '{"id":701,"statut":"ANNULEE","remboursementMinutes":0,'
          '"soldeMinutes":60}',
          200,
        );
      }),
    );
    await client.changerSession(
      const Session(
        accessToken: 'a',
        refreshToken: 'r',
        id: 101,
        role: 'ELEVE',
      ),
    );
    final depot = EleveApi(client);
    expect((await depot.apercuAnnulation(701)).sansRemboursement, isTrue);
    expect((await depot.annuler(701)).soldeMinutes, 60);
    expect(appels, [
      'GET /lecons/701/annulation',
      'POST /lecons/701/annulation',
    ]);
  });
}

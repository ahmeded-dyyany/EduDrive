import 'dart:convert';

import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/faux_serveur.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/connexion/domain/session.dart';
import 'package:edudrive/eleve/data/eleve_api.dart';
import 'package:edudrive/eleve/domain/demande.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import '../outils.dart';

void main() {
  late FauxServeur serveur;
  setUp(() => serveur = FauxServeur());

  /// Ouvre le report de la seule leçon « Circuit » confirmée de l'élève.
  Future<void> ouvrirReport(WidgetTester tester, String contact) async {
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, contact);
    await appuyer(tester, 'Circuit · Confirmée');
    await appuyer(tester, 'Reporter la leçon');
  }

  Future<void> choisir(WidgetTester tester, String duree) async {
    await saisir(tester, 'Motif', 'Séance plus courte');
    await appuyer(tester, duree);
  }

  testWidgets('Plus de 24 h : report accepté, solde et date changés', (
    tester,
  ) async {
    serveur.ajouterLecon(serveur.creneaux.first, 101);
    serveur.soldes[101] = 60;
    await ouvrirReport(tester, 'eleve1@demo.test');
    await appuyer(tester, 'Demander le report');
    expect(find.textContaining('Saisissez un motif'), findsOneWidget);

    await choisir(tester, '30 min');
    expect(find.textContaining('Saisissez un motif'), findsNothing);
    await appuyer(tester, 'Demander le report');
    expect(find.textContaining('Report accepté.'), findsOneWidget);

    await appuyer(tester, 'Voir mes demandes');
    expect(find.text('Acceptée'), findsOneWidget);
    expect(find.text('Motif : Séance plus courte'), findsOneWidget);
    await tester.tap(find.byTooltip('Retour'));
    await tester.pumpAndSettle();
    expect(find.text('90 min'), findsOneWidget);
    expect(find.text('30 min'), findsOneWidget);
  });

  testWidgets('Moins de 24 h : en attente, leçon inchangée, refus visible', (
    tester,
  ) async {
    await ouvrirReport(tester, 'eleve3@demo.test');
    await choisir(tester, '30 min');
    await appuyer(tester, 'Demander le report');
    expect(find.textContaining('Demande envoyée.'), findsOneWidget);
    expect(serveur.lecons.last.creneauId, 507);

    await appuyer(tester, 'Voir mes demandes');
    expect(find.text('En attente'), findsOneWidget);
    expect(find.text('Refusée'), findsOneWidget);
    expect(find.text('Réponse : Moniteur absent ce jour-là'), findsOneWidget);
  });

  testWidgets('Seconde demande refusée par le serveur', (tester) async {
    serveur.demandes[2] = const Demande(
      id: 2,
      leconId: 701,
      cibleId: 504,
      motif: 'x',
      statut: 'EN_ATTENTE',
    );
    await ouvrirReport(tester, 'eleve3@demo.test');
    await choisir(tester, '30 min');
    await appuyer(tester, 'Demander le report');
    expect(find.textContaining('déjà ouverte'), findsOneWidget);
    expect(find.textContaining('Demande envoyée.'), findsNothing);
  });

  testWidgets('Aucune demande', (tester) async {
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'eleve1@demo.test');
    await appuyer(tester, 'Mes demandes de report');
    expect(find.text('Aucune demande de report.'), findsOneWidget);
  });

  testWidgets('Créneau proposé par le secrétariat : accepter', (tester) async {
    serveur.demandes[1] = const Demande(
      id: 1,
      leconId: 701,
      cibleId: 505,
      motif: 'x',
      statut: 'PROPOSEE',
      reponse: 'Disponible à 11 h',
    );
    await lancer(tester, Services.fausses(serveur));
    await connecter(tester, 'eleve3@demo.test');
    await appuyer(tester, 'Mes demandes de report');
    expect(find.text('Autre créneau proposé'), findsOneWidget);
    await appuyer(tester, 'Accepter');
    expect(find.text('Acceptée'), findsOneWidget);
    expect(serveur.lecons.last.creneauId, 505);
    expect(serveur.soldes[104], 90);
    await tester.tap(find.byTooltip('Retour'));
    await tester.pumpAndSettle();
  });

  test('Report : routes et champs du contrat', () async {
    const demande = {
      'id': 1,
      'leconId': 701,
      'auteurId': 101,
      'initialId': 501,
      'cibleId': 505,
      'motif': 'Séance plus courte',
      'statut': 'EN_ATTENTE',
      'reponse': null,
      'decideurId': null,
      'creeLe': '2026-12-29T20:00:00',
    };
    final client = ClientApi(
      adresse: 'http://test',
      stockage: StockageMemoire(),
      client: MockClient((requete) async {
        switch ('${requete.method} ${requete.url.path}') {
          case 'POST /lecons/701/report':
            expect(jsonDecode(requete.body), {
              'creneauId': 505,
              'motif': 'Séance plus courte',
            });
            return http.Response.bytes(utf8.encode(jsonEncode(demande)), 201);
          case 'GET /modifications':
            return http.Response.bytes(utf8.encode(jsonEncode([demande])), 200);
          case 'POST /modifications/1/reponse':
            expect(jsonDecode(requete.body), {'accepter': true});
            return http.Response.bytes(utf8.encode(jsonEncode(demande)), 200);
        }
        return http.Response('', 404);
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
    final creee = await depot.reporter(701, 505, 'Séance plus courte');
    expect(creee.libelleStatut, 'En attente');
    expect((await depot.demandes()).single.cibleId, 505);
    await depot.repondre(1, true);
  });
}

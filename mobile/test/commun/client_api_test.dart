import 'dart:convert';

import 'package:edudrive/app.dart';
import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/reglages.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/connexion/data/connexion_api.dart';
import 'package:edudrive/connexion/domain/session.dart';
import 'package:edudrive/eleve/data/eleve_api.dart';
import 'package:edudrive/eleve/domain/eleve.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import '../outils.dart';

http.Response json(int statut, Object corps) => http.Response.bytes(
  utf8.encode(jsonEncode(corps)),
  statut,
  headers: {'content-type': 'application/json'},
);

Map<String, Object> jetons(int n) => {
  'accessToken': 'acces$n',
  'refreshToken': 'renouvellement$n',
  'expiresIn': 900,
  'id': 101,
  'role': 'ELEVE',
};

void main() {
  late StockageMemoire stockage;
  var expirations = 0;
  setUp(() {
    stockage = StockageMemoire();
    expirations = 0;
  });

  Future<ClientApi> client(MockClientHandler serveur) async {
    final api = ClientApi(
      adresse: 'http://test/',
      stockage: stockage,
      onSessionExpiree: () => expirations++,
      client: MockClient(serveur),
    );
    await api.changerSession(sessionDepuisJson(jetons(1)));
    return api;
  }

  Matcher echec(int? statut) =>
      throwsA(isA<EchecApi>().having((e) => e.statut, 'statut', statut));

  test('401 : deux requêtes, un seul renouvellement', () async {
    var renouvellements = 0;
    final api = await client((requete) async {
      if (requete.url.path == '/auth/renouvellement') {
        renouvellements++;
        expect(jsonDecode(requete.body), {'refreshToken': 'renouvellement1'});
        return json(200, jetons(2));
      }
      return requete.headers['Authorization'] == 'Bearer acces2'
          ? json(200, [])
          : json(401, {'code': 'AUTH_INVALIDE', 'message': 'x'});
    });
    await Future.wait([api.lire('/lecons'), api.lire('/creneaux')]);
    expect(renouvellements, 1);
    expect(stockage.valeurs['session'], contains('renouvellement2'));
    expect(expirations, 0);
  });

  test('Renouvellement refusé : session fermée, sans boucle', () async {
    var appels = 0;
    final api = await client((_) async {
      appels++;
      return json(401, {'code': 'AUTH_INVALIDE', 'message': 'x'});
    });
    await expectLater(api.lire('/lecons'), echec(401));
    expect(appels, 2); // La requête, puis le renouvellement.
    expect(expirations, 1);
    expect(stockage.valeurs, isEmpty);
  });

  test('Coupure pendant le renouvellement : session gardée', () async {
    final api = await client((requete) async {
      if (requete.url.path == '/auth/renouvellement') {
        throw http.ClientException('coupure');
      }
      return http.Response('', 401);
    });
    await expectLater(api.lire('/lecons'), echec(null));
    expect(api.session, isNotNull);
    expect(expirations, 0);
  });

  test(
    '400, 403, 404, 409, 422 et 500 gardent le message du serveur',
    () async {
      for (final statut in [400, 403, 404, 409, 422, 500]) {
        final api = await client(
          (_) async => json(statut, {
            'code': 'C$statut',
            'message': 'Message $statut.',
            'champ': statut == 400 ? 'niveau' : null,
          }),
        );
        await expectLater(
          api.lire('/x'),
          throwsA(
            isA<EchecApi>()
                .having((e) => e.statut, 'statut', statut)
                .having((e) => e.code, 'code', 'C$statut')
                .having(
                  (e) => e.message,
                  'message',
                  contains('Message $statut'),
                )
                .having((e) => e.estIncertain, 'incertain', statut == 500),
          ),
        );
      }
    },
  );

  test('Réponse d’erreur qui n’est pas du JSON', () async {
    final api = await client((_) async => http.Response('<html>', 404));
    await expectLater(api.lire('/x'), echec(404));
  });

  test('Réservation : exactement les cinq champs du contrat', () async {
    final api = await client((requete) async {
      expect(requete.method, 'POST');
      expect(requete.url.toString(), 'http://test/lecons');
      expect(requete.headers['Authorization'], 'Bearer acces1');
      expect(jsonDecode(requete.body), {
        'creneauId': 501,
        'moniteurId': 201,
        'vehiculeId': 301,
        'dureeMinutes': 60,
        'operationId': 'op-1',
      });
      return json(201, {
        'id': 701,
        'statut': 'CONFIRMEE',
        'dureeMinutes': 60,
        'soldeMinutes': 60,
      });
    });
    final reponse = await EleveApi(api).reserver(
      Creneau(
        id: 501,
        debut: DateTime(2027),
        dureeMinutes: 60,
        type: 'Circuit',
        moniteurId: 201,
        vehiculeId: 301,
        lieu: 'Circuit A',
      ),
      'op-1',
    );
    expect(reponse.soldeMinutes, 60);
  });

  test('Administrateur : HTTP 202 donne un défi, sans session', () async {
    final api = ClientApi(
      adresse: 'http://test',
      stockage: stockage,
      client: MockClient(
        (_) async =>
            json(202, {'defiId': 'd1', 'etape': 'TOTP', 'expiresIn': 120}),
      ),
    );
    final resultat = await ConnexionApi(api).connecter('admin', 'x');
    expect((resultat as DefiTotp).defiId, 'd1');
    expect(api.session, isNull);
  });

  test('Déconnexion sans réseau : jetons effacés', () async {
    final api = await client(
      (_) async => throw http.ClientException('coupure'),
    );
    await api.deconnecter();
    expect(api.session, isNull);
    expect(stockage.valeurs, isEmpty);
  });

  testWidgets('Session expirée : retour à la connexion', (tester) async {
    stockage.valeurs['session'] = jsonEncode(jetons(1));
    await tester.pumpWidget(
      EduDriveApp(
        stockage: stockage,
        creerServices: (reglages, stockage, onExpiree) => Services.api(
          adresse: reglages.adresse,
          stockage: stockage,
          onSessionExpiree: onExpiree,
          client: MockClient((_) async => http.Response('', 401)),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
    expect(find.textContaining('session a expiré'), findsOneWidget);
    expect(find.text('MODE FAUSSES DONNÉES'), findsNothing);
  });

  testWidgets('Les réglages changent le mode et sont gardés', (tester) async {
    await tester.pumpWidget(EduDriveApp(stockage: stockage));
    await tester.pumpAndSettle();
    expect(find.text('MODE FAUSSES DONNÉES'), findsNothing);
    await tester.tap(find.byTooltip('Réglages'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Fausses données'));
    await tester.tap(find.text('Enregistrer'));
    await tester.pumpAndSettle();
    expect(find.text('MODE FAUSSES DONNÉES'), findsOneWidget);
    expect((await Reglages.lire(stockage)).faussesDonnees, isTrue);
    await connecter(tester, 'eleve1@demo.test');
    expect(find.text('120 min'), findsOneWidget);
  });

  testWidgets('L’écran des deux leçons reste accessible', (tester) async {
    await lancer(tester);
    await tester.tap(find.text('Voir les deux leçons d’exemple'));
    await tester.pumpAndSettle();
    expect(find.text('EduDrive · Leçons'), findsOneWidget);
    expect(find.text('30 min'), findsOneWidget);
    expect(find.text('60 min'), findsOneWidget);
  });

  test('Adresse du serveur', () {
    expect(Reglages.adresseValide('http://192.168.1.20:8080'), isTrue);
    expect(Reglages.adresseValide('192.168.1.20'), isFalse);
    expect(Reglages.adresseValide('ftp://pc'), isFalse);
  });
}

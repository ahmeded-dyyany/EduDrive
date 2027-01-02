import 'dart:convert';

import 'package:edudrive/app.dart';
import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/commun/presentation/entrees_p4.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

void main() {
  testWidgets('Un écran TOTP fourni par P4 ouvre l’administration', (
    tester,
  ) async {
    final services = Services.fausses();
    Object? refus;
    await tester.pumpWidget(
      EduDriveApp(
        stockage: StockageMemoire(),
        creerServices: (_, _, _) => services,
        entreesP4: EntreesP4(
          totp: (defi, valider, annuler) => Scaffold(
            body: Column(
              children: [
                TextButton(
                  onPressed: () =>
                      valider('000000').catchError((Object e) => refus = e),
                  child: const Text('mauvais'),
                ),
                TextButton(
                  onPressed: () => valider('123456'),
                  child: const Text('bon'),
                ),
              ],
            ),
          ),
          administrateur: (_, deconnecter) => TextButton(
            onPressed: deconnecter,
            child: const Text('Tableau de bord P4'),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await connecter(tester, 'admin@demo.test');

    await tester.tap(find.text('mauvais'));
    await tester.pumpAndSettle();
    expect((refus as EchecApi).statut, 401);
    expect(find.text('Tableau de bord P4'), findsNothing);

    await tester.tap(find.text('bon'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Tableau de bord P4'));
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
  });

  /// Lance l'application avec un serveur simulé et des écrans de P4 factices.
  Future<Services> lancerAvecServeur(
    WidgetTester tester,
    EntreesP4 entrees,
    List<http.Request> recues,
  ) async {
    late Services services;
    await tester.pumpWidget(
      EduDriveApp(
        stockage: StockageMemoire(),
        creerServices: (_, stockage, onExpiree) => services = Services.api(
          adresse: 'http://test',
          stockage: stockage,
          onSessionExpiree: onExpiree,
          client: MockClient((requete) async {
            recues.add(requete);
            final admin = requete.body.contains('admin@');
            return switch (requete.url.path) {
              '/auth/connexion' when admin => http.Response(
                jsonEncode({'defiId': 'd1', 'etape': 'TOTP', 'expiresIn': 120}),
                202,
              ),
              '/auth/connexion' || '/auth/totp' => http.Response(
                jsonEncode({
                  'accessToken': 'acces',
                  'refreshToken': 'renouvellement',
                  'expiresIn': 900,
                  'id': 1,
                  'role': requete.url.path == '/auth/totp'
                      ? 'ADMINISTRATEUR'
                      : 'SECRETAIRE',
                }),
                200,
              ),
              '/auth/deconnexion' => http.Response('', 204),
              _ => http.Response('[]', 200),
            };
          }),
        ),
        entreesP4: entrees,
      ),
    );
    await tester.pumpAndSettle();
    return services;
  }

  testWidgets('TOTP valide : tableau de bord direct, avec le client connecté', (
    tester,
  ) async {
    final recues = <http.Request>[];
    ClientApi? recu;
    final services = await lancerAvecServeur(
      tester,
      EntreesP4(
        totp: (defi, valider, _) => TextButton(
          onPressed: () => valider('123456'),
          child: Text('Code pour ${defi.defiId}'),
        ),
        administrateur: (client, _) {
          recu = client;
          return const Text('Tableau de bord P4');
        },
      ),
      recues,
    );
    await connecter(tester, 'admin@demo.test');
    expect(find.text('Tableau de bord P4'), findsNothing);
    await tester.tap(find.text('Code pour d1'));
    await tester.pumpAndSettle();

    expect(find.text('Tableau de bord P4'), findsOneWidget);
    expect(jsonDecode(recues.last.body), {'defiId': 'd1', 'code': '123456'});
    expect(recu, same(services.client));
    await recu!.lire('/statistiques');
    expect(recues.last.headers['Authorization'], 'Bearer acces');
  });

  testWidgets('Annuler le TOTP revient à la connexion, sans session', (
    tester,
  ) async {
    final services = await lancerAvecServeur(
      tester,
      EntreesP4(
        totp: (_, _, annuler) =>
            TextButton(onPressed: annuler, child: const Text('Annuler')),
      ),
      [],
    );
    await connecter(tester, 'admin@demo.test');
    await tester.tap(find.text('Annuler'));
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
    expect(services.client!.session, isNull);
  });

  testWidgets('Secrétaire : même client, déconnexion gérée par P2', (
    tester,
  ) async {
    final recues = <http.Request>[];
    final services = await lancerAvecServeur(
      tester,
      EntreesP4(
        secretaire: (client, deconnecter) => TextButton(
          onPressed: deconnecter,
          child: Text('Session ${client!.session!.role}'),
        ),
      ),
      recues,
    );
    await connecter(tester, 'secretaire@demo.test');
    await tester.tap(find.text('Session SECRETAIRE'));
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
    expect(recues.last.url.path, '/auth/deconnexion');
    expect(services.client!.session, isNull);
  });

  testWidgets('Sans écran de P4, la page d’attente reste affichée', (
    tester,
  ) async {
    await lancerAvecServeur(tester, const EntreesP4(), []);
    await connecter(tester, 'secretaire@demo.test');
    expect(
      find.textContaining('espace secrétaire vient de P4'),
      findsOneWidget,
    );
  });

  test('Fausses données : pas de client HTTP', () {
    expect(Services.fausses().client, isNull);
  });
}

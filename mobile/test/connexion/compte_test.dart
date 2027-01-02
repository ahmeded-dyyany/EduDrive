import 'dart:convert';

import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/connexion/data/compte_api.dart';
import 'package:edudrive/connexion/domain/compte.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

/// Client sans session, avec un serveur simulé.
ClientApi clientDe(MockClientHandler serveur) => ClientApi(
  adresse: 'http://test',
  stockage: StockageMemoire(),
  client: MockClient(serveur),
);

void main() {
  Future<void> inscrire(
    WidgetTester tester, {
    String contact = 'nadia@demo.test',
  }) async {
    await appuyer(tester, 'Créer un compte');
    await saisir(tester, 'Nom', 'Nadia');
    await saisir(tester, 'E-mail ou téléphone', contact);
    await saisir(tester, 'Mot de passe', 'Nadia!2027');
    await saisir(tester, 'Confirmer le mot de passe', 'Nadia!2027');
    await tester.ensureVisible(find.text('Créer mon compte'));
    await tester.tap(find.text('Créer mon compte'));
    await tester.pump();
  }

  testWidgets('Inscription, mauvais code, activation, connexion', (
    tester,
  ) async {
    await lancer(tester);
    await inscrire(tester);
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    await tester.pumpAndSettle();
    expect(find.textContaining('Compte créé'), findsOneWidget);

    await saisir(tester, 'Code à six chiffres', '12');
    await appuyer(tester, 'Activer');
    expect(find.text('Le code contient six chiffres.'), findsOneWidget);
    await saisir(tester, 'Code à six chiffres', '000000');
    await appuyer(tester, 'Activer');
    expect(find.text('Code incorrect ou expiré.'), findsOneWidget);

    await appuyer(tester, 'Renvoyer le code');
    expect(find.textContaining('un nouveau code est envoyé'), findsOneWidget);
    await saisir(tester, 'Code à six chiffres', '123456');
    await appuyer(tester, 'Activer');
    expect(find.text('Votre compte est activé.'), findsOneWidget);

    await appuyer(tester, 'Aller à la connexion');
    await connecter(tester, 'nadia@demo.test', motDePasse: 'Nadia!2027');
    expect(find.text('Espace élève'), findsOneWidget);
    expect(find.textContaining('Aucun forfait.'), findsOneWidget);
    expect(find.text('Aucune leçon.'), findsOneWidget);
  });

  testWidgets('Compte non activé : connexion refusée', (tester) async {
    await lancer(tester);
    await inscrire(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await connecter(tester, 'nadia@demo.test', motDePasse: 'Nadia!2027');
    expect(find.text('Identifiants incorrects.'), findsOneWidget);
  });

  testWidgets('Contact déjà pris, champs vides et mots de passe différents', (
    tester,
  ) async {
    await lancer(tester);
    await inscrire(tester, contact: 'eleve1@demo.test');
    await tester.pumpAndSettle();
    expect(find.text('Ce contact est déjà utilisé.'), findsOneWidget);

    await saisir(tester, 'Nom', '');
    await saisir(tester, 'Confirmer le mot de passe', 'autre');
    await appuyer(tester, 'Créer mon compte');
    expect(find.text('Saisissez votre nom.'), findsOneWidget);
    expect(
      find.text('Les deux mots de passe sont différents.'),
      findsOneWidget,
    );
  });

  testWidgets('Coupure pendant l’inscription : pas de faux succès', (
    tester,
  ) async {
    await lancer(
      tester,
      Services.api(
        adresse: 'http://test',
        stockage: StockageMemoire(),
        client: MockClient((_) async => throw http.ClientException('coupure')),
      ),
    );
    await inscrire(tester);
    await tester.pumpAndSettle();
    expect(find.textContaining('Serveur injoignable'), findsOneWidget);
    expect(find.textContaining('Compte créé'), findsNothing);
  });

  testWidgets('Mot de passe oublié : code, puis nouveau mot de passe', (
    tester,
  ) async {
    await lancer(tester);
    await tester.enterText(find.byType(TextFormField).first, '0600000001');
    await appuyer(tester, 'Mot de passe oublié ?');
    await appuyer(tester, 'Recevoir un code');
    expect(find.text('Indiquez votre adresse e-mail.'), findsOneWidget);
    await saisir(tester, 'Votre e-mail', 'eleve1@demo.test');
    await appuyer(tester, 'Recevoir un code');
    expect(find.textContaining('un code est envoyé'), findsOneWidget);

    await saisir(tester, 'Code à six chiffres', '000000');
    await saisir(tester, 'Nouveau mot de passe', 'faible');
    await appuyer(tester, 'Changer le mot de passe');
    expect(find.textContaining('8 caractères minimum'), findsOneWidget);
    await saisir(tester, 'Nouveau mot de passe', 'Nouveau!2027');
    await saisir(tester, 'Confirmer le mot de passe', 'Nouveau!2027');
    await appuyer(tester, 'Changer le mot de passe');
    expect(find.text('Code incorrect ou expiré.'), findsOneWidget);
    await saisir(tester, 'Code à six chiffres', '123456');
    await appuyer(tester, 'Changer le mot de passe');
    expect(find.textContaining('mot de passe est changé'), findsOneWidget);

    await appuyer(tester, 'Aller à la connexion');
    await connecter(tester, 'eleve1@demo.test');
    expect(find.text('Identifiants incorrects.'), findsOneWidget);
    await connecter(tester, 'eleve1@demo.test', motDePasse: 'Nouveau!2027');
    expect(find.text('Espace élève'), findsOneWidget);
  });

  testWidgets('Adresse inconnue : l’écran ne dit pas si le compte existe', (
    tester,
  ) async {
    await lancer(tester);
    await appuyer(tester, 'Mot de passe oublié ?');
    await saisir(tester, 'Votre e-mail', 'inconnu@demo.test');
    await appuyer(tester, 'Recevoir un code');
    expect(find.textContaining('Si un compte existe'), findsOneWidget);
  });

  test('Mot de passe oublié : routes et champs du contrat', () async {
    final envois = <String, Object?>{};
    final depot = CompteApi(
      clientDe((requete) async {
        envois[requete.url.path] = jsonDecode(requete.body);
        return requete.url.path == '/auth/mot-de-passe/oublie'
            ? http.Response('{"expiresIn":600}', 202)
            : http.Response('', 204);
      }),
    );
    await depot.demanderReinitialisation('n@demo.test');
    await depot.reinitialiser('n@demo.test', '012345', 'Autre!2026');
    expect(envois, {
      '/auth/mot-de-passe/oublie': {'contact': 'n@demo.test'},
      '/auth/mot-de-passe/reinitialisation': {
        'contact': 'n@demo.test',
        'code': '012345',
        'motDePasse': 'Autre!2026',
      },
    });
  });

  test('Mot de passe : règle du contrat', () {
    for (final bon in ['DemoEdu!26', 'Été 2027!x']) {
      expect(erreurMotDePasse(bon), isNull, reason: bon);
    }
    for (final mauvais in [
      'Court!1',
      'sansmajuscule!1',
      'SansChiffre!',
      'SansSpecial1',
      'Avec espace 1',
      'Aa1!${'x' * 70}',
    ]) {
      expect(erreurMotDePasse(mauvais), isNotNull, reason: mauvais);
    }
  });

  test('Inscription et activation : routes et champs du contrat', () async {
    final envois = <String, Object?>{};
    final depot = CompteApi(
      clientDe((requete) async {
        expect(requete.method, 'POST');
        expect(requete.headers.containsKey('Authorization'), isFalse);
        envois[requete.url.path] = jsonDecode(requete.body);
        return requete.url.path == '/auth/activation'
            ? http.Response('', 204)
            : http.Response('{"expiresIn":600}', 202);
      }),
    );
    await depot.inscrire('Nadia', 'n@demo.test', 'DemoEdu!26');
    await depot.renvoyerCode('n@demo.test');
    await depot.activer('n@demo.test', '012345');
    expect(envois, {
      '/auth/inscription': {
        'nom': 'Nadia',
        'contact': 'n@demo.test',
        'motDePasse': 'DemoEdu!26',
      },
      '/auth/activation/renvoi': {'contact': 'n@demo.test'},
      '/auth/activation': {'contact': 'n@demo.test', 'code': '012345'},
    });
  });

  test('Trop de demandes : le message du serveur est gardé', () async {
    final depot = CompteApi(
      clientDe(
        (_) async => http.Response(
          '{"code":"TROP_DE_TENTATIVES","message":"Trop de demandes."}',
          429,
        ),
      ),
    );
    await expectLater(
      depot.renvoyerCode('n@demo.test'),
      throwsA(
        isA<EchecApi>().having(
          (e) => e.message,
          'message',
          'Trop de demandes.',
        ),
      ),
    );
  });
}

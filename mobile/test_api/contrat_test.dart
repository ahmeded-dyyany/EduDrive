// Test avec le VRAI backend de P1, fraîchement démarré (profil p1).
// flutter test test_api --dart-define=API_URL=http://127.0.0.1:8080
import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/reglages.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/connexion/data/compte_api.dart';
import 'package:edudrive/connexion/data/connexion_api.dart';
import 'package:edudrive/connexion/domain/session.dart';
import 'package:edudrive/eleve/data/eleve_api.dart';
import 'package:edudrive/livret/data/livret_api.dart';
import 'package:edudrive/livret/domain/evaluation.dart';
import 'package:edudrive/moniteur/data/moniteur_api.dart';
import 'package:flutter_test/flutter_test.dart' hide Evaluation;

ClientApi nouveauClient() =>
    ClientApi(adresse: Reglages.parDefaut.adresse, stockage: StockageMemoire());

Future<ClientApi> ouvrir(String contact) async {
  final client = nouveauClient();
  await ConnexionApi(client).connecter(contact, 'DemoEdu!26');
  return client;
}

Matcher echec(int statut) =>
    throwsA(isA<EchecApi>().having((e) => e.statut, 'statut', statut));

void main() {
  test('eleve1 réserve 501, eleve2 reçoit 409 sur 502', () async {
    final eleve1 = EleveApi(await ouvrir('eleve1@demo.test'));
    final eleve2 = EleveApi(await ouvrir('eleve2@demo.test'));
    expect((await eleve1.forfait()).soldeMinutes, 120);
    final c501 = (await eleve1.creneaux()).firstWhere((c) => c.id == 501);
    expect(c501.moniteur, 'Amine');
    final c502 = (await eleve2.creneaux()).firstWhere((c) => c.id == 502);

    final premiere = await eleve1.reserver(c501, 'test-api-1');
    expect(premiere.soldeMinutes, 60);
    final rejouee = await eleve1.reserver(c501, 'test-api-1');
    expect(rejouee.id, premiere.id);
    expect((await eleve1.forfait()).soldeMinutes, 60);
    expect((await eleve1.lecons()).single.id, premiere.id);

    await expectLater(eleve2.reserver(c502, 'test-api-2'), echec(409));
    expect((await eleve2.forfait()).soldeMinutes, 120);
    expect((await eleve2.creneaux()).map((c) => c.id), isNot(contains(502)));

    // 90 minutes avec un solde de 60.
    final c506 = (await eleve1.creneaux()).firstWhere((c) => c.id == 506);
    await expectLater(eleve1.reserver(c506, 'test-api-3'), echec(422));

    // Annulation à J+3 : 60 minutes rendues, puis seconde annulation refusée.
    final apercu = await eleve1.apercuAnnulation(premiere.id);
    expect(apercu.remboursementMinutes, 60);
    expect((await eleve1.forfait()).soldeMinutes, 60);
    expect((await eleve1.annuler(premiere.id)).soldeMinutes, 120);
    await expectLater(eleve1.annuler(premiere.id), echec(409));
    await expectLater(eleve2.annuler(premiere.id), echec(403));

    // Report à plus de 24 h : accepté tout de suite, 30 minutes rendues.
    expect(await eleve1.demandes(), isEmpty);
    final seconde = await eleve1.reserver(c501, 'test-api-4');
    final demande = await eleve1.reporter(seconde.id, 505, 'Plus court');
    expect(demande.estAcceptee, isTrue);
    expect((await eleve1.demandes()).single.id, demande.id);
    expect((await eleve1.forfait()).soldeMinutes, 90);
    final reportee = (await eleve1.lecons()).singleWhere(
      (l) => l.id == seconde.id,
    );
    expect(reportee.creneauId, 505);
  });

  test('Compte : réponses sans fuite et refus du serveur', () async {
    final depot = CompteApi(nouveauClient());
    await expectLater(
      depot.inscrire('Sara', 'eleve1@demo.test', 'DemoEdu!26'),
      echec(409),
    );
    await expectLater(
      depot.inscrire('Nadia', 'test-api@demo.test', 'faible'),
      echec(422),
    );
    await depot.inscrire('Nadia', 'test-api@demo.test', 'DemoEdu!26');
    await expectLater(depot.activer('test-api@demo.test', 'x'), echec(400));
    await depot.renvoyerCode('test-api@demo.test');
    await depot.demanderReinitialisation('inconnu@demo.test');
    await expectLater(
      depot.reinitialiser('inconnu@demo.test', '123456', 'DemoEdu!26'),
      echec(401),
    );
  });

  test('moniteur2 fait la leçon 700, eleve3 voit son livret', () async {
    final client = await ouvrir('moniteur2@demo.test');
    final moniteur = MoniteurApi(client);
    expect((await moniteur.planning()).map((l) => l.id), contains(700));
    await expectLater(moniteur.terminer(700), echec(409));
    expect((await moniteur.demarrer(700)).statut, 'EN_COURS');
    expect((await moniteur.terminer(700)).statut, 'TERMINEE');
    final note = await moniteur.evaluer(
      Evaluation(
        leconId: 700,
        competence: 'Freinage',
        niveau: 4,
        commentaire: 'Freinage maîtrisé',
      ),
    );
    expect(note.leconId, 700);
    // Le serveur doit accepter toutes les compétences proposées à l'écran.
    final competences = await moniteur.competences();
    expect(competences, contains('Freinage'));
    for (final nom in competences.where((c) => c != 'Freinage')) {
      await moniteur.evaluer(
        Evaluation(leconId: 700, competence: nom, niveau: 0),
      );
    }
    await expectLater(
      client.envoyer('/lecons/700/evaluations', {
        'competence': 'Virages',
        'niveau': 5,
        'commentaire': null,
      }),
      echec(400),
    );
    await expectLater(moniteur.demarrer(99999), echec(404));

    final eleve3 = LivretApi(await ouvrir('eleve3@demo.test'));
    final livret = await eleve3.livret(104);
    expect(livret, hasLength(competences.length));
    expect(
      livret.singleWhere((e) => e.competence == 'Freinage').commentaire,
      'Freinage maîtrisé',
    );
    final eleve1 = LivretApi(await ouvrir('eleve1@demo.test'));
    await expectLater(eleve1.livret(104), echec(403));
  });

  test('Jeton refusé : renouvellement réel, puis déconnexion', () async {
    final client = await ouvrir('eleve3@demo.test');
    final bonne = client.session!;
    await client.changerSession(
      Session(
        accessToken: 'jeton-invalide',
        refreshToken: bonne.refreshToken,
        id: bonne.id,
        role: bonne.role,
      ),
    );
    expect((await EleveApi(client).forfait()).soldeMinutes, 60);
    final renouvelee = client.session!;
    expect(renouvelee.refreshToken, isNot(bonne.refreshToken));

    await client.deconnecter();
    await client.changerSession(renouvelee);
    await expectLater(EleveApi(client).forfait(), echec(401));
  });

  test('Mauvais mot de passe et compte suspendu', () async {
    final service = ConnexionApi(nouveauClient());
    await expectLater(service.connecter('eleve1@demo.test', 'x'), echec(401));
    await expectLater(
      service.connecter('suspendu@demo.test', 'DemoEdu!26'),
      echec(401),
    );
  });
}

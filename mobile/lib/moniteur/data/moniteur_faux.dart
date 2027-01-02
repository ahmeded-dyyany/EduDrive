import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/evaluation.dart';
import '../domain/moniteur.dart';

class MoniteurFaux implements DepotMoniteur {
  MoniteurFaux(this.serveur);

  final FauxServeur serveur;

  @override
  Future<List<Seance>> planning({DateTime? date}) async {
    await serveur.attendre();
    return serveur.lecons
        .where((l) => l.moniteurId == serveur.idConnecte)
        .where(
          (l) =>
              date == null ||
              (l.debut.year == date.year &&
                  l.debut.month == date.month &&
                  l.debut.day == date.day),
        )
        .toList();
  }

  @override
  Future<Seance> demarrer(int leconId) =>
      _changer(leconId, de: 'CONFIRMEE', vers: 'EN_COURS');

  @override
  Future<Seance> terminer(int leconId) =>
      _changer(leconId, de: 'EN_COURS', vers: 'TERMINEE');

  Future<Seance> _changer(
    int id, {
    required String de,
    required String vers,
  }) async {
    await serveur.attendre();
    final index = serveur.lecons.indexWhere((l) => l.id == id);
    final l = serveur.lecons[index];
    if (l.statut != de) {
      throw const EchecApi(
        statut: 409,
        code: 'TRANSITION_INVALIDE',
        message: 'Cette action est incompatible avec le statut actuel.',
      );
    }
    final maintenant = DateTime.now();
    if (maintenant.isBefore(l.debut)) {
      throw const EchecApi(
        statut: 422,
        code: 'TROP_TOT',
        message: 'La leçon n’a pas encore commencé.',
      );
    }
    final fin = vers == 'TERMINEE' ? maintenant : null;
    final debut = l.debutReel ?? maintenant;
    return serveur.lecons[index] = Seance(
      id: l.id,
      type: l.type,
      debut: l.debut,
      dureeMinutes: l.dureeMinutes,
      statut: vers,
      eleveId: l.eleveId,
      eleve: l.eleve,
      moniteurId: l.moniteurId,
      moniteur: l.moniteur,
      vehiculeId: l.vehiculeId,
      lieu: l.lieu,
      debutReel: debut,
      finReelle: fin,
      dureeReelleMinutes: fin?.difference(debut).inMinutes,
    );
  }

  @override
  Future<List<String>> competences() async {
    await serveur.attendre();
    return FauxServeur.competences;
  }

  @override
  Future<Evaluation> evaluer(Evaluation evaluation) async {
    await serveur.attendre();
    final lecon = serveur.lecons.firstWhere((l) => l.id == evaluation.leconId);
    if (lecon.statut != 'TERMINEE') {
      throw const EchecApi(
        statut: 409,
        code: 'LECON_NON_TERMINEE',
        message: 'Terminez la leçon avant de l’évaluer.',
      );
    }
    final existe = serveur.evaluations.any(
      (e) =>
          e.leconId == evaluation.leconId &&
          e.competence == evaluation.competence,
    );
    if (existe) {
      throw const EchecApi(
        statut: 409,
        code: 'DEJA_EVALUEE',
        message: 'Cette compétence a déjà été évaluée.',
        champ: 'competence',
      );
    }
    serveur.evaluations.add(evaluation);
    return evaluation;
  }
}

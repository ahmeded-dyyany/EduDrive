import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../../lecons/domain/seance.dart';
import '../domain/eleve.dart';

class EleveFaux implements DepotEleve {
  EleveFaux(this.serveur);

  final FauxServeur serveur;

  /// Pour montrer un conflit : quand eleve2 confirme le créneau 502, on fait
  /// comme si eleve1 venait de prendre le 501 (même véhicule).
  bool _conflitJoue = false;

  int get _eleve => serveur.idConnecte!;

  int get _solde =>
      serveur.soldes[_eleve] ??
      (throw const EchecApi(
        statut: 422,
        code: 'FORFAIT_ABSENT',
        message: 'Aucun forfait attribué.',
      ));

  @override
  Future<Forfait> forfait() async {
    await serveur.attendre();
    final maintenant = DateTime.now();
    return Forfait(
      soldeMinutes: _solde,
      finValidite: maintenant.add(const Duration(days: 60)),
      minutesInitiales: 120,
      examensBlancs: 1,
    );
  }

  @override
  Future<List<Seance>> lecons() async {
    await serveur.attendre();
    return serveur.lecons.where((l) => l.eleveId == _eleve).toList();
  }

  @override
  Future<List<Creneau>> creneaux() async {
    await serveur.attendre();
    return serveur.creneaux.where((c) => !serveur.estPris(c, _eleve)).toList();
  }

  @override
  Future<Confirmation> reserver(Creneau creneau, String operationId) async {
    await serveur.attendre();
    final cle = '$_eleve/$operationId';
    if (!serveur.operations.containsKey(cle)) {
      _creer(creneau, cle);
    }
    if (serveur.perdreProchaineReponse) {
      serveur.perdreProchaineReponse = false;
      throw const EchecApi.reseau();
    }
    return Confirmation(
      id: serveur.operations[cle]!,
      statut: 'CONFIRMEE',
      dureeMinutes: creneau.dureeMinutes,
      soldeMinutes: _solde,
    );
  }

  void _creer(Creneau creneau, String cle) {
    final voisin = serveur.creneaux.first;
    if (_eleve == 102 && creneau.id == 502 && !_conflitJoue) {
      _conflitJoue = true;
      if (!serveur.estPris(voisin, 101)) serveur.ajouterLecon(voisin, 101);
    }
    if (serveur.estPris(creneau, _eleve)) {
      throw const EchecApi(
        statut: 409,
        code: 'VEHICULE_OCCUPE',
        message: 'Le véhicule est déjà réservé sur cette plage.',
        champ: 'vehiculeId',
      );
    }
    final reste = _solde - creneau.dureeMinutes;
    if (reste < 0) {
      throw const EchecApi(
        statut: 422,
        code: 'SOLDE_INSUFFISANT',
        message: 'Le forfait ne couvre pas cette durée.',
        champ: 'dureeMinutes',
      );
    }
    serveur.operations[cle] = serveur.ajouterLecon(creneau, _eleve).id;
    serveur.soldes[_eleve] = reste;
  }
}

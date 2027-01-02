import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../../lecons/domain/seance.dart';
import '../domain/demande.dart';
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

  Seance _aVenir(int leconId, String code, String message) {
    final lecon = serveur.lecons.firstWhere((l) => l.id == leconId);
    if (lecon.statut != 'CONFIRMEE' || !DateTime.now().isBefore(lecon.debut)) {
      throw EchecApi(statut: 409, code: code, message: message, champ: 'id');
    }
    return lecon;
  }

  @override
  Future<Annulation> apercuAnnulation(int leconId) async {
    await serveur.attendre();
    final lecon = _aVenir(
      leconId,
      'ANNULATION_IMPOSSIBLE',
      'La leçon ne peut plus être annulée.',
    );
    final credit = FauxServeur.moinsDe24h(lecon) ? 0 : lecon.dureeMinutes;
    return Annulation(
      remboursementMinutes: credit,
      soldeMinutes: _solde + credit,
    );
  }

  @override
  Future<Annulation> annuler(int leconId) async {
    final resultat = await apercuAnnulation(leconId);
    serveur.remplacer(leconId, (l) => l.copie(statut: 'ANNULEE'));
    serveur.soldes[_eleve] = resultat.soldeMinutes;
    serveur.demandes.updateAll(
      (_, d) => d.leconId == leconId && d.estOuverte
          ? _changer(d, 'REFUSEE', 'Leçon annulée')
          : d,
    );
    return resultat;
  }

  /// Comme le serveur : accepté tout de suite à 24 h ou plus de la leçon,
  /// sinon en attente du secrétariat.
  @override
  Future<Demande> reporter(int leconId, int creneauId, String motif) async {
    await serveur.attendre();
    final lecon = _aReporter(leconId);
    if (serveur.demandes.values.any(
      (d) => d.leconId == leconId && d.estOuverte,
    )) {
      throw const EchecApi(
        statut: 409,
        code: 'DEMANDE_EN_COURS',
        message: 'Une demande est déjà ouverte pour cette leçon.',
        champ: 'id',
      );
    }
    final demande = Demande(
      id: serveur.demandes.length + 1,
      leconId: leconId,
      cibleId: creneauId,
      motif: motif,
      statut: 'EN_ATTENTE',
    );
    final cible = _verifierCible(lecon, creneauId);
    if (FauxServeur.moinsDe24h(lecon)) {
      return serveur.demandes[demande.id] = demande;
    }
    return _appliquer(demande, lecon, cible, 'Report direct');
  }

  @override
  Future<List<Demande>> demandes() async {
    await serveur.attendre();
    final ids = {
      for (final l in serveur.lecons)
        if (l.eleveId == _eleve) l.id,
    };
    return [
      for (final d in serveur.demandes.values)
        if (ids.contains(d.leconId)) d,
    ];
  }

  @override
  Future<void> repondre(int demandeId, bool accepter) async {
    await serveur.attendre();
    final demande = serveur.demandes[demandeId]!;
    if (!accepter) {
      serveur.demandes[demandeId] = _changer(
        demande,
        'REFUSEE',
        'Proposition refusée par le demandeur',
      );
      return;
    }
    final lecon = _aReporter(demande.leconId);
    final cible = _verifierCible(lecon, demande.cibleId);
    _appliquer(demande, lecon, cible, demande.reponse);
  }

  Seance _aReporter(int leconId) => _aVenir(
    leconId,
    'REPORT_IMPOSSIBLE',
    'Seule une leçon confirmée à venir peut être déplacée.',
  );

  Creneau _verifierCible(Seance lecon, int creneauId) {
    final cible = serveur.creneaux.firstWhere((c) => c.id == creneauId);
    if (serveur.estPris(cible, _eleve, sauf: lecon.id)) throw _occupe;
    if (_solde + lecon.dureeMinutes < cible.dureeMinutes) {
      throw _soldeInsuffisant;
    }
    return cible;
  }

  Demande _appliquer(
    Demande demande,
    Seance lecon,
    Creneau cible,
    String? reponse,
  ) {
    serveur.soldes[_eleve] = _solde + lecon.dureeMinutes - cible.dureeMinutes;
    serveur.remplacer(lecon.id, (l) => serveur.seance(l.id, cible, l.eleveId));
    return serveur.demandes[demande.id] = _changer(
      demande,
      'ACCEPTEE',
      reponse,
    );
  }

  static Demande _changer(Demande d, String statut, String? reponse) => Demande(
    id: d.id,
    leconId: d.leconId,
    cibleId: d.cibleId,
    motif: d.motif,
    statut: statut,
    reponse: reponse,
  );

  static const _occupe = EchecApi(
    statut: 409,
    code: 'VEHICULE_OCCUPE',
    message: 'Le véhicule est déjà réservé sur cette plage.',
    champ: 'vehiculeId',
  );

  static const _soldeInsuffisant = EchecApi(
    statut: 422,
    code: 'SOLDE_INSUFFISANT',
    message: 'Le forfait ne couvre pas cette durée.',
    champ: 'dureeMinutes',
  );

  void _creer(Creneau creneau, String cle) {
    final voisin = serveur.creneaux.first;
    if (_eleve == 102 && creneau.id == 502 && !_conflitJoue) {
      _conflitJoue = true;
      if (!serveur.estPris(voisin, 101)) serveur.ajouterLecon(voisin, 101);
    }
    if (serveur.estPris(creneau, _eleve)) throw _occupe;
    final reste = _solde - creneau.dureeMinutes;
    if (reste < 0) throw _soldeInsuffisant;
    serveur.operations[cle] = serveur.ajouterLecon(creneau, _eleve).id;
    serveur.soldes[_eleve] = reste;
  }
}

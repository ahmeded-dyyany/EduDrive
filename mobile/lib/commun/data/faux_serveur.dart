import '../../eleve/domain/demande.dart';
import '../../eleve/domain/eleve.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/evaluation.dart';
import '../domain/echec_api.dart';

/// Joue le rôle du serveur en mode « fausses données ».
/// Les comptes sont ceux du contrat P1.
class FauxServeur {
  static const motDePasse = 'DemoEdu!26';
  static const codeTotp = '123456';

  /// Code envoyé pour activer un compte ou changer le mot de passe.
  static const codeContact = '123456';

  static const nonAuthentifie = EchecApi(
    statut: 401,
    code: 'AUTH_INVALIDE',
    message: 'Authentification invalide ou expirée.',
  );

  /// Mêmes noms que le référentiel du backend.
  static const competences = [
    'Démarrage',
    'Freinage',
    'Installation',
    'Distances',
    'Intersections',
    'Signalisation',
    'Conduite de nuit',
    'Dépassements',
    'Anticipation',
    'Manoeuvres',
  ];

  final comptes = {
    'eleve1@demo.test': (id: 101, role: 'ELEVE', nom: 'Sara'),
    'eleve2@demo.test': (id: 102, role: 'ELEVE', nom: 'Yassine'),
    'eleve3@demo.test': (id: 104, role: 'ELEVE', nom: 'Lina'),
    'moniteur1@demo.test': (id: 201, role: 'MONITEUR', nom: 'Amine'),
    'moniteur2@demo.test': (id: 202, role: 'MONITEUR', nom: 'Salma'),
    'secretaire@demo.test': (id: 401, role: 'SECRETAIRE', nom: 'Nora'),
    'admin@demo.test': (id: 402, role: 'ADMINISTRATEUR', nom: 'Rania'),
  };

  /// Mots de passe différents de [motDePasse].
  final motsDePasse = <String, String>{};

  /// Comptes créés mais pas encore activés.
  final inactifs = <String>{};

  static String cleContact(String contact) => contact.trim().toLowerCase();

  int? idConnecte;

  /// Soldes en minutes. Seul ce faux serveur les modifie.
  final soldes = {101: 120, 102: 120, 104: 60};

  /// Leçon déjà créée pour chaque couple élève et `operationId`.
  final operations = <String, int>{};

  final evaluations = <Evaluation>[];

  /// Demandes de report par numéro. La première montre un refus.
  final demandes = {
    1: const Demande(
      id: 1,
      leconId: 701,
      cibleId: 505,
      motif: 'Cours à l’université',
      statut: 'REFUSEE',
      reponse: 'Moniteur absent ce jour-là',
    ),
  };

  /// Pour les tests : réserve vraiment, puis simule une réponse perdue.
  bool perdreProchaineReponse = false;

  static DateTime _jour(int decalage, int heure) {
    final maintenant = DateTime.now();
    return DateTime(
      maintenant.year,
      maintenant.month,
      maintenant.day + decalage,
      heure,
    );
  }

  late final creneaux = [
    for (final (id, heure, duree, type, moniteur, vehicule, lieu) in const [
      (501, 10, 60, 'Circuit', 201, 301, 'Circuit A'),
      (502, 10, 60, 'Circuit', 202, 301, 'Circuit B'),
      (503, 10, 60, 'Conduite en ville', 201, 302, 'Agence'),
      (504, 10, 60, 'Conduite en ville', 202, 302, 'Agence'),
      (505, 11, 30, 'Circuit', 201, 301, 'Circuit A'),
      (506, 12, 90, 'Autoroute', 202, 302, 'Agence'),
    ])
      Creneau(
        id: id,
        debut: _jour(3, heure),
        dureeMinutes: duree,
        type: type,
        moniteurId: moniteur,
        moniteur: _nom(moniteur),
        vehiculeId: vehicule,
        lieu: lieu,
      ),
  ];

  late final lecons = <Seance>[
    Seance(
      id: 700,
      creneauId: 510,
      type: 'Conduite en ville',
      debut: _jour(0, 0),
      dureeMinutes: 60,
      statut: 'CONFIRMEE',
      eleveId: 104,
      eleve: 'Lina',
      moniteurId: 202,
      moniteur: 'Salma',
      vehiculeId: 302,
      lieu: 'Agence',
    ),
    // Demain à minuit, donc à moins de 24 h : annulation sans remboursement.
    Seance(
      id: 701,
      creneauId: 507,
      type: 'Circuit',
      debut: _jour(1, 0),
      dureeMinutes: 60,
      statut: 'CONFIRMEE',
      eleveId: 104,
      eleve: 'Lina',
      moniteurId: 201,
      moniteur: 'Amine',
      vehiculeId: 301,
      lieu: 'Circuit A',
    ),
  ];

  static bool moinsDe24h(Seance lecon) =>
      lecon.debut.isBefore(DateTime.now().add(const Duration(hours: 24)));

  Seance remplacer(int leconId, Seance Function(Seance ancienne) changer) {
    final index = lecons.indexWhere((l) => l.id == leconId);
    return lecons[index] = changer(lecons[index]);
  }

  String _nom(int id) => comptes.values.firstWhere((c) => c.id == id).nom;

  /// Ajoute une leçon confirmée. Ne change pas le solde.
  Seance ajouterLecon(Creneau creneau, int eleveId) {
    final ajoutee = seance(700 + lecons.length, creneau, eleveId);
    lecons.add(ajoutee);
    return ajoutee;
  }

  Seance seance(int id, Creneau creneau, int eleveId) => Seance(
    id: id,
    creneauId: creneau.id,
    type: creneau.type,
    debut: creneau.debut,
    dureeMinutes: creneau.dureeMinutes,
    statut: 'CONFIRMEE',
    eleveId: eleveId,
    eleve: _nom(eleveId),
    moniteurId: creneau.moniteurId,
    moniteur: creneau.moniteur,
    vehiculeId: creneau.vehiculeId,
    lieu: creneau.lieu,
  );

  /// Vrai si l'élève, le moniteur ou le véhicule est déjà pris, [sauf] par la
  /// leçon à déplacer.
  bool estPris(Creneau creneau, int eleveId, {int? sauf}) {
    final fin = creneau.debut.add(Duration(minutes: creneau.dureeMinutes));
    return lecons.any(
      (l) =>
          l.id != sauf &&
          l.statut != 'ANNULEE' &&
          l.debut.isBefore(fin) &&
          creneau.debut.isBefore(
            l.debut.add(Duration(minutes: l.dureeMinutes)),
          ) &&
          (l.eleveId == eleveId ||
              l.moniteurId == creneau.moniteurId ||
              l.vehiculeId == creneau.vehiculeId),
    );
  }

  Future<void> attendre() =>
      Future<void>.delayed(const Duration(milliseconds: 300));

  ({int id, String role, String nom}) verifierCompte(
    String contact,
    String motDePasseSaisi,
  ) {
    final cle = cleContact(contact);
    final compte = comptes[cle];
    if (compte == null ||
        inactifs.contains(cle) ||
        motDePasseSaisi != (motsDePasse[cle] ?? motDePasse)) {
      throw nonAuthentifie;
    }
    return compte;
  }
}

// Modèles de présentation propres à P4. L'adaptateur commun traduit les DTO.
enum Profil { secretaire, administrateur }
enum Vue { calendrier, dossiers, forfaits, affectations, demandes, notifications, examens, messages, disponibilites,
  tableau, utilisateurs, flotte, rapports, audit, ecole, personnel, catalogue, typesLecon, competences, questions, interventions }
enum ActionP4 { dossier, ajuster, affecter, arbitrer, notifier, compte, vehicule, prolonger, examen, message, ecole, personnel, offre, typeLecon, competence, question, intervention, disponibilite }
typedef Champs = Map<String, String>;

class Fiche {
  final String id, titre, resume;
  final Champs valeurs;
  const Fiche(this.id, this.titre, this.resume, this.valeurs);
}

class Periode {
  final DateTime debut, finExclusive;
  const Periode(this.debut, this.finExclusive);
  bool contient(DateTime date) => !date.isBefore(debut) && date.isBefore(finExclusive);
}

// Les identifiants stables servent aux écritures. Les libellés sont affichés.
abstract interface class GestionPort {
  Future<List<Fiche>> lire(Vue vue, Periode periode);
  Future<List<Fiche>> calendrier(Periode periode,{String? vehiculeId,String? moniteurId});
  Future<void> agir(ActionP4 action, String? id, Champs saisie);
  /// Couples identifiant -> libellé autorisés par le serveur pour un formulaire.
  Future<Map<String,String>> options(String champ);
  Future<List<Fiche>> vehiculesCompatibles(String leconId);
  Future<String> configurerTotp();
  Future<void> verifierTotp(String code);
  Future<void> exporter(Periode periode, String format);
  Set<String> get formatsExport;
  Set<String> get rolesAttribuables;
  /// Clé stable de permission -> libellé indicatif. Les valeurs des fiches
  /// utilisateur utilisent la clé "Droit/<clé>" et Autorisé ou Refusé.
  Map<String,String> get droitsConfigurables;
  bool get peutProposerCreneau;
  bool get valideDisponibilites;
}

class ErreurGestion implements Exception {
  final String message;
  const ErreurGestion(this.message);
  @override
  String toString() => message;
}

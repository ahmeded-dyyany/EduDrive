/// Une leçon telle que l'API P1 la décrit (GET /lecons).
class Seance {
  const Seance({
    required this.id,
    required this.type,
    required this.debut,
    required this.dureeMinutes,
    required this.statut,
    required this.eleveId,
    required this.eleve,
    required this.moniteurId,
    required this.moniteur,
    required this.vehiculeId,
    required this.lieu,
    this.debutReel,
    this.finReelle,
    this.dureeReelleMinutes,
  });

  final int id;
  final String type;
  final DateTime debut;
  final int dureeMinutes;
  final String statut;
  final int eleveId;
  final String eleve;
  final int moniteurId;
  final String moniteur;
  final int vehiculeId;
  final String lieu;
  final DateTime? debutReel;
  final DateTime? finReelle;
  final int? dureeReelleMinutes;

  String get libelleStatut => switch (statut) {
    'CONFIRMEE' => 'Confirmée',
    'EN_COURS' => 'En cours',
    'TERMINEE' => 'Terminée',
    'ANNULEE' => 'Annulée',
    'ABSENT' => 'Absent',
    _ => statut,
  };
}

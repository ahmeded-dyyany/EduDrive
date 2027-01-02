/// Une leçon telle que l'API P1 la décrit (GET /lecons).
class Seance {
  const Seance({
    required this.id,
    required this.creneauId,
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

  /// Créneau actuel. Il change après un report.
  final int creneauId;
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

  Seance copie({
    String? statut,
    DateTime? debutReel,
    DateTime? finReelle,
    int? dureeReelleMinutes,
  }) => Seance(
    id: id,
    creneauId: creneauId,
    type: type,
    debut: debut,
    dureeMinutes: dureeMinutes,
    statut: statut ?? this.statut,
    eleveId: eleveId,
    eleve: eleve,
    moniteurId: moniteurId,
    moniteur: moniteur,
    vehiculeId: vehiculeId,
    lieu: lieu,
    debutReel: debutReel ?? this.debutReel,
    finReelle: finReelle ?? this.finReelle,
    dureeReelleMinutes: dureeReelleMinutes ?? this.dureeReelleMinutes,
  );

  String get libelleStatut => switch (statut) {
    'CONFIRMEE' => 'Confirmée',
    'EN_COURS' => 'En cours',
    'TERMINEE' => 'Terminée',
    'ANNULEE' => 'Annulée',
    'ABSENT' => 'Absent',
    _ => statut,
  };
}

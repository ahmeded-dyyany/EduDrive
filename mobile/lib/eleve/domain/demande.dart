/// Demande de report d'une leçon, telle que l'API P1 la décrit.
class Demande {
  const Demande({
    required this.id,
    required this.leconId,
    required this.cibleId,
    required this.motif,
    required this.statut,
    this.reponse,
  });

  final int id;
  final int leconId;

  /// Créneau demandé, ou créneau proposé par le secrétariat.
  final int cibleId;
  final String motif;
  final String statut;
  final String? reponse;

  bool get estAcceptee => statut == 'ACCEPTEE';
  bool get estProposee => statut == 'PROPOSEE';
  bool get estOuverte => statut == 'EN_ATTENTE' || estProposee;

  String get libelleStatut => switch (statut) {
    'ACCEPTEE' => 'Acceptée',
    'EN_ATTENTE' => 'En attente',
    'REFUSEE' => 'Refusée',
    'PROPOSEE' => 'Autre créneau proposé',
    _ => statut,
  };
}

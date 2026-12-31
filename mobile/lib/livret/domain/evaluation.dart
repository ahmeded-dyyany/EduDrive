/// Note d'une compétence, de 0 (non abordé) à 4 (acquis).
class Evaluation {
  Evaluation({
    required this.leconId,
    required this.competence,
    required this.niveau,
    this.commentaire,
  }) {
    if (!estNiveauValide(niveau)) {
      throw ArgumentError.value(niveau, 'niveau', 'attendu entre 0 et 4');
    }
  }

  static const niveauMax = 4;

  static bool estNiveauValide(int niveau) => niveau >= 0 && niveau <= niveauMax;

  final int leconId;
  final String competence;
  final int niveau;
  final String? commentaire;

  String get libelleNiveau => niveau == 0 ? 'Non abordé' : '$niveau / 4';
}

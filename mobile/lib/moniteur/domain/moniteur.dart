import '../../lecons/domain/seance.dart';
import '../../livret/domain/evaluation.dart';

abstract interface class DepotMoniteur {
  /// Leçons affectées au moniteur, pour [date] ou pour toutes les dates.
  Future<List<Seance>> planning({DateTime? date});
  Future<Seance> demarrer(int leconId);
  Future<Seance> terminer(int leconId);
  Future<Evaluation> evaluer(Evaluation evaluation);
}

/// Compétences proposées à la saisie. Le contrat P1 n'a pas de route pour lire
/// un référentiel : cette liste est locale, le serveur accepte un texte libre.
const competencesProposees = [
  'Démarrage',
  'Freinage',
  'Virages',
  'Priorités',
  'Stationnement',
  'Circulation en ville',
];

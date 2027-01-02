import '../../lecons/domain/seance.dart';
import '../../livret/domain/evaluation.dart';

abstract interface class DepotMoniteur {
  /// Leçons affectées au moniteur, pour [date] ou pour toutes les dates.
  Future<List<Seance>> planning({DateTime? date});
  Future<Seance> demarrer(int leconId);
  Future<Seance> terminer(int leconId);
  Future<Evaluation> evaluer(Evaluation evaluation);

  /// Noms des compétences du référentiel. Le serveur refuse les autres.
  Future<List<String>> competences();
}

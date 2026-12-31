import '../../commun/data/client_api.dart';
import '../../lecons/data/seance_json.dart';
import '../domain/depot_livret.dart';
import '../domain/evaluation.dart';

class LivretApi implements DepotLivret {
  LivretApi(this.client);

  final ClientApi client;

  @override
  Future<List<Evaluation>> livret(int eleveId) async => listeDepuisJson(
    await client.lire('/eleves/$eleveId/livret'),
    evaluationDepuisJson,
  );
}

Evaluation evaluationDepuisJson(Map<String, dynamic> json) => Evaluation(
  leconId: json['leconId'] as int,
  competence: json['competence'] as String,
  niveau: json['niveau'] as int,
  commentaire: json['commentaire'] as String?,
);

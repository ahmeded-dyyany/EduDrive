import 'package:intl/intl.dart';

import '../../commun/data/client_api.dart';
import '../../lecons/data/seance_json.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/data/livret_api.dart';
import '../../livret/domain/evaluation.dart';
import '../domain/moniteur.dart';

class MoniteurApi implements DepotMoniteur {
  MoniteurApi(this.client);

  final ClientApi client;

  @override
  Future<List<Seance>> planning({DateTime? date}) async => listeDepuisJson(
    await client.lire(
      '/lecons',
      date == null ? null : {'date': DateFormat('yyyy-MM-dd').format(date)},
    ),
    seanceDepuisJson,
  );

  @override
  Future<Seance> demarrer(int leconId) => _agir(leconId, 'demarrage');

  @override
  Future<Seance> terminer(int leconId) => _agir(leconId, 'fin');

  Future<Seance> _agir(int id, String action) async => seanceDepuisJson(
    await client.envoyer('/lecons/$id/$action') as Map<String, dynamic>,
  );

  @override
  Future<Evaluation> evaluer(Evaluation e) async => evaluationDepuisJson(
    await client.envoyer('/lecons/${e.leconId}/evaluations', {
      'competence': e.competence,
      'niveau': e.niveau,
      'commentaire': e.commentaire,
    }) as Map<String, dynamic>,
  );

  @override
  Future<List<String>> competences() async => listeDepuisJson(
    await client.lire('/competences'),
    (json) => json['nom'] as String,
  );
}

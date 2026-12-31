import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../domain/depot_livret.dart';
import '../domain/evaluation.dart';

class LivretFaux implements DepotLivret {
  LivretFaux(this.serveur);

  final FauxServeur serveur;

  @override
  Future<List<Evaluation>> livret(int eleveId) async {
    await serveur.attendre();
    final id = serveur.idConnecte;
    final leconsEleve = serveur.lecons.where((l) => l.eleveId == eleveId);
    if (id != eleveId && !leconsEleve.any((l) => l.moniteurId == id)) {
      throw const EchecApi(
        statut: 403,
        code: 'ACCES_REFUSE',
        message: 'Action interdite pour ce compte.',
      );
    }
    final ids = {for (final l in leconsEleve) l.id};
    return serveur.evaluations.where((e) => ids.contains(e.leconId)).toList();
  }
}

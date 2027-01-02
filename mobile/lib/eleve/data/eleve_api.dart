import '../../commun/data/client_api.dart';
import '../../lecons/data/seance_json.dart';
import '../../lecons/domain/seance.dart';
import '../domain/demande.dart';
import '../domain/eleve.dart';

class EleveApi implements DepotEleve {
  EleveApi(this.client);

  final ClientApi client;

  @override
  Future<Forfait> forfait() async {
    final json = await client.lire('/moi/forfait') as Map<String, dynamic>;
    return Forfait(
      soldeMinutes: json['soldeMinutes'] as int,
      finValidite: DateTime.parse(json['finValidite'] as String),
      minutesInitiales: json['minutesInitiales'] as int,
      examensBlancs: json['examensBlancs'] as int,
    );
  }

  @override
  Future<List<Seance>> lecons() async =>
      listeDepuisJson(await client.lire('/lecons'), seanceDepuisJson);

  @override
  Future<List<Creneau>> creneaux() async => listeDepuisJson(
    await client.lire('/creneaux'),
    (json) => Creneau(
      id: json['id'] as int,
      debut: DateTime.parse(json['debut'] as String),
      dureeMinutes: json['dureeMinutes'] as int,
      type: json['type'] as String,
      moniteurId: json['moniteurId'] as int,
      moniteur: json['moniteur'] as String,
      vehiculeId: json['vehiculeId'] as int,
      lieu: json['lieu'] as String,
    ),
  );

  @override
  Future<Confirmation> reserver(Creneau creneau, String operationId) async {
    final json = await client.envoyer('/lecons', {
      'creneauId': creneau.id,
      'moniteurId': creneau.moniteurId,
      'vehiculeId': creneau.vehiculeId,
      'dureeMinutes': creneau.dureeMinutes,
      'operationId': operationId,
    }) as Map<String, dynamic>;
    return Confirmation(
      id: json['id'] as int,
      statut: json['statut'] as String,
      dureeMinutes: json['dureeMinutes'] as int,
      soldeMinutes: json['soldeMinutes'] as int,
    );
  }

  @override
  Future<Annulation> apercuAnnulation(int leconId) async =>
      _annulation(await client.lire('/lecons/$leconId/annulation'));

  @override
  Future<Annulation> annuler(int leconId) async =>
      _annulation(await client.envoyer('/lecons/$leconId/annulation'));

  @override
  Future<Demande> reporter(int leconId, int creneauId, String motif) async =>
      _demande(
        await client.envoyer('/lecons/$leconId/report', {
          'creneauId': creneauId,
          'motif': motif,
        }) as Map<String, dynamic>,
      );

  @override
  Future<List<Demande>> demandes() async =>
      listeDepuisJson(await client.lire('/modifications'), _demande);

  @override
  Future<void> repondre(int demandeId, bool accepter) => client.envoyer(
    '/modifications/$demandeId/reponse',
    {'accepter': accepter},
  );

  static Demande _demande(Map<String, dynamic> json) => Demande(
    id: json['id'] as int,
    leconId: json['leconId'] as int,
    cibleId: json['cibleId'] as int,
    motif: json['motif'] as String,
    statut: json['statut'] as String,
    reponse: json['reponse'] as String?,
  );

  static Annulation _annulation(Object? json) {
    final map = json as Map<String, dynamic>;
    return Annulation(
      remboursementMinutes: map['remboursementMinutes'] as int,
      soldeMinutes: map['soldeMinutes'] as int,
    );
  }
}

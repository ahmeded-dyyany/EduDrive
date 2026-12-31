import '../../commun/data/client_api.dart';
import '../domain/session.dart';

class ConnexionApi implements ServiceConnexion {
  ConnexionApi(this.client);

  final ClientApi client;

  @override
  Future<ResultatConnexion> connecter(String contact, String motDePasse) async {
    final reponse = await client.envoyerSansJeton('/auth/connexion', {
      'contact': contact,
      'motDePasse': motDePasse,
    });
    if (reponse.statut == 202) {
      final json = reponse.json as Map<String, dynamic>;
      return DefiTotp(
        defiId: json['defiId'] as String,
        expiresIn: json['expiresIn'] as int,
      );
    }
    return SessionOuverte(await _ouvrir(reponse.json));
  }

  @override
  Future<Session> verifierTotp(String defiId, String code) async {
    final reponse = await client.envoyerSansJeton('/auth/totp', {
      'defiId': defiId,
      'code': code,
    });
    return _ouvrir(reponse.json);
  }

  Future<Session> _ouvrir(Object? json) async {
    final session = sessionDepuisJson(json);
    await client.changerSession(session);
    return session;
  }

  @override
  Future<Session?> restaurer() => client.restaurerSession();

  @override
  Future<void> deconnecter() => client.deconnecter();
}

import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../domain/session.dart';

class ConnexionFausse implements ServiceConnexion {
  ConnexionFausse(this.serveur);

  final FauxServeur serveur;

  Session _ouvrir(int id, String role) {
    serveur.idConnecte = id;
    return Session(
      accessToken: 'faux-acces',
      refreshToken: 'faux-renouvellement',
      id: id,
      role: role,
    );
  }

  @override
  Future<ResultatConnexion> connecter(String contact, String motDePasse) async {
    await serveur.attendre();
    final compte = serveur.verifierCompte(contact, motDePasse);
    if (compte.role == 'ADMINISTRATEUR') {
      return DefiTotp(defiId: 'faux-defi', expiresIn: 120);
    }
    return SessionOuverte(_ouvrir(compte.id, compte.role));
  }

  @override
  Future<Session> verifierTotp(String defiId, String code) async {
    await serveur.attendre();
    if (code != FauxServeur.codeTotp) {
      throw const EchecApi(
        statut: 401,
        code: 'AUTH_INVALIDE',
        message: 'Code incorrect ou expiré.',
      );
    }
    return _ouvrir(402, 'ADMINISTRATEUR');
  }

  @override
  Future<Session?> restaurer() async => null;

  @override
  Future<void> deconnecter() async => serveur.idConnecte = null;
}

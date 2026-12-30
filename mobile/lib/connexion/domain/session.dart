class Session {
  const Session({
    required this.accessToken,
    required this.refreshToken,
    required this.id,
    required this.role,
  });

  final String accessToken;
  final String refreshToken;
  final int id;
  final String role;
}

/// Réponse du serveur à une connexion : session ouverte (200) ou second
/// facteur demandé (202).
sealed class ResultatConnexion {}

class SessionOuverte extends ResultatConnexion {
  SessionOuverte(this.session);
  final Session session;
}

class DefiTotp extends ResultatConnexion {
  DefiTotp({required this.defiId, required this.expiresIn});
  final String defiId;
  final int expiresIn;
}

abstract interface class ServiceConnexion {
  Future<ResultatConnexion> connecter(String contact, String motDePasse);
  Future<Session> verifierTotp(String defiId, String code);

  /// Session gardée depuis le dernier lancement, ou `null`.
  Future<Session?> restaurer();

  /// Ferme la session. Les jetons locaux sont effacés même sans réseau.
  Future<void> deconnecter();
}

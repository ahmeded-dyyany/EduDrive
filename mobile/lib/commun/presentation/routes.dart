/// Noms des routes, partagés avec P4.
abstract final class Routes {
  static const demarrage = '/demarrage';
  static const connexion = '/connexion';
  static const reglages = '/reglages';
  static const prototype = '/prototype';
  static const eleve = '/eleve';
  static const moniteur = '/moniteur';
  static const totp = '/totp';
  static const secretaire = '/gestion/secretaire';
  static const administrateur = '/gestion/administrateur';

  /// Page d'accueil d'un rôle, tel que le serveur l'écrit.
  static String pourRole(String role) => switch (role) {
    'ELEVE' => eleve,
    'MONITEUR' => moniteur,
    'SECRETAIRE' => secretaire,
    'ADMINISTRATEUR' => administrateur,
    _ => connexion,
  };
}

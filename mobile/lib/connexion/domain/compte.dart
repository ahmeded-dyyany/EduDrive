import 'dart:convert';

/// Création et récupération d'un compte, avant toute connexion.
abstract interface class DepotCompte {
  /// Crée un compte élève inactif. Le serveur envoie un code.
  Future<void> inscrire(String nom, String contact, String motDePasse);
  Future<void> activer(String contact, String code);
  Future<void> renvoyerCode(String contact);

  /// Mot de passe oublié : envoie un code par e-mail si le compte existe.
  Future<void> demanderReinitialisation(String contact);
  Future<void> reinitialiser(String contact, String code, String motDePasse);
}

/// Règle du contrat P1. Le serveur la vérifie aussi.
String? erreurMotDePasse(String motDePasse) {
  bool contient(String motif) =>
      RegExp(motif, unicode: true).hasMatch(motDePasse);
  if (utf8.encode(motDePasse).length > 72) return 'Mot de passe trop long.';
  return motDePasse.runes.length >= 8 &&
          contient(r'\p{Lu}') &&
          contient(r'\p{Nd}') &&
          contient(r'[^\p{L}\p{Nd}\s]')
      ? null
      : '8 caractères minimum, avec une majuscule, un chiffre et un '
            'caractère spécial.';
}

String? erreurCode(String code) => RegExp(r'^[0-9]{6}$').hasMatch(code)
    ? null
    : 'Le code contient six chiffres.';

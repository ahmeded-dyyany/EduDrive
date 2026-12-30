import '../domain/echec_api.dart';

/// Joue le rôle du serveur en mode « fausses données ».
/// Les comptes sont ceux du contrat P1.
class FauxServeur {
  static const motDePasse = 'DemoEdu!26';
  static const codeTotp = '123456';

  static const _comptes = {
    'eleve1@demo.test': (id: 101, role: 'ELEVE', nom: 'Sara'),
    'eleve2@demo.test': (id: 102, role: 'ELEVE', nom: 'Yassine'),
    'eleve3@demo.test': (id: 104, role: 'ELEVE', nom: 'Lina'),
    'moniteur1@demo.test': (id: 201, role: 'MONITEUR', nom: 'Amine'),
    'moniteur2@demo.test': (id: 202, role: 'MONITEUR', nom: 'Salma'),
    'secretaire@demo.test': (id: 401, role: 'SECRETAIRE', nom: 'Nora'),
    'admin@demo.test': (id: 402, role: 'ADMINISTRATEUR', nom: 'Rania'),
  };

  int? idConnecte;

  Future<void> attendre() =>
      Future<void>.delayed(const Duration(milliseconds: 300));

  ({int id, String role, String nom}) verifierCompte(
    String contact,
    String motDePasseSaisi,
  ) {
    final compte = _comptes[contact.trim().toLowerCase()];
    if (compte == null || motDePasseSaisi != motDePasse) {
      throw const EchecApi(
        statut: 401,
        code: 'AUTH_INVALIDE',
        message: 'Authentification invalide ou expirée.',
      );
    }
    return compte;
  }
}

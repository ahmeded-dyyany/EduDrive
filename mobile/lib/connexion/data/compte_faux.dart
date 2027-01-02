import '../../commun/data/faux_serveur.dart';
import '../../commun/domain/echec_api.dart';
import '../domain/compte.dart';

/// Le code reçu est toujours [FauxServeur.codeContact].
class CompteFaux implements DepotCompte {
  CompteFaux(this.serveur);

  final FauxServeur serveur;

  @override
  Future<void> inscrire(String nom, String contact, String motDePasse) async {
    await serveur.attendre();
    final cle = FauxServeur.cleContact(contact);
    if (serveur.comptes.containsKey(cle)) {
      throw const EchecApi(
        statut: 409,
        code: 'CONTACT_EXISTANT',
        message: 'Ce contact est déjà utilisé.',
        champ: 'contact',
      );
    }
    serveur.comptes[cle] = (
      id: 1000 + serveur.comptes.length,
      role: 'ELEVE',
      nom: nom,
    );
    serveur.motsDePasse[cle] = motDePasse;
    serveur.inactifs.add(cle);
  }

  @override
  Future<void> activer(String contact, String code) async {
    await serveur.attendre();
    final cle = FauxServeur.cleContact(contact);
    if (code != FauxServeur.codeContact || !serveur.inactifs.remove(cle)) {
      throw FauxServeur.nonAuthentifie;
    }
  }

  @override
  Future<void> renvoyerCode(String contact) => serveur.attendre();

  @override
  Future<void> demanderReinitialisation(String contact) async {
    await serveur.attendre();
    if (!contact.contains('@')) {
      throw const EchecApi(
        statut: 422,
        code: 'EMAIL_REQUIS',
        message: 'Indiquez votre adresse e-mail.',
        champ: 'contact',
      );
    }
  }

  @override
  Future<void> reinitialiser(
    String contact,
    String code,
    String motDePasse,
  ) async {
    await serveur.attendre();
    final cle = FauxServeur.cleContact(contact);
    if (code != FauxServeur.codeContact ||
        !serveur.comptes.containsKey(cle) ||
        serveur.inactifs.contains(cle)) {
      throw FauxServeur.nonAuthentifie;
    }
    serveur.motsDePasse[cle] = motDePasse;
  }
}

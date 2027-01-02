import '../../commun/data/client_api.dart';
import '../domain/compte.dart';

class CompteApi implements DepotCompte {
  CompteApi(this.client);

  final ClientApi client;

  @override
  Future<void> inscrire(String nom, String contact, String motDePasse) =>
      client.envoyerSansJeton('/auth/inscription', {
        'nom': nom,
        'contact': contact,
        'motDePasse': motDePasse,
      });

  @override
  Future<void> activer(String contact, String code) => client.envoyerSansJeton(
    '/auth/activation',
    {'contact': contact, 'code': code},
  );

  @override
  Future<void> renvoyerCode(String contact) =>
      client.envoyerSansJeton('/auth/activation/renvoi', {'contact': contact});
}

import 'stockage.dart';

/// Mode et adresse du serveur. Les valeurs par défaut viennent de
/// `--dart-define=MODE=...` et `--dart-define=API_URL=...`.
class Reglages {
  const Reglages({required this.faussesDonnees, required this.adresse});

  static const parDefaut = Reglages(
    faussesDonnees: String.fromEnvironment('MODE') == 'fausses',
    adresse: String.fromEnvironment(
      'API_URL',
      defaultValue: 'http://10.0.2.2:8080',
    ),
  );

  final bool faussesDonnees;
  final String adresse;

  static Future<Reglages> lire(Stockage stockage) async {
    final mode = await stockage.lire('mode');
    return Reglages(
      faussesDonnees: mode == null
          ? parDefaut.faussesDonnees
          : mode == 'fausses',
      adresse: await stockage.lire('adresse') ?? parDefaut.adresse,
    );
  }

  Future<void> enregistrer(Stockage stockage) async {
    await stockage.ecrire('mode', faussesDonnees ? 'fausses' : 'api');
    await stockage.ecrire('adresse', adresse);
  }

  static bool adresseValide(String texte) {
    final uri = Uri.tryParse(texte.trim());
    return uri != null &&
        (uri.scheme == 'http' || uri.scheme == 'https') &&
        uri.host.isNotEmpty;
  }
}

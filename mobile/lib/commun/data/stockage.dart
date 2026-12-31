import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Petites valeurs gardées sur le téléphone (jetons, réglages).
abstract interface class Stockage {
  Future<String?> lire(String cle);
  Future<void> ecrire(String cle, String? valeur);
}

/// Stockage chiffré par Android.
class StockageSecurise implements Stockage {
  static const _coffre = FlutterSecureStorage();

  @override
  Future<String?> lire(String cle) async {
    try {
      return await _coffre.read(key: cle);
    } on PlatformException {
      return null; // Donnée illisible : l'utilisateur se reconnectera.
    }
  }

  @override
  Future<void> ecrire(String cle, String? valeur) =>
      _coffre.write(key: cle, value: valeur); // `null` efface la clé.
}

/// Pour les tests.
class StockageMemoire implements Stockage {
  final valeurs = <String, String>{};

  @override
  Future<String?> lire(String cle) async => valeurs[cle];

  @override
  Future<void> ecrire(String cle, String? valeur) async {
    if (valeur == null) {
      valeurs.remove(cle);
    } else {
      valeurs[cle] = valeur;
    }
  }
}

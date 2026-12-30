/// Une erreur compréhensible par les écrans.
///
/// [statut] est le code HTTP, ou `null` si aucune réponse n'est arrivée.
class EchecApi implements Exception {
  const EchecApi({
    required this.statut,
    required this.code,
    required this.message,
    this.champ,
  });

  const EchecApi.reseau()
    : this(
        statut: null,
        code: 'RESEAU',
        message: 'Serveur injoignable. Vérifiez la connexion puis réessayez.',
      );

  final int? statut;
  final String code;
  final String message;
  final String? champ;

  bool get estConflit => statut == 409;

  /// Vrai si on ne sait pas si le serveur a traité la demande.
  bool get estIncertain => statut == null || statut! >= 500;

  @override
  String toString() => 'EchecApi($statut, $code, $message)';
}

String messageErreur(Object erreur) =>
    erreur is EchecApi ? erreur.message : 'Une erreur inattendue est survenue.';

import 'package:material_ui/material_ui.dart';

import '../domain/echec_api.dart';

/// Envoi d'une demande au serveur : bouton bloqué pendant l'attente, puis
/// message en cas d'erreur.
mixin Envoi<T extends StatefulWidget> on State<T> {
  bool enCours = false;
  String? erreur;

  Future<void> envoyer(
    Future<void> Function() action, {
    String Function(EchecApi echec)? message,
  }) async {
    // Ferme le clavier, sinon il cache la réponse.
    FocusManager.instance.primaryFocus?.unfocus();
    setState(() {
      enCours = true;
      erreur = null;
    });
    try {
      await action();
    } catch (e) {
      if (!mounted) return;
      setState(
        () => erreur = e is EchecApi && message != null
            ? message(e)
            : messageErreur(e),
      );
    } finally {
      if (mounted) setState(() => enCours = false);
    }
  }
}

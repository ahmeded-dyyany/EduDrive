import 'package:material_ui/material_ui.dart';

import '../../connexion/domain/session.dart';
import '../data/client_api.dart';
import 'composants.dart';

/// Écran d'accueil d'un profil de P4.
///
/// [client] est le client déjà connecté, ou `null` en mode fausses données.
/// [deconnecter] ferme la session et revient à la connexion.
typedef EspaceP4 = Widget Function(ClientApi? client, VoidCallback deconnecter);

/// Points d'entrée des écrans de P4 (`lib/gestion/`).
///
/// Tant qu'une valeur est `null`, une page d'attente s'affiche.
/// Pour raccorder P4, il suffit de renseigner ces trois champs dans main.dart.
class EntreesP4 {
  const EntreesP4({this.totp, this.secretaire, this.administrateur});

  /// `valider` envoie le code au serveur. En cas de refus, il lève un EchecApi
  /// que l'écran de P4 affiche. En cas de succès, le tableau de bord s'ouvre
  /// tout seul. `annuler` revient à la connexion, par exemple si le défi expire.
  final Widget Function(
    DefiTotp defi,
    Future<void> Function(String code) valider,
    VoidCallback annuler,
  )?
  totp;
  final EspaceP4? secretaire;
  final EspaceP4? administrateur;
}

class PageAttenteP4 extends StatelessWidget {
  const PageAttenteP4({
    super.key,
    required this.titre,
    required this.message,
    required this.onRetour,
  });

  final String titre;
  final String message;
  final VoidCallback onRetour;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(titre), automaticallyImplyLeading: false),
    body: VueMessage(
      icone: Icons.construction,
      message: message,
      texteAction: 'Revenir à la connexion',
      onAction: onRetour,
    ),
  );
}

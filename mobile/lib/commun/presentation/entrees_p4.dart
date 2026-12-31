import 'package:material_ui/material_ui.dart';

import '../../connexion/domain/session.dart';
import 'composants.dart';

/// Points d'entrée des écrans de P4 (`lib/gestion/`).
///
/// Tant qu'une valeur est `null`, une page d'attente s'affiche.
/// Pour raccorder P4, il suffit de renseigner ces trois champs dans main.dart.
class EntreesP4 {
  const EntreesP4({this.totp, this.secretaire, this.administrateur});

  /// `valider` envoie le code au serveur. En cas de refus, il lève un EchecApi
  /// que l'écran de P4 affiche. En cas de succès, la navigation est automatique.
  final Widget Function(
    DefiTotp defi,
    Future<void> Function(String code) valider,
  )?
  totp;
  final Widget Function(VoidCallback deconnecter)? secretaire;
  final Widget Function(VoidCallback deconnecter)? administrateur;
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

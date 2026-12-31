import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../domain/eleve.dart';
import 'confirmation_page.dart';

/// Écran 4 : affiché seulement après la réponse de succès du serveur.
class ResultatPage extends StatelessWidget {
  const ResultatPage({
    super.key,
    required this.creneau,
    required this.confirmation,
  });

  final Creneau creneau;
  final Confirmation confirmation;

  @override
  Widget build(BuildContext context) {
    final titres = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: const Text('Réservation')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Icon(Icons.check_circle, size: 64, color: Colors.green),
          const SizedBox(height: 8),
          Text(
            'Leçon confirmée',
            style: titres.headlineSmall,
            textAlign: TextAlign.center,
          ),
          Text('Leçon n° ${confirmation.id}', textAlign: TextAlign.center),
          const SizedBox(height: 16),
          CarteCreneau(creneau: creneau),
          const SizedBox(height: 16),
          Text(
            'Il vous reste ${confirmation.soldeMinutes} min',
            style: titres.titleLarge,
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 24),
          BoutonPrincipal(
            texte: 'Retour à mes leçons',
            onPressed: () => Navigator.of(context).pop(),
          ),
        ],
      ),
    );
  }
}

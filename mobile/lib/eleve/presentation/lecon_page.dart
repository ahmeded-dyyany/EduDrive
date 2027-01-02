import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../lecons/domain/seance.dart';
import '../domain/eleve.dart';
import 'annulation_page.dart';
import 'report_page.dart';

/// Détail d'une leçon de l'élève, avec les actions possibles.
class LeconPage extends StatelessWidget {
  const LeconPage({
    super.key,
    required this.seance,
    required this.depot,
    required this.onChangement,
  });

  final Seance seance;
  final DepotEleve depot;

  /// Appelé quand le serveur a modifié la leçon.
  final VoidCallback onChangement;

  @override
  Widget build(BuildContext context) {
    void ouvrir(Widget page) =>
        Navigator.of(context)
            .push(MaterialPageRoute<void>(builder: (_) => page));

    return Scaffold(
      appBar: AppBar(title: Text('Leçon n° ${seance.id}')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          CarteSeance(seance: seance),
          const SizedBox(height: 16),
          // Le serveur vérifie l'heure et refuse une leçon déjà commencée.
          if (seance.statut == 'CONFIRMEE') ...[
            BoutonPrincipal(
              texte: 'Reporter la leçon',
              onPressed: () => ouvrir(
                ReportPage(
                  seance: seance,
                  depot: depot,
                  onReport: onChangement,
                ),
              ),
            ),
            const SizedBox(height: 8),
            OutlinedButton(
              onPressed: () => ouvrir(
                AnnulationPage(
                  seance: seance,
                  depot: depot,
                  onAnnulation: onChangement,
                ),
              ),
              child: const Text('Annuler la leçon'),
            ),
          ] else
            const Encadre(message: 'Cette leçon ne peut plus être modifiée.'),
        ],
      ),
    );
  }
}

class CarteSeance extends StatelessWidget {
  const CarteSeance({super.key, required this.seance});

  final Seance seance;

  @override
  Widget build(BuildContext context) => Card(
    child: ListTile(
      leading: const Icon(Icons.directions_car_outlined),
      title: Text(formaterDateHeure(seance.debut)),
      subtitle: Text(
        '${seance.type} · ${seance.dureeMinutes} min · '
        '${seance.libelleStatut}\n'
        '${seance.lieu} · Moniteur ${seance.moniteur}',
      ),
      isThreeLine: true,
    ),
  );
}

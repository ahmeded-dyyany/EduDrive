import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/depot_livret.dart';
import '../domain/moniteur.dart';
import 'seance_page.dart';

class PlanningPage extends StatefulWidget {
  const PlanningPage({
    super.key,
    required this.depot,
    required this.livret,
    required this.onDeconnexion,
  });

  final DepotMoniteur depot;
  final DepotLivret livret;
  final VoidCallback onDeconnexion;

  @override
  State<PlanningPage> createState() => _PlanningPageState();
}

class _PlanningPageState extends State<PlanningPage> {
  final _planning = GlobalKey<ChargeurState<List<Seance>>>();
  bool _aujourdhui = true;

  Future<void> _ouvrir(Seance seance) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => SeancePage(
          seance: seance,
          depot: widget.depot,
          livret: widget.livret,
        ),
      ),
    );
    if (mounted) _planning.currentState?.recharger();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Espace moniteur'),
        actions: [
          IconButton(
            tooltip: 'Actualiser',
            onPressed: () => _planning.currentState?.recharger(),
            icon: const Icon(Icons.refresh),
          ),
          IconButton(
            tooltip: 'Se déconnecter',
            onPressed: widget.onDeconnexion,
            icon: const Icon(Icons.logout),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(16),
            child: SegmentedButton<bool>(
              segments: const [
                ButtonSegment(value: true, label: Text('Aujourd’hui')),
                ButtonSegment(value: false, label: Text('Toutes')),
              ],
              selected: {_aujourdhui},
              onSelectionChanged: (choix) {
                setState(() => _aujourdhui = choix.first);
                _planning.currentState?.recharger();
              },
            ),
          ),
          Expanded(
            child: Chargeur<List<Seance>>(
              key: _planning,
              charger: () => widget.depot.planning(
                date: _aujourdhui ? DateTime.now() : null,
              ),
              estVide: (seances) => seances.isEmpty,
              messageVide: 'Aucune leçon sur cette période.',
              construire: (_, seances) => ListView.builder(
                itemCount: seances.length,
                itemBuilder: (_, index) {
                  final seance = seances[index];
                  return ListTile(
                    leading: const Icon(Icons.person_outline),
                    title: Text('${seance.eleve} · ${seance.libelleStatut}'),
                    subtitle: Text(
                      '${formaterDateHeure(seance.debut)}\n'
                      '${seance.type} · ${seance.lieu} · '
                      'Véhicule ${seance.vehiculeId}',
                    ),
                    isThreeLine: true,
                    trailing: Text('${seance.dureeMinutes} min'),
                    onTap: () => _ouvrir(seance),
                  );
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}

import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../domain/depot_livret.dart';
import '../domain/evaluation.dart';

/// Livret d'un élève, lu par lui-même ou par son moniteur.
class LivretPage extends StatefulWidget {
  const LivretPage({super.key, required this.depot, required this.eleveId});

  final DepotLivret depot;
  final int eleveId;

  @override
  State<LivretPage> createState() => _LivretPageState();
}

class _LivretPageState extends State<LivretPage> {
  final _livret = GlobalKey<ChargeurState<List<Evaluation>>>();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Livret'),
        actions: [
          IconButton(
            tooltip: 'Actualiser',
            onPressed: () => _livret.currentState?.recharger(),
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: Chargeur<List<Evaluation>>(
        key: _livret,
        charger: () => widget.depot.livret(widget.eleveId),
        estVide: (evaluations) => evaluations.isEmpty,
        messageVide: 'Aucune compétence évaluée pour le moment.',
        construire: (_, evaluations) => ListView.builder(
          padding: const EdgeInsets.all(16),
          itemCount: evaluations.length,
          itemBuilder: (_, index) {
            final e = evaluations[index];
            final commentaire = e.commentaire ?? '';
            return Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            e.competence,
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                        ),
                        Text(e.libelleNiveau),
                      ],
                    ),
                    const SizedBox(height: 8),
                    ExcludeSemantics(
                      child: LinearProgressIndicator(
                        value: e.niveau / Evaluation.niveauMax,
                      ),
                    ),
                    const SizedBox(height: 8),
                    if (commentaire.isNotEmpty) Text(commentaire),
                    Text(
                      'Leçon n° ${e.leconId}',
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ],
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}

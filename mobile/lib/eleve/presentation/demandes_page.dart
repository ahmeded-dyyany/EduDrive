import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../domain/demande.dart';
import '../domain/eleve.dart';

typedef _Suivi = ({Demande demande, String lecon, String creneau});

/// Suivi des demandes de report : acceptée, en attente ou refusée.
class DemandesPage extends StatefulWidget {
  const DemandesPage({
    super.key,
    required this.depot,
    required this.onChangement,
  });

  final DepotEleve depot;

  /// Appelé quand une réponse a pu déplacer la leçon.
  final VoidCallback onChangement;

  @override
  State<DemandesPage> createState() => _DemandesPageState();
}

class _DemandesPageState extends State<DemandesPage> with Envoi {
  final _demandes = GlobalKey<ChargeurState<List<_Suivi>>>();

  /// Une demande ne contient que des numéros. On cherche les dates dans les
  /// leçons et les créneaux libres.
  Future<List<_Suivi>> _charger() async {
    final demandes = await widget.depot.demandes();
    if (demandes.isEmpty) return [];
    final lecons = await widget.depot.lecons();
    final libres = await widget.depot.creneaux();
    final dates = {
      for (final c in libres) c.id: c.debut,
      for (final l in lecons) l.creneauId: l.debut,
    };
    demandes.sort((a, b) => b.id.compareTo(a.id));
    return [
      for (final d in demandes)
        (
          demande: d,
          lecon: [
            'Leçon n° ${d.leconId}',
            for (final l in lecons)
              if (l.id == d.leconId)
                '${l.type}, le ${formaterDateHeure(l.debut)}',
          ].join(' · '),
          creneau: switch (dates[d.cibleId]) {
            final date? => formaterDateHeure(date),
            null => 'n° ${d.cibleId}',
          },
        ),
    ];
  }

  void _repondre(Demande demande, bool accepter) => envoyer(() async {
    try {
      await widget.depot.repondre(demande.id, accepter);
    } finally {
      // Même après un refus du serveur, on montre l'état réel.
      widget.onChangement();
      _demandes.currentState?.recharger();
    }
  });

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: const Text('Mes demandes'),
      actions: [
        IconButton(
          tooltip: 'Actualiser',
          onPressed: () => _demandes.currentState?.recharger(),
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: Column(
      children: [
        if (erreur != null)
          Padding(
            padding: const EdgeInsets.all(16),
            child: Encadre(message: erreur!, erreur: true),
          ),
        Expanded(
          child: Chargeur<List<_Suivi>>(
            key: _demandes,
            charger: _charger,
            estVide: (suivis) => suivis.isEmpty,
            messageVide: 'Aucune demande de report.',
            construire: (_, suivis) => ListView(
              padding: const EdgeInsets.all(16),
              children: [for (final suivi in suivis) _carte(suivi)],
            ),
          ),
        ),
      ],
    ),
  );

  Widget _carte(_Suivi suivi) {
    final demande = suivi.demande;
    final reponse = demande.reponse ?? '';
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(switch (demande) {
                  _ when demande.estOuverte => Icons.hourglass_top,
                  _ when demande.estAcceptee => Icons.check_circle,
                  _ => Icons.cancel_outlined,
                }),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    demande.libelleStatut,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(suivi.lecon),
            Text(
              '${demande.estProposee ? 'Créneau proposé' : 'Nouveau créneau'}'
              ' : ${suivi.creneau}',
            ),
            Text('Motif : ${demande.motif}'),
            if (reponse.isNotEmpty) Text('Réponse : $reponse'),
            if (demande.estProposee)
              Wrap(
                spacing: 8,
                children: [
                  FilledButton(
                    onPressed: enCours ? null : () => _repondre(demande, true),
                    child: const Text('Accepter'),
                  ),
                  OutlinedButton(
                    onPressed: enCours ? null : () => _repondre(demande, false),
                    child: const Text('Refuser'),
                  ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}

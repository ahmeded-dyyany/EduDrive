import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../../lecons/domain/seance.dart';
import '../domain/eleve.dart';
import 'lecon_page.dart';

/// Annulation : le serveur annonce les minutes rendues, l'élève confirme,
/// puis on affiche le solde renvoyé.
class AnnulationPage extends StatefulWidget {
  const AnnulationPage({
    super.key,
    required this.seance,
    required this.depot,
    required this.onAnnulation,
  });

  final Seance seance;
  final DepotEleve depot;
  final VoidCallback onAnnulation;

  @override
  State<AnnulationPage> createState() => _AnnulationPageState();
}

class _AnnulationPageState extends State<AnnulationPage> with Envoi {
  Annulation? _resultat;

  Future<void> _annuler() async {
    final confirme = await showDialog<bool>(
      context: context,
      builder: (dialogue) => AlertDialog(
        title: const Text('Annuler cette leçon ?'),
        content: const Text('Cette action est définitive.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogue).pop(false),
            child: const Text('Garder la leçon'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(dialogue).pop(true),
            child: const Text('Oui, annuler'),
          ),
        ],
      ),
    );
    if (confirme != true || !mounted) return;
    await envoyer(
      () async {
        final resultat = await widget.depot.annuler(widget.seance.id);
        widget.onAnnulation();
        if (mounted) setState(() => _resultat = resultat);
      },
      message: (e) => e.estIncertain
          ? '${e.message}\nL’annulation n’est pas confirmée. Vérifiez la '
                'leçon dans « Mes leçons » avant de recommencer.'
          : e.message,
    );
  }

  @override
  Widget build(BuildContext context) {
    final resultat = _resultat;
    return Scaffold(
      appBar: AppBar(title: const Text('Annuler la leçon')),
      body: resultat != null
          ? _succes(resultat)
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                CarteSeance(seance: widget.seance),
                const SizedBox(height: 16),
                Chargeur<Annulation>(
                  charger: () =>
                      widget.depot.apercuAnnulation(widget.seance.id),
                  construire: (_, apercu) => _demande(apercu),
                ),
              ],
            ),
    );
  }

  Widget _demande(Annulation apercu) => Column(
    children: [
      apercu.sansRemboursement
          ? Encadre(
              message:
                  'Attention : la leçon commence dans moins de 24 h. '
                  'Vos ${widget.seance.dureeMinutes} minutes ne seront pas '
                  'rendues.',
              erreur: true,
            )
          : Encadre(
              message:
                  'Vos ${apercu.remboursementMinutes} minutes seront rendues.',
            ),
      const SizedBox(height: 16),
      if (erreur != null) ...[
        Encadre(message: erreur!, erreur: true),
        const SizedBox(height: 16),
      ],
      BoutonPrincipal(
        texte: 'Annuler la leçon',
        enCours: enCours,
        onPressed: _annuler,
      ),
    ],
  );

  Widget _succes(Annulation resultat) => VueMessage(
    icone: Icons.check_circle,
    message:
        'Leçon annulée.\n'
        '${resultat.sansRemboursement ? 'Aucune minute rendue' : '${resultat.remboursementMinutes} min rendues'}.\n'
        'Votre solde : ${resultat.soldeMinutes} min',
    texteAction: 'Retour à mes leçons',
    onAction: () => Navigator.of(context).popUntil((route) => route.isFirst),
  );
}

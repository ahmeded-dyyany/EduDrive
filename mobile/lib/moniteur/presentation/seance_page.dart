import 'package:material_ui/material_ui.dart';

import '../../commun/domain/echec_api.dart';
import '../../commun/presentation/composants.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/depot_livret.dart';
import '../../livret/presentation/livret_page.dart';
import '../domain/moniteur.dart';
import 'evaluation_page.dart';

/// Une leçon : démarrer, terminer puis évaluer selon le statut du serveur.
class SeancePage extends StatefulWidget {
  const SeancePage({
    super.key,
    required this.seance,
    required this.depot,
    required this.livret,
  });

  final Seance seance;
  final DepotMoniteur depot;
  final DepotLivret livret;

  @override
  State<SeancePage> createState() => _SeancePageState();
}

class _SeancePageState extends State<SeancePage> {
  late Seance _seance = widget.seance;
  bool _enCours = false;
  String? _erreur;

  Future<void> _agir(Future<Seance> Function(int id) action) async {
    setState(() {
      _enCours = true;
      _erreur = null;
    });
    try {
      final reponse = await action(_seance.id);
      if (mounted) setState(() => _seance = reponse);
    } on EchecApi catch (e) {
      await _relire();
      if (mounted) setState(() => _erreur = e.message);
    } catch (e) {
      if (mounted) setState(() => _erreur = messageErreur(e));
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  /// Après une erreur, l'action a peut-être quand même réussi : on relit le
  /// statut du serveur.
  Future<void> _relire() async {
    try {
      final seances = await widget.depot.planning();
      final trouvees = seances.where((s) => s.id == _seance.id);
      if (mounted && trouvees.isNotEmpty) {
        setState(() => _seance = trouvees.first);
      }
    } on EchecApi {
      return; // Le message de la première erreur suffit.
    }
  }

  Widget? _bouton() => switch (_seance.statut) {
    'CONFIRMEE' => BoutonPrincipal(
      texte: 'Démarrer la leçon',
      enCours: _enCours,
      onPressed: () => _agir(widget.depot.demarrer),
    ),
    'EN_COURS' => BoutonPrincipal(
      texte: 'Terminer la leçon',
      enCours: _enCours,
      onPressed: () => _agir(widget.depot.terminer),
    ),
    'TERMINEE' => BoutonPrincipal(
      texte: 'Évaluer l’élève',
      onPressed: () => Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => EvaluationPage(seance: _seance, depot: widget.depot),
        ),
      ),
    ),
    _ => null,
  };

  @override
  Widget build(BuildContext context) {
    final debut = _seance.debutReel;
    final fin = _seance.finReelle;
    return Scaffold(
      appBar: AppBar(title: Text('Leçon de ${_seance.eleve}')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text(
            _seance.libelleStatut,
            style: Theme.of(context).textTheme.headlineSmall,
          ),
          const SizedBox(height: 8),
          Text(
            '${formaterDateHeure(_seance.debut)} · '
            '${_seance.dureeMinutes} min\n'
            '${_seance.type} · ${_seance.lieu} · '
            'Véhicule ${_seance.vehiculeId}',
          ),
          if (debut != null) Text('Démarrée : ${formaterDateHeure(debut)}'),
          if (fin != null)
            Text(
              'Terminée : ${formaterDateHeure(fin)} '
              '(${_seance.dureeReelleMinutes ?? 0} min)',
            ),
          const SizedBox(height: 24),
          if (_erreur != null) ...[
            Encadre(message: _erreur!, erreur: true),
            const SizedBox(height: 16),
          ],
          ?_bouton(),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) =>
                    LivretPage(depot: widget.livret, eleveId: _seance.eleveId),
              ),
            ),
            child: const Text('Livret de l’élève'),
          ),
        ],
      ),
    );
  }
}

import 'package:material_ui/material_ui.dart';

import '../../commun/domain/echec_api.dart';
import '../../commun/presentation/composants.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/evaluation.dart';
import '../domain/moniteur.dart';

/// Une compétence est envoyée à la fois, comme le demande le contrat P1.
class EvaluationPage extends StatefulWidget {
  const EvaluationPage({super.key, required this.seance, required this.depot});

  final Seance seance;
  final DepotMoniteur depot;

  @override
  State<EvaluationPage> createState() => _EvaluationPageState();
}

class _EvaluationPageState extends State<EvaluationPage> {
  final _commentaire = TextEditingController();
  final _enregistrees = <Evaluation>[];
  String? _competence;
  int? _niveau;
  bool _enCours = false;
  String? _erreur;

  @override
  void dispose() {
    _commentaire.dispose();
    super.dispose();
  }

  Future<void> _enregistrer() async {
    // Ferme le clavier, sinon il cache la réponse.
    FocusManager.instance.primaryFocus?.unfocus();
    final competence = _competence;
    final niveau = _niveau;
    if (competence == null || niveau == null) {
      setState(() => _erreur = 'Choisissez une compétence et un niveau.');
      return;
    }
    setState(() {
      _enCours = true;
      _erreur = null;
    });
    try {
      final reponse = await widget.depot.evaluer(
        Evaluation(
          leconId: widget.seance.id,
          competence: competence,
          niveau: niveau,
          commentaire: _commentaire.text.trim(),
        ),
      );
      if (!mounted) return;
      setState(() {
        _enregistrees.add(reponse);
        _competence = null;
        _niveau = null;
        _commentaire.clear();
      });
    } catch (e) {
      if (mounted) setState(() => _erreur = messageErreur(e));
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final titres = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: Text('Évaluer ${widget.seance.eleve}')),
      body: Chargeur<List<String>>(
        charger: widget.depot.competences,
        estVide: (competences) => competences.isEmpty,
        messageVide: 'Aucune compétence dans le référentiel.',
        construire: (_, competences) => ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Text('Compétence', style: titres.titleMedium),
            Wrap(
              spacing: 8,
              children: [
                for (final competence in competences)
                  ChoiceChip(
                    label: Text(competence),
                    selected: _competence == competence,
                    onSelected: (_) => setState(() => _competence = competence),
                  ),
              ],
            ),
            const SizedBox(height: 16),
            Text('Niveau', style: titres.titleMedium),
            const SizedBox(height: 8),
            SegmentedButton<int>(
              emptySelectionAllowed: true,
              showSelectedIcon: false,
              segments: [
                for (var n = 0; n <= Evaluation.niveauMax; n++)
                  ButtonSegment(value: n, label: Text('$n')),
              ],
              selected: {?_niveau},
              onSelectionChanged: (choix) =>
                  setState(() => _niveau = choix.firstOrNull),
            ),
            const SizedBox(height: 4),
            const Text('0 = non abordé · 4 = acquis'),
            const SizedBox(height: 16),
            ChampTexte(
              libelle: 'Commentaire (facultatif)',
              controleur: _commentaire,
              lignes: 3,
              longueurMax: 1000,
            ),
            const SizedBox(height: 16),
            if (_erreur != null) ...[
              Encadre(message: _erreur!, erreur: true),
              const SizedBox(height: 16),
            ],
            BoutonPrincipal(
              texte: 'Enregistrer',
              enCours: _enCours,
              onPressed: _enregistrer,
            ),
            const SizedBox(height: 16),
            for (final e in _enregistrees)
              Encadre(
                message: 'Enregistré : ${e.competence} · ${e.libelleNiveau}',
              ),
          ],
        ),
      ),
    );
  }
}

import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../../lecons/domain/seance.dart';
import '../domain/demande.dart';
import '../domain/eleve.dart';
import 'demandes_page.dart';
import 'lecon_page.dart';

/// Report : choisir un créneau et donner un motif. Le serveur accepte tout de
/// suite, ou met la demande en attente à moins de 24 h de la leçon.
class ReportPage extends StatefulWidget {
  const ReportPage({
    super.key,
    required this.seance,
    required this.depot,
    required this.onReport,
  });

  final Seance seance;
  final DepotEleve depot;
  final VoidCallback onReport;

  @override
  State<ReportPage> createState() => _ReportPageState();
}

class _ReportPageState extends State<ReportPage> with Envoi {
  final _creneaux = GlobalKey<ChargeurState<List<Creneau>>>();
  final _motif = TextEditingController();
  Creneau? _choix;
  Demande? _resultat;

  @override
  void dispose() {
    _motif.dispose();
    super.dispose();
  }

  void _choisir(Creneau creneau) => setState(() {
    _choix = creneau;
    erreur = null;
  });

  void _demander() {
    final choix = _choix;
    final motif = _motif.text.trim();
    if (choix == null || motif.isEmpty) {
      setState(() => erreur = 'Saisissez un motif et choisissez un créneau.');
      return;
    }
    envoyer(
      () async {
        final demande = await widget.depot.reporter(
          widget.seance.id,
          choix.id,
          motif,
        );
        widget.onReport();
        if (mounted) setState(() => _resultat = demande);
      },
      message: (e) {
        if (e.estConflit) {
          // La place a pu être prise : on relit les créneaux libres.
          _choix = null;
          _creneaux.currentState?.recharger();
        }
        return e.estIncertain
            ? '${e.message}\nLa demande n’est pas confirmée. Vérifiez dans '
                  '« Mes demandes » avant de recommencer.'
            : e.message;
      },
    );
  }

  void _voirDemandes() => Navigator.of(context).pushAndRemoveUntil(
    MaterialPageRoute<void>(
      builder: (_) =>
          DemandesPage(depot: widget.depot, onChangement: widget.onReport),
    ),
    (route) => route.isFirst,
  );

  @override
  Widget build(BuildContext context) {
    final resultat = _resultat;
    return Scaffold(
      appBar: AppBar(title: const Text('Reporter la leçon')),
      body: resultat != null
          ? VueMessage(
              icone: resultat.estAcceptee
                  ? Icons.check_circle
                  : Icons.hourglass_top,
              message: resultat.estAcceptee
                  ? 'Report accepté.\nNouvelle date : '
                        '${formaterDateHeure(_choix!.debut)}'
                  : 'Demande envoyée. Le secrétariat doit répondre.\n'
                        'En attendant, votre leçon garde sa date.',
              texteAction: 'Voir mes demandes',
              onAction: _voirDemandes,
            )
          : Column(
              children: [
                Expanded(child: _formulaire()),
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    children: [
                      if (erreur != null) ...[
                        Encadre(message: erreur!, erreur: true),
                        const SizedBox(height: 8),
                      ],
                      BoutonPrincipal(
                        texte: 'Demander le report',
                        enCours: enCours,
                        onPressed: _demander,
                      ),
                    ],
                  ),
                ),
              ],
            ),
    );
  }

  Widget _formulaire() => ListView(
    padding: const EdgeInsets.all(16),
    children: [
      CarteSeance(seance: widget.seance),
      const SizedBox(height: 8),
      const Text(
        'À moins de 24 h de la leçon, le secrétariat doit donner son accord.',
      ),
      const SizedBox(height: 16),
      ChampTexte(libelle: 'Motif', controleur: _motif, longueurMax: 250),
      const SizedBox(height: 8),
      Text('Nouveau créneau', style: Theme.of(context).textTheme.titleMedium),
      Chargeur<List<Creneau>>(
        key: _creneaux,
        charger: widget.depot.creneaux,
        estVide: (creneaux) => creneaux.isEmpty,
        messageVide: 'Aucun créneau libre.',
        construire: (_, creneaux) => Column(
          children: [
            for (final c in creneaux)
              ListTile(
                selected: _choix?.id == c.id,
                leading: Icon(
                  _choix?.id == c.id
                      ? Icons.radio_button_checked
                      : Icons.radio_button_off,
                ),
                title: Text(formaterDateHeure(c.debut)),
                subtitle: Text('${c.type} · ${c.lieu}\nMoniteur ${c.moniteur}'),
                isThreeLine: true,
                trailing: Text('${c.dureeMinutes} min'),
                onTap: enCours ? null : () => _choisir(c),
              ),
          ],
        ),
      ),
    ],
  );
}

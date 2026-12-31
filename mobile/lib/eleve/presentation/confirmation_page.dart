import 'package:material_ui/material_ui.dart';

import '../../commun/domain/echec_api.dart';
import '../../commun/presentation/composants.dart';
import '../domain/eleve.dart';
import 'resultat_page.dart';

/// Écran 3 : vérification, envoi au serveur et gestion du conflit.
class ConfirmationPage extends StatefulWidget {
  const ConfirmationPage({
    super.key,
    required this.creneau,
    required this.depot,
    required this.operations,
    required this.onReservation,
  });

  final Creneau creneau;
  final DepotEleve depot;
  final OperationsReservation operations;
  final VoidCallback onReservation;

  @override
  State<ConfirmationPage> createState() => _ConfirmationPageState();
}

class _ConfirmationPageState extends State<ConfirmationPage> {
  final _forfait = GlobalKey<ChargeurState<Forfait>>();
  late Creneau _creneau = widget.creneau;
  bool _enCours = false;
  String? _erreur;
  bool _conflit = false;
  bool _aReessayer = false;
  Creneau? _proposition;

  Future<void> _confirmer() async {
    setState(() {
      _enCours = true;
      _erreur = null;
    });
    final operationId = widget.operations.idPour(_creneau.id);
    try {
      final confirmation = await widget.depot.reserver(_creneau, operationId);
      widget.operations.terminer(_creneau.id);
      widget.onReservation();
      if (!mounted) return;
      Navigator.of(context).pushAndRemoveUntil(
        MaterialPageRoute<void>(
          builder: (_) =>
              ResultatPage(creneau: _creneau, confirmation: confirmation),
        ),
        (route) => route.isFirst,
      );
    } on EchecApi catch (e) {
      if (e.estConflit) {
        await _traiterConflit(e);
      } else {
        _montrerEchec(e, operationId);
      }
    } catch (e) {
      if (mounted) setState(() => _erreur = messageErreur(e));
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  void _montrerEchec(EchecApi e, String operationId) {
    if (!mounted) return;
    setState(() {
      _aReessayer = e.estIncertain;
      _erreur = switch (e) {
        _ when e.estIncertain =>
          '${e.message}\nLa réservation n’est pas confirmée. Vous pouvez '
              'réessayer : la leçon ne sera pas comptée deux fois.',
        _ when e.code == 'SOLDE_INSUFFISANT' =>
          '${e.message}\nRéférence pour le secrétariat : $operationId',
        _ => e.message,
      };
    });
  }

  /// La place est prise : on recharge les créneaux et le solde du serveur.
  Future<void> _traiterConflit(EchecApi e) async {
    widget.operations.terminer(_creneau.id);
    Creneau? proposition;
    try {
      proposition = proposerAutre(_creneau, await widget.depot.creneaux());
    } on EchecApi {
      proposition = null; // Le bouton « Voir les créneaux » reste disponible.
    }
    if (!mounted) return;
    _forfait.currentState?.recharger();
    setState(() {
      _conflit = true;
      _erreur =
          'Ce créneau vient d’être pris. ${e.message}\n'
          'Rien n’a été débité.';
      _proposition = proposition;
    });
  }

  void _choisirProposition() => setState(() {
    _creneau = _proposition!;
    _proposition = null;
    _conflit = false;
    _aReessayer = false;
    _erreur = null;
  });

  @override
  Widget build(BuildContext context) {
    final proposition = _proposition;
    return Scaffold(
      appBar: AppBar(title: const Text('Confirmer la réservation')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          CarteCreneau(creneau: _creneau),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Chargeur<Forfait>(
                key: _forfait,
                charger: widget.depot.forfait,
                construire: (_, forfait) => Text(
                  'Solde actuel : ${forfait.soldeMinutes} min\n'
                  'Coût de la leçon : ${_creneau.dureeMinutes} min',
                ),
              ),
            ),
          ),
          const SizedBox(height: 16),
          if (_erreur != null) ...[
            Encadre(message: _erreur!, erreur: true),
            const SizedBox(height: 16),
          ],
          if (!_conflit)
            BoutonPrincipal(
              texte: _aReessayer ? 'Réessayer' : 'Confirmer',
              enCours: _enCours,
              onPressed: _confirmer,
            )
          else ...[
            if (proposition != null) ...[
              const Text('Autre créneau proposé :'),
              CarteCreneau(creneau: proposition),
              const SizedBox(height: 8),
              BoutonPrincipal(
                texte: 'Choisir ce créneau',
                onPressed: _choisirProposition,
              ),
              const SizedBox(height: 8),
            ],
            OutlinedButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('Voir les créneaux'),
            ),
          ],
        ],
      ),
    );
  }
}

class CarteCreneau extends StatelessWidget {
  const CarteCreneau({super.key, required this.creneau});

  final Creneau creneau;

  @override
  Widget build(BuildContext context) => Card(
    child: ListTile(
      leading: const Icon(Icons.event),
      title: Text(formaterDateHeure(creneau.debut)),
      subtitle: Text(
        '${creneau.type} · ${creneau.dureeMinutes} min\n'
        '${creneau.lieu} · Moniteur ${creneau.moniteurId} · '
        'Véhicule ${creneau.vehiculeId}',
      ),
      isThreeLine: true,
    ),
  );
}

import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../domain/eleve.dart';
import 'confirmation_page.dart';

/// Écran 2 : choix d'un créneau libre.
class CreneauxPage extends StatefulWidget {
  const CreneauxPage({
    super.key,
    required this.depot,
    required this.operations,
    required this.onReservation,
  });

  final DepotEleve depot;
  final OperationsReservation operations;
  final VoidCallback onReservation;

  @override
  State<CreneauxPage> createState() => _CreneauxPageState();
}

class _CreneauxPageState extends State<CreneauxPage> {
  final _creneaux = GlobalKey<ChargeurState<List<Creneau>>>();

  Future<void> _choisir(Creneau creneau) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => ConfirmationPage(
          creneau: creneau,
          depot: widget.depot,
          operations: widget.operations,
          onReservation: widget.onReservation,
        ),
      ),
    );
    // Au retour, la liste a pu changer.
    if (mounted) _creneaux.currentState?.recharger();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Créneaux libres')),
      body: Chargeur<List<Creneau>>(
        key: _creneaux,
        charger: widget.depot.creneaux,
        estVide: (creneaux) => creneaux.isEmpty,
        messageVide: 'Aucun créneau libre.',
        construire: (_, creneaux) => ListView.separated(
          itemCount: creneaux.length,
          separatorBuilder: (_, _) => const Divider(height: 1),
          itemBuilder: (_, index) {
            final creneau = creneaux[index];
            return ListTile(
              title: Text(formaterDateHeure(creneau.debut)),
              subtitle: Text(
                '${creneau.type} · ${creneau.lieu}\n'
                'Moniteur ${creneau.moniteurId} · '
                'Véhicule ${creneau.vehiculeId}',
              ),
              isThreeLine: true,
              trailing: Text('${creneau.dureeMinutes} min'),
              onTap: () => _choisir(creneau),
            );
          },
        ),
      ),
    );
  }
}

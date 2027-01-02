import 'package:material_ui/material_ui.dart';

import '../../commun/domain/echec_api.dart';
import '../../commun/presentation/composants.dart';
import '../../lecons/domain/seance.dart';
import '../../livret/domain/depot_livret.dart';
import '../../livret/presentation/livret_page.dart';
import '../domain/eleve.dart';
import 'creneaux_page.dart';
import 'demandes_page.dart';
import 'lecon_page.dart';

/// Écran 1 : solde et leçons.
class EleveAccueilPage extends StatefulWidget {
  const EleveAccueilPage({
    super.key,
    required this.depot,
    required this.livret,
    required this.eleveId,
    required this.onDeconnexion,
  });

  final DepotEleve depot;
  final DepotLivret livret;
  final int eleveId;
  final VoidCallback onDeconnexion;

  @override
  State<EleveAccueilPage> createState() => _EleveAccueilPageState();
}

class _EleveAccueilPageState extends State<EleveAccueilPage> {
  final _forfait = GlobalKey<ChargeurState<Forfait?>>();
  final _lecons = GlobalKey<ChargeurState<List<Seance>>>();
  final _operations = OperationsReservation();

  void _recharger() {
    _forfait.currentState?.recharger();
    _lecons.currentState?.recharger();
  }

  /// Un nouveau compte n'a pas encore de forfait : ce n'est pas une panne.
  Future<Forfait?> _chargerForfait() async {
    try {
      return await widget.depot.forfait();
    } on EchecApi catch (e) {
      if (e.code == 'FORFAIT_ABSENT') return null;
      rethrow;
    }
  }

  Future<void> _ouvrirCreneaux() async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CreneauxPage(
          depot: widget.depot,
          operations: _operations,
          onReservation: _recharger,
        ),
      ),
    );
  }

  void _ouvrirLecon(Seance seance) => Navigator.of(context).push(
    MaterialPageRoute<void>(
      builder: (_) => LeconPage(
        seance: seance,
        depot: widget.depot,
        onChangement: _recharger,
      ),
    ),
  );

  void _ouvrirDemandes() => Navigator.of(context).push(
    MaterialPageRoute<void>(
      builder: (_) =>
          DemandesPage(depot: widget.depot, onChangement: _recharger),
    ),
  );

  void _ouvrirLivret() => Navigator.of(context).push(
    MaterialPageRoute<void>(
      builder: (_) => LivretPage(depot: widget.livret, eleveId: widget.eleveId),
    ),
  );

  @override
  Widget build(BuildContext context) {
    final titres = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Espace élève'),
        actions: [
          IconButton(
            tooltip: 'Actualiser',
            onPressed: _recharger,
            icon: const Icon(Icons.refresh),
          ),
          IconButton(
            tooltip: 'Se déconnecter',
            onPressed: widget.onDeconnexion,
            icon: const Icon(Icons.logout),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Chargeur<Forfait?>(
                key: _forfait,
                charger: _chargerForfait,
                estVide: (forfait) => forfait == null,
                messageVide:
                    'Aucun forfait. Le secrétariat doit vous en attribuer un.',
                construire: (_, forfait) => Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text('Solde du forfait'),
                    Text(
                      '${forfait!.soldeMinutes} min',
                      style: titres.displaySmall,
                    ),
                    Text(
                      'Valable jusqu’au ${formaterDate(forfait.finValidite)}',
                    ),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(height: 16),
          BoutonPrincipal(
            texte: 'Réserver une leçon',
            onPressed: _ouvrirCreneaux,
          ),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _ouvrirLivret,
            child: const Text('Mon livret'),
          ),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _ouvrirDemandes,
            child: const Text('Mes demandes de report'),
          ),
          const SizedBox(height: 24),
          Text('Mes leçons', style: titres.titleLarge),
          Chargeur<List<Seance>>(
            key: _lecons,
            charger: widget.depot.lecons,
            estVide: (lecons) => lecons.isEmpty,
            messageVide: 'Aucune leçon.',
            construire: (_, lecons) => Column(
              children: [
                for (final lecon in lecons)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: const Icon(Icons.directions_car_outlined),
                    title: Text('${lecon.type} · ${lecon.libelleStatut}'),
                    subtitle: Text(
                      '${formaterDateHeure(lecon.debut)}\n'
                      '${lecon.moniteur} · ${lecon.lieu}',
                    ),
                    isThreeLine: true,
                    trailing: Text('${lecon.dureeMinutes} min'),
                    onTap: () => _ouvrirLecon(lecon),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

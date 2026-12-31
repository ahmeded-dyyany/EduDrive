import 'package:material_ui/material_ui.dart';

import '../../commun/data/reglages.dart';
import '../../commun/presentation/composants.dart';

/// Choix du mode et de l'adresse, utile pour un vrai téléphone.
class ReglagesPage extends StatefulWidget {
  const ReglagesPage({
    super.key,
    required this.reglages,
    required this.onEnregistrer,
  });

  final Reglages reglages;
  final Future<void> Function(Reglages) onEnregistrer;

  @override
  State<ReglagesPage> createState() => _ReglagesPageState();
}

class _ReglagesPageState extends State<ReglagesPage> {
  late bool _fausses = widget.reglages.faussesDonnees;
  late final _adresse = TextEditingController(text: widget.reglages.adresse);
  String? _erreur;

  @override
  void dispose() {
    _adresse.dispose();
    super.dispose();
  }

  void _enregistrer() {
    if (!Reglages.adresseValide(_adresse.text)) {
      setState(() => _erreur = 'Exemple attendu : http://192.168.1.20:8080');
      return;
    }
    widget.onEnregistrer(
      Reglages(faussesDonnees: _fausses, adresse: _adresse.text.trim()),
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Réglages')),
    body: ListView(
      padding: const EdgeInsets.all(16),
      children: [
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Fausses données'),
          subtitle: const Text('Pour montrer l’application sans serveur.'),
          value: _fausses,
          onChanged: (valeur) => setState(() => _fausses = valeur),
        ),
        const SizedBox(height: 16),
        ChampTexte(
          libelle: 'Adresse du serveur',
          controleur: _adresse,
          clavier: TextInputType.url,
        ),
        const SizedBox(height: 16),
        if (_erreur != null) ...[
          Encadre(message: _erreur!, erreur: true),
          const SizedBox(height: 16),
        ],
        BoutonPrincipal(texte: 'Enregistrer', onPressed: _enregistrer),
      ],
    ),
  );
}

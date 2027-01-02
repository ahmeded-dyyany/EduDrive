import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../domain/compte.dart';

/// Activation du compte avec le code à six chiffres, valable 10 minutes.
class ActivationPage extends StatefulWidget {
  const ActivationPage({
    super.key,
    required this.depot,
    this.contact = '',
    this.message,
  });

  final DepotCompte depot;
  final String contact;
  final String? message;

  @override
  State<ActivationPage> createState() => _ActivationPageState();
}

class _ActivationPageState extends State<ActivationPage> with Envoi {
  final _formulaire = GlobalKey<FormState>();
  late final _contact = TextEditingController(text: widget.contact);
  final _code = TextEditingController();
  late String? _message = widget.message;
  bool _active = false;

  @override
  void dispose() {
    _contact.dispose();
    _code.dispose();
    super.dispose();
  }

  void _activer() {
    if (!_formulaire.currentState!.validate()) return;
    envoyer(
      () async {
        await widget.depot.activer(_contact.text.trim(), _code.text);
        if (mounted) setState(() => _active = true);
      },
      message: (e) => e.statut == 401 ? 'Code incorrect ou expiré.' : e.message,
    );
  }

  void _renvoyer() {
    final contact = _contact.text.trim();
    if (contact.isEmpty) {
      setState(() => erreur = 'Saisissez votre contact.');
      return;
    }
    envoyer(() async {
      await widget.depot.renvoyerCode(contact);
      if (!mounted) return;
      _code.clear();
      // Le serveur ne dit pas si le contact existe.
      setState(
        () => _message =
            'Si ce compte attend une activation, un nouveau code est envoyé. '
            'L’ancien ne marche plus.',
      );
    });
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Activer mon compte')),
    body: _active
        ? VueMessage(
            icone: Icons.check_circle,
            message: 'Votre compte est activé.',
            texteAction: 'Aller à la connexion',
            onAction: () => Navigator.of(context).pop(),
          )
        : Form(
            key: _formulaire,
            child: ListView(
              padding: const EdgeInsets.all(24),
              children: [
                if (erreur != null || _message != null) ...[
                  Encadre(message: erreur ?? _message!, erreur: erreur != null),
                  const SizedBox(height: 16),
                ],
                ChampTexte(
                  libelle: 'E-mail ou téléphone',
                  controleur: _contact,
                  clavier: TextInputType.emailAddress,
                  erreurSiVide: 'Saisissez votre contact.',
                ),
                const SizedBox(height: 16),
                ChampTexte(
                  libelle: 'Code à six chiffres',
                  controleur: _code,
                  clavier: TextInputType.number,
                  longueurMax: 6,
                  valider: erreurCode,
                ),
                const SizedBox(height: 16),
                BoutonPrincipal(
                  texte: 'Activer',
                  enCours: enCours,
                  onPressed: _activer,
                ),
                TextButton(
                  onPressed: enCours ? null : _renvoyer,
                  child: const Text('Renvoyer le code'),
                ),
              ],
            ),
          ),
  );
}

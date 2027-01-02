import 'package:material_ui/material_ui.dart';

import '../../commun/domain/echec_api.dart';
import '../../commun/presentation/composants.dart';
import '../domain/compte.dart';
import '../domain/session.dart';
import 'activation_page.dart';
import 'inscription_page.dart';
import 'mot_de_passe_page.dart';

class ConnexionPage extends StatefulWidget {
  const ConnexionPage({
    super.key,
    required this.service,
    required this.compte,
    required this.onSession,
    required this.onDefi,
    this.message,
    this.actions = const [],
    this.pied,
  });

  final ServiceConnexion service;
  final DepotCompte compte;
  final void Function(Session session) onSession;
  final void Function(DefiTotp defi) onDefi;

  /// Par exemple « Votre session a expiré ».
  final String? message;
  final List<Widget> actions;
  final Widget? pied;

  @override
  State<ConnexionPage> createState() => _ConnexionPageState();
}

class _ConnexionPageState extends State<ConnexionPage> {
  final _formulaire = GlobalKey<FormState>();
  final _contact = TextEditingController();
  final _motDePasse = TextEditingController();
  bool _enCours = false;
  String? _erreur;

  @override
  void dispose() {
    _contact.dispose();
    _motDePasse.dispose();
    super.dispose();
  }

  void _ouvrir(Widget page) =>
      Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => page));

  Future<void> _connecter() async {
    FocusManager.instance.primaryFocus?.unfocus();
    if (!_formulaire.currentState!.validate()) return;
    setState(() {
      _enCours = true;
      _erreur = null;
    });
    try {
      final resultat = await widget.service.connecter(
        _contact.text.trim(),
        _motDePasse.text,
      );
      if (!mounted) return;
      _motDePasse.clear();
      switch (resultat) {
        case SessionOuverte(:final session):
          widget.onSession(session);
        case DefiTotp():
          widget.onDefi(resultat);
      }
    } catch (e) {
      if (!mounted) return;
      setState(
        () => _erreur = e is EchecApi && e.statut == 401
            ? 'Identifiants incorrects.'
            : messageErreur(e),
      );
    } finally {
      if (mounted) setState(() => _enCours = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final message = _erreur ?? widget.message;
    return Scaffold(
      appBar: AppBar(title: const Text('EduDrive'), actions: widget.actions),
      body: Form(
        key: _formulaire,
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            Text(
              'Connexion',
              style: Theme.of(context).textTheme.headlineMedium,
            ),
            const SizedBox(height: 24),
            if (message != null) ...[
              Encadre(message: message, erreur: true),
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
              libelle: 'Mot de passe',
              controleur: _motDePasse,
              masque: true,
              erreurSiVide: 'Saisissez votre mot de passe.',
            ),
            const SizedBox(height: 24),
            BoutonPrincipal(
              texte: 'Se connecter',
              enCours: _enCours,
              onPressed: _connecter,
            ),
            TextButton(
              onPressed: () => _ouvrir(
                MotDePassePage(
                  depot: widget.compte,
                  contact: _contact.text.trim(),
                ),
              ),
              child: const Text('Mot de passe oublié ?'),
            ),
            const SizedBox(height: 16),
            OutlinedButton(
              onPressed: () => _ouvrir(InscriptionPage(depot: widget.compte)),
              child: const Text('Créer un compte'),
            ),
            TextButton(
              onPressed: () => _ouvrir(
                ActivationPage(
                  depot: widget.compte,
                  contact: _contact.text.trim(),
                ),
              ),
              child: const Text('J’ai reçu un code'),
            ),
            if (widget.pied != null) ...[
              const SizedBox(height: 16),
              widget.pied!,
            ],
          ],
        ),
      ),
    );
  }
}

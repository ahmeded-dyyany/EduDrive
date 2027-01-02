import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../domain/compte.dart';

enum _Etape { demande, code, termine }

/// Mot de passe oublié : demander un code, puis choisir un mot de passe.
class MotDePassePage extends StatefulWidget {
  const MotDePassePage({super.key, required this.depot, this.contact = ''});

  final DepotCompte depot;
  final String contact;

  @override
  State<MotDePassePage> createState() => _MotDePassePageState();
}

class _MotDePassePageState extends State<MotDePassePage> with Envoi {
  final _formulaire = GlobalKey<FormState>();
  late final _contact = TextEditingController(text: widget.contact);
  final _code = TextEditingController();
  final _motDePasse = TextEditingController();
  final _confirmation = TextEditingController();
  _Etape _etape = _Etape.demande;

  @override
  void dispose() {
    for (final champ in [_contact, _code, _motDePasse, _confirmation]) {
      champ.dispose();
    }
    super.dispose();
  }

  void _demander() {
    if (!_formulaire.currentState!.validate()) return;
    envoyer(() async {
      await widget.depot.demanderReinitialisation(_contact.text.trim());
      if (mounted) setState(() => _etape = _Etape.code);
    });
  }

  void _changer() {
    if (!_formulaire.currentState!.validate()) return;
    envoyer(
      () async {
        await widget.depot.reinitialiser(
          _contact.text.trim(),
          _code.text,
          _motDePasse.text,
        );
        if (mounted) setState(() => _etape = _Etape.termine);
      },
      message: (e) => e.statut == 401 ? 'Code incorrect ou expiré.' : e.message,
    );
  }

  void _recommencer() => setState(() {
    _etape = _Etape.demande;
    erreur = null;
    _code.clear();
  });

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Mot de passe oublié')),
    body: _etape == _Etape.termine
        ? VueMessage(
            icone: Icons.check_circle,
            message:
                'Votre mot de passe est changé.\n'
                'Reconnectez-vous sur tous vos appareils.',
            texteAction: 'Aller à la connexion',
            onAction: () => Navigator.of(context).pop(),
          )
        : Form(
            key: _formulaire,
            child: ListView(
              padding: const EdgeInsets.all(24),
              children: [
                if (_etape == _Etape.demande)
                  ..._champsDemande()
                else
                  ..._champsCode(),
              ],
            ),
          ),
  );

  List<Widget> _messageErreur() => [
    if (erreur != null) ...[
      Encadre(message: erreur!, erreur: true),
      const SizedBox(height: 16),
    ],
  ];

  List<Widget> _champsDemande() => [
    ChampTexte(
      libelle: 'Votre e-mail',
      controleur: _contact,
      clavier: TextInputType.emailAddress,
      erreurSiVide: 'Saisissez votre e-mail.',
    ),
    const SizedBox(height: 24),
    ..._messageErreur(),
    BoutonPrincipal(
      texte: 'Recevoir un code',
      enCours: enCours,
      onPressed: _demander,
    ),
  ];

  List<Widget> _champsCode() => [
    Encadre(
      message:
          'Si un compte existe pour ${_contact.text.trim()}, un code est '
          'envoyé. Il est valable 10 minutes.',
    ),
    const SizedBox(height: 16),
    ChampTexte(
      libelle: 'Code à six chiffres',
      controleur: _code,
      clavier: TextInputType.number,
      longueurMax: 6,
      valider: erreurCode,
    ),
    const SizedBox(height: 8),
    ChampTexte(
      libelle: 'Nouveau mot de passe',
      controleur: _motDePasse,
      masque: true,
      valider: erreurMotDePasse,
    ),
    const SizedBox(height: 16),
    ChampTexte(
      libelle: 'Confirmer le mot de passe',
      controleur: _confirmation,
      masque: true,
      valider: (valeur) => valeur == _motDePasse.text
          ? null
          : 'Les deux mots de passe sont différents.',
    ),
    const SizedBox(height: 24),
    ..._messageErreur(),
    BoutonPrincipal(
      texte: 'Changer le mot de passe',
      enCours: enCours,
      onPressed: _changer,
    ),
    TextButton(
      onPressed: enCours ? null : _recommencer,
      child: const Text('Demander un autre code'),
    ),
  ];
}

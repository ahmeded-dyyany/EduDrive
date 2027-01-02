import 'package:material_ui/material_ui.dart';

import '../../commun/presentation/composants.dart';
import '../../commun/presentation/envoi.dart';
import '../domain/compte.dart';
import 'activation_page.dart';

/// Création d'un compte élève. L'activation par code vient ensuite.
class InscriptionPage extends StatefulWidget {
  const InscriptionPage({super.key, required this.depot});

  final DepotCompte depot;

  @override
  State<InscriptionPage> createState() => _InscriptionPageState();
}

class _InscriptionPageState extends State<InscriptionPage> with Envoi {
  final _formulaire = GlobalKey<FormState>();
  final _nom = TextEditingController();
  final _contact = TextEditingController();
  final _motDePasse = TextEditingController();
  final _confirmation = TextEditingController();

  @override
  void dispose() {
    for (final champ in [_nom, _contact, _motDePasse, _confirmation]) {
      champ.dispose();
    }
    super.dispose();
  }

  void _inscrire() {
    if (!_formulaire.currentState!.validate()) return;
    final contact = _contact.text.trim();
    envoyer(
      () async {
        await widget.depot.inscrire(
          _nom.text.trim(),
          contact,
          _motDePasse.text,
        );
        if (!mounted) return;
        Navigator.of(context).pushReplacement(
          MaterialPageRoute<void>(
            builder: (_) => ActivationPage(
              depot: widget.depot,
              contact: contact,
              message: 'Compte créé. Saisissez le code reçu.',
            ),
          ),
        );
      },
      message: (e) => e.estIncertain
          ? '${e.message}\nSi vous avez reçu un code, votre compte est créé : '
                'choisissez « J’ai reçu un code » sur la page de connexion.'
          : e.message,
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Créer un compte')),
    body: Form(
      key: _formulaire,
      child: ListView(
        padding: const EdgeInsets.all(24),
        children: [
          ChampTexte(
            libelle: 'Nom',
            controleur: _nom,
            clavier: TextInputType.name,
            longueurMax: 90,
            erreurSiVide: 'Saisissez votre nom.',
          ),
          const SizedBox(height: 8),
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
          if (erreur != null) ...[
            Encadre(message: erreur!, erreur: true),
            const SizedBox(height: 16),
          ],
          BoutonPrincipal(
            texte: 'Créer mon compte',
            enCours: enCours,
            onPressed: _inscrire,
          ),
        ],
      ),
    ),
  );
}

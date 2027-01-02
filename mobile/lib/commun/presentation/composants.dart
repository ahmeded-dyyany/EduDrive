import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../domain/echec_api.dart';

final _dateHeure = DateFormat('dd/MM/yyyy • HH:mm');
final _date = DateFormat('dd/MM/yyyy');

String formaterDateHeure(DateTime date) => _dateHeure.format(date);
String formaterDate(DateTime date) => _date.format(date);

/// Bouton principal. Il se bloque et montre l'attente quand [enCours] est vrai.
class BoutonPrincipal extends StatelessWidget {
  const BoutonPrincipal({
    super.key,
    required this.texte,
    required this.onPressed,
    this.enCours = false,
  });

  final String texte;
  final VoidCallback? onPressed;
  final bool enCours;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      child: FilledButton(
        onPressed: enCours ? null : onPressed,
        child: enCours
            ? const SizedBox.square(
                dimension: 22,
                child: CircularProgressIndicator(
                  strokeWidth: 3,
                  semanticsLabel: 'Envoi en cours',
                ),
              )
            : Text(texte, textAlign: TextAlign.center),
      ),
    );
  }
}

class ChampTexte extends StatelessWidget {
  const ChampTexte({
    super.key,
    required this.libelle,
    required this.controleur,
    this.masque = false,
    this.clavier,
    this.lignes = 1,
    this.longueurMax,
    this.erreurSiVide,
    this.valider,
  });

  final String libelle;
  final TextEditingController controleur;
  final bool masque;
  final TextInputType? clavier;
  final int lignes;
  final int? longueurMax;
  final String? erreurSiVide;

  /// Rend le message d'erreur, ou `null` si la saisie est bonne.
  final String? Function(String valeur)? valider;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controleur,
      obscureText: masque,
      autocorrect: !masque && clavier == null,
      enableSuggestions: !masque,
      keyboardType: clavier,
      maxLines: lignes,
      maxLength: longueurMax,
      decoration: InputDecoration(labelText: libelle),
      validator: (valeur) =>
          erreurSiVide != null && (valeur ?? '').trim().isEmpty
          ? erreurSiVide
          : valider?.call(valeur ?? ''),
    );
  }
}

class VueChargement extends StatelessWidget {
  const VueChargement({super.key});

  @override
  Widget build(BuildContext context) => const Center(
    child: CircularProgressIndicator(semanticsLabel: 'Chargement'),
  );
}

/// Message centré : sert pour une liste vide, une erreur ou une attente.
class VueMessage extends StatelessWidget {
  const VueMessage({
    super.key,
    required this.icone,
    required this.message,
    this.texteAction,
    this.onAction,
  });

  final IconData icone;
  final String message;
  final String? texteAction;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icone, size: 48),
            const SizedBox(height: 16),
            Text(message, textAlign: TextAlign.center),
            if (onAction != null) ...[
              const SizedBox(height: 16),
              OutlinedButton(
                onPressed: onAction,
                child: Text(texteAction ?? 'Réessayer'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Encadré d'information ou d'erreur placé dans un écran.
class Encadre extends StatelessWidget {
  const Encadre({super.key, required this.message, this.erreur = false});

  final String message;
  final bool erreur;

  @override
  Widget build(BuildContext context) {
    final couleurs = Theme.of(context).colorScheme;
    final texte = erreur
        ? couleurs.onErrorContainer
        : couleurs.onSecondaryContainer;
    return Semantics(
      liveRegion: true,
      child: Container(
        width: double.infinity,
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: erreur ? couleurs.errorContainer : couleurs.secondaryContainer,
          borderRadius: BorderRadius.circular(8),
        ),
        child: Row(
          children: [
            Icon(
              erreur ? Icons.error_outline : Icons.info_outline,
              color: texte,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Text(message, style: TextStyle(color: texte)),
            ),
          ],
        ),
      ),
    );
  }
}

/// Charge des données et choisit l'état à montrer :
/// chargement, erreur, vide ou succès.
class Chargeur<T> extends StatefulWidget {
  const Chargeur({
    super.key,
    required this.charger,
    required this.construire,
    this.estVide,
    this.messageVide = 'Aucune donnée.',
  });

  final Future<T> Function() charger;
  final Widget Function(BuildContext context, T donnees) construire;
  final bool Function(T donnees)? estVide;
  final String messageVide;

  @override
  State<Chargeur<T>> createState() => ChargeurState<T>();
}

class ChargeurState<T> extends State<Chargeur<T>> {
  late Future<T> _donnees = widget.charger();

  void recharger() => setState(() {
    _donnees = widget.charger();
  });

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<T>(
      future: _donnees,
      builder: (context, etat) {
        if (etat.connectionState != ConnectionState.done) {
          return const VueChargement();
        }
        if (etat.hasError) {
          return VueMessage(
            icone: Icons.cloud_off,
            message: messageErreur(etat.error!),
            onAction: recharger,
          );
        }
        final donnees = etat.data as T;
        if (widget.estVide?.call(donnees) ?? false) {
          return VueMessage(
            icone: Icons.inbox_outlined,
            message: widget.messageVide,
            texteAction: 'Actualiser',
            onAction: recharger,
          );
        }
        return widget.construire(context, donnees);
      },
    );
  }
}

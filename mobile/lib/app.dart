import 'package:material_ui/material_ui.dart';

import 'commun/data/reglages.dart';
import 'commun/data/stockage.dart';
import 'commun/presentation/composants.dart';
import 'commun/presentation/entrees_p4.dart';
import 'commun/presentation/routes.dart';
import 'commun/presentation/theme.dart';
import 'connexion/domain/session.dart';
import 'connexion/presentation/connexion_page.dart';
import 'connexion/presentation/reglages_page.dart';
import 'eleve/presentation/eleve_accueil_page.dart';
import 'lecons/data/lecons_exemple.dart';
import 'lecons/presentation/lecons_page.dart';
import 'moniteur/presentation/planning_page.dart';
import 'services.dart';

class EduDriveApp extends StatefulWidget {
  const EduDriveApp({
    super.key,
    required this.stockage,
    this.creerServices = Services.selon,
    this.entreesP4 = const EntreesP4(),
  });

  final Stockage stockage;
  final Services Function(Reglages, Stockage, void Function() onSessionExpiree)
  creerServices;
  final EntreesP4 entreesP4;

  @override
  State<EduDriveApp> createState() => _EduDriveAppState();
}

class _EduDriveAppState extends State<EduDriveApp> {
  final _navigation = GlobalKey<NavigatorState>();
  Session? _session;

  Reglages _reglages = Reglages.parDefaut;
  late Services _services = _creerServices();

  Services _creerServices() =>
      widget.creerServices(_reglages, widget.stockage, _sessionExpiree);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _demarrer());
  }

  /// Lit les réglages, puis reprend la session gardée s'il y en a une.
  Future<void> _demarrer() async {
    _reglages = await Reglages.lire(widget.stockage);
    if (!mounted) return;
    setState(() => _services = _creerServices());
    final session = await _services.connexion.restaurer();
    if (session == null) {
      _remplacerTout(Routes.connexion);
    } else {
      _ouvrirSession(session);
    }
  }

  void _sessionExpiree() {
    _session = null;
    _remplacerTout(
      Routes.connexion,
      arguments: 'Votre session a expiré. Reconnectez-vous.',
    );
  }

  Future<void> _changerReglages(Reglages reglages) async {
    // Un jeton d'un serveur ne doit pas partir vers un autre.
    await _services.connexion.deconnecter();
    await reglages.enregistrer(widget.stockage);
    if (!mounted) return;
    setState(() {
      _reglages = reglages;
      _services = _creerServices();
    });
    _remplacerTout(Routes.connexion);
  }

  /// Ouvre une page en effaçant l'historique : le bouton retour ne peut plus
  /// ramener à une page privée.
  void _remplacerTout(String route, {Object? arguments}) => _navigation
      .currentState
      ?.pushNamedAndRemoveUntil(route, (_) => false, arguments: arguments);

  void _ouvrirSession(Session session) {
    _session = session;
    _remplacerTout(Routes.pourRole(session.role));
  }

  Future<void> _deconnecter() async {
    _session = null;
    _remplacerTout(Routes.connexion);
    await _services.connexion.deconnecter();
  }

  Route<void> _creerRoute(RouteSettings demande) {
    var nom = demande.name ?? Routes.connexion;
    const privees = {
      Routes.eleve,
      Routes.moniteur,
      Routes.secretaire,
      Routes.administrateur,
    };
    // Une page privée n'est construite que pour le rôle de la session.
    if (privees.contains(nom) &&
        (_session == null || Routes.pourRole(_session!.role) != nom)) {
      nom = Routes.connexion;
    }
    return MaterialPageRoute<void>(
      settings: RouteSettings(name: nom, arguments: demande.arguments),
      builder: (_) => _page(nom, demande.arguments),
    );
  }

  Widget _page(String nom, Object? arguments) {
    final p4 = widget.entreesP4;
    switch (nom) {
      case Routes.demarrage:
        return const Scaffold(body: VueChargement());
      case Routes.reglages:
        return ReglagesPage(
          reglages: _reglages,
          onEnregistrer: _changerReglages,
        );
      case Routes.prototype:
        return const LeconsPage(charger: chargerLeconsExemple);
      case Routes.eleve:
        return EleveAccueilPage(
          depot: _services.eleve,
          livret: _services.livret,
          eleveId: _session!.id,
          onDeconnexion: _deconnecter,
        );
      case Routes.moniteur:
        return PlanningPage(
          depot: _services.moniteur,
          livret: _services.livret,
          onDeconnexion: _deconnecter,
        );
      case Routes.totp when arguments is DefiTotp:
        Future<void> valider(String code) async => _ouvrirSession(
          await _services.connexion.verifierTotp(arguments.defiId, code),
        );
        void annuler() => _remplacerTout(Routes.connexion);
        return p4.totp?.call(arguments, valider, annuler) ??
            PageAttenteP4(
              titre: 'Second facteur',
              message:
                  'Mot de passe accepté. Un code à six chiffres est demandé.\n'
                  'L’écran de saisie du code est préparé par P4.',
              onRetour: annuler,
            );
      case Routes.secretaire:
        return p4.secretaire?.call(_services.client, _deconnecter) ??
            PageAttenteP4(
              titre: 'Secrétariat',
              message: 'Connexion réussie. L’espace secrétaire vient de P4.',
              onRetour: _deconnecter,
            );
      case Routes.administrateur:
        return p4.administrateur?.call(_services.client, _deconnecter) ??
            PageAttenteP4(
              titre: 'Administration',
              message:
                  'Connexion réussie. L’espace administrateur vient de P4.',
              onRetour: _deconnecter,
            );
      default:
        return ConnexionPage(
          service: _services.connexion,
          compte: _services.compte,
          actions: [
            IconButton(
              tooltip: 'Réglages',
              onPressed: () =>
                  _navigation.currentState?.pushNamed(Routes.reglages),
              icon: const Icon(Icons.settings),
            ),
          ],
          pied: _services.faussesDonnees
              ? TextButton(
                  onPressed: () =>
                      _navigation.currentState?.pushNamed(Routes.prototype),
                  child: const Text('Voir les deux leçons d’exemple'),
                )
              : null,
          message: arguments is String ? arguments : null,
          onSession: _ouvrirSession,
          onDefi: (defi) => _remplacerTout(Routes.totp, arguments: defi),
        );
    }
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'EduDrive',
      debugShowCheckedModeBanner: false,
      theme: themeEduDrive(Brightness.light),
      darkTheme: themeEduDrive(Brightness.dark),
      locale: const Locale('fr'),
      supportedLocales: const [Locale('fr')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      navigatorKey: _navigation,
      initialRoute: Routes.demarrage,
      onGenerateRoute: _creerRoute,
      onGenerateInitialRoutes: (nom) => [_creerRoute(RouteSettings(name: nom))],
      builder: (context, page) =>
          _services.faussesDonnees ? BandeauFaussesDonnees(page: page!) : page!,
    );
  }
}

/// Bandeau toujours visible en mode fausses données.
class BandeauFaussesDonnees extends StatelessWidget {
  const BandeauFaussesDonnees({super.key, required this.page});

  final Widget page;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.amber,
      child: Column(
        children: [
          const SafeArea(
            bottom: false,
            child: Padding(
              padding: EdgeInsets.all(4),
              child: Text(
                'MODE FAUSSES DONNÉES',
                style: TextStyle(
                  color: Colors.black,
                  fontWeight: FontWeight.bold,
                ),
              ),
            ),
          ),
          Expanded(
            child: MediaQuery.removePadding(
              context: context,
              removeTop: true,
              // Sans ce conteneur, un lecteur d'écran n'annonce pas le bandeau.
              child: Semantics(container: true, child: page),
            ),
          ),
        ],
      ),
    );
  }
}

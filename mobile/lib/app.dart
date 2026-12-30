import 'package:material_ui/material_ui.dart';

import 'commun/presentation/entrees_p4.dart';
import 'commun/presentation/routes.dart';
import 'commun/presentation/theme.dart';
import 'connexion/domain/session.dart';
import 'connexion/presentation/connexion_page.dart';
import 'eleve/presentation/eleve_accueil_page.dart';
import 'moniteur/presentation/planning_page.dart';
import 'services.dart';

class EduDriveApp extends StatefulWidget {
  const EduDriveApp({
    super.key,
    required this.services,
    this.entreesP4 = const EntreesP4(),
  });

  final Services services;
  final EntreesP4 entreesP4;

  @override
  State<EduDriveApp> createState() => _EduDriveAppState();
}

class _EduDriveAppState extends State<EduDriveApp> {
  final _navigation = GlobalKey<NavigatorState>();
  Session? _session;

  Services get _services => widget.services;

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
        return p4.totp?.call(arguments, (code) async {
              _ouvrirSession(
                await _services.connexion.verifierTotp(arguments.defiId, code),
              );
            }) ??
            PageAttenteP4(
              titre: 'Second facteur',
              message:
                  'Mot de passe accepté. Un code à six chiffres est demandé.\n'
                  'L’écran de saisie du code est préparé par P4.',
              onRetour: () => _remplacerTout(Routes.connexion),
            );
      case Routes.secretaire:
        return p4.secretaire?.call(_deconnecter) ??
            PageAttenteP4(
              titre: 'Secrétariat',
              message: 'Connexion réussie. L’espace secrétaire vient de P4.',
              onRetour: _deconnecter,
            );
      case Routes.administrateur:
        return p4.administrateur?.call(_deconnecter) ??
            PageAttenteP4(
              titre: 'Administration',
              message:
                  'Connexion réussie. L’espace administrateur vient de P4.',
              onRetour: _deconnecter,
            );
      default:
        return ConnexionPage(
          service: _services.connexion,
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
      navigatorKey: _navigation,
      initialRoute: Routes.connexion,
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
              child: page,
            ),
          ),
        ],
      ),
    );
  }
}

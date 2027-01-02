import 'package:http/http.dart' as http;

import 'commun/data/client_api.dart';
import 'commun/data/faux_serveur.dart';
import 'commun/data/reglages.dart';
import 'commun/data/stockage.dart';
import 'connexion/data/compte_api.dart';
import 'connexion/data/compte_faux.dart';
import 'connexion/data/connexion_api.dart';
import 'connexion/data/connexion_fausse.dart';
import 'connexion/domain/compte.dart';
import 'connexion/domain/session.dart';
import 'eleve/data/eleve_api.dart';
import 'eleve/data/eleve_faux.dart';
import 'eleve/domain/eleve.dart';
import 'livret/data/livret_api.dart';
import 'livret/data/livret_faux.dart';
import 'livret/domain/depot_livret.dart';
import 'moniteur/data/moniteur_api.dart';
import 'moniteur/data/moniteur_faux.dart';
import 'moniteur/domain/moniteur.dart';

/// Regroupe les accès aux données. Les écrans ne savent pas s'ils parlent au
/// vrai serveur ou aux fausses données.
class Services {
  const Services({
    required this.faussesDonnees,
    required this.connexion,
    required this.compte,
    required this.eleve,
    required this.moniteur,
    required this.livret,
    this.client,
  });

  factory Services.fausses([FauxServeur? serveur]) {
    final faux = serveur ?? FauxServeur();
    return Services(
      faussesDonnees: true,
      connexion: ConnexionFausse(faux),
      compte: CompteFaux(faux),
      eleve: EleveFaux(faux),
      moniteur: MoniteurFaux(faux),
      livret: LivretFaux(faux),
    );
  }

  factory Services.api({
    required String adresse,
    required Stockage stockage,
    void Function()? onSessionExpiree,
    http.Client? client,
  }) {
    final api = ClientApi(
      adresse: adresse,
      stockage: stockage,
      onSessionExpiree: onSessionExpiree,
      client: client,
    );
    return Services(
      faussesDonnees: false,
      connexion: ConnexionApi(api),
      compte: CompteApi(api),
      eleve: EleveApi(api),
      moniteur: MoniteurApi(api),
      livret: LivretApi(api),
      client: api,
    );
  }

  /// Choisit le mode d'après les réglages.
  factory Services.selon(
    Reglages reglages,
    Stockage stockage,
    void Function() onSessionExpiree,
  ) => reglages.faussesDonnees
      ? Services.fausses()
      : Services.api(
          adresse: reglages.adresse,
          stockage: stockage,
          onSessionExpiree: onSessionExpiree,
        );

  final bool faussesDonnees;
  final ServiceConnexion connexion;
  final DepotCompte compte;
  final DepotEleve eleve;
  final DepotMoniteur moniteur;
  final DepotLivret livret;

  /// Client connecté, le même pour les quatre profils. `null` en mode fausses
  /// données, car il n'y a pas de serveur.
  final ClientApi? client;
}

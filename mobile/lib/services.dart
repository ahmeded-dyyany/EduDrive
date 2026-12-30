import 'commun/data/faux_serveur.dart';
import 'connexion/data/connexion_fausse.dart';
import 'connexion/domain/session.dart';
import 'eleve/data/eleve_faux.dart';
import 'eleve/domain/eleve.dart';
import 'livret/data/livret_faux.dart';
import 'livret/domain/depot_livret.dart';
import 'moniteur/data/moniteur_faux.dart';
import 'moniteur/domain/moniteur.dart';

/// Regroupe les accès aux données. Les écrans ne savent pas s'ils parlent au
/// vrai serveur ou aux fausses données.
class Services {
  const Services({
    required this.faussesDonnees,
    required this.connexion,
    required this.eleve,
    required this.moniteur,
    required this.livret,
  });

  factory Services.fausses([FauxServeur? serveur]) {
    final faux = serveur ?? FauxServeur();
    return Services(
      faussesDonnees: true,
      connexion: ConnexionFausse(faux),
      eleve: EleveFaux(faux),
      moniteur: MoniteurFaux(faux),
      livret: LivretFaux(faux),
    );
  }

  final bool faussesDonnees;
  final ServiceConnexion connexion;
  final DepotEleve eleve;
  final DepotMoniteur moniteur;
  final DepotLivret livret;
}

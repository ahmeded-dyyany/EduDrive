import 'commun/data/faux_serveur.dart';
import 'connexion/data/connexion_fausse.dart';
import 'connexion/domain/session.dart';

/// Regroupe les accès aux données. Les écrans ne savent pas s'ils parlent au
/// vrai serveur ou aux fausses données.
class Services {
  const Services({required this.faussesDonnees, required this.connexion});

  factory Services.fausses([FauxServeur? serveur]) {
    final faux = serveur ?? FauxServeur();
    return Services(faussesDonnees: true, connexion: ConnexionFausse(faux));
  }

  final bool faussesDonnees;
  final ServiceConnexion connexion;
}

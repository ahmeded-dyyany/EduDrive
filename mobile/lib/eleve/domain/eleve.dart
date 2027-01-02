import 'dart:math';

import '../../lecons/domain/seance.dart';
import 'demande.dart';

class Forfait {
  const Forfait({
    required this.soldeMinutes,
    required this.finValidite,
    required this.minutesInitiales,
    required this.examensBlancs,
  });

  final int soldeMinutes;
  final DateTime finValidite;
  final int minutesInitiales;
  final int examensBlancs;
}

class Creneau {
  const Creneau({
    required this.id,
    required this.debut,
    required this.dureeMinutes,
    required this.type,
    required this.moniteurId,
    required this.moniteur,
    required this.vehiculeId,
    required this.lieu,
  });

  final int id;
  final DateTime debut;
  final int dureeMinutes;
  final String type;
  final int moniteurId;
  final String moniteur;
  final int vehiculeId;
  final String lieu;
}

/// Réponse du serveur après une réservation réussie.
class Confirmation {
  const Confirmation({
    required this.id,
    required this.statut,
    required this.dureeMinutes,
    required this.soldeMinutes,
  });

  final int id;
  final String statut;
  final int dureeMinutes;
  final int soldeMinutes;
}

/// Aperçu ou résultat d'une annulation. Le serveur calcule les minutes.
class Annulation {
  const Annulation({
    required this.remboursementMinutes,
    required this.soldeMinutes,
  });

  final int remboursementMinutes;
  final int soldeMinutes;

  /// Le serveur ne rend rien à moins de 24 h de la leçon.
  bool get sansRemboursement => remboursementMinutes == 0;
}

abstract interface class DepotEleve {
  Future<Forfait> forfait();
  Future<List<Seance>> lecons();
  Future<List<Creneau>> creneaux();
  Future<Confirmation> reserver(Creneau creneau, String operationId);

  /// Ce que l'annulation rendrait, sans rien modifier.
  Future<Annulation> apercuAnnulation(int leconId);
  Future<Annulation> annuler(int leconId);

  Future<Demande> reporter(int leconId, int creneauId, String motif);
  Future<List<Demande>> demandes();

  /// Répond à un créneau proposé par le secrétariat.
  Future<void> repondre(int demandeId, bool accepter);
}

/// Garde un `operationId` par créneau tant que la demande n'est pas réglée.
///
/// Après une coupure, on renvoie le même identifiant : si le serveur avait
/// déjà réservé, il renvoie la même leçon au lieu de débiter deux fois.
class OperationsReservation {
  final _parCreneau = <int, String>{};
  final _hasard = Random.secure();

  String idPour(int creneauId) => _parCreneau.putIfAbsent(creneauId, _nouvelId);

  void terminer(int creneauId) => _parCreneau.remove(creneauId);

  String _nouvelId() {
    final hexa = [
      for (var i = 0; i < 16; i++)
        _hasard.nextInt(256).toRadixString(16).padLeft(2, '0'),
    ];
    return 'mobile-${hexa.join()}';
  }
}

/// Choisit un créneau à proposer après un conflit : même durée si possible.
/// [libres] vient d'être rechargé depuis le serveur.
Creneau? proposerAutre(Creneau refuse, List<Creneau> libres) {
  final autres = libres.where((c) => c.id != refuse.id).toList();
  for (final creneau in autres) {
    if (creneau.dureeMinutes == refuse.dureeMinutes) return creneau;
  }
  return autres.firstOrNull;
}

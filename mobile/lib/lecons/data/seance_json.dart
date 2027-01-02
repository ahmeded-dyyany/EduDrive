import '../domain/seance.dart';

Seance seanceDepuisJson(Map<String, dynamic> json) => Seance(
  id: json['id'] as int,
  creneauId: json['creneauId'] as int,
  type: json['type'] as String,
  debut: DateTime.parse(json['debut'] as String),
  dureeMinutes: json['dureeMinutes'] as int,
  statut: json['statut'] as String,
  eleveId: json['eleveId'] as int,
  eleve: json['eleve'] as String,
  moniteurId: json['moniteurId'] as int,
  moniteur: json['moniteur'] as String,
  vehiculeId: json['vehiculeId'] as int,
  lieu: json['lieu'] as String,
  debutReel: _date(json['debutReel']),
  finReelle: _date(json['finReelle']),
  dureeReelleMinutes: json['dureeReelleMinutes'] as int?,
);

DateTime? _date(Object? valeur) =>
    valeur == null ? null : DateTime.parse(valeur as String);

/// Convertit un tableau JSON en liste d'objets.
List<T> listeDepuisJson<T>(
  Object? json,
  T Function(Map<String, dynamic>) convertir,
) => [
  for (final element in json as List)
    convertir(element as Map<String, dynamic>),
];

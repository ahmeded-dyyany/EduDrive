import '../domain/lecon.dart';

/// Les deux leçons du prototype, pour le mode fausses données.
Future<List<Lecon>> chargerLeconsExemple() async => [
  Lecon(
    type: 'Circuit',
    debut: DateTime(2026, 12, 21, 9, 30),
    dureeMinutes: 30,
  ),
  Lecon(
    type: 'Conduite en ville',
    debut: DateTime(2026, 12, 21, 14),
    dureeMinutes: 60,
  ),
];

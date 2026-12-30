import 'dart:convert';

import 'package:http/http.dart' as http;

import '../domain/lecon.dart';

// Depuis l'émulateur Android, 10.0.2.2 désigne le PC de développement.
const _baseUrl = String.fromEnvironment(
  'API_URL',
  defaultValue: 'http://10.0.2.2:8080',
);

Future<List<Lecon>> chargerLecons() async {
  final reponse = await http
      .get(Uri.parse('$_baseUrl/lecons'))
      .timeout(const Duration(seconds: 8));
  if (reponse.statusCode != 200) {
    throw Exception('Erreur HTTP ${reponse.statusCode}');
  }

  final liste = jsonDecode(utf8.decode(reponse.bodyBytes)) as List;
  return [
    for (final json in liste)
      Lecon(
        type: json['type'] as String,
        debut: DateTime.parse(json['debut'] as String),
        dureeMinutes: json['dureeMinutes'] as int,
      ),
  ];
}

import 'package:edudrive/lecons/data/lecon_api.dart';
import 'package:edudrive/lecons/presentation/lecons_page.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('Affiche une leçon reçue via GET /lecons', (tester) async {
    final client = MockClient((requete) async {
      expect(requete.method, 'GET');
      expect(requete.url.path, '/lecons');
      return http.Response(
        '[{"id":2,"type":"Circuit","debut":"2026-12-21T09:30:00","dureeMinutes":30}]',
        200,
      );
    });
    await tester.pumpWidget(
      MaterialApp(
        home: LeconsPage(
          charger: () => http.runWithClient(chargerLecons, () => client),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Circuit'), findsOneWidget);
    expect(find.text('21/12/2026 • 09:30'), findsOneWidget);
    expect(find.text('30 min'), findsOneWidget);
  });
}

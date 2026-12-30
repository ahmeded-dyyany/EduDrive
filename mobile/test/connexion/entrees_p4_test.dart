import 'package:edudrive/app.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/commun/presentation/entrees_p4.dart';
import 'package:edudrive/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../outils.dart';

void main() {
  testWidgets('Un écran TOTP fourni par P4 ouvre l’administration', (
    tester,
  ) async {
    final services = Services.fausses();
    Object? refus;
    await tester.pumpWidget(
      EduDriveApp(
        stockage: StockageMemoire(),
        creerServices: (_, _, _) => services,
        entreesP4: EntreesP4(
          totp: (defi, valider) => Scaffold(
            body: Column(
              children: [
                TextButton(
                  onPressed: () =>
                      valider('000000').catchError((Object e) => refus = e),
                  child: const Text('mauvais'),
                ),
                TextButton(
                  onPressed: () => valider('123456'),
                  child: const Text('bon'),
                ),
              ],
            ),
          ),
          administrateur: (deconnecter) => TextButton(
            onPressed: deconnecter,
            child: const Text('Tableau de bord P4'),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await connecter(tester, 'admin@demo.test');

    await tester.tap(find.text('mauvais'));
    await tester.pumpAndSettle();
    expect((refus as EchecApi).statut, 401);
    expect(find.text('Tableau de bord P4'), findsNothing);

    await tester.tap(find.text('bon'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Tableau de bord P4'));
    await tester.pumpAndSettle();
    expect(find.text('Se connecter'), findsOneWidget);
  });
}

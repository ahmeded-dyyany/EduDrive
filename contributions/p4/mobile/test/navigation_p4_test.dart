import 'package:edudrive_p4/main.dart';
import 'package:edudrive_p4/gestion/contrat.dart';
import 'package:edudrive_p4/gestion/espace.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

Future<void> ouvrirMenu(WidgetTester t, String rubrique) async {
  await t.tap(find.byIcon(Icons.menu));
  await t.pumpAndSettle();
  final option =
      find.descendant(of: find.byType(Drawer), matching: find.text(rubrique));
  await t.ensureVisible(option);
  await t.tap(option);
  await t.pumpAndSettle();
}

void main() {
  for (final profil in Profil.values) {
    testWidgets('Navigation dans toutes les rubriques du profil ${profil.name}',
        (t) async {
      t.view.physicalSize = const Size(650, 1280);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.resetPhysicalSize);
      addTearDown(t.view.resetDevicePixelRatio);
      await t.pumpWidget(const DemoP4());
      final admin = profil == Profil.administrateur;
      await t.tap(find.text(admin ? 'Administrateur' : 'Secrétaire'));
      await t.pumpAndSettle();
      if (admin) {
        await t.enterText(find.byType(TextField), 'DEMO');
        await t.tap(find.text('Valider'));
        await t.pumpAndSettle();
      }
      for (final vue in Vue.values) {
        if ((vue.index >= Vue.tableau.index) != admin) continue;
        if (vue == Vue.disponibilites &&
            !const bool.fromEnvironment('EDUDRIVE_S11')) continue;
        await ouvrirMenu(t, titres[vue]!);
        expect(
            find.descendant(
                of: find.byType(AppBar), matching: find.text(titres[vue]!)),
            findsOneWidget);
        expect(find.text('Réessayer'), findsNothing);
        expect(t.takeException(), isNull);
      }
    });
  }

  testWidgets('Le secrétaire accepte un report et retrouve la séance dans S16',
      (t) async {
    await t.pumpWidget(const DemoP4());
    await t.tap(find.text('Secrétaire'));
    await t.pumpAndSettle();
    await ouvrirMenu(t, 'Demandes de modification');
    await t.tap(find.text('Salma Amrani'));
    await t.pumpAndSettle();
    await t.ensureVisible(find.text('Accepter'));
    await t.tap(find.text('Accepter'));
    await t.pumpAndSettle();
    await t.tap(find.text('Enregistrer'));
    await t.pumpAndSettle();
    await ouvrirMenu(t, 'Calendrier global');
    await t.tap(find.text('Véhicule · Tous'));
    await t.pumpAndSettle();
    await t.tap(find.text('DEMO-01').last);
    await t.pumpAndSettle();
    expect(find.text('14:00 · Salma Amrani'), findsOneWidget);
    expect(find.text('10:00 · Salma Amrani'), findsNothing);
  });

  testWidgets('Accès administrateur, erreur de code et ouverture des rapports',
      (t) async {
    await t.pumpWidget(const DemoP4());
    await t.tap(find.text('Administrateur'));
    await t.pumpAndSettle();
    await t.enterText(find.byType(TextField), 'FAUX');
    await t.tap(find.text('Valider'));
    await t.pumpAndSettle();
    expect(find.text('Code de démonstration incorrect.'), findsOneWidget);
    await t.enterText(find.byType(TextField), 'DEMO');
    await t.tap(find.text('Valider'));
    await t.pumpAndSettle();
    await ouvrirMenu(t, 'Rapports d’activité');
    expect(find.text('Exporter PDF'), findsOneWidget);
    expect(find.text('Exporter CSV'), findsOneWidget);
  });
}

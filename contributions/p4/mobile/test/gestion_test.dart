import 'package:edudrive_p4/gestion/contrat.dart';
import 'package:edudrive_p4/gestion/demo/service_demo.dart';
import 'package:edudrive_p4/main.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main(){
  final date=DateTime(2027,1,5);
  final periode=Periode(date,DateTime(2027,1,6));
  late ServiceDemo sec;
  setUp(()=>sec=ServiceDemo(Profil.secretaire,maintenant:()=>date));
  test('Le calendrier et le solde correspondent au jeu post-réservation',()async{
    final liste=await sec.lire(Vue.calendrier,periode);
    expect(liste.where((f)=>f.valeurs['Véhicule']=='DEMO-01').single.id,'l1');
    expect((await sec.lire(Vue.forfaits,periode)).singleWhere((f)=>f.id=='e1').valeurs['Solde (min)'],'60');
    expect(await sec.lire(Vue.calendrier,Periode(DateTime(2027,1,6),DateTime(2027,1,7))),isEmpty);
  });
  test('Un ajustement est visible par le secrétaire et tracé pour l’administrateur',()async{
    await sec.agir(ActionP4.ajuster,'e1',{'Variation (min)':'30','Motif':'Prolongation'});
    expect((await sec.lire(Vue.forfaits,periode)).singleWhere((f)=>f.id=='e1').valeurs['Solde (min)'],'90');
    final admin=ServiceDemo(Profil.administrateur,maintenant:()=>date,partage:sec.tables);
    await expectLater(admin.lire(Vue.audit,periode),throwsA(isA<ErreurGestion>()));
    await admin.verifierTotp('DEMO');
    expect((await admin.lire(Vue.audit,periode)).single.valeurs['Élément'],'e1');
  });
  test('Le refus exige un motif et le véhicule en maintenance est écarté',()async{
    await expectLater(sec.agir(ActionP4.arbitrer,'d1',{'Statut':'Refusée'}),throwsA(isA<ErreurGestion>()));
    expect((await sec.vehiculesCompatibles('l1')).map((v)=>v.id),isNot(contains('v3')));
    await expectLater(sec.agir(ActionP4.affecter,'l1',{'Véhicule ID':'v3'}),throwsA(isA<ErreurGestion>()));
  });
  testWidgets('Ouverture du calendrier et du menu secrétaire',(tester)async{
    await tester.pumpWidget(const DemoP4());
    await tester.tap(find.text('Secrétaire'));await tester.pumpAndSettle();
    expect(find.textContaining('Salma Amrani'),findsOneWidget);
    await tester.tap(find.byIcon(Icons.menu));await tester.pumpAndSettle();
    expect(find.text('Forfaits'),findsOneWidget);
    expect(find.text('Journal d’audit'),findsNothing);
  });
}

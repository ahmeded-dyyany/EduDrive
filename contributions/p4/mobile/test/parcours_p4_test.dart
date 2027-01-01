import 'dart:convert';
import 'package:flutter_test/flutter_test.dart';
import 'package:edudrive_p4/gestion/contrat.dart';
import 'package:edudrive_p4/gestion/demo/service_demo.dart';
import 'package:edudrive_p4/gestion/demo/export.dart';

void main(){
  TestWidgetsFlutterBinding.ensureInitialized();
  final date=DateTime(2027,1,5);
  final jour=Periode(date,DateTime(2027,1,6));
  late ServiceDemo sec,admin;
  setUp(()async{
    sec=ServiceDemo(Profil.secretaire,maintenant:()=>date);
    admin=ServiceDemo(Profil.administrateur,maintenant:()=>date,partage:sec.tables);
    await admin.verifierTotp('DEMO');
  });
  test('Inscription avec forfait et prolongation motivée',()async{
    await sec.agir(ActionP4.dossier,null,{'Nom':'Amine','Permis':'B','Référent ID':'u1','Offre ID':'o1'});
    final d=(await sec.lire(Vue.dossiers,jour)).singleWhere((f)=>f.titre=='Amine');
    final forfait=(await sec.lire(Vue.forfaits,jour)).singleWhere((f)=>f.id==d.id);
    expect(forfait.valeurs['Solde (min)'],'120');
    await expectLater(sec.agir(ActionP4.prolonger,d.id,{'Validité':'2027-01-06','Motif':'Report'}),throwsA(isA<ErreurGestion>()));
    await sec.agir(ActionP4.prolonger,d.id,{'Validité':'2028-01-01','Motif':'Prolongation'});
    expect((await sec.lire(Vue.forfaits,jour)).singleWhere((f)=>f.id==d.id).valeurs['Validité'],'2028-01-01');
  });
  test('Arbitrage, notification et lecture S16 filtrée par identifiant',()async{
    await sec.agir(ActionP4.arbitrer,'d1',{'Statut':'Acceptée'});
    final l=(await sec.calendrier(jour,vehiculeId:'v1',moniteurId:'u1')).single;
    expect(l.valeurs['Heure'],'14:00');
    expect(await sec.calendrier(jour,vehiculeId:'v2'),isEmpty);
    expect((await sec.lire(Vue.notifications,jour)).any((f)=>f.titre=='Décision de planning'),isTrue);
    await expectLater(sec.agir(ActionP4.arbitrer,'d1',{'Statut':'Acceptée'}),throwsA(isA<ErreurGestion>()));
  });
  test('Une collision laisse la demande et la leçon intactes',()async{
    final l=sec.tables[Vue.calendrier]!.first;
    sec.tables[Vue.calendrier]!.add(Fiche('collision','Autre élève','',{...l.valeurs,'Heure':'14:30'}));
    await expectLater(sec.agir(ActionP4.arbitrer,'d1',{'Statut':'Acceptée'}),throwsA(isA<ErreurGestion>()));
    expect(sec.tables[Vue.calendrier]!.first.valeurs['Heure'],'10:00');
    expect(sec.tables[Vue.demandes]!.single.valeurs['Statut'],'En attente');
  });
  test('Disponibilité après intervention et séparation des droits',()async{
    await admin.agir(ActionP4.intervention,null,{'Type':'Assurance','Véhicule ID':'v2','Date':'2027-01-05',
      'Échéance':'2027-01-04','Kilométrage':'43000','Détail':'Ancienne échéance enregistrée'});
    expect((await sec.vehiculesCompatibles('l1')).map((f)=>f.id),isNot(contains('v2')));
    expect((await admin.lire(Vue.interventions,jour)).single.titre,'DEMO-02');
    await expectLater(sec.lire(Vue.audit,jour),throwsA(isA<ErreurGestion>()));
    await expectLater(sec.agir(ActionP4.offre,null,{}),throwsA(isA<ErreurGestion>()));
  });
  test('Rapport et exports sur la même période',()async{
    final r=await admin.lire(Vue.rapports,jour);
    final indicateurs=r.first.valeurs;
    expect(indicateurs['Planifiées'],'1');expect(indicateurs['Effectuées'],'0');
    expect(indicateurs['Occupation moniteurs'],'12.5 %');
    expect(indicateurs['Occupation véhicules'],'6.3 %');
    expect(utf8.decode(await rapportBytes(r,jour,'CSV')),contains('"Planifiées";"1"'));
    final bytes=await rapportBytes(r,jour,'PDF');
    expect(ascii.decode(bytes.take(4).toList()),'%PDF');
  });
}

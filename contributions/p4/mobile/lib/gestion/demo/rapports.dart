import '../contrat.dart';
import 'donnees.dart';

List<Fiche> rapport(Map<Vue,List<Fiche>> tables,Periode p,DateTime maintenant){
  final lecons=tables[Vue.calendrier]!;
  final selection=lecons.where((l)=>p.contient(DateTime.parse(l.valeurs['Date']!))).toList();
  int minutes(Iterable<Fiche> lignes)=>lignes.fold(0,(n,f)=>n+int.parse(f.valeurs['Durée (min)']!));
  String heures(int n)=>(n/60).toStringAsFixed(2);
  String taux(int n,int capacite)=>capacite==0?'Sans données':'${(100*n/capacite).toStringAsFixed(1)} %';
  int nombre(String s)=>selection.where((f)=>f.valeurs['Statut']==s).length;
  final finies=selection.where((f)=>f.valeurs['Statut']=='Terminée');
  final jours=DateTime.utc(p.finExclusive.year,p.finExclusive.month,p.finExclusive.day)
      .difference(DateTime.utc(p.debut.year,p.debut.month,p.debut.day)).inDays;
  final moniteurs=tables[Vue.personnel]!.where((f)=>f.valeurs['Fonction']=='Moniteur');
  final flotte=tables[Vue.flotte]!;
  final disponibles=flotte.where((f)=>f.valeurs['Statut']=='Disponible');
  final occupees=selection.where((f)=>f.valeurs['Statut']!='Annulée');
  final examens=tables[Vue.examens]!.where((f)=>p.contient(DateTime.parse(f.valeurs['Date']!)));
  final admis=examens.where((f)=>f.valeurs['Résultat']=='Admis').length;
  final ajournes=examens.where((f)=>f.valeurs['Résultat']=='Ajourné').length;
  final durees=<int>[];
  for(final e in examens.where((f)=>f.valeurs['Résultat']=='Admis')){
    final dossier=tables[Vue.dossiers]!.where((f)=>f.id==e.valeurs['Élève ID']).firstOrNull;
    final debut=DateTime.tryParse(dossier?.valeurs['Inscription']??'');
    if(debut!=null)durees.add(DateTime.parse(e.valeurs['Date']!).difference(debut).inDays);
  }
  final creneaux=<String,int>{};
  for(final f in selection){
    final d=DateTime.parse(f.valeurs['Date']!);
    final cle="${['Lun','Mar','Mer','Jeu','Ven','Sam','Dim'][d.weekday-1]} ${f.valeurs['Heure']}";
    creneaux[cle]=(creneaux[cle]??0)+1;
  }
  return [
    Fiche('activite','Activité de la période','',{
      'Élèves actifs':'${tables[Vue.utilisateurs]!.where((f)=>f.valeurs['Rôle']=='Élève' && f.valeurs['Statut']=='Actif').length}',
      'Leçons du jour':'${lecons.where((f)=>f.valeurs['Date']==jour(maintenant)).length}',
      'Planifiées':'${nombre('Planifiée')}','Effectuées':'${finies.length}','Annulées':'${nombre('Annulée')}',
      'Absences':'${nombre('Absent')}','Taux d’absence':taux(nombre('Absent'),finies.length+nombre('Absent')),
      'Heures dispensées':heures(minutes(finies)),
      'Occupation moniteurs':taux(minutes(occupees),jours*moniteurs.fold<int>(0,(n,f)=>n+int.parse(f.valeurs['Minutes disponibles par jour']!))),
      'Occupation véhicules':taux(minutes(occupees),jours*480*disponibles.length),
      'Flotte disponible':'${disponibles.length} / ${flotte.length}',
      'Alertes de maintenance':'${flotte.where((f)=>f.valeurs['Statut']=='Maintenance').length}'}),
    for(final cle in ['Moniteur','Véhicule'])
      for(final f in (cle=='Moniteur'?moniteurs:flotte))
        Fiche('$cle-${f.id}',f.titre,cle,{
          'Ressource':cle,'Heures dispensées':heures(minutes(finies.where((l)=>l.valeurs['$cle ID']==f.id))),
          'Occupation':taux(minutes(occupees.where((l)=>l.valeurs['$cle ID']==f.id)),
            jours*(cle=='Moniteur'?int.parse(f.valeurs['Minutes disponibles par jour']!):f.valeurs['Statut']=='Disponible'?480:0)),
          if(cle=='Véhicule')'Disponibilité':f.valeurs['Statut']!}),
    Fiche('pedagogie','Indicateurs pédagogiques','',{
      'Réussite aux examens':taux(admis,admis+ajournes),
      'Durée moyenne de formation':durees.isEmpty?'Sans données':'${(durees.reduce((a,b)=>a+b)/durees.length).toStringAsFixed(1)} jours',
      for(final c in tables[Vue.competences]!)if(c.valeurs['Évaluations']!=null)
        'Difficulté · ${c.titre}':taux(int.parse(c.valeurs['À renforcer']!),int.parse(c.valeurs['Évaluations']!))}),
    Fiche('tendance','Évolution des séances','',{
      for(final date in (selection.map((l)=>l.valeurs['Date']!).toSet().toList()..sort()))
        date:'${selection.where((l)=>l.valeurs['Date']==date).length}'}),
    Fiche('creneaux','Fréquentation des créneaux','',creneaux.map((k,v)=>MapEntry(k,'$v')))
  ];
}

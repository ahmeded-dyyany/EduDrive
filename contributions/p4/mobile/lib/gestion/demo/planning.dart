import '../contrat.dart';

DateTime debutLecon(Fiche f)=>DateTime.parse("${f.valeurs['Date']}T${f.valeurs['Heure']}");
bool chevauche(Fiche autre,DateTime debut,int minutes){
  final d=debutLecon(autre);
  return autre.valeurs['Statut']!='Annulée' && d.isBefore(debut.add(Duration(minutes:minutes))) &&
    debut.isBefore(d.add(Duration(minutes:int.parse(autre.valeurs['Durée (min)']!))));
}
void deplacer(List<Fiche> lecons,Fiche demande,String creneau){
  final i=lecons.indexWhere((f)=>f.id==demande.valeurs['Leçon']);
  if(i<0)throw const ErreurGestion('La leçon concernée est introuvable.');
  final l=lecons[i];
  final debut=DateTime.tryParse(creneau);
  if(debut==null)throw const ErreurGestion('Créneau demandé invalide.');
  for(final autre in lecons){
    if(autre.id==l.id || !chevauche(autre,debut,int.parse(l.valeurs['Durée (min)']!)))continue;
    for(final cle in ['Véhicule ID','Moniteur ID','Lieu']){
      if(l.valeurs[cle]!=null && l.valeurs[cle]==autre.valeurs[cle])throw ErreurGestion('Conflit · $cle : ${l.valeurs[cle]}');
    }
    if(autre.valeurs['Élève ID']==l.valeurs['Élève ID'])throw ErreurGestion('Conflit · élève : ${l.titre}');
  }
  final iso=debut.toIso8601String();
  lecons[i]=Fiche(l.id,l.titre,l.resume,{...l.valeurs,'Date':iso.substring(0,10),'Heure':iso.substring(11,16)});
}

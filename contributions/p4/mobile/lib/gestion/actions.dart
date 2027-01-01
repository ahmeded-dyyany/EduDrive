import 'package:flutter/material.dart';
import 'contrat.dart';
import 'catalogue.dart';
import 'formulaire.dart';

const etatsPiece=['Manquante','Reçue','Validée','Expirée'];
Future<bool> editer(BuildContext context,GestionPort port,ActionP4 action,Fiche? fiche,{String? decision}) async{
  late List<Champ> champs;
  String titre;
  Map<String,String> ids={};
  switch(action){
    case ActionP4.dossier:
      titre='Dossier élève'; champs=[const Champ('Nom'),const Champ('Permis'),const Champ('Référent ID'),if(fiche==null)const Champ('Offre ID'),
        for(final nom in ['Identité','Certificat médical','Photos','Justificatif'])Champ(nom,choix:etatsPiece)];
    case ActionP4.ajuster:
      titre='Ajuster le forfait'; champs=const [Champ('Variation (min)'),Champ('Motif')];
    case ActionP4.vehicule:
      titre='Fiche véhicule'; champs=const [Champ('Immatriculation'),Champ('Marque'),Champ('Modèle'),Champ('Catégorie'),
        Champ('Boîte',choix:['Manuelle','Automatique']),Champ('Kilométrage'),Champ('Statut',choix:['Disponible','Maintenance','Hors service']),
        Champ('Assurance'),Champ('Contrôle technique'),Champ('Prochain entretien (km)',facultatif:true),Champ('Entretien',facultatif:true),Champ('Réparations',facultatif:true),Champ('Incidents',facultatif:true)];
    case ActionP4.compte:
      titre='Droits du compte';champs=[Champ('Rôle',choix:port.rolesAttribuables.toList()),const Champ('Statut',choix:['Actif','Désactivé']),
        for(final cle in port.droitsConfigurables.keys)Champ('Droit/$cle',choix:['Refusé','Autorisé'],libelle:port.droitsConfigurables[cle])];
    case ActionP4.notifier:
      titre='Nouvelle notification';champs=const [Champ('Destinataire ID'),Champ('Objet'),Champ('Message')];
    case ActionP4.affecter:
      titre='Affecter un véhicule';final choix=await port.vehiculesCompatibles(fiche!.id);
      if(choix.isEmpty)throw const ErreurGestion('Aucun véhicule compatible et disponible sur ce créneau.');
      ids={for(final v in choix)'${v.titre} · ${v.id}':v.id};
      champs=[Champ('Véhicule',choix:ids.keys.toList())];
    case ActionP4.arbitrer:
      titre=decision!;champs=decision=='Refusée'?const [Champ('Décision motivée')]:
        decision=='Proposition'?const [Champ('Autre créneau')]:const [];
    default:
      final schema=saisies[action]!;
      titre=schema.titre;
      champs=schema.champs;
  }
  final init=<String,String>{};
  if(![ActionP4.ajuster,ActionP4.prolonger,ActionP4.notifier,ActionP4.arbitrer].contains(action)){
    init.addAll(fiche?.valeurs??{});
  }
  final choixParChamp=<String,Map<String,String>>{};
  final resolus=<Champ>[];
  for(final champ in champs){
    if(!['Référent ID','Offre ID','Élève ID','Objet lié','Destinataire ID','Véhicule ID'].contains(champ.nom)){
      resolus.add(champ);continue;
    }
    final liste=Map<String,String>.of(await port.options(champ.nom));
    if(action==ActionP4.message && champ.nom=='Destinataire ID'){
      liste.removeWhere((id,_)=>id=='tous'||id.startsWith('groupe/'));
    }
    if(liste.isEmpty)throw ErreurGestion('Aucun choix disponible pour ${champ.nom}.');
    final choix={for(final e in liste.entries)'${e.value} · ${e.key}':e.key};
    choixParChamp[champ.nom]=choix;
    final ancien=init[champ.nom];
    if(ancien!=null)init[champ.nom]=choix.entries.where((e)=>e.value==ancien).firstOrNull?.key??'';
    resolus.add(Champ(champ.nom,choix:choix.keys.toList(),libelle:champ.nom.replaceAll(' ID','')));
  }
  if(!context.mounted)return false;
  final saisie=await formulaire(context,titre,resolus,initial:init);
  if(saisie==null)return false;
  for(final e in choixParChamp.entries){saisie[e.key]=e.value[saisie[e.key]]!;}
  if(action==ActionP4.affecter)saisie['Véhicule ID']=ids[saisie.remove('Véhicule')]!;
  if(action==ActionP4.arbitrer)saisie['Statut']=decision=='Proposition'?'En attente':decision!;
  await port.agir(action,fiche?.id,saisie);
  return true;
}

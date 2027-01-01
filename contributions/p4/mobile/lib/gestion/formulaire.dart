import 'package:flutter/material.dart';
import 'contrat.dart';

class Champ {
  final String nom;
  final List<String> choix;
  final bool facultatif;
  final String? libelle;
  const Champ(this.nom,{this.choix=const [],this.facultatif=false,this.libelle});
}

Future<Champs?> formulaire(BuildContext context,String titre,List<Champ> champs,{Champs initial=const {}}) =>
  showDialog<Champs>(context:context,builder:(_)=>_Formulaire(titre,champs,initial));

class _Formulaire extends StatefulWidget {
  final String titre;
  final List<Champ> champs;
  final Champs initial;
  const _Formulaire(this.titre,this.champs,this.initial);
  @override State<_Formulaire> createState()=>_Etat();
}
class _Etat extends State<_Formulaire> {
  final cle=GlobalKey<FormState>();
  late final Champs valeurs={for(final c in widget.champs)c.nom:widget.initial[c.nom]??(c.choix.firstOrNull??'')};
  String? valider(Champ c,String? brut){
    final v=(brut??'').trim();
    if(v.isEmpty && !c.facultatif)return 'Champ obligatoire';
    if(c.nom=='Variation (min)' && (int.tryParse(v)??0)==0)return 'Saisissez une variation entière, positive ou négative.';
    if((c.nom=='Kilométrage' || (c.nom=='Prochain entretien (km)' && v.isNotEmpty)) && (int.tryParse(v)??-1)<0)return 'Kilométrage entier positif ou nul attendu.';
    if(['Minutes incluses','Validité en jours','Minutes disponibles par jour','Examens inclus'].contains(c.nom)){
      final n=int.tryParse(v);
      if(n==null || n<(c.nom=='Examens inclus'?0:1) || (c.nom=='Minutes disponibles par jour' && n>1440))return 'Quantité invalide.';
    }
    if(['Assurance','Contrôle technique','Autre créneau','Date','Échéance','Validité'].contains(c.nom) && v.isNotEmpty){
      final d=DateTime.tryParse(v);
      if(d==null || (c.nom=='Autre créneau'?v!=d.toIso8601String().substring(0,16):v!=d.toIso8601String().split('T').first) ||
        (c.nom=='Autre créneau' && !RegExp(r'^\d{4}-\d\d-\d\dT\d\d:\d\d$').hasMatch(v)))return 'Format attendu : ${c.nom=='Autre créneau'?'AAAA-MM-JJTHH:MM':'AAAA-MM-JJ'}';
    }
    return null;
  }
  @override Widget build(BuildContext context)=>AlertDialog(title:Text(widget.titre),
    content:SizedBox(width:440,child:SingleChildScrollView(child:Form(key:cle,child:Column(mainAxisSize:MainAxisSize.min,
      children:[for(final c in widget.champs) Padding(padding:const EdgeInsets.symmetric(vertical:6),child:
        c.choix.isEmpty?TextFormField(initialValue:valeurs[c.nom],decoration:InputDecoration(labelText:c.libelle??c.nom),
          validator:(v)=>valider(c,v),onChanged:(v)=>valeurs[c.nom]=v.trim()):
        DropdownButtonFormField<String>(value:c.choix.contains(valeurs[c.nom])?valeurs[c.nom]:null,isExpanded:true,
          decoration:InputDecoration(labelText:c.libelle??c.nom),items:[for(final v in c.choix) DropdownMenuItem(value:v,child:Text(v))],
          validator:(v)=>valider(c,v),onChanged:(v)=>valeurs[c.nom]=v??''))])))),
    actions:[TextButton(onPressed:()=>Navigator.pop(context),child:const Text('Annuler')),
      FilledButton(onPressed:(){if(cle.currentState!.validate())Navigator.pop(context,valeurs);},child:const Text('Enregistrer'))]);
}

import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'contrat.dart';
import 'actions.dart';
import 'catalogue.dart';
import 'graphiques.dart';

const titres={
  ...nomsVues,
  Vue.calendrier:'Calendrier global',Vue.dossiers:'Dossiers élèves',Vue.forfaits:'Forfaits',
  Vue.affectations:'Affectations',Vue.demandes:'Demandes de modification',Vue.notifications:'Notifications',
  Vue.tableau:'Tableau de bord',Vue.utilisateurs:'Utilisateurs et droits',Vue.flotte:'Flotte et entretiens',
  Vue.rapports:'Rapports d’activité',Vue.audit:'Journal d’audit'
};
String dateCourte(DateTime d)=>d.toIso8601String().split('T').first;

class EspaceGestion extends StatefulWidget {
  final Profil profil;
  final GestionPort port;
  const EspaceGestion({super.key,required this.profil,required this.port});
  @override State<EspaceGestion> createState()=>_Espace();
}
class _Espace extends State<EspaceGestion>{
  late Vue vue;
  bool valide=false,occupe=false;
  String? instruction,erreur;
  final code=TextEditingController();
  @override void initState(){super.initState();vue=widget.profil==Profil.secretaire?Vue.calendrier:Vue.tableau;}
  @override void dispose(){code.dispose();super.dispose();}
  Future<void> totp(bool config)async{
    setState((){occupe=true;erreur=null;});
    try{
      if(config){final s=await widget.port.configurerTotp();if(mounted)setState(()=>instruction=s);}
      else{await widget.port.verifierTotp(code.text.trim());if(mounted)setState(()=>valide=true);}
    }catch(e){if(mounted)setState(()=>erreur=e.toString());}
    finally{if(mounted)setState(()=>occupe=false);}
  }
  @override Widget build(BuildContext context){
    if(widget.profil==Profil.administrateur && !valide){
      return Scaffold(appBar:AppBar(title:const Text('Accès administrateur')),body:ListView(padding:const EdgeInsets.all(24),
        children:[Text('Authentification à deux facteurs',style:Theme.of(context).textTheme.headlineSmall),
          TextButton(onPressed:occupe?null:()=>totp(true),child:const Text('Configurer le second facteur')),
          if(instruction!=null)
            if(Uri.tryParse(instruction!)?.scheme=='otpauth')
              Center(child:Semantics(label:'Code QR de configuration TOTP',child:QrImageView(
                data:instruction!,size:200,backgroundColor:Colors.white)))
            else SelectableText(instruction!),
          TextField(controller:code,obscureText:true,
            decoration:const InputDecoration(labelText:'Code temporaire')),if(erreur!=null)Text(erreur!),
          FilledButton(onPressed:occupe?null:()=>totp(false),child:Text(occupe?'Vérification…':'Valider'))]));
    }
    return Scaffold(appBar:AppBar(title:Text(titres[vue]!)),drawer:Drawer(child:SafeArea(child:ListView(children:[
      ListTile(title:Text(widget.profil==Profil.secretaire?'Secrétariat':'Administration',style:Theme.of(context).textTheme.titleLarge)),
      for(final v in Vue.values.where((v)=>(v.index<Vue.tableau.index)==(widget.profil==Profil.secretaire) && (v!=Vue.disponibilites || widget.port.valideDisponibilites)))
        ListTile(selected:v==vue,title:Text(titres[v]!),onTap:(){Navigator.pop(context);setState(()=>vue=v);})
    ]))),body:PageGestion(key:ValueKey(vue),vue:vue,port:widget.port));
  }
}

class PageGestion extends StatefulWidget{
  final Vue vue;final GestionPort port;
  const PageGestion({super.key,required this.vue,required this.port});
  @override State<PageGestion> createState()=>_Page();
}
class _Page extends State<PageGestion>{
  late Future<List<Fiche>> lecture;
  Map<String,String> vehicules={},moniteurs={};
  bool get agenda=>vue==Vue.calendrier || vue==Vue.affectations;
  Future<List<Fiche>> charger()async{
    if(!agenda)return widget.port.lire(vue,periode);
    final choix=await Future.wait([widget.port.options('Véhicule calendrier'),widget.port.options('Moniteur calendrier')]);
    if(!mounted)return [];
    vehicules=choix[0];moniteurs=choix[1];
    return widget.port.calendrier(periode,vehiculeId:vehicule.isEmpty?null:vehicule,moniteurId:moniteur.isEmpty?null:moniteur);
  }
  late DateTime jour;
  String mode='Jour',recherche='',vehicule='',moniteur='',statut='';
  DateTimeRange? intervalle;
  bool envoi=false;
  Vue get vue=>widget.vue;
  bool get datee=>[Vue.calendrier,Vue.affectations,Vue.rapports,Vue.tableau,Vue.audit].contains(vue);
  Periode get periode{
    DateTime d=DateUtils.dateOnly(jour);
    if(mode=='Personnalisée' && intervalle!=null){
      final fin=intervalle!.end;return Periode(intervalle!.start,DateTime(fin.year,fin.month,fin.day+1));}
    if(mode=='Mois')return Periode(DateTime(d.year,d.month),DateTime(d.year,d.month+1));
    if(mode=='Semaine')d=DateTime(d.year,d.month,d.day-d.weekday+1);
    return Periode(d,DateTime(d.year,d.month,d.day+(mode=='Semaine'?7:1)));
  }
  @override void initState(){super.initState();jour=DateTime.now();lecture=charger();}
  void relire()=>setState((){lecture=charger();});
  void message(String s)=>ScaffoldMessenger.of(context).showSnackBar(SnackBar(content:Text(s)));
  Future<void> action(ActionP4 a,Fiche? f,{String? decision})async{
    if(envoi)return;
    setState(()=>envoi=true);
    try{if(await editer(context,widget.port,a,f,decision:decision) && mounted){relire();message('Modification enregistrée.');}}
    catch(e){if(mounted)message(e.toString());}finally{if(mounted)setState(()=>envoi=false);}
  }
  Future<void> changerMode(String? m) async{
    if(m==null)return;
    if(m=='Personnalisée'){
      final r=await showDateRangePicker(context:context,firstDate:DateTime(2000),lastDate:DateTime(2100));
      if(!mounted || r==null)return;intervalle=r;
    }mode=m;relire();
  }
  Future<void> choisirJour()async{
    final d=await showDatePicker(context:context,initialDate:jour,firstDate:DateTime(2000),lastDate:DateTime(2100));
    if(d!=null && mounted){jour=d;relire();}
  }
  Widget filtre(String nom,String actif,Iterable<String> options,ValueChanged<String> changer,{Map<String,String> libelles=const {}}){
    final tous={'',...options,actif}.toList()..sort();
    return DropdownButton<String>(value:actif,items:[for(final o in tous)DropdownMenuItem(value:o,child:Text(o==''?'$nom · Tous':libelles[o]??o))],onChanged:(v)=>setState(()=>changer(v??'')));
  }
  String etat(Fiche f)=>f.valeurs['Statut']??f.valeurs['État']??(vue==Vue.dossiers?f.resume:'');
  Widget carte(Fiche f){
    final boutons=<Widget>[];
    void ajouter(String texte,ActionP4 a,{String? decision})=>boutons.add(TextButton(onPressed:envoi?null:()=>action(a,f,decision:decision),child:Text(texte)));
    switch(vue){
      case Vue.dossiers:ajouter('Modifier le dossier',ActionP4.dossier);
      case Vue.forfaits:
        ajouter('Ajuster les heures',ActionP4.ajuster);
        ajouter('Prolonger la validité',ActionP4.prolonger);
      case Vue.flotte:ajouter('Modifier le véhicule',ActionP4.vehicule);
      case Vue.utilisateurs:ajouter('Modifier les droits',ActionP4.compte);
      case Vue.affectations:ajouter('Choisir un véhicule',ActionP4.affecter);
      case Vue.demandes:
        if(etat(f)=='En attente'){
          ajouter('Accepter',ActionP4.arbitrer,decision:'Acceptée');ajouter('Refuser',ActionP4.arbitrer,decision:'Refusée');
          if(widget.port.peutProposerCreneau)ajouter('Proposer un créneau',ActionP4.arbitrer,decision:'Proposition');}
      default:
        for(final e in saisies.entries){
          if(e.value.vue==vue && ![Vue.messages,Vue.interventions].contains(vue) && (vue!=Vue.disponibilites || etat(f)=='En attente'))ajouter('Modifier',e.key);
        }
    }
    final agenda=vue==Vue.calendrier || vue==Vue.affectations;
    return Card(child:ExpansionTile(key:PageStorageKey('${vue.name}-${f.id}'),title:Text(agenda?"${f.valeurs['Heure']} · ${f.titre}":f.titre),
      leading:agenda?Icon(Icons.event,color:switch(etat(f)){
        'Annulée'||'Absent'=>Theme.of(context).colorScheme.error,
        'Terminée'=>Colors.green.shade700,'En cours'=>Colors.orange.shade800,
        _=>Theme.of(context).colorScheme.primary}):null,
      subtitle:Text(agenda?"${f.valeurs['Date']} · ${f.valeurs['Véhicule']} · ${etat(f)}":f.resume),
      childrenPadding:const EdgeInsets.all(16),expandedCrossAxisAlignment:CrossAxisAlignment.start,
      children:[for(final e in f.valeurs.entries)Padding(padding:const EdgeInsets.only(bottom:6),child:Text('${e.key}  ·  ${e.value}')),
        if(vue==Vue.flotte)for(final cle in ['Contrôle technique','Assurance'])
          if(proche(f.valeurs[cle]))Text('$cle · ${alerte(f.valeurs[cle]!)}',style:const TextStyle(fontWeight:FontWeight.bold)),
        Wrap(children:boutons)]));
  }
  bool proche(String? s){final d=DateTime.tryParse(s??'');return d!=null && d.difference(DateUtils.dateOnly(DateTime.now())).inDays<=30;}
  String alerte(String s)=>DateTime.parse(s).isBefore(DateUtils.dateOnly(DateTime.now()))?'Échéance dépassée':'Échéance sous 30 jours';
  Widget indicateurs(Fiche f){
    final maximum=['Planifiées','Effectuées','Annulées','Absences'].fold<int>(1,(m,k){final v=int.tryParse(f.valeurs[k]??'')??0;return m>v?m:v;});
    return Card(child:Padding(padding:const EdgeInsets.all(16),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[
      Text(f.titre,style:Theme.of(context).textTheme.titleLarge),
      if(['activite','creneaux','tendance'].contains(f.id)) GraphiqueGestion(fiche:f),
      for(final e in f.valeurs.entries)Padding(padding:const EdgeInsets.only(top:12),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[
        Text('${e.key}  ·  ${e.value}'),if(['Planifiées','Effectuées','Annulées','Absences'].contains(e.key))
          LinearProgressIndicator(value:(int.tryParse(e.value)??0)/maximum)
      ]))
    ])));
  }
  @override Widget build(BuildContext context)=>FutureBuilder<List<Fiche>>(future:lecture,builder:(context,snap){
    final data=snap.data??[];
    final agenda=vue==Vue.calendrier||vue==Vue.affectations;
    final stats=vue==Vue.tableau||vue==Vue.rapports;
    final liste=data.where((f)=>(statut.isEmpty||etat(f)==statut) &&
      [f.titre,f.resume,...f.valeurs.values].join(' ').toLowerCase().contains(recherche.toLowerCase())).toList();
    if(agenda)liste.sort((a,b)=>("${a.valeurs['Date']} ${a.valeurs['Heure']}").compareTo("${b.valeurs['Date']} ${b.valeurs['Heure']}"));
    return ListView(padding:const EdgeInsets.all(16),children:[
      Row(children:[Expanded(child:Text(titres[vue]!,style:Theme.of(context).textTheme.headlineSmall)),
        IconButton(tooltip:'Actualiser',onPressed:relire,icon:const Icon(Icons.refresh))]),
      if(datee)Wrap(spacing:12,crossAxisAlignment:WrapCrossAlignment.center,children:[
        DropdownButton<String>(value:mode,items:[for(final m in ['Jour','Semaine',if(!agenda)'Mois',if(!agenda)'Personnalisée'])
          DropdownMenuItem(value:m,child:Text(m))],onChanged:changerMode),
        TextButton(onPressed:mode=='Personnalisée'?()=>changerMode(mode):choisirJour,child:Text(mode=='Jour'?dateCourte(jour):
          '${dateCourte(periode.debut)} – ${dateCourte(periode.finExclusive.subtract(const Duration(microseconds:1)))}'))]),
      if(!stats)TextField(decoration:const InputDecoration(prefixIcon:Icon(Icons.search),labelText:'Rechercher'),onChanged:(v)=>setState(()=>recherche=v)),
      Wrap(spacing:16,children:[
        if(agenda)filtre('Véhicule',vehicule,vehicules.keys,(v){vehicule=v;lecture=charger();},libelles:vehicules),
        if(agenda)filtre('Moniteur',moniteur,moniteurs.keys,(v){moniteur=v;lecture=charger();},libelles:moniteurs),
        if(data.any((f)=>etat(f).isNotEmpty)||statut.isNotEmpty)filtre('État',statut,data.map(etat),(v)=>statut=v)]),
      for(final e in {Vue.dossiers:ActionP4.dossier,Vue.flotte:ActionP4.vehicule,Vue.notifications:ActionP4.notifier}.entries)
        if(e.key==vue)Align(alignment:Alignment.centerLeft,child:FilledButton.icon(onPressed:envoi?null:()=>action(e.value,null),icon:const Icon(Icons.add),
          label:Text(vue==Vue.dossiers?'Créer un dossier':vue==Vue.flotte?'Ajouter un véhicule':'Envoyer une notification'))),
      for(final e in saisies.entries)
        if(e.value.vue==vue && e.key!=ActionP4.prolonger && e.key!=ActionP4.disponibilite && !(vue==Vue.ecole && data.isNotEmpty))
          Align(alignment:Alignment.centerLeft,child:FilledButton.icon(icon:const Icon(Icons.add),
            label:Text(e.value.titre),onPressed:envoi?null:()=>action(e.key,null))),
      if(vue==Vue.rapports)Wrap(children:[for(final fmt in widget.port.formatsExport)TextButton(onPressed:()async{
        try{await widget.port.exporter(periode,fmt);}catch(e){if(mounted)message(e.toString());}},child:Text('Exporter $fmt'))]),
      if(snap.connectionState!=ConnectionState.done)const LinearProgressIndicator()
      else if(snap.hasError)ListTile(title:Text(snap.error.toString()),trailing:TextButton(onPressed:relire,child:const Text('Réessayer')))
      else if(liste.isEmpty)const Padding(padding:EdgeInsets.symmetric(vertical:24),child:Text('Aucun résultat pour cette sélection.'))
      else for(final f in liste)stats?indicateurs(f):carte(f)
    ]);
  });
}

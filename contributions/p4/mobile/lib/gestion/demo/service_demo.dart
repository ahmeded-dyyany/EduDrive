import '../contrat.dart';
import 'donnees.dart';
import '../catalogue.dart';
import 'rapports.dart';
import 'export.dart';
import 'planning.dart';

class ServiceDemo implements GestionPort {
  final DateTime Function() horloge;
  final Map<Vue,List<Fiche>> tables;
  bool _admin = false;
  final Profil _profil;
  static int _sequence=0;
  ServiceDemo(this._profil, {DateTime Function()? maintenant, Map<Vue,List<Fiche>>? partage})
    : horloge=maintenant??DateTime.now, tables=partage??donnees((maintenant??DateTime.now)());
  @override Set<String> get formatsExport => {'CSV','PDF'};
  @override Set<String> get rolesAttribuables => {'Élève','Moniteur','Secrétaire','Administrateur'};
  @override Map<String,String> get droitsConfigurables => {'lecturePlanning':'Lecture du planning','lectureRapport':'Lecture des rapports'};
  @override bool get valideDisponibilites=>const bool.fromEnvironment('EDUDRIVE_S11');
  @override bool get peutProposerCreneau => true;
  @override Future<String> configurerTotp() async => 'Simulation pédagogique. Saisir DEMO pour ouvrir la session fictive.';
  @override Future<void> verifierTotp(String code) async {
    if(_profil!=Profil.administrateur || code!='DEMO') throw const ErreurGestion('Code de démonstration incorrect.');
    _admin=true;
  }
  void _autoriser(bool admin) {
    if(admin ? (!_admin || _profil!=Profil.administrateur) : _profil!=Profil.secretaire) {
      throw const ErreurGestion('Accès refusé pour ce profil.');
    }
  }
  void maintenance(){
    final liste=tables[Vue.flotte]!;
    final aujourdHui=DateTime.parse(jour(horloge()));
    for(var i=0;i<liste.length;i++){
      final f=liste[i];
      final depassee=['Contrôle technique','Assurance'].any((cle){
        final d=DateTime.tryParse(f.valeurs[cle]??'');
        return d!=null && d.isBefore(aujourdHui);
      });
      final km=int.tryParse(f.valeurs['Prochain entretien (km)']??'');
      final atteint=km!=null && (int.tryParse(f.valeurs['Kilométrage']??'')??0)>=km;
      if(f.valeurs['Statut']=='Disponible' && (depassee || atteint)){
        liste[i]=Fiche(f.id,f.titre,'Maintenance',{...f.valeurs,'Statut':'Maintenance','Alerte':depassee?'Échéance dépassée':'Entretien kilométrique dû'});
      }
    }
  }
  @override Future<List<Fiche>> lire(Vue vue, Periode periode) async {
    _autoriser(vue.index>=Vue.tableau.index);
    if(vue==Vue.disponibilites && !valideDisponibilites)throw const ErreurGestion('Attribution de S11 en attente.');
    maintenance();
    final lecons=tables[Vue.calendrier]!.where((f)=>periode.contient(DateTime.parse(f.valeurs['Date']!))).toList();
    if(vue==Vue.calendrier || vue==Vue.affectations) return lecons;
    if(vue==Vue.tableau || vue==Vue.rapports)return rapport(tables,periode,horloge());
    if(vue==Vue.notifications){
      final rappels=<Fiche>[];
      for(final d in tables[Vue.dossiers]!){
        if(d.resume=='Dossier incomplet')rappels.add(Fiche('piece-${d.id}',d.titre,'Relance dossier',{'Objet':'Pièces à régulariser','Canal':'Rappel local'}));
      }
      for(final f in tables[Vue.forfaits]!){
        if(_etat(f.valeurs)!='Valide')rappels.add(Fiche('solde-${f.id}',f.titre,'Alerte forfait',{'Objet':_etat(f.valeurs),'Canal':'Rappel local'}));
      }
      for(final e in tables[Vue.examens]!){
        final reste=DateTime.parse(e.valeurs['Date']!).difference(DateTime.parse(jour(horloge()))).inDays;
        if(e.valeurs['Résultat']=='Convoqué' && reste>=0 && reste<=1)rappels.add(Fiche('rappel-${e.id}',e.titre,'Rappel examen',{'Date':e.valeurs['Date']!,'Lieu':e.valeurs['Lieu']!}));
      }
      return [...tables[vue]!,...rappels];
    }
    if(vue==Vue.forfaits)return [for(final f in tables[vue]!)Fiche(f.id,f.titre,f.resume,{...f.valeurs,'État':_etat(f.valeurs)})];
    return List.of(tables[vue]!.where((f)=>vue!=Vue.audit || periode.contient(DateTime.parse(f.valeurs['Horodatage']!))));
  }
  @override Future<List<Fiche>> calendrier(Periode p,{String? vehiculeId,String? moniteurId})async{
    final lignes=await lire(Vue.calendrier,p);
    return lignes.where((f)=>(vehiculeId==null || f.valeurs['Véhicule ID']==vehiculeId) &&
      (moniteurId==null || f.valeurs['Moniteur ID']==moniteurId)).toList();
  }
  String _etat(Champs v){
    final jours=DateTime.parse(v['Validité']!).difference(DateTime.parse(jour(horloge()))).inDays;
    if(jours<0)return 'Expiré';
    if(int.parse(v['Solde (min)']!)==0)return 'Épuisé';
    return jours<=30?'Proche expiration':'Valide';
  }
  Fiche trouver(Vue v,String? id)=>tables[v]!.where((f)=>f.id==id).firstOrNull??
    (throw const ErreurGestion('Ressource référencée introuvable.'));
  @override Future<Map<String,String>> options(String champ)async{
    _autoriser(champ=='Véhicule ID');
    return switch(champ){
      'Référent ID'||'Moniteur calendrier'=>{for(final f in tables[Vue.personnel]!)if(f.valeurs['Fonction']=='Moniteur')f.id:f.titre},
      'Offre ID'=>{for(final f in tables[Vue.catalogue]!)f.id:f.titre},
      'Élève ID'=>{for(final f in tables[Vue.dossiers]!)if(f.valeurs['Prêt examen']=='Oui')f.id:f.titre},
      'Véhicule ID'||'Véhicule calendrier'=>{for(final f in tables[Vue.flotte]!)f.id:f.titre},
      'Objet lié'=>{for(final f in tables[Vue.dossiers]!)'dossier/${f.id}':'Dossier · ${f.titre}',
        for(final f in tables[Vue.calendrier]!)'lecon/${f.id}':'Leçon · ${f.titre}'},
      'Destinataire ID'=>{'tous':'Annonce générale','groupe/eleves':'Tous les élèves','groupe/moniteurs':'Tous les moniteurs',
        for(final f in tables[Vue.dossiers]!)'eleve/${f.id}':f.titre,for(final f in tables[Vue.personnel]!)'personnel/${f.id}':f.titre},
      _=>throw const ErreurGestion('Liste de choix inconnue.')
    };
  }
  void notification(String objet,String pourQui,String message){
    tables[Vue.notifications]!.insert(0,Fiche('n-${++_sequence}',objet,pourQui,{'Destinataire':pourQui,'Message':message,'Date':jour(horloge())}));
  }
  @override Future<List<Fiche>> vehiculesCompatibles(String leconId) async {
    _autoriser(false);
    maintenance();
    final l=tables[Vue.calendrier]!.firstWhere((f)=>f.id==leconId);
    DateTime debut(Fiche f)=>DateTime.parse("${f.valeurs['Date']}T${f.valeurs['Heure']}");
    DateTime fin(Fiche f)=>debut(f).add(Duration(minutes:int.parse(f.valeurs['Durée (min)']!)));
    return tables[Vue.flotte]!.where((v)=>v.valeurs['Statut']=='Disponible' &&
      v.valeurs['Catégorie']==l.valeurs['Catégorie'] && v.valeurs['Boîte']==l.valeurs['Boîte'] &&
      !tables[Vue.calendrier]!.any((f)=>f.id!=l.id && f.valeurs['Véhicule ID']==v.id &&
      f.valeurs['Statut']!='Annulée' && debut(f).isBefore(fin(l)) && debut(l).isBefore(fin(f)))).toList();
  }
  @override Future<void> agir(ActionP4 action,String? id,Champs saisie) async {

    final vue={ActionP4.dossier:Vue.dossiers,ActionP4.ajuster:Vue.forfaits,ActionP4.affecter:Vue.calendrier,
      ActionP4.arbitrer:Vue.demandes,ActionP4.notifier:Vue.notifications,ActionP4.compte:Vue.utilisateurs,
      ActionP4.vehicule:Vue.flotte,for(final e in saisies.entries)e.key:e.value.vue}[action]!;
    _autoriser(vue.index>=Vue.tableau.index);
    final liste=tables[vue]!;
    final idx=liste.indexWhere((f)=>f.id==id);
    final ancien=idx<0?null:liste[idx];
    if(id!=null && ancien==null)throw const ErreurGestion('Élément introuvable.');
    final cle=id??'demo-${++_sequence}';
    final valeurs={...?ancien?.valeurs,...saisie};
    String titre=ancien?.titre??'';
    String resume=ancien?.resume??'';
    switch(action){
      case ActionP4.dossier:
        titre=valeurs['Nom']!;
        valeurs['Référent']=trouver(Vue.personnel,valeurs['Référent ID']).titre;
        if(ancien==null){
          final offre=trouver(Vue.catalogue,valeurs['Offre ID']);
          valeurs['Inscription']=jour(horloge());
          tables[Vue.utilisateurs]!.add(Fiche(cle,titre,'Élève',{'Rôle':'Élève','Statut':'Actif'}));
          tables[Vue.forfaits]!.add(Fiche(cle,titre,offre.titre,{
            'Inclus (min)':offre.valeurs['Minutes incluses']!,'Solde (min)':offre.valeurs['Minutes incluses']!,
            'Consommé (min)':'0','Examens inclus':offre.valeurs['Examens inclus']!,
            'Examens consommés':'0','Historique':'Attribution à l’inscription',
            'Validité':jour(horloge().add(Duration(days:int.parse(offre.valeurs['Validité en jours']!))))}));
        }
        if(ancien!=null){
          for(final v in [Vue.forfaits,Vue.utilisateurs]){
            final i=tables[v]!.indexWhere((f)=>f.id==cle);
            if(i>=0){final f=tables[v]![i];tables[v]![i]=Fiche(f.id,titre,f.resume,f.valeurs);}
          }
        }
        resume=['Identité','Photos','Certificat médical','Justificatif'].every((k)=>valeurs[k]=='Validée')?'Dossier complet':'Dossier incomplet';
      case ActionP4.ajuster:
        final delta=int.tryParse(saisie['Variation (min)']??'');
        final solde=int.parse(ancien!.valeurs['Solde (min)']!);
        if(delta==null || delta==0 || solde+delta<0 || saisie['Motif']!.trim().isEmpty) throw const ErreurGestion('Variation ou motif invalide.');
        valeurs['Solde (min)']='${solde+delta}';
        valeurs['Inclus (min)']='${int.parse(valeurs['Inclus (min)']!)+delta}';
        valeurs['Historique']="${valeurs['Historique']}\n$delta min · ${saisie['Motif']}";
        final reste=DateTime.parse(valeurs['Validité']!).difference(DateTime.parse(jour(horloge()))).inDays;
        valeurs['État']=solde+delta==0?'Épuisé':reste<0?'Expiré':reste<=30?'Proche expiration':'Valide';
      case ActionP4.affecter:
        final choix=await vehiculesCompatibles(id!);
        final v=choix.where((f)=>f.id==saisie['Véhicule ID']).firstOrNull;
        if(v==null) throw const ErreurGestion('Conflit de disponibilité ou véhicule incompatible.');
        valeurs['Véhicule']=v.titre;
      case ActionP4.arbitrer:
        if(ancien?.valeurs['Statut']!='En attente') throw const ErreurGestion('Demande déjà traitée.');
        if(saisie['Statut']=='Refusée' && (saisie['Décision motivée']??'').trim().isEmpty) throw const ErreurGestion('Indiquez le motif du refus.');
        if(saisie['Statut']=='Acceptée'){
          deplacer(tables[Vue.calendrier]!,ancien!,valeurs['Autre créneau']??valeurs['Créneau demandé']??'');
        }
        notification('Décision de planning',ancien!.titre,saisie['Autre créneau']??saisie['Statut']!);
      case ActionP4.notifier:
        titre=valeurs['Objet']!; resume=(await options('Destinataire ID'))[valeurs['Destinataire ID']]??'Destinataire inconnu';
      case ActionP4.compte:
        resume=valeurs['Rôle']!;
      case ActionP4.vehicule:
        if(liste.any((f)=>f.id!=id && f.titre.trim().toUpperCase()==valeurs['Immatriculation']!.trim().toUpperCase())){
          throw const ErreurGestion('Cette immatriculation existe déjà.');
        }
        titre=valeurs['Immatriculation']!; resume=valeurs['Statut']!;
      case ActionP4.prolonger:
        final date=DateTime.tryParse(saisie['Validité']??'');
        if(date==null || !date.isAfter(DateTime.parse(ancien!.valeurs['Validité']!)) || (saisie['Motif']??'').trim().isEmpty){
          throw const ErreurGestion('Choisissez une date ultérieure et indiquez le motif.');
        }
        valeurs['Historique']="${valeurs['Historique']}\nProlongé au ${valeurs['Validité']} · ${saisie['Motif']}";
      case ActionP4.examen:
        final eleve=trouver(Vue.dossiers,valeurs['Élève ID']);
        if(eleve.valeurs['Prêt examen']!='Oui')throw const ErreurGestion('Seuil de préparation non atteint.');
        titre=eleve.titre;resume=valeurs['Résultat']!;
        notification('Examen · $resume',titre,"${valeurs['Date']} · ${valeurs['Convocation']}");
      case ActionP4.message:
        titre=(await options('Objet lié'))[valeurs['Objet lié']]??'Conversation';
        resume=valeurs['Message']!;
        valeurs['Horodatage']=horloge().toIso8601String();
      case ActionP4.intervention:
        final v=trouver(Vue.flotte,valeurs['Véhicule ID']);
        titre=v.titre;resume=valeurs['Type']!;
        final ajustee={...v.valeurs,'Kilométrage':valeurs['Kilométrage']!};
        if(int.parse(ajustee['Kilométrage']!)<int.parse(v.valeurs['Kilométrage']!))throw const ErreurGestion('Kilométrage inférieur au dernier relevé.');
        final echeance=valeurs['Échéance'];
        if(['Assurance','Contrôle technique'].contains(resume) && echeance!=null && echeance.isNotEmpty)ajustee[resume]=echeance;
        tables[Vue.flotte]![tables[Vue.flotte]!.indexOf(v)]=Fiche(v.id,v.titre,v.resume,ajustee);
      case ActionP4.disponibilite:
        if(!valideDisponibilites || ancien?.valeurs['Statut']!='En attente')throw const ErreurGestion('Décision indisponible.');
        valeurs['Statut']=valeurs['Décision']!;
        notification('Disponibilité',titre,valeurs['Statut']!);
      case ActionP4.ecole:
      case ActionP4.personnel:
      case ActionP4.offre:
      case ActionP4.typeLecon:
      case ActionP4.competence:
      case ActionP4.question:
        titre=valeurs['Nom']??valeurs['Question']!;
        resume=valeurs['Fonction']??valeurs['Thème']??saisies[action]!.titre;
    }
    final nouveau=Fiche(cle,titre,resume,valeurs);
    if(idx<0){liste.add(nouveau);}else{liste[idx]=nouveau;}
    tables[Vue.audit]!.insert(0,Fiche('audit-${++_sequence}',action.name,titre,{
      'Auteur':_profil.name,'Horodatage':horloge().toIso8601String(),'IP':'Simulation locale',
      'Élément':nouveau.id,'Avant':ancien?.valeurs.toString()??'Création','Après':valeurs.toString()
    }));
  }
  @override Future<void> exporter(Periode periode,String format) async {
    _autoriser(true);
    await partagerRapport(await lire(Vue.rapports,periode),periode,format);
  }
}

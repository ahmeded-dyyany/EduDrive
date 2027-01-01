import 'dart:async';
import 'contrat.dart';

/// P2 utilise son client et sa session pour exécuter cette requête.
/// P1 fournit les chemins et codecs via ContratsP4 à partir du vrai OpenAPI.
class RequeteP4<T> {
  final String methode, chemin;
  final Map<String,String> parametres;
  final Object? corps;
  final T Function(Object? reponse) decoder;
  const RequeteP4(this.methode,this.chemin,this.decoder,{this.parametres=const {},this.corps});
}
class ReponseP4 {
  final int statut;
  final Object? contenu;
  /// Message métier affichable et déjà nettoyé par le client commun.
  final String? message;
  const ReponseP4(this.statut,this.contenu,{this.message});
}
abstract interface class ContratsP4 {
  RequeteP4<List<Fiche>> lecture(Vue vue,Periode periode);
  RequeteP4<List<Fiche>> calendrier(Periode periode,String? vehiculeId,String? moniteurId);
  RequeteP4<void> ecriture(ActionP4 action,String? id,Champs saisie);
  RequeteP4<Map<String,String>> options(String champ);
  RequeteP4<List<Fiche>> vehicules(String lecon);
  RequeteP4<String> configuration();
  RequeteP4<void> verification(String code);
  RequeteP4<List<int>> rapport(Periode periode,String format);
  Set<String> get formats;
  Set<String> get roles;
  Map<String,String> get droits;
  bool get propositions;
  bool get secretariatValideConges;
}
class ApiGestion implements GestionPort {
  final ContratsP4 contrats;
  final Future<ReponseP4> Function(String methode,String chemin,Map<String,String> parametres,Object? corps) envoyer;
  final Future<void> Function(List<int> octets,String format,Periode periode) sauvegarder;
  const ApiGestion(this.contrats,this.envoyer,this.sauvegarder);
  Future<T> _appel<T>(RequeteP4<T> requete) async {
    try{
      final r=await envoyer(requete.methode,requete.chemin,requete.parametres,requete.corps);
      if(r.statut>=200 && r.statut<300)return requete.decoder(r.contenu);
      throw ErreurGestion(r.message??switch(r.statut){
        400||422=>'Vérifiez les champs saisis.',401=>'Session expirée. Reconnectez-vous.',
        403=>'Accès refusé.',404=>'Ressource introuvable.',409=>'Conflit : actualisez le planning.',
        _=>'Le serveur a renvoyé une erreur (${r.statut}).'});
    }on ErreurGestion{rethrow;}on TimeoutException{throw const ErreurGestion('Temps de réponse dépassé. Actualisez les données.');}
    on FormatException{throw const ErreurGestion('Format de réponse incompatible avec le contrat API.');}
    catch(_){throw const ErreurGestion('Échange impossible. Vérifiez la connexion et le contrat API.');}
  }
  @override Future<List<Fiche>> lire(Vue vue,Periode p)=>_appel(contrats.lecture(vue,p));
  @override Future<List<Fiche>> calendrier(Periode p,{String? vehiculeId,String? moniteurId})=>
    _appel(contrats.calendrier(p,vehiculeId,moniteurId));
  @override Future<void> agir(ActionP4 a,String? id,Champs champs)=>_appel(contrats.ecriture(a,id,champs));
  @override Future<Map<String,String>> options(String champ)=>_appel(contrats.options(champ));
  @override Future<List<Fiche>> vehiculesCompatibles(String id)=>_appel(contrats.vehicules(id));
  @override Future<String> configurerTotp()=>_appel(contrats.configuration());
  @override Future<void> verifierTotp(String code)=>_appel(contrats.verification(code));
  @override Future<void> exporter(Periode p,String format)async{
    if(!formatsExport.contains(format))throw const ErreurGestion('Format indisponible.');
    await sauvegarder(await _appel(contrats.rapport(p,format)),format,p);
  }
  @override Set<String> get formatsExport=>contrats.formats;
  @override Set<String> get rolesAttribuables=>contrats.roles;
  @override Map<String,String> get droitsConfigurables=>contrats.droits;
  @override bool get valideDisponibilites=>contrats.secretariatValideConges;
  @override bool get peutProposerCreneau=>contrats.propositions;
}

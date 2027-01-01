import 'package:flutter_test/flutter_test.dart';
import 'package:edudrive_p4/gestion/adaptateur_api.dart';
import 'package:edudrive_p4/gestion/contrat.dart';

// Contrat de test en mémoire. Aucun chemin serveur n'est supposé.
class _Contrats implements ContratsP4 {
  @override RequeteP4<List<Fiche>> calendrier(Periode p,String? v,String? m)=>
    RequeteP4('GET','fixture',(corps)=>(corps as List<Fiche>),parametres:{
      'du':p.debut.toIso8601String(),'au':p.finExclusive.toIso8601String(),
      if(v!=null)'vehicule':v,if(m!=null)'moniteur':m});
  @override dynamic noSuchMethod(Invocation invocation)=>super.noSuchMethod(invocation);
}
void main(){
  final p=Periode(DateTime(2027,1,1),DateTime(2027,1,2));
  test('S16 transmet les filtres et décode la réponse du client partagé',()async{
    final api=ApiGestion(_Contrats(),(methode,chemin,params,corps)async{
      expect(methode,'GET');expect(params['vehicule'],'v1');expect(params['moniteur'],'u1');
      expect(params['au'],p.finExclusive.toIso8601String());
      return const ReponseP4(200,<Fiche>[Fiche('l1','Salma','',{})]);
    },(_,__,___)async{});
    expect((await api.calendrier(p,vehiculeId:'v1',moniteurId:'u1')).single.id,'l1');
  });
  for(final statut in [400,401,403,404,409,422,500]){
    test('Une erreur HTTP $statut arrive à la couche de présentation',()async{
      final api=ApiGestion(_Contrats(),(_,__,___,____)async=>ReponseP4(statut,null),(_,__,___)async{});
      await expectLater(api.calendrier(p),throwsA(isA<ErreurGestion>()));
    });
  }
}

import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'contrat.dart';

class GraphiqueGestion extends StatelessWidget {
  final Fiche fiche;
  const GraphiqueGestion({super.key,required this.fiche});
  @override Widget build(BuildContext context){
    final couleurs=Theme.of(context).colorScheme;
    final palette=[couleurs.primary,couleurs.tertiary,Colors.orange.shade800,couleurs.error];
    if(fiche.id=='creneaux'){
      if(fiche.valeurs.isEmpty)return const Text('Aucune séance sur la période.');
      final max=fiche.valeurs.values.map(int.parse).reduce((a,b)=>a>b?a:b);
      const jours=['Lun','Mar','Mer','Jeu','Ven','Sam','Dim'];
      final heures=fiche.valeurs.keys.map((k)=>k.split(' ').last).toSet().toList()..sort();
      return SingleChildScrollView(scrollDirection:Axis.horizontal,child:DataTable(columnSpacing:8,
        columns:[const DataColumn(label:Text('Heure')),for(final j in jours)DataColumn(label:Text(j))],
        rows:[for(final heure in heures)DataRow(cells:[DataCell(Text(heure)),for(final j in jours)
          DataCell(Builder(builder:(context){
            final n=int.tryParse(fiche.valeurs['$j $heure']??'0')??0;
            return Semantics(label:'$j $heure : $n séances',child:Container(width:32,height:28,
              alignment:Alignment.center,color:Color.lerp(couleurs.surface,couleurs.primaryContainer,n/max),
              child:Text('$n')));
          }))])]));

    }
    final repartition=fiche.id=='activite';
    final series=repartition?{for(final k in ['Planifiées','Effectuées','Annulées','Absences'])k:fiche.valeurs[k]??'0'}:fiche.valeurs;
    final valeurs=series.values.map((s)=>double.tryParse(s)??0.0).toList();
    if(valeurs.isEmpty || valeurs.every((v)=>v==0))return const SizedBox.shrink();
    return Column(crossAxisAlignment:CrossAxisAlignment.start,children:[
      Semantics(label:series.entries.map((e)=>'${e.key} ${e.value}').join(', '),child:SizedBox(height:100,width:double.infinity,
        child:CustomPaint(painter:_Trace(valeurs,palette,repartition)))),
      if(repartition)Wrap(spacing:10,children:[for(var i=0;i<series.length;i++)Text('● ${series.keys.elementAt(i)}',style:TextStyle(color:palette[i]))])
    ]);
  }
}
class _Trace extends CustomPainter{
  final List<double> valeurs;final List<Color> palette;final bool cercle;
  _Trace(this.valeurs,this.palette,this.cercle);
  @override void paint(Canvas canvas,Size taille){
    final pinceau=Paint()..strokeWidth=2.5..color=palette.first;
    if(cercle){
      final total=valeurs.fold<double>(0,(a,b)=>a+b);
      var debut=-math.pi/2;
      final zone=Rect.fromCircle(center:Offset(taille.width/2,taille.height/2),radius:taille.shortestSide*.4);
      for(var i=0;i<valeurs.length;i++){
        final angle=valeurs[i]*2*math.pi/total;
        canvas.drawArc(zone,debut,angle,true,pinceau..color=palette[i]);debut+=angle;
      }
    }else{
      final maximum=valeurs.reduce((a,b)=>a>b?a:b);
      Offset? precedent;
      for(var i=0;i<valeurs.length;i++){
        final x=valeurs.length==1?taille.width/2:6+i*(taille.width-12)/(valeurs.length-1);
        final point=Offset(x,taille.height-8-valeurs[i]*(taille.height-16)/maximum);
        if(precedent!=null)canvas.drawLine(precedent,point,pinceau);
        canvas.drawCircle(point,3,pinceau);precedent=point;
      }
    }
  }
  @override bool shouldRepaint(_Trace ancien)=>ancien.valeurs!=valeurs || ancien.palette!=palette;
}

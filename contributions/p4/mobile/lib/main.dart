import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'gestion/contrat.dart';
import 'gestion/espace.dart';
import 'gestion/demo/donnees.dart';
import 'gestion/demo/service_demo.dart';

void main()=>runApp(const DemoP4());

class DemoP4 extends StatelessWidget {
  const DemoP4({super.key});
  @override Widget build(BuildContext context)=>MaterialApp(
    title:'EduDrive · Gestion',debugShowCheckedModeBanner:false,
    locale:const Locale('fr'),supportedLocales:const [Locale('fr')],
    localizationsDelegates:GlobalMaterialLocalizations.delegates,
    theme:ThemeData(fontFamily:'EduDriveSans',colorSchemeSeed:const Color(0xff16665a),useMaterial3:true),
    home:const AccueilDemo());
}
class AccueilDemo extends StatefulWidget {
  const AccueilDemo({super.key});
  @override State<AccueilDemo> createState()=>_Accueil();
}
class _Accueil extends State<AccueilDemo>{
  final tables=donnees(DateTime.now());
  void ouvrir(Profil profil){
    final port=ServiceDemo(profil,partage:tables);
    Navigator.push(context,MaterialPageRoute<void>(builder:(_)=>EspaceGestion(profil:profil,port:port)));
  }
  @override Widget build(BuildContext context)=>Scaffold(appBar:AppBar(title:const Text('EduDrive Manager')),
    body:Center(child:ConstrainedBox(constraints:const BoxConstraints(maxWidth:520),child:ListView(shrinkWrap:true,padding:const EdgeInsets.all(24),children:[
      Text('Espaces de gestion',style:Theme.of(context).textTheme.headlineMedium),
      const Padding(padding:EdgeInsets.symmetric(vertical:16),child:Text('Démonstration locale. Les changements sont conservés jusqu’au redémarrage.')),
      for(final p in Profil.values)Card(child:ListTile(leading:Icon(p==Profil.secretaire?Icons.calendar_month:Icons.admin_panel_settings),
        title:Text(p==Profil.secretaire?'Secrétaire':'Administrateur'),trailing:const Icon(Icons.chevron_right),onTap:()=>ouvrir(p)))
    ]))));
}

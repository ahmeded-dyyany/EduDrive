import 'dart:convert';
import 'package:flutter/services.dart' show rootBundle;
import 'dart:typed_data';
import 'package:pdf/widgets.dart' as pw;
import 'package:share_plus/share_plus.dart';
import '../contrat.dart';
import 'donnees.dart';

Future<Uint8List> rapportBytes(List<Fiche> fiches,Periode p,String format)async{
  final lignes=[['Rubrique','Indicateur','Valeur'],for(final f in fiches)
    for(final e in f.valeurs.entries)[f.titre,e.key,e.value]];
  final periode=['Période',jour(p.debut),jour(p.finExclusive.subtract(const Duration(seconds:1)))];
  if(format=='CSV'){
    String cellule(String s){
      if(RegExp(r'^[=+@\-\t\r]').hasMatch(s))s="'$s";
      return '"${s.replaceAll('"','""')}"';
    }
    return Uint8List.fromList(utf8.encode('\ufeff${[periode,...lignes].map((r)=>r.map(cellule).join(';')).join('\r\n')}'));
  }
  if(format!='PDF')throw const ErreurGestion('Format inconnu.');
  final normal=pw.Font.ttf(await rootBundle.load('assets/fonts/DejaVuSans.ttf'));
  final gras=pw.Font.ttf(await rootBundle.load('assets/fonts/DejaVuSans-Bold.ttf'));
  final doc=pw.Document(theme:pw.ThemeData.withFont(base:normal,bold:gras,italic:normal,boldItalic:gras));
  doc.addPage(pw.MultiPage(build:(_)=>[
    pw.Header(text:'EduDrive - Rapport de gestion'),pw.Text('Du ${jour(p.debut)} au ${jour(p.finExclusive.subtract(const Duration(seconds:1)))}'),
    pw.SizedBox(height:12),pw.TableHelper.fromTextArray(data:lignes)
  ]));
  return doc.save();
}

Future<void> partagerRapport(List<Fiche> fiches,Periode p,String format)async{
  final bytes=await rapportBytes(fiches,p,format);
  final nom='EduDrive-${jour(p.debut)}.${format.toLowerCase()}';
  await Share.shareXFiles([XFile.fromData(bytes,name:nom,mimeType:format=='PDF'?'application/pdf':'text/csv')],fileNameOverrides:[nom]);
}

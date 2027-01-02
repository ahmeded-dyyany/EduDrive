// Client commun contre le VRAI backend, profil postgres, base de démo neuve.
// flutter test test_api --dart-define=API_URL=http://127.0.0.1:8080
//   --dart-define=TOTP_SECRET=<même secret Base32 que EDUDRIVE_TOTP_SECRET>
import 'dart:convert';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:edudrive/commun/data/client_api.dart';
import 'package:edudrive/commun/data/reglages.dart';
import 'package:edudrive/commun/data/stockage.dart';
import 'package:edudrive/commun/domain/echec_api.dart';
import 'package:edudrive/connexion/data/connexion_api.dart';
import 'package:edudrive/connexion/domain/session.dart';
import 'package:flutter_test/flutter_test.dart';

const _secret = String.fromEnvironment('TOTP_SECRET');

Matcher echec(int statut) =>
    throwsA(isA<EchecApi>().having((e) => e.statut, 'statut', statut));

ClientApi nouveauClient() =>
    ClientApi(adresse: Reglages.parDefaut.adresse, stockage: StockageMemoire());

/// Le code affiché par l'application d'authentification (RFC 6238).
String codeTotp() {
  final bits = [
    for (final lettre in _secret.split(''))
      'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
          .indexOf(lettre)
          .toRadixString(2)
          .padLeft(5, '0'),
  ].join();
  final cle = [
    for (var i = 0; i + 8 <= bits.length; i += 8)
      int.parse(bits.substring(i, i + 8), radix: 2),
  ];
  final periode = DateTime.now().millisecondsSinceEpoch ~/ 30000;
  final message = ByteData(8)..setUint64(0, periode);
  final h = Hmac(sha1, cle).convert(message.buffer.asUint8List()).bytes;
  final valeur = ByteData.sublistView(Uint8List.fromList(h))
      .getUint32(h.last & 15);
  return ((valeur & 0x7fffffff) % 1000000).toString().padLeft(6, '0');
}

void main() {
  test('Administrateur : TOTP, PUT, PDF et CSV', () async {
    final client = nouveauClient();
    final connexion = ConnexionApi(client);
    final defi = await connexion.connecter('admin@demo.test', 'DemoEdu!26');
    final session = await connexion.verifierTotp(
      (defi as DefiTotp).defiId,
      codeTotp(),
    );
    expect(session.role, 'ADMINISTRATEUR');

    // Même valeur renvoyée, pour ne pas changer les règles de réservation.
    final delai = await client.lire('/admin/delai-reservation');
    expect(await client.modifier('/admin/delai-reservation', delai!), delai);
    await expectLater(
      client.modifier('/admin/delai-reservation', {'jours': 'x'}),
      echec(400),
    );

    final pdf = await client.lireOctets('/statistiques/rapport.pdf', {
      'date': '2027-01-01',
      'periode': 'MOIS',
    });
    expect(ascii.decode(pdf.sublist(0, 5)), '%PDF-');
    final csv = await client.lireOctets('/statistiques/export.csv', {
      'debut': '2027-01-01',
      'fin': '2027-01-31',
    });
    expect(utf8.decode(csv), contains(RegExp('[;,]')));
  });

  test('Secrétaire : pièce envoyée puis relue, même jeton expiré', () async {
    final client = nouveauClient();
    await ConnexionApi(client).connecter('secretaire@demo.test', 'DemoEdu!26');
    final bonne = client.session!;
    await client.changerSession(
      Session(
        accessToken: 'jeton-invalide',
        refreshToken: bonne.refreshToken,
        id: bonne.id,
        role: bonne.role,
      ),
    );
    final pdf = latin1.encode('%PDF-1.4\né\n%%EOF');
    await client.envoyerFichier(
      '/dossiers/101/pieces/IDENTITE',
      octets: pdf,
      nomFichier: 'identité.pdf',
      typeMime: 'application/pdf',
      champs: {'expiration': '2030-01-01'},
    );
    expect(client.session!.refreshToken, isNot(bonne.refreshToken));
    expect(await client.lireOctets('/dossiers/101/pieces/IDENTITE'), pdf);
    final dossier = await client.lire('/dossiers/101') as Map<String, dynamic>;
    final piece = (dossier['pieces'] as List).firstWhere(
      (p) => (p as Map)['nature'] == 'IDENTITE',
    );
    expect((piece as Map)['expiration'], '2030-01-01');

    await expectLater(
      client.envoyerFichier(
        '/dossiers/101/pieces/IDENTITE',
        octets: [1, 2, 3],
        nomFichier: 'faux.pdf',
        typeMime: 'application/pdf',
      ),
      echec(422),
    );
    await expectLater(
      client.lireOctets('/statistiques/rapport.pdf', {
        'date': '2027-01-01',
        'periode': 'MOIS',
      }),
      echec(403),
    );
  });
}

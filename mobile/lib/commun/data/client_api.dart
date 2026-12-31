import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../connexion/domain/session.dart';
import '../domain/echec_api.dart';
import 'stockage.dart';

typedef ReponseApi = ({int statut, Object? json});

/// Seul endroit qui parle HTTP. Il ajoute le jeton, renouvelle la session une
/// fois sur 401 et transforme les erreurs en [EchecApi].
class ClientApi {
  ClientApi({
    required this.adresse,
    required this.stockage,
    this.onSessionExpiree,
    http.Client? client,
  }) : _http = client ?? http.Client();

  static const _cleSession = 'session';
  static const _delai = Duration(seconds: 8);

  final String adresse;
  final Stockage stockage;
  final void Function()? onSessionExpiree;
  final http.Client _http;

  Session? _session;
  Future<Session>? _renouvellement;

  Session? get session => _session;

  Future<Object?> lire(String chemin, [Map<String, String>? filtres]) async =>
      (await _proteger('GET', chemin, filtres: filtres)).json;

  Future<Object?> envoyer(String chemin, [Object? corps]) async =>
      (await _proteger('POST', chemin, corps: corps)).json;

  /// Pour les routes `/auth/...` qui n'utilisent pas de jeton.
  Future<ReponseApi> envoyerSansJeton(String chemin, Object corps) async =>
      _verifier(await _appeler('POST', chemin, corps: corps));

  Future<ReponseApi> _proteger(
    String methode,
    String chemin, {
    Map<String, String>? filtres,
    Object? corps,
  }) async {
    final utilisee = _session;
    if (utilisee == null) throw _expiree;
    Future<http.Response> appeler(Session s) => _appeler(
      methode,
      chemin,
      filtres: filtres,
      corps: corps,
      jeton: s.accessToken,
    );

    var reponse = await appeler(utilisee);
    if (reponse.statusCode == 401) {
      // Un seul renouvellement, puis un seul nouvel essai.
      reponse = await appeler(await _renouveler(utilisee));
      if (reponse.statusCode == 401) throw await _fermerSession();
    }
    return _verifier(reponse);
  }

  /// Le jeton de renouvellement ne sert qu'une fois. Si plusieurs requêtes
  /// reçoivent 401 ensemble, elles attendent donc le même renouvellement.
  Future<Session> _renouveler(Session utilisee) async {
    final actuelle = _session;
    if (actuelle != null && actuelle != utilisee) return actuelle;
    return _renouvellement ??= _demanderRenouvellement(utilisee)
        .whenComplete(() => _renouvellement = null);
  }

  Future<Session> _demanderRenouvellement(Session ancienne) async {
    try {
      final reponse = await envoyerSansJeton('/auth/renouvellement', {
        'refreshToken': ancienne.refreshToken,
      });
      // L'utilisateur s'est peut-être déconnecté pendant l'attente.
      if (_session != ancienne) throw _expiree;
      final nouvelle = sessionDepuisJson(reponse.json);
      await changerSession(nouvelle);
      return nouvelle;
    } on EchecApi catch (e) {
      // Une coupure réseau ne ferme pas la session, un refus oui.
      if (e.statut == 401 && _session == ancienne) throw await _fermerSession();
      rethrow;
    }
  }

  Future<EchecApi> _fermerSession() async {
    if (_session != null) {
      await changerSession(null);
      onSessionExpiree?.call();
    }
    return _expiree;
  }

  /// Oublie d'abord les jetons sur le téléphone, puis prévient le serveur.
  Future<void> deconnecter() async {
    final ancienne = _session;
    await changerSession(null);
    if (ancienne == null) return;
    try {
      final reponse = await _appeler(
        'POST',
        '/auth/deconnexion',
        jeton: ancienne.accessToken,
      );
      if (reponse.statusCode != 401) return;
      final nouvelle = sessionDepuisJson(
        (await envoyerSansJeton('/auth/renouvellement', {
          'refreshToken': ancienne.refreshToken,
        })).json,
      );
      await _appeler('POST', '/auth/deconnexion', jeton: nouvelle.accessToken);
    } on EchecApi {
      return; // Sans réseau, la session expirera seule sur le serveur.
    }
  }

  Future<void> changerSession(Session? session) async {
    _session = session;
    await stockage.ecrire(
      _cleSession,
      session == null
          ? null
          : jsonEncode({
              'accessToken': session.accessToken,
              'refreshToken': session.refreshToken,
              'id': session.id,
              'role': session.role,
            }),
    );
  }

  Future<Session?> restaurerSession() async {
    final texte = await stockage.lire(_cleSession);
    if (texte == null) return null;
    return _session = sessionDepuisJson(jsonDecode(texte));
  }

  Future<http.Response> _appeler(
    String methode,
    String chemin, {
    Map<String, String>? filtres,
    Object? corps,
    String? jeton,
  }) async {
    final base = adresse.replaceFirst(RegExp(r'/+$'), '');
    final uri = Uri.parse('$base$chemin').replace(queryParameters: filtres);
    final requete = http.Request(methode, uri);
    if (jeton != null) requete.headers['Authorization'] = 'Bearer $jeton';
    if (corps != null) {
      requete.headers['Content-Type'] = 'application/json; charset=utf-8';
      requete.bodyBytes = utf8.encode(jsonEncode(corps));
    }
    try {
      return await _http
          .send(requete)
          .then(http.Response.fromStream)
          .timeout(_delai);
    } on Exception {
      throw const EchecApi.reseau();
    }
  }

  ReponseApi _verifier(http.Response reponse) {
    final statut = reponse.statusCode;
    Object? json;
    try {
      final texte = utf8.decode(reponse.bodyBytes);
      json = texte.isEmpty ? null : jsonDecode(texte);
    } on FormatException {
      json = null;
    }
    if (statut >= 200 && statut < 300) return (statut: statut, json: json);

    final erreur = json is Map ? json : const {};
    final champ = erreur['champ'] as String?;
    var message = erreur['message'] as String? ?? _messageParDefaut(statut);
    if (statut == 400 && champ != null) message = '$message Champ : $champ.';
    throw EchecApi(
      statut: statut,
      code: erreur['code'] as String? ?? 'HTTP_$statut',
      message: message,
      champ: champ,
    );
  }

  static String _messageParDefaut(int statut) => switch (statut) {
    400 => 'Vérifiez les données saisies.',
    403 => 'Vous n’avez pas accès à cette page.',
    404 => 'Élément introuvable. Actualisez la page.',
    409 => 'Conflit avec l’état actuel. Actualisez la page.',
    422 => 'Cette action est refusée par une règle de l’école.',
    _ => 'Erreur du serveur ($statut). Réessayez plus tard.',
  };

  static const _expiree = EchecApi(
    statut: 401,
    code: 'SESSION_EXPIREE',
    message: 'Votre session a expiré. Reconnectez-vous.',
  );
}

Session sessionDepuisJson(Object? json) {
  final map = json as Map<String, dynamic>;
  return Session(
    accessToken: map['accessToken'] as String,
    refreshToken: map['refreshToken'] as String,
    id: map['id'] as int,
    role: map['role'] as String,
  );
}

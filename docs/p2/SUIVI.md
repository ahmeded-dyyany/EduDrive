# Suivi P2

## Étape 0 — Application de départ
- **Fait et testé sur l'émulateur pixel_flutter** : les deux leçons s'affichent avec le backend sans profil (capture `captures/00-application-de-depart.png`).
- **Problèmes** : le port 8080 du PC est occupé par Apache (`httpd.exe`), laissé en place. Le backend est lancé sur 8081. L'instantané de l'émulateur bloquait adb : démarrage à froid avec `-no-snapshot-load`.

## Étape 1 — Base commune
- **Fait** : thème, bouton, champ, chargement, vide, erreur, noms de routes. Dépendance ajoutée : `flutter_secure_storage`.
- **Testé** : tests automatiques des quatre états.
- **Non testé** : rendu sur l'émulateur (fait avec l'étape 2).
- **Prochaine étape** : connexion.

## Étape 2 — Connexion
- **Fait** : formulaire, erreur d'identifiants, page selon le rôle, déconnexion qui efface l'historique, garde de rôle sur les routes. Administrateur : page d'attente, car `mobile/lib/gestion/` n'existe pas. Le raccord est prêt dans `EntreesP4`.
- **Testé** : tests automatiques avec les fausses données.
- **Non testé** : vrai serveur (étape 6).
- **Prochaine étape** : espace élève.

## Étape 3 — Espace élève
- **Fait** : solde, mes leçons, créneaux, réservation en 4 écrans (accueil, créneaux, confirmation, résultat). Sur 409 : message, créneaux et solde rechargés, autre créneau proposé. Même `operationId` après une coupure.
- **Testé** : tests automatiques (120 → 60, conflit, coupure avec un seul débit).
- **Choix** : l'`operationId` reste en mémoire ; il est perdu si l'application est tuée. L'app n'affiche que l'ID du moniteur, car `GET /creneaux` ne donne pas son nom.
- **Prochaine étape** : espace moniteur.

## Étape 4 — Espace moniteur
- **Fait** : planning du jour ou complet, démarrer, terminer, évaluer de 0 à 4 avec commentaire. Après une erreur, le statut est relu sur le serveur.
- **Testé** : tests automatiques, dont niveau 5 refusé et 0 = « Non abordé ».
- **Route manquante** : aucun référentiel de compétences dans le contrat ; la liste est écrite dans l'application.
- **Prochaine étape** : livret.

## Étape 5 — Livret
- **Fait** : livret de l'élève, aussi ouvert depuis la leçon par son moniteur.
- **Testé** : tests automatiques (livret rempli, vide, accès refusé).
- **Prochaine étape** : vraie API.

## Étape 6 — Vraie API
- **Fait** : client HTTP commun, jeton Bearer, stockage sécurisé, un seul renouvellement sur 401 (partagé entre requêtes simultanées), erreurs du contrat, réglages du mode et de l'adresse.
- **Testé avec le vrai backend p1 (port 8081)**, par `flutter test test_api` : 501 réservé (120 → 60), même `operationId` rejoué sans second débit, 409 sur 502 avec solde inchangé, leçon 700 complète, livret de l'élève 104, erreurs 400, 401, 403, 404, 409, 422, renouvellement et déconnexion.
- **Testé seulement avec un serveur simulé** : erreur 500 et coupures réseau.

### Essais à l'écran, émulateur pixel_flutter et vrai backend p1 (port 8081)
| Parcours | Résultat | APK |
|---|---|---|
| Mauvais mot de passe | « Identifiants incorrects. » | debug |
| eleve1 réserve 501 | 120 → 60 min, leçon dans la liste | debug |
| eleve2 confirme 502 après la réservation de 501 | 409, solde 120, créneau 504 proposé | debug |
| Mode avion pendant la confirmation, puis « Réessayer » | message clair, puis leçon confirmée, 60 min | debug |
| Fermer et rouvrir l'application | session reprise | debug |
| Déconnexion puis bouton retour | l'application se ferme, connexion demandée | debug |
| Session d'un backend arrêté | « Votre session a expiré » | debug |
| Administrateur (vrai 202) et secrétaire | pages d'attente de P4 | debug |
| moniteur2 : leçon 700, note Freinage 4 | enregistrée | release |
| eleve3 : livret | note visible | release |
| Réglages, mode fausses données, deux leçons | corrects | release |

Pour le 409, la réservation de 501 par eleve1 a été envoyée au serveur en ligne de commande pendant qu'eleve2 était sur l'écran de confirmation : sinon le serveur retire déjà 502 de la liste.

- **Défauts trouvés et corrigés** : le clavier cachait le message « Enregistré » ; le bandeau fausses données n'était pas annoncé aux lecteurs d'écran.

## Étape 7 — Écrans de P4
- **Problème** : au 30 décembre, ni `mobile/lib/gestion/` ni branche de P4 sur GitHub. Pages d'attente en place.
- **Fait** : `EntreesP4` (dans `lib/commun/presentation/entrees_p4.dart`) reçoit trois écrans : TOTP, secrétaire, administrateur.
- **Testé** : test automatique avec un faux écran TOTP. **Non testé** : vrai code TOTP envoyé à `/auth/totp`.
- **À prévoir** : les écrans de P4 auront besoin du client HTTP commun (`ClientApi`) pour leurs appels ; à raccorder ensemble.

## Étape 8 — Tests, captures, APK
- **Fait** : 35 tests automatiques, 4 tests avec le vrai backend (`test_api`), captures dans `captures/`.
- **APK** : `mobile/build/app/outputs/flutter-apk/app-release.apk` (48,8 Mo), non suivi par Git, signé avec la clé de debug. Adresse par défaut `http://10.0.2.2:8080`, modifiable dans Réglages.
- **Raccourci « EduDrive » du Bureau** : créé et testé (backend sur 8081, application, connexion d’eleve1 à 120 min). Au premier essai, le script disait « Prêt » sans backend ; corrigé, il attend maintenant sa réponse. L’émulateur était déjà ouvert : son démarrage par le script n’a pas été testé.
- **Non testé** : vrai téléphone, réseau Wi-Fi, thème sombre, texte agrandi, erreur 500 du vrai serveur.
- **Effet hors projet** : la construction a installé seule CMake 3.22.1 dans le SDK Android (demandé par le stockage sécurisé).

## Étape 9 — Oral
- **Fait** : `ORAL.md`.

## Notes pour P1
- Pas de route pour lire le référentiel de compétences.
- `GET /creneaux` ne donne pas le nom du moniteur, seulement son ID.
- L'heure réelle renvoyée au démarrage (21:17) avait une heure de moins que le PC (22:17). À vérifier : zone `Africa/Casablanca`.

## Hors de cette livraison
Inscription, activation, mot de passe oublié, annulation, report, notifications, langues : routes présentes dans le contrat pour la plupart, écrans non faits.

## Essais manuels par P2 sur l'émulateur
Faits à la main par P2, en plus des essais ci-dessus. Tout fonctionne :
- réservation : 120 → 60 min ;
- évaluation par le moniteur ;
- livret de l'élève 3 ;
- conflit 409, en mode fausses données.

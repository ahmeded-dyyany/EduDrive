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

## Étape 10 — Raccord avec P4 (2 janvier 2027)
Branche `p2/integration-gestion`, créée depuis `main` avec le backend de P1 (a36e21a).
- **Client commun** : `Services.client` est le même `ClientApi` connecté pour les quatre profils (`null` en fausses données). Ajouts : `modifier` (PUT), `envoyerFichier` (multipart, champ `fichier`), `lireOctets` (PDF, CSV, images). `supprimer` (DELETE, utile pour `/admin/horaires-connexion/{role}`) a été ajouté ensuite. Jeton, renouvellement unique et erreurs passent par le même code que GET et POST. Délai de 30 s pour les fichiers, 8 s sinon.
- **Entrées de P4** : `entreesP4` dans `main.dart`, encore vide, donc pages d'attente. `totp` reçoit `(defi, valider, annuler)`, `secretaire` et `administrateur` reçoivent `(client, deconnecter)`. Un code valide ouvre directement le tableau de bord.
- **Contrat changé** : le backend PostgreSQL refuse (422) les compétences hors référentiel, et quatre des six compétences écrites dans l'application n'y étaient pas. L'écran d'évaluation lit maintenant `GET /competences`.
- **Dépendances** : `http_parser` (type du fichier envoyé) et `crypto` (tests seulement, calcul du code TOTP). Elles étaient déjà installées indirectement.
- **Testé** : `flutter analyze` sans remarque, 45 tests automatiques.
- **Testé avec le vrai backend, profil `postgres`** (PostgreSQL 18 local sur une base temporaire, sans Docker ; le guide P3 prévoit la version 16) : 6 tests `test_api`, dont réservation et conflit 409, leçon 700 avec toutes les compétences, vrai code TOTP, PUT, pièce PDF envoyée puis relue, renouvellement pendant un envoi de fichier, rapport PDF et export CSV.
- **Testé avec le profil `p1`** (H2, celui de la démo) : les 4 tests élève et moniteur.
- **Non testé** : parcours à l'écran sur l'émulateur avec le nouveau backend, APK, profil `livraison`, Docker, vrais écrans de P4.
- **À faire avec P4** : `EspaceGestion` redemande un code TOTP à l'administrateur, à retirer. Ses fichiers importent `flutter/material.dart`, l'application utilise `material_ui`.

## Étape 11 — Écrans manquants (2 janvier 2027)
Branche `p2/ecrans-manquants`, créée depuis `p2/integration-gestion`. Aucun fichier de `backend/` ni de P4 modifié.

| Écran | Routes | Ce que voit l'utilisateur |
|---|---|---|
| Inscription | `POST /auth/inscription` | nom, contact, mot de passe deux fois |
| Activation | `/auth/activation`, `/auth/activation/renvoi` | code à six chiffres, renvoi du code |
| Mot de passe oublié | `/auth/mot-de-passe/oublie`, `/reinitialisation` | code, puis nouveau mot de passe |
| Annulation | `GET` puis `POST /lecons/{id}/annulation` | avertissement à moins de 24 h, confirmation, solde du serveur |
| Report | `POST /lecons/{id}/report` | motif et créneau, accepté ou en attente |
| Suivi | `GET /modifications`, `/modifications/{id}/reponse` | acceptée, en attente, refusée, autre créneau proposé (accepter ou refuser) |

- **Choix** : l'avertissement des 24 h vient du serveur (minutes rendues = 0), pas de l'horloge du téléphone. Après une coupure, l'application demande de vérifier avant de recommencer, car ces routes n'ont pas d'`operationId`.
- **Nouveau compte** : sans forfait, l'accueil le dit au lieu d'afficher une panne.
- **Fausses données** : le code reçu est toujours `123456`. Avec eleve3, la leçon 701 est à moins de 24 h et une demande refusée est déjà visible.

### Testé
- `flutter analyze` sans remarque, 65 tests automatiques.
- `test_api/contrat_test.dart` avec le vrai backend, profils `p1` et `postgres` : 5 tests, dont annulation, report et refus de l'inscription.
- À l'écran, émulateur pixel_flutter et vrai backend `p1` (port 8081). Le délai de réservation était mis à 0 jour au lancement (`EDUDRIVE_DELAIJOURS=0`) pour pouvoir réserver une leçon à moins de 24 h.

| Parcours | Résultat | APK |
|---|---|---|
| Inscription, mauvais code, renvoi, activation | compte activé, code lu dans la console du serveur | debug |
| Mot de passe oublié | ancien mot de passe refusé, nouveau accepté | debug |
| eleve1 réserve, reporte vers 30 min, annule | 120 → 60 → 90 → 120 min | debug |
| Report à moins de 24 h | en attente, puis créneau proposé, puis refusé | debug |
| Annulation à moins de 24 h | avertissement, aucune minute rendue, solde 90 | debug |
| moniteur2 : leçon 700, Freinage 4 | enregistré | debug |
| eleve3 : livret, aucune demande | corrects | release |
| eleve2 : réservation, mode avion pendant le report, nouvel essai | message clair, puis report accepté, 90 min | release |

Les décisions du secrétariat ont été envoyées en ligne de commande, car son écran vient de P4.

- **Corrigé pendant les essais** : libellé « Créneau demandé » trompeur après une proposition ; ancien message d'erreur qui restait après le choix d'un créneau.
- **APK** : `EduDrive-rendu/EduDrive-P2-test.apk` sur le Bureau (release, signé avec la clé de debug). Adresse par défaut `http://10.0.2.2:8080`, à changer dans Réglages si le serveur est sur 8081.
- **Non testé** : vrai e-mail ou SMS, vrai téléphone, acceptation d'un créneau proposé à l'écran avec le vrai serveur (test automatique seulement), profil `livraison`, thème sombre.

## Notes pour P1
- Réglé par P1 : `GET /competences` donne le référentiel, l'application l'utilise.
- Réglé par P1 : `GET /creneaux` donne le nom du moniteur. L'application l'affiche à la place de l'ID.
- Heure réelle d'une heure de moins que le PC : expliqué. Le PC et l'émulateur sont à l'heure de Paris, et Java 21.0.13 place `Africa/Casablanca` une heure avant. Le calcul des 24 h suit l'heure de l'école. P1 doit confirmer que c'est voulu.

## Hors de cette livraison
Notifications, liste d'attente, connexion Google, langues : écrans non faits.

## Essais manuels par P2 sur l'émulateur
Faits à la main par P2, en plus des essais ci-dessus. Tout fonctionne :
- réservation : 120 → 60 min ;
- évaluation par le moniteur ;
- livret de l'élève 3 ;
- conflit 409, en mode fausses données.

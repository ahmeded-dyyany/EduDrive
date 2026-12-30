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

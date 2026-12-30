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

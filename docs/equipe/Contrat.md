# Contrat de départ à valider ensemble

**État actuel.** Le projet contient une lecture générale `GET /lecons` triée par début, deux exemples H2 et un écran Flutter. Le modèle Dart n’exploite pas encore `id`. Le test du widget utilise une réponse simulée. L’intégration sur émulateur reste à vérifier. Toutes les autres opérations de ce document sont proposées pour le développement.

## Test commun initial

Depuis le dossier `backend`, lancer `.\mvnw.cmd test` puis `.\mvnw.cmd spring-boot:run`. Depuis `mobile`, exécuter `flutter pub get`, `flutter analyze`, `flutter test` puis `flutter run` avec un émulateur Android. Le README du prototype donne le chemin local du SDK. Sur cet émulateur, l’hôte par défaut est `http://10.0.2.2:8080`.

La lecture sur le PC utilise `http://localhost:8080/lecons`. Les champs actuels sont les suivants.

```json
[
  {"id":2,"type":"Circuit","debut":"2026-12-21T09:30:00","dureeMinutes":30},
  {"id":1,"type":"Conduite en ville","debut":"2026-12-21T14:00:00","dureeMinutes":60}
]
```

Les identifiants sont illustratifs. Ne pas coder en dur les identifiants ni les dates. Ces enregistrements testent la lecture. Pour les réservations, générer un créneau futur à J+3 avec une horloge de test commune.

## Interfaces proposées pour la première démonstration

Les quatre membres travaillent sur **une API Spring Boot et un client Flutter**. Depuis le mobile, les accès aux données passent par l’API. Les appels entre modules Spring utilisent des services Java dans la même application. Éviter de créer un serveur par personne.

| Responsable | Opération HTTP proposée | Contrainte pour les autres modules |
|---|---|---|
| P1 | `POST /auth/connexion`, `GET /moi`, `GET /moi/forfait` | Fournir l’utilisateur, ses rôles et le solde en minutes. Valider le second facteur administrateur avant la session complète. |
| P4 | `GET /vehicules/disponibles` | Restreindre la liste aux profils autorisés. P2 utilise aussi le service interne de flotte à la confirmation. |
| P2 | `GET /creneaux`, `POST /lecons`, `GET /lecons` | Le serveur déduit l’élève de la session pour une réservation personnelle. Filtrer les lectures par rôle en conservant les champs historiques. |
| P2 | `POST /lecons/{id}/annulation`, `POST /lecons/{id}/demarrage`, `POST /lecons/{id}/fin` | Un seul service contrôle les transitions et les effets sur le forfait. |
| P3 | `GET /competences`, `POST /lecons/{id}/evaluations`, `GET /eleves/{id}/livret` | Limiter la saisie au moniteur autorisé de la séance terminée. Les notes privées sont exclues du livret. |

### Conventions à retenir dans le contrat approuvé

- Identifiants numériques, champs JSON en camelCase et minutes entières. Dates de planning en heure locale de l’école, zone proposée `Africa/Casablanca`, conformément au format local utilisé par le prototype. Horloges synchronisées pour les tests.
- DTO séparés des entités JPA. P2 centralise les statuts `DEMANDEE`, `PLANIFIEE`, `CONFIRMEE`, `EN_COURS`, `TERMINEE`, `ANNULEE`, `ABSENT`. Valider la table des transitions complète avec l’équipe.
- Pour la première réservation, proposer une confirmation immédiate si les contrôles passent. P1 fournit à P2 la vérification du forfait et le débit dans la même transaction. P4 fournit la vérification du véhicule. P3 lit l’affectation et l’état de la leçon via P2.
- Utiliser un identifiant de requête stable lors des nouvelles tentatives et une seule écriture de débit par opération. Publier les notifications seulement après validation de la transaction. P4 ne modifie pas les tables d’évaluation ou de réservation pour rejouer les actions hors ligne.
- Réponse d’erreur commune proposée avec `code`, `message` et `champ`. Distinguer 400 (saisie), 401 (session absente), 403 (droit absent), 409 (ressource ou état en conflit), 422 (règle métier).
- P2 met à jour cette fiche après accord. Chaque membre documente ses endpoints dans OpenAPI. Après intégration, confronter la fiche aux réponses réellement reçues et conserver un exemple de chaque erreur.

### Exemple proposé pour POST /lecons

Le jeu fictif contient deux élèves distincts, chacun doté de 120 minutes, deux moniteurs habilités et un seul véhicule partagé. `creneauId` désigne une plage compatible générée à J+3 et renvoyée par `GET /creneaux`.

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"demo-a-01"}
```

Une confirmation réussie renvoie HTTP 201. Le début et le type sont dérivés du créneau côté serveur.

```json
{"id":701,"statut":"CONFIRMEE","dureeMinutes":60,"soldeMinutes":60}
```

Exemple de réponse pour le second élève avec un autre moniteur sur la même voiture et la même plage, HTTP 409.

```json
{"code":"VEHICULE_OCCUPE","message":"Le véhicule est déjà réservé sur cette plage.","champ":"vehiculeId"}
```

## Tests d’intégration en binôme

| Binôme | Essai | Résultat attendu |
|---|---|---|
| P1 et P2 | Deux réservations simultanées de la même voiture sur PostgreSQL | Un seul succès, un conflit, une seule leçon active et un débit de 60 minutes. Le solde du perdant reste à 120. |
| P1 et P2 | Même essai pour le moniteur puis l’élève, y compris des intervalles partiellement superposés | Aucun doublon. Les séances consécutives sans chevauchement restent possibles. |
| P1 et P2 | Rejouer le même identifiant d’opération puis annuler sur deux scénarios distincts à 24 h et à 23 h 59 | Aucun débit en double. Annulation gratuite à 24 h, décompte à 23 h 59 sauf exception météo ou panne imputable à l’école. |
| P2 et P4 | Le véhicule passe en maintenance entre affichage et confirmation | Refus, aucun débit et aucune notification de succès. |
| P2 et P3 | Terminer, évaluer à 4 puis tenter une note de 5 | Le livret affiche 4. Le niveau 5 est rejeté. |
| P1 et P3 | Un autre élève essaie d’ouvrir le livret | Aucun accès aux données d’autrui. |
| P3 et P4 | Rejouer une évaluation saisie hors ligne après une coupure | Une seule évaluation enregistrée. Un conflit non résolu reste visible. |

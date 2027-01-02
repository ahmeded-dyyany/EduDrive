# EduDrive Manager | Justification des design patterns de P1

**Périmètre** — API Spring Boot, version de référence `main` (`a36e21a`). Les pages 8 à 10 du [dossier UML](EduDrive-UML.pdf) montrent les collaborations entre classes. Les pages 5 à 7 suivent une leçon de la réservation à l’évaluation.

## 1. Service Layer · page 8

**Problème.** Une réservation doit appliquer les mêmes règles à chaque client. Si le débit échoue après l’insertion de la leçon, les deux écritures doivent être annulées ensemble.

**Choix.** Le contrôleur extrait l’identité du JWT et valide la demande. Le service porte la règle métier et la transaction. Pour l’agenda, `PlanningService.lister` impose le périmètre de l’élève ou du moniteur avant de lire les leçons. Pour la réservation, `ReservationService.reserver` contrôle le créneau, le délai, les conflits et le forfait, puis enregistre le débit et l’audit dans la même transaction.

**Conséquence.** Une modification du délai se traite dans le service. Les garanties contre les écritures concurrentes dépendent aussi des verrous et des contraintes PostgreSQL.

[Contrôleur de réservation](../../backend/src/main/java/ma/ensmr/edudrive/planning/ReservationController.java) · [Service de réservation](../../backend/src/main/java/ma/ensmr/edudrive/planning/ReservationService.java) · [Service du planning](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningService.java)

## 2. Repository · page 8

**Problème.** L’agenda doit filtrer les leçons par élève, moniteur, véhicule et période, puis fournir les données du créneau actuel et du créneau d’origine.

**Choix.** `PlanningPostgres.agenda` délègue à `Reservations`, une interface Spring Data JPA. La requête JPQL `chercher` charge les associations utiles avec `join fetch`. La méthode `agenda` transforme ensuite chaque entité avec `Reservation.vue()`.

**Conséquence.** Les filtres de persistance restent regroupés. La lecture de l’agenda utilise JPA tandis que les écritures de réservation utilisent JDBC. Une évolution de la requête doit préserver les deux références au créneau.

[Repository Reservations](../../backend/src/main/java/ma/ensmr/edudrive/persistence/Reservations.java) · [Entité Reservation](../../backend/src/main/java/ma/ensmr/edudrive/persistence/Reservation.java) · [Implémentation PostgreSQL](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningPostgres.java)

## 3. DTO et projection · page 8

**Problème.** L’écran du planning doit afficher les noms et les durées sans dépendre de la structure des entités JPA.

**Choix.** `Reservation.vue()` produit un objet métier `Planning.Lecon`. La méthode `PlanningService.vue()` construit ensuite le DTO `VueLecon` avec les noms, la durée réelle, la révision et l’identifiant du créneau courant.

**Conséquence.** Le contrat JSON reste explicite. Le champ `creneauId` identifie le créneau actuel, tandis que `id` identifie la leçon. Un report peut modifier le premier en conservant le second. Le service doit mettre à jour la projection quand le contrat évolue.

[Contrôleur du planning](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningController.java) · [Modèle Planning](../../backend/src/main/java/ma/ensmr/edudrive/planning/Planning.java) · [Projection VueLecon](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningService.java)

## 4. Stratégie · page 9

**Problème.** L’inscription doit envoyer un code d’activation et la récupération doit transmettre un lien. Le mode d’envoi dépend de l’environnement.

**Choix.** `InscriptionService` reçoit une implémentation de `CanalVerification` par injection de constructeur. Spring sélectionne `CanalConsole` pour les essais locaux avec SMTP désactivé, hors profil `livraison`. Avec SMTP activé, Spring utilise `CanalMail`.

**Conséquence.** Le service conserve le même contrat pour les deux stratégies. La sélection intervient au démarrage. Le profil `livraison` active SMTP et exclut la console.

[Service d’inscription](../../backend/src/main/java/ma/ensmr/edudrive/auth/InscriptionService.java) · [Contrat et console](../../backend/src/main/java/ma/ensmr/edudrive/auth/CanalVerification.java) · [Configuration de livraison](../../backend/src/main/resources/application-livraison.properties)

## 5. Adaptateur · page 9

**Problème.** Le service d’inscription manipule un contact, un motif et un code. Les transports de messagerie ont chacun leur format.

**Choix.** `CanalMail` construit un message pour `JavaMailSender`. Pour une activation par téléphone, il délègue à `CanalSms`, qui traduit la demande en requête HTTP pour Twilio. La récupération du mot de passe utilise le courriel.

**Conséquence.** Le format du fournisseur reste localisé dans l’adaptateur. Le SMS exige le profil `postgres` et une configuration Twilio. En l’absence du composant SMS, l’activation par téléphone renvoie `503 SMS_NON_CONFIGURE`.

[Adaptateur de messagerie](../../backend/src/main/java/ma/ensmr/edudrive/auth/CanalMail.java) · [Adaptateur SMS](../../backend/src/main/java/ma/ensmr/edudrive/auth/CanalSms.java)

## 6. Observateur · page 10

**Problème.** Un écran qui écoute les changements du planning doit être averti après la validation de la réservation. Une transaction annulée ne doit pas produire une fausse confirmation.

**Choix.** `PlanningPostgres.tracer` publie un événement `FluxPlanning.Changement` pour les actions suivies. `FluxPlanning.diffuser` le reçoit via `@TransactionalEventListener` après validation. Le listener vérifie les sessions actives et envoie un signal SSE aux abonnés concernés.

**Conséquence.** Le producteur ignore les connexions des clients. Le flux signale qu’une nouvelle lecture est nécessaire. Les abonnements sont conservés en mémoire. À l’ouverture de `GET /moi/flux`, le serveur envoie un signal d’actualisation pour resynchroniser le client.

[Publication de l’événement](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningPostgres.java) · [Réception et diffusion SSE](../../backend/src/main/java/ma/ensmr/edudrive/planning/FluxPlanning.java)

## Responsabilités et dépendances

Le contrôleur traite HTTP, le service applique les règles et la persistance gère les données. Cette répartition illustre la responsabilité unique. Le service dépend de l’interface `Planning`, ce qui illustre l’inversion des dépendances. Spring injecte `PlanningPostgres` avec le profil `postgres` ou `PlanningH2` avec `p1` sans `postgres`. Les deux classes héritent de `PlanningJdbc`.

Le diagramme d’états décrit les transitions métier. L’implémentation utilise l’énumération `Planning.Statut`, les contrôles du service et la migration V15. Le modèle repose sur une énumération commune aux états.

[PlanningJdbc](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningJdbc.java) · [PlanningH2](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningH2.java) · [Transitions SQL](../../backend/src/main/resources/db/migration/V15__livraison.sql)

## Vérification pour la soutenance

Les assertions suivantes figurent dans [PostgresTest](../../backend/src/test/java/ma/ensmr/edudrive/PostgresTest.java). Elles permettent de relier les séquences aux résultats attendus.

| Test | Scénario | Résultat attendu |
| --- | --- | --- |
| `deuxForfaitsMemeVehicule` | Deux élèves réservent simultanément le même véhicule sur des créneaux qui se chevauchent. | Un succès HTTP 201, un refus HTTP 409 `VEHICULE_OCCUPE`, un seul débit de 60 minutes. Les soldes finaux sont 60 et 120 minutes. |
| `repetitionSimultaneeEtRejeu` | Deux requêtes concurrentes utilisent le même `operationId`, puis la demande est rejouée. | HTTP 201 et 200, puis 200 au rejeu. La réponse est identique dans ce scénario et le débit reste unique. |
| `echecDebitAnnuleLaReservation` | Le débit échoue pendant la réservation. | La transaction est annulée et la leçon n’est pas conservée. |
| `cycleEtEvaluation` | Le moniteur démarre la leçon 700, la termine puis attribue le niveau 4 à la compétence Freinage. | Le livret contient l’évaluation. PostgreSQL refuse le retour à `CONFIRMEE`. |

Pour reproduire ces contrôles, démarrer Docker Desktop et ouvrir PowerShell dans le dossier `backend`.

```powershell
.\mvnw.cmd "-Dtest=PostgresTest#deuxForfaitsMemeVehicule+repetitionSimultaneeEtRejeu+echecDebitAnnuleLaReservation+cycleEtEvaluation" test
```

Vérifier que les quatre tests ont été exécutés et que le compteur `Skipped` vaut zéro. Les contraintes de [planning](../../backend/src/main/resources/db/migration/V1__planning.sql) et d’[intégrité comptable](../../backend/src/main/resources/db/migration/V4__integrite.sql) complètent les contrôles du service.

## Exemple d’explication orale

« Je suis responsable de la logique du backend. Quand un élève réserve, le contrôleur lit son identité dans le JWT. Mon service vérifie les ressources et le forfait dans une transaction. PostgreSQL protège les écritures concurrentes. Si deux élèves demandent le même véhicule au même moment, un seul obtient la réservation et un seul forfait est débité. Si le client renvoie la même demande après une coupure réseau, l’identifiant d’opération permet de retrouver la leçon sans débiter une deuxième fois. »

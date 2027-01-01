# EduDrive · Planning, séances et examens

## Rejouer une réservation

Dans PowerShell, depuis `EduDrive/backend`, lancer `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=p1"`. Sur le PC ouvrir [Swagger](http://127.0.0.1:8080/swagger-ui/index.html). Les comptes et la connexion figurent dans le [contrat P1](Contrat-P1.md). Pour chaque rôle, employer son propre jeton Bearer. Les données de ce profil sont temporaires.

1. Avec eleve1, consulter `GET /creneaux?moniteurId=201&dureeMinutes=60`. Réserver par `POST /lecons` avec le JSON ci-dessous. Conserver l’identifiant retourné.
2. Rejouer la demande identique. Le statut passe de 201 à 200 et le solde reste à 60 minutes. Une nouvelle intention exige un autre operationId.
3. Avec eleve2, essayer le créneau 502 avec moniteur 202 et véhicule 301. Le conflit 409 doit conserver ses 120 minutes. Appeler `POST /creneaux/501/attente` sans corps.
4. Avec eleve1, consulter `GET /lecons/{id}/annulation` pour simuler le remboursement puis appeler la même URL en POST pour confirmer. Le calcul est refait à la confirmation. À 24 h pile, la durée est entièrement restituée.
5. Avec eleve2, consulter `GET /moi/notifications` puis réserver le 501. Une alerte de libération ne garantit pas une place. Le serveur refait tous les contrôles dans la transaction.

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"demo-a-01"}
```

## Expliquer la transaction à l’oral

```mermaid
sequenceDiagram
    actor E as Élève
    participant C as ReservationController
    participant S as ReservationService
    participant P as PlanningH2
    E->>C: POST /lecons avec operationId
    C->>S: reserver(identité du JWT, demande)
    S->>P: Verrouiller et relire le créneau et l’opération
    alt Même demande déjà confirmée
        S-->>C: Confirmation existante et solde courant
        C-->>E: 200 sans nouveau débit
    else Ressource déjà occupée
        S-->>C: Conflit et annulation de la transaction
        C-->>E: 409 sans débit
    else Créneau libre et forfait suffisant
        S->>P: Confirmer, débiter, retirer de la liste et journaliser
        S-->>C: Transaction validée
        C-->>E: 201 et solde restant
    end
```

Le contrôleur transforme la requête en objet Java. Le service vérifie les règles dans une seule transaction. L’interface `Planning` sépare ces règles de l’accès aux données effectué ici par `PlanningH2`. Si le débit échoue, la création de la leçon est annulée aussi. Le verrou protège les demandes concurrentes, tandis que la clé `operationId` permet de réessayer après une coupure réseau.

## Règles du profil local

- Les dates et heures métier sont celles de Casablanca. Les bornes de dates sont inclusives. Deux leçons contiguës sont permises. Sur H2, un lieu nommé « Circuit » suivi d’un espace et d’un identifiant est traité comme une piste exclusive. Sur PostgreSQL, la capacité configurée dans `lieu` détermine le nombre de leçons simultanées. Une capacité vide laisse le lieu partagé. L’agence est un point de rendez-vous partagé.
- `GET /lecons` accepte date, debut, fin, moniteurId, vehiculeId, eleveId, statut et lieu. Les filtres se cumulent dans les limites du rôle connecté. La réponse inclut revision.
- `GET /creneaux/suggestions` classe jusqu’à dix offres couvertes par le forfait. Les critères valent chacun un point pour cette démo. Le moniteur et le lieu préférés sont passés en paramètres moniteurId et lieu. Les autres critères sont le jour et l’heure habituels et un intervalle de sept jours maximum avec une autre leçon. La proximité utilise le nom du lieu.
- L’attente donne une position d’arrivée. En cas de libération, l’ordre de traitement privilégie la prochaine date d’examen officiel puis l’ordre d’inscription. Le délai de deux jours reste en vigueur tant que X08 est ouvert.
- Les rappels locaux consultent le planning confirmé chaque minute. Un rappel est mémorisé par leçon, horaire et seuil (8 h ou 1 h). En cas de redémarrage tardif du traitement, seul le seuil courant est retenu. Les alertes de solde et d’échéance utilisent les seuils de démo de 60 minutes et 7 jours. Une notification générale peut avoir leconId nul.

## Ressources et indisponibilités

| Appel | Utilisateur et contrat |
|---|---|
| POST /creneaux | Secrétaire. debut ISO local, dureeMinutes (30, 60 ou 90), moniteurId, vehiculeId, lieu et type. Les offres alternatives sont permises. Seule la confirmation occupe les ressources. |
| GET /vehicules/disponibles | Secrétaire. Filtres categorie et boite. Pour vérifier une période, donner ensemble debut et dureeMinutes. |
| POST /plages | Moniteur. debut, fin, disponible (booléen), motif. Retourne la plage et les identifiants des leçons touchées. |
| GET /plages | Moniteur pour ses plages ou responsable paramétré pour toutes. |
| POST /plages/{id}/decision | Corps `{"accepter":true}`. Pour tester S11, définir `$env:EDUDRIVE_VALIDEURPLAGES="SECRETAIRE"` avant le démarrage ou passer `--edudrive.valideur-plages=ADMINISTRATEUR` à Spring. Par défaut aucun arbitre. |
| GET /lecons/{id}/remplacements | Secrétaire. Recherche les alternatives déjà publiées, de même durée, horaire, type, lieu, catégorie et boîte. |
| POST /lecons/{id}/reaffectation | Secrétaire. initialId, creneauId et motif. L’identifiant initial protège contre un déplacement concurrent. Retourne le nouveau créneau. Aucun nouveau débit. |
| POST /vehicules/{id}/etat | Administrateur pour DISPONIBLE, MAINTENANCE, HORS_SERVICE. Un moniteur affecté peut déclarer HORS_SERVICE. Fournir etat et motif. Renvoie les leçons futures concernées. |
| GET /journal | Administrateur. page à partir de 0 et taille de 1 à 100. Journal des actions métier instrumentées. |

Une plage de disponibilité validée délimite les horaires du jour concerné. Un congé validé prime sur ces horaires. Les leçons existantes restent à réaffecter.

### Remplacer un moniteur après réservation

1. Activer la validation des plages pour le secrétariat au démarrage. Réserver le créneau 501 et conserver l’identifiant de la leçon.
2. Comme secrétaire, appeler `POST /creneaux?remplacementDe={idLecon}` avec le début exact de 501, 60 minutes, le moniteur 202, le véhicule 301, le type Circuit et le lieu Circuit A. Sans ce paramètre, le véhicule réservé provoque un conflit 409. Conserver le nouvel identifiant de créneau.
3. Faire déclarer une absence au moniteur 201 puis la valider. Consulter `GET /lecons/{idLecon}/remplacements`.
4. Appeler `POST /lecons/{idLecon}/reaffectation` avec `initialId` égal à 501, le nouveau `creneauId` et le motif. Vérifier que la même leçon indique le moniteur 202 et que le forfait conserve 60 minutes.

## Séance 700

Les routes de ce tableau utilisent le préfixe `/lecons/700`. Le moniteur est moniteur2, l’élève eleve3. Démarrer par POST /demarrage et terminer par POST /fin.

| Appel | Comportement |
|---|---|
| POST /qr puis POST /presence | L’élève génère le code pendant la séance. Le moniteur transmet le champ code. Durée 2 minutes, confirmation unique. Le client encode la valeur dans le QR. |
| POST /consentement | L’élève transmet actif. L’activation exige une séance en cours. La révocation empêche les envois et la lecture. |
| POST /positions puis GET /trajet | Le moniteur transmet latitude et longitude pendant la séance. Les participants autorisés lisent les points ordonnés et distanceMetres. |
| POST /releves | Le moniteur envoie depart, kilometrage et carburant (0 à 100) au départ puis à l’arrivée avant la fin. |
| POST /avis | Après la fin, l’élève note seance et moniteur de 1 à 5 et peut joindre commentaire. |
| POST et GET /note-privee | Le moniteur saisit texte après la fin. Lecture réservée à ce moniteur et à l’administrateur. |
| POST /examen-blanc | Moniteur. fautes (nombre de fautes éliminatoires), observations et reussi. Une faute éliminatoire interdit un succès. |
| POST /synchronisation | Moniteur. Envoyer les actions dans l’ordre, une requête par action. Conserver operationId, revision et contenu à l’identique pour une reprise. |

Exemple hors ligne, en utilisant l’heure réelle de saisie et la révision reçue sur GET /lecons.

```json
{"operationId":"mobile-1","revision":0,"action":"DEMARRAGE","dateLocale":"2027-01-01T10:00:00"}
```

Utiliser ensuite FIN avec une nouvelle clé et la révision retournée, puis EVALUATION avec evaluation contenant competence, niveau et commentaire. En cas de 409 REVISION_OBSOLETE, recharger la séance et examiner le conflit. Une répétition strictement identique renvoie la révision enregistrée pour cette action.

Le titulaire consulte GET /moi/historique, /moi/conduite et /moi/preparation. Le moniteur consulte GET /moniteur/eleves. GET /eleves/{id}/progression conserve les évaluations et traite 0 comme non abordé. Deux derniers niveaux abordés de 1 ou 2 signalent une difficulté récurrente. GET /eleves/{id}/livret.pdf accepte leconId pour limiter le document à une séance terminée. L’administrateur exporte GET /statistiques/export.csv avec debut et fin.

## QCM et examen officiel

L’administrateur ajoute une question par POST /admin/qcm/questions. La banque H2 du profil p1 démarre vide. PostgreSQL conserve les questions, les tentatives et les résultats.

```json
{"theme":"signalisation","difficulte":1,"enonce":"Quelle est la forme du panneau STOP ?","choix":["Triangle","Octogone"],"solution":1,"explication":"Le panneau STOP est octogonal."}
```

Les indices commencent à zéro. POST /admin/qcm/parametres reçoit seuil et secondesParQuestion (80 et 60 initialement). POST /qcm reçoit mode (EXAMEN, ERREURS ou THEMES_FAIBLES), nombre, et éventuellement theme et difficulte. La sélection contient au plus le nombre demandé. GET /qcm/courant reprend une tentative. POST /qcm/{id}/correction reçoit par exemple `{"reponses":{"1":1}}`. Une réponse omise est fausse. GET /qcm/historique et /qcm/themes sont personnels.

POST /admin/preparation règle competences, heures, regularite, examens (poids initiaux 40, 25, 10, 25), seuil (80) et objectifMinutes (1200). Le calcul combine moyenne des niveaux abordés sur 4, minutes réelles plafonnées à l’objectif, série de semaines sur 4 et moyenne des examens blancs. Les exercices de révision sont exclus. Ces paramètres de démonstration sont à valider. Le secrétariat consulte GET /candidats et GET /examens, crée une session par POST /examens avec debut, lieu et capacite, puis appelle POST /examens/{id}/candidats/{eleve}. Après le début, POST /examens/{id}/candidats/{eleve}/resultat reçoit admis (booléen).

## Exploitation et communications

Le secrétariat utilise POST /annonces avec destinataires (liste d’identifiants élèves ou moniteurs) et message. Les participants d’une leçon et le secrétariat peuvent consulter le fil GET /lecons/{id}/messages ou envoyer un message avec POST sur le même chemin et le champ texte. Le fil est associé à la leçon et à ses participants actuels.

POST /lecons/{id}/signalements reçoit nature, gravite (FAIBLE, MOYENNE ou GRAVE) et description. Un signalement du moniteur est rattaché au véhicule de la séance. Le secrétariat voit toutes les demandes et l’administrateur voit les incidents véhicules. Les auteurs consultent leurs propres demandes via GET /signalements. Pour avancer, le responsable utilise POST /signalements/{id}/avancer?statutInitial=DECLARE puis la même route avec PRIS_EN_CHARGE. Le statut final est RESOLU. La déclaration d’incident et la mise hors service sont deux décisions distinctes.

L’administrateur règle une échéance par POST /vehicules/{id}/echeances avec nature (VIDANGE, PNEUS, FREINS, CONTROLE_TECHNIQUE ou ASSURANCE) et dateLimite ou kmLimite. La première limite atteinte déclenche la maintenance. Un relevé du véhicule, une modification de limite et le traitement périodique déclenchent le contrôle. La remise en service via POST /vehicules/{id}/etat exige des échéances à jour. Le journal emploie l’auteur 0 pour la maintenance automatique.

POST /admin/comptes/{id}/suspension et POST /admin/comptes/{id}/reactivation exigent le champ motif. Une suspension ferme les sessions. La réactivation impose une nouvelle connexion. Une inscription en attente d’activation ne peut pas être validée par cette route.

## Vérifications locales

Depuis `backend`, exécuter `.\mvnw.cmd clean verify` avec Java 21 et Docker Desktop démarré. La version intégrée a réussi 62 tests, dont 25 sur PostgreSQL 16, sans échec ni test ignoré. Les tests de retour arrière provoquent volontairement les erreurs SQL `TEST_DEBIT` et `panne_test` pour vérifier qu’aucune réservation incomplète ne subsiste. Vérifier le nombre de tests ignorés car Testcontainers désactive la suite PostgreSQL si Docker est indisponible.

Sur un démarrage neuf du profil p1, rejouer la [collection Postman](../../backend/EduDrive-P1.postman_collection.json) dans l’ordre. Le rejeu HTTP local de la collection a validé 54 requêtes et 70 assertions. Redémarrer le profil avant de passer à la démonstration manuelle pour retrouver les soldes initiaux.

## Limites de l’intégration

Le [profil postgres](../p3/Guide-P3.md) utilise les migrations Flyway de P3 et la migration [V8](../../backend/src/main/resources/db/migration/V8__planning_p1.sql) pour le planning. La migration [V9](../../backend/src/main/resources/db/demo/V9__ressources_p1.sql) complète les données de démonstration. Les quatre tests de contrat Flutter et le rejeu HTTP des 54 requêtes de la collection avec 70 assertions ont réussi sur une base PostgreSQL neuve. Un redémarrage avec le même volume conserve les réservations.

Les sessions et les QCM sont persistants sur PostgreSQL. La signature manuscrite du bilan et le flux d’actualisation SSE sont documentés dans le [guide de livraison](Livraison-P1.md). Les défis de connexion restent en mémoire. Le push Firebase est configurable. La diffusion SSE multi-instance reste à raccorder. La fenêtre de dérogation flash, le suivi GPS en approche et le rôle d’arbitrage définitif restent à trancher.

# P3 — Démarrer EduDrive avec PostgreSQL

Le profil `postgres` active aussi les contrôleurs et services du profil `p1`. Spring sélectionne les adaptateurs PostgreSQL. Les deux modes H2 restent disponibles avec les commandes du [README](../../README.md).

## Lancement local avec Docker

Ouvrir PowerShell à la racine du dépôt. Docker Desktop doit utiliser les conteneurs Linux. Le JDK du PC est facultatif pour cette méthode. Si Docker manque, installer Docker Desktop, puis démarrer son moteur.

```powershell
docker version
docker compose version
if (!(Test-Path .env)) {
    @(
        "POSTGRES_PASSWORD=$([guid]::NewGuid())"
        "EDUDRIVE_DEMO_PASSWORD=$([guid]::NewGuid())"
    ) | Set-Content -Encoding ascii .env
}
docker compose up -d --build --wait
docker compose ps
```

Le fichier local `.env` est ignoré par Git. Si le fichier existait déjà, y renseigner les deux variables manquantes. Garder les mêmes valeurs pour réutiliser le volume. Le mot de passe de démonstration est converti en BCrypt au premier lancement. Le changer dans le fichier ne modifie pas les comptes déjà initialisés.

- API sur [Swagger](http://127.0.0.1:8080/swagger-ui/index.html). Si le port est pris, ajouter `EDUDRIVE_PORT=18083` dans `.env` et adapter l'URL.
- PostgreSQL reste sur le réseau interne de Compose. L'API attend le contrôle `pg_isready`. Son propre contrôle lit le document OpenAPI.
- Les contacts fictifs du [contrat P1](../p1/Contrat-P1.md) sont conservés. Utiliser la valeur locale de `EDUDRIVE_DEMO_PASSWORD` pour la connexion. Pour le défi administrateur, configurer également `EDUDRIVE_TOTP_SECRET` selon le [guide P1](../p1/Guide-P1.md).
- La migration de démonstration crée les créneaux 501 à 510, la leçon 700, les comptes, deux modèles et des questions de code. Les dates sont relatives au premier démarrage. Si les créneaux deviennent trop proches, utiliser un nouveau projet Compose avec `docker compose -p eduautredemo up -d --build --wait` après arrêt du précédent. Garder le même `-p` pour toutes les commandes de cette nouvelle pile.

```powershell
docker compose logs --tail 80 api
Get-Content -Raw docs/p3/Verification-P3.sql | docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U edudrive -d edudrive
docker compose stop api db
docker compose up -d --wait
```

Le volume nommé `donnees` conserve les écritures. Ne pas utiliser l'option de suppression des volumes. Refaire la connexion après redémarrage, car les clés JWT, les sessions et les défis P1 restent en mémoire.

## Exécution Java hors Compose

Utiliser un JDK 21 et le wrapper Maven 3.10.2 du dépôt. Sous Windows, si nécessaire, exécuter `winget install -e --id EclipseAdoptium.Temurin.21.JDK`, rouvrir le terminal et vérifier `java -version`. Prévoir une base PostgreSQL vide dédiée. Le compte de migration doit pouvoir y créer les tables et l'extension `btree_gist`.

```powershell
cd backend
$env:EDUDRIVE_DB_URL='jdbc:postgresql://localhost:5432/edudrive'
$env:POSTGRES_USER='edudrive'
$env:POSTGRES_PASSWORD=(Get-Credential -UserName edudrive -Message 'PostgreSQL').GetNetworkCredential().Password
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=postgres"
```

Spring seul ne lit pas le fichier Compose `.env`. Pour inclure les données fictives, définir également `$env:EDUDRIVE_DEMO_LOCATION=',classpath:db/demo'` et `$env:EDUDRIVE_DEMO_PASSWORD` avant le premier lancement et garder cet emplacement sur les démarrages suivants. Sans ce choix, Flyway applique V1, V2, V2.1 puis V4 à V19. V3 est réservée à la démo. Choisir la démo dès la création du volume.

## Architecture et frontières

```mermaid
classDiagram
    class Comptes {
        <<interface>>
    }
    class Planning {
        <<interface>>
    }
    Comptes <|.. ComptesPostgres
    Comptes <|.. ComptesDemo
    ComptesPostgres --> Utilisateurs
    Planning <|.. PlanningJdbc
    PlanningJdbc <|-- PlanningH2
    PlanningJdbc <|-- PlanningPostgres
    PlanningPostgres --> Reservations
    PlanningJdbc --> DemandesJdbc
    PlanningJdbc --> ForfaitsJdbc
    Indicateurs --> JdbcClient
    ReservationService --> Planning
    PlanningService --> Planning
    PlanningService --> Comptes
```

Les adaptateurs réutilisent les interfaces P1 et les DTO existants. Spring Data JPA gère les comptes, le calendrier filtré, les statistiques et les lectures pédagogiques et de flotte. Le SQL partagé via JdbcClient conserve les écritures P1 dans la transaction du service. PostgreSQL ajoute des requêtes ciblées et les verrous. Voir [MCD](MCD.md), [MLD](MLD.md), [MPD](MPD.md) et [tests](Tests-P3.md).

Compose est destiné à la démonstration locale. Les tables de session, vérification, permissions, GPS, synchronisation, documents, examens et messagerie préparent les extensions. Les routes et traitements absents de P1 restent à développer avec l'équipe. Ne pas exposer cette configuration de démonstration en production.

## Migrations et lectures de gestion

[V4](../../backend/src/main/resources/db/migration/V4__integrite.sql), [V5](../../backend/src/main/resources/db/migration/V5__indicateurs.sql) et [V6](../../backend/src/main/resources/db/migration/V6__tracabilite.sql) s'ajoutent à l'historique. Exécuter [Verification-P3.sql](Verification-P3.sql) après migration pour identifier les éventuels écarts historiques. Les contrôles différés s'appliquent aux nouvelles écritures.

Le [module persistence](../../backend/src/main/java/ma/ensmr/edudrive/persistence) sépare les entités par fichier. Roles et Permissions lisent les associations complémentaires. JournalAudit reçoit le contexte fourni par l'appelant. Trajets filtre les retraits de consentement. Messagerie limite la lecture aux participants. ListeAttente classe par priorité fournie puis ancienneté. Synchronisations conserve le premier résultat. P1 garde les autorisations, le traitement des conflits et les choix métier.

[Indicateurs](../../backend/src/main/java/ma/ensmr/edudrive/persistence/Indicateurs.java) expose les lectures P4 sans changer les routes P1. La fin est exclue. Pour les dates inclusives P1, passer le lendemain du dernier jour.

| Lecture | Interprétation |
|---|---|
| bilan | Comptes élèves actifs actuels, participants hors annulations, séances, minutes réservées et réelles. Absences divisées par le nombre de séances terminées ou absentes, NULL sans dénominateur |
| activite | Jour de début, statut, moniteur, véhicule et catégorie. Les élèves distincts ne sont pas additionnables entre groupes |
| occupation | Plages validées fusionnées et tronquées, moins les immobilisations et absences validées datées. Taux calculé sur cette offre nette, NULL si vide |
| demandes | Heure initiale des réservations acceptées, même annulées ou reportées. Les refus HTTP ne créent aucune ligne |
| niveaux | Moyenne par compétence et moniteur, effectifs sous le niveau 3 |
| examens | Résultats connus et délais moyens depuis la première séance terminée et depuis l'inscription, si renseignée |

Avec [V7](../../backend/src/main/resources/db/migration/V7__occupation_flotte.sql), la vue flotte retire des minutes futures les véhicules indisponibles, hors service, en maintenance, en incident grave ouvert ou en entretien dépassé. Les retraits datés sont déduits avant de fusionner les alternatives. Une autre voiture peut donc maintenir la disponibilité du moniteur. Les minutes mesurent une capacité nette, même si une interruption partielle bloque la réservation du créneau entier. Sa durée passée ne se déduit pas de l'état courant. Les périodes d'immobilisation historiques doivent être renseignées. Les dates d'inscription historiques restent inconnues.

## Intégration avec P1

- **Audit.** La migration V18 exploite l’auteur et l’IP transmis par `ContexteAudit` pour la transaction. Les déclencheurs conservent les états de compte, les changements de créneau ou de statut et les mouvements de forfait. Le journal de l’API est accessible à l’administrateur sur `GET /admin/audit`. Le dépôt `JournalAudit` est testé séparément. Une même action peut produire un événement métier et un changement technique distinct.
- **Permis.** La publication exige une catégorie identique pour la leçon et le véhicule, avec habilitation du moniteur. `PlanningPostgres` compare les catégories renseignées de l’élève, de la leçon et du véhicule et vérifie les habilitations existantes. Les anciennes données sans catégorie ou sans habilitation restent utilisables pour les créneaux déjà publiés. La vérification se fait à la consultation, à la réservation et au report.
- **Boîte de vitesses.** Si `eleve.boite` est renseigné, `vehicule.boite` doit correspondre exactement à `MANUELLE` ou `AUTOMATIQUE`. Sans préférence, aucune restriction de boîte ne s’applique. Le test `offreAvecNomEtFiltrageParBoite` vérifie le filtrage et le refus HTTP 422 sans débit.

## Démonstration E06

Depuis la racine, avec Docker Desktop démarré, exécuter `.\docs\p3\Demo-E06.ps1`. Le [script](Demo-E06.ps1) utilise une pile Compose neuve, un port local dynamique et des identifiants temporaires. Il attend deux réponses concurrentes 201 et 409 et vérifie le débit par SQL. Chaque exécution arrête ses conteneurs et conserve son volume. Les piles existantes restent intactes.

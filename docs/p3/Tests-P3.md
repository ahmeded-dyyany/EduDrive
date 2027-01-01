# Tests P3 — 31 décembre 2026

## Reproduire

Démarrer Docker Desktop et utiliser Java 21. Dans PowerShell, depuis la racine du projet, lancer les commandes suivantes.

```powershell
docker version
cd backend
.\mvnw.cmd -B -ntp verify
Get-Content target/surefire-reports/*.txt | Select-String 'Tests run'
```

Pour cibler la base, utiliser `.\mvnw.cmd test "-Dtest=PostgresTest"`. Testcontainers lance une base jetable `postgres:16-alpine` et y applique les migrations, y compris la démo. Le jeu d'essai vérifie l'URL de connexion avant toute réinitialisation. Docker indisponible entraîne des tests ignorés. Vérifier explicitement leur nombre avant de conclure.

## Intégration avec P1 et P2

La vérification de la branche intégrée avec `mvnw.cmd -o clean verify` a donné 62 tests réussis, dont 25 dans `PostgresTest`, sans échec ni test ignoré. Les cinq scénarios supplémentaires vérifient la capacité d’un lieu, le remplacement après une absence, la synchronisation et le suivi de séance, les messages et signalements ainsi que la liaison Google et la suspension. Les quatre tests Flutter de `mobile/test_api` et les 70 assertions de la collection Postman ont également réussi sur deux bases PostgreSQL de démonstration distinctes.

## Résultats observés avant l’intégration

OpenJDK Corretto 21.0.13.1, Maven Wrapper 3.10.2, Spring Boot 4.2.0, Hibernate 7.4.15.Final, PostgreSQL 16.16, Testcontainers 2.0.5 et Docker Engine 29.10.1. La commande `verify` a produit le JAR exécutable.

| Classe | Exécutés | Échecs | Erreurs | Ignorés |
|---|---:|---:|---:|---:|
| LeconApiTest | 1 | 0 | 0 | 0 |
| P1ApiTest | 19 | 0 | 0 | 0 |
| ReservationServiceTest | 1 | 0 | 0 | 0 |
| PostgresTest | 20 | 0 | 0 | 0 |
| Total | 41 | 0 | 0 | 0 |

Deux dépôts secondaires de métadonnées Maven ont renvoyé 401. Les dépendances nécessaires ont été résolues. Les deux erreurs de contrainte `TEST_DEBIT` et `panne_test` visibles dans les journaux sont injectées pour tester le rollback.

## Scénarios PostgreSQL exécutés

[Source Java](../../backend/src/test/java/ma/ensmr/edudrive/PostgresTest.java). Les scénarios concurrents utilisent une barrière à deux participants et des appels HTTP sur un port aléatoire.

| Méthode | Observation |
|---|---|
| deuxIntentionsUnDebit | Élève 101, 120 min au départ, créneau 501 de 60 min, opérations A et B. HTTP 201 et 409, une ligne, un débit de −60, solde 60 |
| repetitionSimultaneeEtRejeu | Même opération C, réponses 201 et 200 de contenu identique, puis 200 au renvoi. Solde 60 |
| deuxForfaitsMemeVehicule | Créneaux 501 et 502, moniteurs différents, même voiture. Conflit VEHICULE_OCCUPE, soldes 60 et 120 |
| contraintesDirectes | Trois violations SQL 23P01 indépendantes pour élève, moniteur et véhicule, dont un chevauchement partiel. Double débit rejeté avec 23505 |
| planningEtReport | Agenda filtré, statistiques du jour, disponibilités, créneau adjacent, report à 30 min, notification et rejeu à 90 min |
| echecDebitAnnuleLaReservation | HTTP 500 provoqué, aucune réservation conservée, solde 120 |
| annulationLibereEtRejeuNeRecreePas | Rejeu de la leçon annulée, remboursement puis nouvelle réservation possible |
| flotteEtReferentiel | Quatre domaines, lecture de question, entretien échu et véhicule refusé |
| compteEtAttribution | Création et activation, attribution par secrétaire, lien au modèle et audit |
| cycleEtEvaluation | Démarrage et fin de 700, freinage niveau 4 dans D1, transition inverse refusée |
| forfaitInsuffisantDeuxHoraires | 60 et 90 min sur 120 disponibles, une création et un refus 422 avec un seul débit |
| reportContreReservation | Report et autre réservation vers 505 en concurrence, 201 et 409, une occupation, deux soldes vérifiés |
| doubleAnnulation | 200 et 409, un remboursement, retour à 120 |
| derogationLimiteeALoperation | Refus hors opération, −30 autorisé, rejeu sans débit supplémentaire, décision protégée, retour à 60 après annulation |
| refusEcrituresIncompletes | SQL 23514 sur solde isolé, réservation sans débit, mouvement isolé et dépassement |
| lieuPartageCapaciteUne | Deux élèves, deux moniteurs et deux véhicules différents au même lieu, une seule place. 201 et 409, créneau suivant disponible |
| occupationRespecteLaFlotteEtLesAlternatives | Véhicule indisponible et incident grave exclus des offres futures, alternative conservée pour les moniteurs |
| indicateursConformesAuPlanning | Calendrier et agrégat identiques. Sur la fenêtre tronquée, 50 minutes offertes après immobilisation, 30 prises, 20 libres et 60 % d'occupation |
| depotsComplementaires | Rôles, autorisation associée, lecture et unicité en attente, conversation filtrée, audit, résultat de synchronisation non écrasé |
| gpsSousConsentement | Refus avant démarrage et sans consentement, point enregistré avec consentement, lecture vide et écriture refusée après retrait |

Les contrôles de cycle incluent les agrégats pédagogiques. La création du compte vérifie également le journal d'activation. Chaque paire concurrente est synchronisée par barrière. Ces essais ne mesurent pas le débit sous forte charge.

## Persistance Docker vérifiée séparément

Le projet Compose isolé `edu-p3-verif-3112` a utilisé le port local 18083 et un volume dédié. Après création via HTTP 201, arrêt de l'API et de la base, redémarrage, reconnexion et répétition de `p3-redemarrage`, l'API a renvoyé HTTP 200 avec la leçon 701 confirmée. La reconstruction de l'image finale et un second arrêt et redémarrage ont donné le même résultat.

[Verification-P3.sql](Verification-P3.sql) a été exécuté dans le conteneur. Une ligne de débit de −60 pour 101, solde de 60, solde de 120 pour 102, zéro anomalie dans les trois contrôles et quatre migrations réussies lors de la première série. Les deux services ont atteint l'état healthy. La pile d'essai a ensuite été arrêtée sans suppression du volume.

La série complémentaire a repris le même volume après V3. Le premier essai de V6 a été annulé par Flyway à cause d'un délimiteur SQL incomplet. Après correction, les nouvelles migrations V4, V5 et V6 ont été appliquées. Les deux conteneurs ont atteint l'état healthy. Avant et après redémarrage, le rejeu HTTP 200 a conservé la leçon 701, un débit de 60 et le solde de 60. Le rapprochement calendrier et activité ne retourne aucun écart. Sur la fenêtre de 90 minutes, le véhicule 301 a 60 minutes réservées et 30 libres, soit 66,67 %.

Ces vérifications couvrent les routes et scénarios listés. Les fonctionnalités mobiles, les envois externes, les règles avancées en attente de décision et les futurs traitements sur les tables complémentaires ne sont pas validés de bout en bout.

## Démonstration concurrente après V7

[Demo-E06.ps1](Demo-E06.ps1) exécuté sous Windows PowerShell 5.1 avec une pile Compose isolée. L’élève 101 avait 120 minutes. Deux appels libérés par la même barrière sur le créneau 501 ont retourné 201 et 409. La lecture SQL a montré une réservation, un débit de −60 et un solde final de 60 minutes. La pile a été arrêtée sans suppression du volume.

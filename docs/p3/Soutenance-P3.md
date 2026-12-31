# Démonstration P3 en cinq minutes

## 1. Expliquer le modèle

Ouvrir le [MCD](MCD.md). Montrer le passage élève → forfait → réservation → mouvement. Pour les ressources, suivre réservation → créneau → moniteur et véhicule. La leçon conserve son identifiant lors d'un report et garde le créneau d'origine pour les répétitions réseau.

## 2. Montrer la concurrence réelle

Avec Java 21 et Docker actifs, ouvrir PowerShell dans `backend`.

```powershell
.\mvnw.cmd test "-Dtest=PostgresTest#deuxIntentionsUnDebit+repetitionSimultaneeEtRejeu+deuxForfaitsMemeVehicule"
```

Afficher le rapport Surefire et vérifier que les trois scénarios sont exécutés. Le premier envoie deux opérations différentes pour le même élève et le même créneau. Le deuxième réessaie la même opération. Le troisième confronte deux élèves sur une voiture commune. Les conteneurs de test sont éphémères, les requêtes SQL suivantes visent la pile Compose séparée.

## 3. Rejouer sur une démonstration neuve

Démarrer Compose selon le [guide](Guide-P3.md). Depuis la racine, exécuter cette commande avant la réservation, puis après chaque action.

```powershell
Get-Content -Raw docs/p3/Verification-P3.sql | docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U edudrive -d edudrive
```

Dans Swagger, appeler `POST /auth/connexion` avec `eleve1@demo.test` et le mot de passe de démonstration local. Copier uniquement le jeton d'accès dans Authorize. Vérifier `GET /moi/forfait`, puis envoyer ce corps à `POST /lecons`.

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"oral-501-a"}
```

| Action | Réponse attendue | Solde |
|---|---|---|
| Avant réservation | Aucune leçon pour 101 | 120 |
| Première demande | 201 et identifiant de leçon | 60 |
| Même corps | 200 et même identifiant | 60 |
| Remplacer seulement l'opération par `oral-501-b` | 409 | 60 |

## 4. Vérifier la durée de vie des données

Exécuter `docker compose stop api db` puis `docker compose up -d --wait`. Se reconnecter et renvoyer le corps initial. Le même identifiant revient avec HTTP 200. Montrer le seul mouvement de −60 et les trois contrôles SQL vides.

## Questions probables

- **Pourquoi trois exclusions ?** Un conflit sur une seule ressource doit bloquer la réservation, même si les deux autres diffèrent.
- **Pourquoi un verrou et une contrainte ?** Le verrou permet de relire le solde à jour et de donner une réponse métier précise. La contrainte protège aussi les écritures SQL concurrentes.
- **Pourquoi la limite de fin est-elle exclue ?** À 11 h la voiture de la séance de 10 h à 11 h est libre.
- **Pourquoi un solde négatif est-il possible ?** Le secrétariat peut autoriser un manque précis pour une opération et un créneau. Le service P1 contrôle cette décision.

## 5. Contrôles supplémentaires

Depuis backend, exécuter les scénarios de la seconde série.

```powershell
.\mvnw.cmd test "-Dtest=PostgresTest#forfaitInsuffisantDeuxHoraires+reportContreReservation+doubleAnnulation+derogationLimiteeALoperation+refusEcrituresIncompletes+lieuPartageCapaciteUne+indicateursConformesAuPlanning"
```

Une séance de 60 minutes et une autre de 90 minutes dépassent ensemble les 120 disponibles. Le second appel relit le solde après le premier et reçoit 422. Un report concurrent sur une place unique ou une seconde annulation aboutit à 409.

Montrer la différence entre les contraintes immédiates et le bilan au commit. PostgreSQL permet à P1 d'insérer d'abord la leçon, puis son débit et son solde. La validation finale rejette une leçon sans mouvement. Une autorisation de 30 minutes permet ici un solde de −30. Le dernier rapprochement SQL compare le tableau P4 au calendrier par moniteur, véhicule et statut. Attendre zéro différence.

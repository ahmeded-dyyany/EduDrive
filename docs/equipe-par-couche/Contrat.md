# EduDrive — Contrat de la première intégration

**Point de départ vérifié dans le code.** `GET /lecons` lit les deux leçons de démonstration H2 triées par début. Les champs sont `id`, `type`, `debut` et `dureeMinutes`. Le client Flutter doit encore reprendre l’identifiant. Les routes et les réponses proposées ci-dessous servent à coordonner le développement. Leur implémentation reste à réaliser et à tester.

**Organisation.** P1 maintient toutes les routes et les DTO. P3 fournit la persistance dans le même backend. P2 et P4 utilisent la même application Flutter et passent par l’API. Chaque changement de format est partagé avec les deux interfaces avant intégration.

## Test initial du prototype

Dans `backend`, exécuter `.\mvnw.cmd test` puis `.\mvnw.cmd spring-boot:run`. Ouvrir `http://localhost:8080/lecons` sur le PC. Dans `mobile`, lancer `flutter pub get`, `flutter analyze`, `flutter test` puis `flutter run` sur émulateur. L’adresse Android de développement par défaut est `http://10.0.2.2:8080`.

## Opérations à convenir avec P1

| ID | Interface HTTP proposée | Échange à vérifier |
|---|---|---|
| C01, A01 | `POST /auth/connexion`, `POST /auth/totp`, `GET /moi` | P2 gère la session commune. P4 fournit la saisie du second facteur. P1 valide les droits avant accès et P3 fournit les données du compte. |
| E04, E23 | `GET /creneaux`, `GET /moi/forfait` | P2 affiche les créneaux et le solde en minutes. P3 calcule les disponibilités avec les leçons actives. |
| E06, S12 | `POST /lecons`, `GET /vehicules/disponibles` | P1 déduit l’élève de la session et contrôle les ressources. P3 protège les écritures. P4 utilise la liste autorisée pour les affectations. |
| E07, M01, S16 | `GET /lecons` avec date et filtres autorisés | P2 lit le planning personnel. P4 filtre le calendrier global par moniteur ou véhicule. P1 limite les résultats au rôle et P3 prépare les requêtes. |
| S09, A19, A23 | `GET /eleves/soldes`, `GET /statistiques` | P4 affiche les soldes et graphiques. P1 définit le périmètre et la période. P3 fournit les agrégats et une requête de contrôle. |
| E09, M06, M07 | `POST /lecons/{id}/annulation`, `POST /lecons/{id}/demarrage`, `POST /lecons/{id}/fin` | P2 déclenche l’action. P1 vérifie l’état et les effets sur le forfait. P3 conserve le changement. P4 actualise le planning. |
| M13, E12 | `POST /lecons/{id}/evaluations`, `GET /eleves/{id}/livret` | P2 saisit puis consulte. P1 contrôle l’accès et le niveau. P3 garantit l’unicité de la compétence évaluée pour une leçon. |

Conserver les identifiants numériques, les champs JSON en camelCase et les durées en minutes entières. Convenir du fuseau de l’école et du format des dates avant l’intégration. Pour un même envoi rejoué après une coupure, conserver le même `operationId`. Utiliser des identifiants distincts pour deux véritables demandes. Distinguer les erreurs 400 pour la saisie, 401 pour la session absente, 403 pour le droit absent, 409 pour un conflit et 422 pour une règle métier non respectée.

## Première démonstration à quatre

Préparer deux élèves fictifs avec 120 minutes chacun. Choisir deux moniteurs disponibles et un seul véhicule sur la même plage de 60 minutes à J+3. Fixer une horloge de test commune. Les valeurs suivantes sont illustratives. P1 et P3 doivent valider les noms et la manière de sélectionner les ressources avant développement.

### Demande E06 proposée

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"demo-a-01"}
```

### Réponse de succès proposée, HTTP 201

```json
{"id":701,"statut":"CONFIRMEE","dureeMinutes":60,"soldeMinutes":60}
```

### Réponse de conflit proposée, HTTP 409

```json
{"code":"VEHICULE_OCCUPE","message":"Le véhicule est déjà réservé sur cette plage.","champ":"vehiculeId"}
```

| Étape de la démo | Intervention | Résultat attendu |
|---|---|---|
| Préparer | P3 charge les comptes puis vérifie les soldes. P2 affiche les places. | Deux soldes de 120 minutes et aucune réservation sur le véhicule concerné. |
| Confirmer | P1 et P3 envoient en parallèle deux demandes distinctes pour le même véhicule, via deux sessions. | Une réponse 201 et une 409. Une seule leçon et un débit de 60 minutes. |
| Vérifier | P2 recharge les deux espaces élèves et le planning du moniteur retenu. | Le gagnant a 60 minutes. L’autre reste à 120 minutes et peut choisir un autre créneau. |
| Recouper | P4 filtre S16 par date et véhicule puis ouvre S09. P3 rapproche ces résultats des écritures. | Le calendrier affiche la séance une fois. Les deux soldes correspondent à la base. |
| Rejouer | P1 rejoue la demande gagnante avec la même clé. P3 vérifie les mouvements. | Aucun second débit et aucune leçon supplémentaire. |

## Autres essais à prévoir

- P1 et P3 refont l’essai en isolant successivement le conflit d’élève et de moniteur. Tester un chevauchement partiel puis deux séances contiguës.
- P1 et P2 comparent une annulation à 24 h et à 23 h 59. Tester séparément les exceptions météo et panne de l’école.
- P2 et P4 vérifient la réception d’un message S22 et d’une alerte X18 avec des données fictives.
- P2 et P1 testent une évaluation de niveau 4 et le refus du niveau 5. Les notes privées restent exclues du livret.
- P3 et P4 comparent un indicateur avant et après changement de période avec les mêmes filtres.

Consigner ici les réponses du professeur sur E30, S11 et X08 avant de débloquer les lignes correspondantes du classeur.

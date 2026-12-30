# EduDrive Manager à quatre

**Premier objectif commun** — Sur un émulateur Android, un élève réserve 60 minutes. Son forfait passe de 120 à 60 minutes. Le moniteur voit la séance, la termine et saisit une évaluation. L’élève retrouve le bilan. Une deuxième réservation concurrente du même véhicule échoue sans débit supplémentaire.

## Première réunion, 30 minutes proposées

1. **0 à 5 min.** Attribuer les codes P1 à P4 aux quatre membres. Noter les prénoms à côté des codes dans le dépôt et conserver les codes dans les filtres du tableau. Choisir un seul tableau de suivi partagé. Les dossiers de travail individuels ne doivent pas servir de tableaux concurrents.
2. **5 à 10 min.** Partir d’une copie propre du seul dossier `EduDrive/`. Le dépôt parent observé contient aussi les révisions et d’autres projets. Ne pas publier ce parent. Si un dépôt EduDrive existe déjà, reprendre celui du groupe. Sinon, créer un dépôt privé avec le prototype, les fichiers de coordination et une branche commune `main`.
3. **10 à 20 min.** Lire [le contrat de départ](Contrat.md), s’accorder sur les noms, les erreurs, les données fictives et la répartition des fichiers communs. Choisir qui interroge le professeur sur E30, S11 et X08.
4. **20 à 30 min.** Attribuer les quatre premières tâches de l’étape 0. Chacun envoie à son IA [la consigne de travail](Consigne-IA.md) avec sa fiche personnelle et le contrat. Se donner rendez-vous pour tester la première intégration.

## Une personne responsable par fonction

| Membre | Domaine et première mission | Relecture habituelle |
|---|---|---|
| [P1](P1.md) | Identité, droits, dossiers et forfaits. Préparer les comptes fictifs et le solde initial. | P2 |
| [P2](P2.md) | Planning, réservation et cycle de la leçon. Conserver le contrat de lecture et reprendre l’identifiant dans Flutter. | P1 |
| [P3](P3.md) | Évaluations, livret et examens. Vérifier le parcours Flutter sur l’émulateur avec la vraie API. | P4 |
| [P4](P4.md) | Flotte, communication, mobilité et rapports. Préparer PostgreSQL et un véhicule disponible. | P3 |

Chaque personne livre les écrans, services, migrations et tests de ses fonctions. Les **32 lignes par personne** sont un point de départ. Une réservation concurrente et un libellé d’écran ne demandent pas le même effort. À chaque intégration, réaffecter les tâches qui prennent du retard avant que l’IA suivante commence. Consigner toute réaffectation dans le suivi partagé et avertir les deux membres.

## Ordre de réalisation

| Étape | Preuve pour passer à la suite |
|---|---|
| 0. Partir du même code | Les quatre personnes lancent les tests et consultent le même exemple. P3 a vu les deux leçons sur émulateur avec l’API réelle. P4 recrée le schéma PostgreSQL. |
| 1. Rendre les ressources disponibles | Une session par profil, un élève, un forfait, un moniteur, un créneau futur, un véhicule et le référentiel D1 à D4 sont utilisables. |
| 2. Réserver ensemble | Les tests de concurrence sur PostgreSQL donnent un succès, un conflit et un débit. Une annulation gratuite remet le bon solde. |
| 3. Terminer une séance | Le moniteur démarre et termine la séance. Une évaluation apparaît dans le livret du bon élève. Les autres élèves n’y ont pas accès. |
| 4. Compléter les parcours | Demandes de report, arbitrages, examens blancs, relances et échanges sont testés avec les profils concernés. |
| 5. Intégrer les fonctions avancées | Tester les tâches restantes par lots, y compris l’absence de réseau, le GPS, les exports et les statistiques. Documenter tout point encore bloqué. |
| 6. Refaire la démonstration à froid | L’installation, les migrations et l’APK fonctionnent depuis une copie propre. Le groupe dispose de la collection Postman, des schémas UML, du guide, de la vidéo et du support de soutenance. |

Vous pouvez avancer en parallèle avec les exemples du contrat. Seuls les résultats obtenus avec les composants réels valident une intégration. Commencer la documentation et les tests avec chaque tâche. L’étape 6 sert à les vérifier ensemble.

## Le premier message de chacun à son IA

Utiliser [la consigne commune](Consigne-IA.md), puis ajouter le message de son rôle.

- **P1 / L01.** « Inspecte le dépôt EduDrive et propose le découpage identité, élèves et forfaits. Prépare le jeu de profils fictifs avec P4 et les contrats de solde pour P2. Ne publie rien. »
- **P2 / L02.** « Dans le module leçon, fais passer l’identifiant JSON jusqu’au modèle Flutter. Ajoute une assertion dans le test. Garde la réponse actuelle et les deux exemples de lecture. »
- **P3 / L03.** « Vérifie la lecture sur émulateur avec le serveur réel. Si elle échoue, indique le message exact. Teste aussi la coupure puis le réessai. Prépare la navigation dans une branche séparée. »
- **P4 / L04.** « Prépare PostgreSQL avec un volume de développement et une première migration. Coordonne les dépendances Spring avec P1, ne touche pas à ses fichiers et vérifie la persistance au redémarrage. »

## Une tâche, une branche, une revue

- Choisir un seul ID dans `Fonctions`. Dans le tableau partagé, indiquer qui le prend et passer à `En cours`. Une grande fonction peut nécessiter plusieurs petites PR.
- À partir du dernier `main`, ouvrir une branche telle que `feat/p2-e06-reservation`. Ne fusionner aucun changement directement dans la branche commune.
- Le responsable d’un fichier partagé centralise ses modifications. Pour les autres, demander une petite PR de préparation. Lors d’un changement d’API, faire relire le contrat par le fournisseur et le consommateur avant d’implémenter.
- L’auteur vérifie le diff et explique une règle métier, un test positif et un refus. Le binôme relit, lance les tests concernés et confirme que son module fonctionne toujours. Fusionner ensuite et remettre les branches de travail à jour.
- Passer à `Terminé` après intégration et démonstration. Décrire un blocage dans le ticket avec le nom de la personne attendue. Réserver `À clarifier` aux décisions métier ouvertes.
- **Tous les jours**, 10 minutes ensemble. Chacun montre sa dernière preuve, annonce son prochain ID et nomme la dépendance qui lui manque. Terminer par un essai du parcours commun sur la branche partagée.

### Exemple de démarrage après création du dépôt commun

```powershell
git switch main
git pull --ff-only
git switch -c feat/p2-e06-reservation
```

Avant la revue, contrôler `git status --short` et `git diff`, ajouter uniquement les fichiers de la tâche et vérifier `git diff --cached`. Ne jamais partager des secrets ou des dossiers d’élèves réels.

## Qui touche les fichiers communs ?

| Responsable | Fichiers et coordination |
|---|---|
| P1 | `backend/pom.xml`, configuration Spring, identité et autorisations. Intègre les demandes de dépendances Java. |
| P2 | Package Java `lecon`, dossier Flutter `lib/lecons`, états et contrat du planning. Centralise les changements du contrat commun. |
| P3 | `mobile/lib/main.dart`, navigation, thème et `pubspec.yaml`. Intègre les entrées d’écran des autres membres. |
| P4 | Docker, ordre des migrations, données de démonstration et services externes. Vérifie les collisions de versions avant fusion. |

Les autres modules vivent dans leurs propres packages. Chaque auteur crée sa migration, après réservation d’un numéro auprès de P4. Ne pas réécrire une migration déjà appliquée. P1 et P4 coordonnent le passage du prototype H2 à PostgreSQL pour éviter de charger deux fois les données.

## Trois questions à poser au professeur

- **E30.** Faut-il afficher la position du véhicule avant le début de la leçon alors que le suivi GPS est limité à la séance ? En attendant, laisser le partage avant départ désactivé.
- **S11.** Qui valide les disponibilités, congés et indisponibilités des moniteurs ? Le secrétariat est proposé, à confirmer.
- **X08.** Un créneau libéré à moins de 24 heures déroge-t-il au délai normal de réservation de 2 jours ? Garder l’exception inactive jusqu’à décision. Les contrôles de solde et de conflit restent nécessaires.

Ces trois cas ne bloquent pas la première réservation normale. Consigner la décision et le test correspondant avant de débloquer chacun des trois ID.

# EduDrive Manager — Organisation de l’équipe

Chaque personne développe sa partie dans le même projet. Les quatre fiches détaillées reprennent les contributions de l’onglet correspondant du classeur **EduDrive-Equipe-Par-Couche.xlsx**. Le PDF résume la fiche sur une page pour l’oral.

| Membre | Responsabilité | Première livraison | Binôme de revue |
|---|---|---|---|
| [P1](P1.md) | API Spring Boot et logique métier | Contrat JSON, exemples et erreurs | P3 |
| [P2](P2.md) | Flutter commun, élève et moniteur | Parcours, composants et navigation | P4 |
| [P3](P3.md) | PostgreSQL, entités et repositories JPA, Docker | Schéma de données et signatures Java | P1 |
| [P4](P4.md) | Flutter secrétaire et administrateur | Maquettes de gestion, filtres et indicateurs | P2 |

## Première séance à quatre

1. Écrire les noms sur les PDF. Ouvrir **Repères** puis filtrer **Étapes** sur le numéro 1. Chaque membre prépare la première livraison de sa fiche en parallèle.
2. Conserver la lecture existante de deux leçons comme point de contrôle. Comparer les champs actuels avec le [contrat proposé](Contrat.md). Fixer les identifiants, les durées en minutes, les dates, les droits et la réponse attendue en cas de conflit.
3. Valider en commun les échanges. P1 et P3 fixent les signatures JPA. P2 et P4 choisissent les composants et les points d’entrée. P1 donne aux deux interfaces les mêmes exemples JSON.
4. Commencer l’étape 2 avec les quatre profils fictifs. P2 et P4 peuvent tester avec des réponses simulées pendant la préparation de l’API et de la base.
5. Après chaque intégration, rejouer un petit scénario à quatre et conserver la preuve dans Excel. Préparer ensuite les autres fonctionnalités des étapes 3 et 4, les tests de l’étape 5 et la livraison de l’étape 6.

## Qui modifie les fichiers partagés

| Périmètre | Responsable | Comment obtenir un changement |
|---|---|---|
| Contrat HTTP, contrôleurs, services, DTO, mappers, sécurité, configuration commune Spring et `pom.xml` | P1 | P2 et P4 proposent les champs. P3 fournit les besoins de configuration pour la base. |
| Entités, repositories, migrations, scripts SQL et Docker | P3 | P1 demande les signatures des méthodes et les garanties de transaction. P4 décrit les agrégats. |
| `main.dart`, `pubspec.yaml`, navigation globale, composants, session et thème | P2 | P4 fournit les écrans et signale les dépendances utiles. |
| `mobile/lib/gestion/`, écrans TOTP, gestion et tableau de bord | P4 | P2 raccorde l’entrée des deux espaces à la connexion et aux routes communes. |

Le partage Flutter concerne neuf ID. Les lignes A01, S21, S22, X18, X19, X20, X21, X22 et X23 précisent le travail de chaque côté dans les fiches P2 et P4. Par exemple, P2 émet l’alerte SOS et P4 affiche sa réception au secrétariat.

## Suivi dans un seul classeur

- **Étapes** contient les 24 lots. Chaque membre met à jour H pour son lot de la phase en cours. Les lots incluent la conception, l’intégration, les tests et la préparation de l’oral.
- **P1 à P4** indiquent l’étape de départ par ID. La colonne E suit le travail local. En G, inscrire un test reproductible, un commit ou une raison de blocage. Après la revue, sélectionner « Validé » pour sa partie.
- **Fonctions** contient les 128 besoins uniques. En K, L et M figurent les responsables Flutter, API et données. La personne qui pilote l’essai commun met G à jour après concertation. Une fonctionnalité devient « Terminé » quand les parties nécessaires fonctionnent ensemble, y compris le scénario de refus.
- **Repères** recalcule les deux bilans. Les contributions locales se recoupent et leur nombre dépend du périmètre. Pour ajuster la charge, comparer le temps de développement et les difficultés rencontrées.
- **Règles**, **Technique** et **Revue CDC** permettent de retrouver les cas de test, les tâches techniques et les exigences d’origine. L’ancien découpage par domaines est conservé à part pour référence.

## Travail avec Git et les quatre assistants

Utiliser la [consigne IA](Consigne-IA.md) et sa propre fiche. Une branche courte par tâche facilite la revue, par exemple `p1/E06-reservation`, `p2/E06-confirmation`, `p3/E06-concurrence` ou `p4/S16-calendrier`. Récupérer les changements de l’équipe avant de démarrer. Revoir la liste des fichiers touchés avant d’intégrer. Garder un seul exemplaire de travail du classeur pour éviter les versions divergentes.

À la fin de chaque séance, donner l’ID traité, la preuve, la dépendance restante et la prochaine action. Si deux personnes ont besoin du même fichier, la personne responsable intègre le changement convenu.

## Points à soumettre au professeur

| ID | Question | Mesure provisoire |
|---|---|---|
| E30 | Peut-on partager la position à l’approche avant le début de la séance ? | Garder le partage en approche inactif. |
| S11 | Qui valide les disponibilités, les congés et les indisponibilités ? | Prévoir la maquette côté secrétariat et garder le droit à confirmer. |
| X08 | Une offre flash peut-elle contourner le délai ordinaire de deux jours ? | Garder le délai habituel tant que la dérogation reste ouverte. |

Après réponse, noter la décision et sa date dans le contrat, mettre à jour les tests puis débloquer les lignes concernées. Les autres travaux peuvent avancer en parallèle.

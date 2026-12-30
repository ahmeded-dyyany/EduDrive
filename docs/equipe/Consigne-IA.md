# Consigne commune aux quatre assistants IA

Copier le bloc dans chaque nouvelle conversation. Remplacer les trois valeurs entre crochets. Joindre les fichiers indiqués si l’assistant n’a pas accès au dépôt. Utiliser des données fictives.

```text
Je suis [P1, P2, P3 ou P4] dans le projet EduDrive Manager.
Ma tâche est [un seul ID ou une tâche de l’étape 0].
Le résultat attendu est [un comportement observable et son cas de refus].

Lis le README du projet, Organisation.md, Contrat.md et ma fiche personnelle.
Consulte la ligne correspondante de Fonctions et les règles associées.
Vérifie d’abord l’état réel du code et la branche. Distingue les routes
déjà réalisées des propositions. Si une information manque, précise laquelle.

Avant le code, indique les fichiers concernés, la dépendance à une autre
personne et le test prévu. Limite tes changements à ma tâche et à mon module.
Conserve la structure Java 21, Spring Boot et Flutter existante.
Ne crée pas une application parallèle. Réutilise les classes et conventions.
Si une route, un champ JSON, un statut ou un fichier commun doit changer,
rédige la demande au responsable. N’impose pas ce changement aux autres.
Pour avancer, isole un exemple fictif dans les tests, jamais dans le parcours livré.
Respecte les droits côté serveur, les transactions et les contraintes SQL.
Ne modifie pas une migration déjà appliquée. Demande le prochain numéro à P4.
Aucun secret ni donnée réelle d’élève. Ne publie et ne fusionne rien.

Ajoute un test positif et un cas d’erreur. Lance les tests pertinents et
indique exactement ce qui a été testé, ce qui n’a pas pu l’être et pourquoi.
Termine avec les fichiers modifiés, la commande de démonstration, le risque
restant, les dépendances et une explication courte que je peux refaire à l’oral.
```

## Fiche de passage au binôme

```text
ID et branche
Auteur et relecteur
Comportement obtenu
Modules, fichiers et migrations touchés
Contrat modifié ou inchangé
Scénario réussi et scénario refusé
Tests réellement exécutés et résultats
Blocage restant et personne attendue
```

### Exemple de message ciblé

« P2, E06. Je dois refuser une deuxième réservation concurrente du même véhicule, sans toucher au solde du perdant. P1 fournit le débit transactionnel et P4 la disponibilité du véhicule. Vérifie leurs interfaces avant de modifier le service de réservation et montre-moi le test PostgreSQL. »

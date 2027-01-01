# EduDrive Manager · Frontend P4

Ce dossier contient le frontend Flutter des espaces Secrétaire et Administrateur. Deux modes utilisent les mêmes écrans. Le lanceur local utilise ServiceDemo avec des données fictives partagées en mémoire. L’application collective injecte ApiGestion, le client HTTP de P2 et les contrats confirmés par P1.

## Exécution et tests des sources

Avec Flutter stable 3.22 ou ultérieur et Chrome, ouvrir un terminal dans mobile.

    flutter pub get
    flutter analyze
    flutter test
    flutter run -d chrome

Pour l’application Android collective, importer lib/gestion dans le projet Android de P2. La démonstration autonome de cette branche cible le web. Le sélecteur de profils et le code DEMO appartiennent au lanceur de démonstration uniquement. Une nouvelle ouverture du profil administrateur redemande le code.

## Écrans livrés

| Espace | Parcours |
| --- | --- |
| Secrétaire | Calendrier jour/semaine, filtres par ID du véhicule et du moniteur, recherche, statut et détail. Dossiers, pièces, moniteur référent, création de compte et attribution du forfait. Suivi des heures et examens, ajustement motivé, historique et prolongation. |
| Planification | Véhicules compatibles par catégorie, boîte, état et créneau. Arbitrage, refus motivé et contre-proposition. La démo applique la décision au planning et crée la notification. |
| Communication | Notifications par destinataire/groupe, annonces, dossiers à relancer, alertes forfait et rappels d’examen. Messages liés à un dossier ou une leçon. Sessions d’examen pour élèves prêts, convocations et résultats. |
| Administration | Second facteur, utilisateurs, activation et rôles, droits configurables et journal avec période/recherche. Informations de l’école, horaires du personnel, offres, types de leçons, référentiel et questions. |
| Flotte | Caractéristiques et états, échéances d’assurance et contrôle, seuil de maintenance kilométrique, ajout d’incidents, d’entretiens et de réparations, historique consultable. |
| Supervision | Indicateurs du jour et de période, heures et occupation par ressource, absences, réussite aux examens, durée de formation, compétences à renforcer, répartition des statuts, tendance et fréquentation des créneaux. Export PDF et CSV UTF-8 compatible Excel avec les mêmes filtres temporels. |

S11 reste masqué par défaut en attendant la décision du professeur. Si le secrétariat est désigné, le serveur communiquera cette permission. Pour essayer le parcours avec les fixtures, ajouter « --dart-define=EDUDRIVE_S11=true » à la commande flutter run.

## Organisation et intégration à l’équipe

| Fichier dans lib/gestion | Utilisation |
| --- | --- |
| espace.dart, graphiques.dart | Point d’entrée EspaceGestion(profil: ..., port: ...), navigation par rôle, filtres, chargements, affichage et graphiques. Réutilise Theme.of(context). P2 fournit une nouvelle route liée à la session et la retire à la déconnexion. |
| actions.dart, formulaire.dart, catalogue.dart | Champs, sélecteurs par identifiant, validation des dates et quantités, schémas d’édition et soumissions. |
| contrat.dart | Modèles de présentation Fiche, Periode, Vue, ActionP4 et interface GestionPort. Les libellés français appartiennent à l’UI et doivent être traduits explicitement vers les DTO réels. |
| adaptateur_api.dart | ApiGestion passe les requêtes au client authentifié fourni par P2. ContratsP4 décrit le mapping des opérations. ReponseP4 porte le statut HTTP. Gestion des accès refusés, validations, sessions expirées, conflits, indisponibilité réseau et erreurs serveur. |
| demo/ | Jeu de données et logique locale destinés aux essais individuels. Aucun composant de ce dossier n’est requis pour ouvrir les écrans avec le port de production. |

**Avec P1.** Utiliser Swagger/OpenAPI pour implémenter ContratsP4 avec les chemins réels, méthodes, DTO, permissions et formats d’export. Pour S16, calendrier(période, véhiculeId, moniteurId) est déclenché à chaque changement de sélection. Les bornes vont du début inclus à la fin exclue, dans le fuseau de l’école. Les autres listes destinées aux filtres locaux doivent être complètes, ou leur pagination doit être gérée par l’adaptateur. Le document de départ mentionne GET /lecons, sans établir que cette route accepte tous les filtres. Le frontend affiche un conflit transmis par le serveur avec le message métier fourni. P1 contrôle la transaction, le solde, les rôles, le TOTP, la protection contre les tentatives répétées, le déclenchement des emails/push et l’audit serveur.

**Avec P2.** Injecter le transport existant dans ApiGestion. Conserver la gestion commune des jetons et du changement de session. Configurer le TOTP via P1, afficher le QR si P1 renvoie une URI otpauth, ou les instructions d’enrôlement renvoyées, puis soumettre le code. Placer la navigation derrière le profil authentifié. Pour un export, transmettre les octets renvoyés par P1 au mécanisme commun de sauvegarde/partage. pdf et share_plus sont utilisés uniquement par le lanceur de démo pour produire et partager des fichiers sans serveur.

**Avec P3.** Confirmer les identifiants et unités, les statuts, les créneaux, les présences, les capacités par ressource et les jeux de données d’évaluation. La démo suppose huit heures disponibles par jour pour un véhicule en état disponible et utilise la capacité journalière renseignée pour chaque moniteur. Les taux couvrant plusieurs jours supposent cette capacité constante. En production, utiliser les disponibilités historiques calculées sur la période par le backend. Le taux d’absence local est absences / (séances effectuées + absences). Une base vide affiche « Sans données ». Valider ces définitions avec l’équipe.

## Recette et démonstration

1. Sélectionner Secrétaire, ouvrir le calendrier du jour et filtrer sur DEMO-01 puis Yassine. La fixture affiche une séance de Salma à 10 h. Dans Forfaits, son solde est de 60 minutes. Cette fixture représente le résultat attendu de la réservation concurrente.
2. Créer un dossier avec une offre et un référent. Ouvrir son forfait, ajouter des minutes avec un motif, puis prolonger la validité. Contrôler le solde, la date et l’historique. Un solde final négatif doit être refusé.
3. Dans Demandes, accepter le report de Salma. Vérifier 14 h dans le calendrier et la notification de décision. Tester le refus motivé ou la contre-proposition sur un jeu réinitialisé.
4. Ouvrir Administrateur, saisir DEMO, puis enregistrer une intervention. Vérifier la fiche et l’historique. Les véhicules en maintenance sont écartés des propositions d’affectation. Rechercher l’action dans le journal.
5. Dans Rapports, choisir une période contenant aujourd’hui et les trois jours précédents. Comparer les statuts et les heures avec le calendrier. Exporter PDF et CSV. Vérifier la période et les valeurs dans les deux fichiers.
6. En équipe, démarrer avec un solde de 120 minutes. P1 et P3 soumettent deux demandes E06 concurrentes de 60 minutes sur le même créneau. P2 vérifie E07 et M01. P4 filtre S16 par véhicule et jour, retrouve une seule leçon, puis contrôle le solde E23 de 60 minutes. Conserver le résultat du test et le commit dans le classeur.

## État de validation

Flutter 3.29.3 et Dart 3.7.2 ont été utilisés. L’analyse Flutter a abouti sans anomalie, les 21 tests du projet ont réussi et la compilation web release a abouti. L’ouverture du calendrier a aussi été vérifiée dans Chromium sur la version compilée. 

La validation collective nécessite le dépôt de P2, les vrais contrats de P1 et le jeu de données de P3. La compilation APK attend l’acceptation de la licence du SDK Android. Le classeur détaillé permettra de vérifier chaque ligne des 55 contributions. La décision du professeur sur S11 reste applicable.

Le projet collectif prévoit les trois entrées dans mobile/lib/commun/presentation/entrees_p4.dart. La contribution autonome est placée ici pour la revue avant raccordement aux services réels.

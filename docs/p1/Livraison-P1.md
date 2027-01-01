# EduDrive Manager · Livraison du backend P1

## Vérifications de la version

La vérification Maven a exécuté 79 tests, dont 39 dans `PostgresTest` et un test de démarrage et de redémarrage du profil `livraison` sur PostgreSQL 16. Aucun échec, aucune erreur et aucun test ignoré. Le test de livraison vérifie l’enrôlement TOTP, la révocation de l’ancienne session et la reconnexion après redémarrage. Les essais utilisent une base isolée et des clés temporaires.

Pour reproduire la vérification, démarrer Docker Desktop, ouvrir PowerShell dans `backend` et lancer `.\mvnw.cmd clean verify`. Vérifier le nombre de tests ignorés dans `target/surefire-reports`. Les tests PostgreSQL sont ignorés si Docker est indisponible.

Les deux collections ont été rejouées par un client HTTP automatisé sur deux bases PostgreSQL neuves. La première a exécuté 54 requêtes et 71 assertions. Les deux premiers dossiers de la collection PostgreSQL ont exécuté 24 requêtes et 35 assertions. Le troisième dossier, consacré au changement du second facteur, est couvert par `LivraisonTest`. Swagger expose le contrat du profil actif sur `/v3/api-docs`.

La mise à niveau d’une base de démonstration V17 vers V19 a préservé la réservation 700, le solde de 60 minutes de l’élève 104 et l’entrée d’audit créée avant la migration. Une seconde exécution Flyway a confirmé que la base était à jour.

## Exécution avec PostgreSQL

Le profil `livraison` utilise Java 21, PostgreSQL 16, Flyway et les routes de `p1`. Il démarre sur une base dédiée, sans jeu de démonstration. Les migrations préservent les données des versions précédentes. Le premier démarrage crée l’administrateur si aucun compte administrateur n’existe. Les clés, mots de passe et identifiants de messagerie restent hors du dépôt.

Depuis `backend`, lancer `.\mvnw.cmd clean verify` avec Docker Desktop démarré pour les tests. Le JAR généré se lance avec `java -jar target/edudrive-0.0.1-SNAPSHOT.jar --spring.profiles.active=livraison`. Le profil écoute sur l’interface locale. Pour une utilisation à distance, placer une terminaison HTTPS devant l’API et configurer la même origine pour la page de récupération.

| Variables d’environnement | Valeur attendue |
|---|---|
| `EDUDRIVE_DB_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Connexion JDBC à la base dédiée. Le compte de migration doit pouvoir installer `btree_gist`. |
| `EDUDRIVE_JWT_PRIVEE`, `EDUDRIVE_JWT_PUBLIQUE` | Chemins des fichiers PEM RSA PKCS#8 et X.509 d’une même paire, au moins 2048 bits. Conserver les clés entre les redémarrages. |
| `EDUDRIVE_ADMIN_CONTACT`, `EDUDRIVE_ADMIN_MOT_DE_PASSE` | Identifiants du premier administrateur. Retirer ces deux variables après initialisation. |
| `EDUDRIVE_COFFRE` | Clé distincte d’au moins 32 caractères pour chiffrer les secrets TOTP. La conserver hors du dépôt et la réutiliser à chaque démarrage. |
| `EDUDRIVE_TOTP_SECRET` | Secret Base32 de 20 octets minimum pour initialiser le premier administrateur. Chaque administrateur supplémentaire utilise `EDUDRIVE_TOTP_<id>` lors de sa première initialisation. Retirer les secrets d’initialisation après le premier démarrage réussi. |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `EDUDRIVE_EXPEDITEUR` | SMTP authentifié avec STARTTLS, port 587 par défaut. |
| `EDUDRIVE_PAGE_RECUPERATION` | URL HTTPS complète de `recuperation.html`. |
| `EDUDRIVE_GOOGLE_CLIENT_ID` | Identifiant du client Google si la connexion Google est activée. |
| `EDUDRIVE_VALIDEURPLAGES` | Rôle habilité à valider les indisponibilités. Le profil `livraison` utilise `SECRETAIRE` par défaut. |

Le [guide P3](../p3/Guide-P3.md) décrit la pile Docker de démonstration. Pour tester une base PostgreSQL neuve, importer la [collection PostgreSQL](../../backend/EduDrive-PostgreSQL.postman_collection.json) dans Postman. Renseigner localement `baseUrl` et `motDePasse` avec la valeur de `EDUDRIVE_DEMO_PASSWORD`. Exécuter le premier dossier seul. Il teste les accès, la messagerie et une réservation annulée avec restitution des minutes. La [collection P1](../../backend/EduDrive-P1.postman_collection.json) couvre le scénario initial. Chaque collection nécessite sa propre base neuve.

Pour le dossier administrateur, envoyer les requêtes une à une. Le code `codeTotp` doit être saisi pendant les 120 secondes du défi. Le dossier de remplacement du second facteur est réservé à une base de test en profil `livraison`. Le code du nouveau téléphone doit être confirmé dans les 5 minutes. L’activation invalide les sessions du compte.

## Mise en service

1. Se connecter avec `POST /auth/connexion`, compléter le défi par `POST /auth/totp`, puis transmettre le jeton d’accès dans `Authorization: Bearer …`. La documentation interactive se trouve sur `/swagger-ui/index.html`.
2. Créer la catégorie de permis, les types de leçon, les lieux, les modèles de forfait, le personnel et les véhicules. Les exemples suivants utilisent la catégorie B.
3. Au guichet, créer le dossier, affecter le moniteur référent et déposer les pièces. L’identifiant de connexion reste le contact initial. Le profil modifie les coordonnées de correspondance.
4. Le secrétaire publie les créneaux. L’élève consulte les offres et confirme la réservation avec un `operationId` unique. La [procédure de réservation](Planning-P1.md) détaille les réponses et les cas de conflit.

| Méthode et route | Exemple de corps JSON |
|---|---|
| POST /admin/categories | `{"nom":"B"}` |
| POST /admin/types-lecon | `{"nom":"Circuit","categorie":"B","durees":[30,60,90]}` |
| POST /admin/lieux | `{"nom":"Circuit A","capacite":1}` |
| POST /admin/forfaits/modeles | `{"nom":"Formation","minutes":1200,"jours":180,"examensBlancs":3}` |
| POST /admin/personnel | `{"nom":"Amine","contact":"moniteur@ecole.invalid","motDePasse":"<mot de passe choisi>","role":"MONITEUR","categories":["B"]}` |
| POST /admin/vehicules | `{"immatriculation":"TEST-01","categorie":"B","boite":"MANUELLE","kilometrage":0}` |

Le rôle `SECRETAIRE` reçoit une liste de catégories vide. Pour un nouveau modèle de même nom, le serveur ajoute une version. Le forfait déjà attribué conserve sa durée initiale. Les identifiants de création sont renvoyés dans le champ `id`.

## API pour P2 et P4

| Fonction | Contrat |
|---|---|
| Créneaux | `GET /creneaux` fournit le nom du moniteur. Les catégories renseignées de l’élève, de la leçon et du véhicule doivent correspondre. Si l’élève a choisi une boîte, elle doit correspondre à celle du véhicule. Le serveur vérifie les règles à la réservation et au report. |
| Planning P4 | `GET /lecons` fournit `id` et `creneauId`. Utiliser le créneau courant comme `initialId` lors d’une réaffectation. Les deux dates `debut` et `fin` sont inclusives. |
| Forfaits P4 | `GET /eleves/{eleveId}/forfait/mouvements` exige le droit `FORFAITS` du secrétariat. L’historique est trié par mouvement décroissant. Le [contrat P1](Contrat-P1.md) détaille les réponses. |
| Cycle de vie | La réservation valide enchaîne `DEMANDEE`, `PLANIFIEE`, `CONFIRMEE` dans une transaction. La table `historique_lecon` conserve chaque transition. La confirmation est suivie de `EN_COURS`, `TERMINEE`, `ANNULEE` ou `ABSENT` selon l’action. |
| Offres flash | `GET /moi/flash` liste les offres réservées au titulaire. Après libération tardive, les élèves admissibles en attente disposent de 10 minutes au maximum, jusqu’au départ. Le premier qui confirme via `POST /lecons` obtient la place. |
| Messagerie | `GET/POST /moi/messages-dossier` pour l’élève et `GET/POST /dossiers/{id}/messages` pour le secrétariat. Corps du message `{"texte":"Pièce déposée"}`. |
| École | `GET/PUT /admin/ecole` pour le nom, l’adresse et les horaires. `GET/PUT /admin/delai-reservation` pour le délai, avec `{"jours":2}` par défaut. |
| Flotte | `PUT /signalements/{id}/photo` avec le champ multipart `fichier` pour le moniteur auteur. L’administrateur lit la photo par GET et gère les réparations via `GET/POST /admin/vehicules/{id}/reparations`. |
| Rapports | `GET /statistiques/rapport.pdf?date=2027-01-01&periode=MOIS` produit un PDF à la demande. Les autres périodes sont `JOUR` et `SEMAINE`. |
| Notifications | `GET/PUT /moi/preferences/types` permet de désactiver le push par famille, par exemple `{"famille":"MESSAGE","actif":false}`. |
| Compétences | `GET /competences` retourne `domaine`, `intitule`, `nom`. L’administrateur ajoute une compétence par `POST /admin/competences` et peut la désactiver par `PUT /admin/competences/{nom}/etat` avec `{"actif":false}`. Les anciennes évaluations restent lisibles. |
| Guichet | `POST /dossiers` reçoit `contact`, `motDePasse`, `modeleId` et `profil`. Exemple de profil `{"nom":"Sara","categorie":"B","boite":"MANUELLE","telephone":"0612345678"}`. L’inscription et le forfait sont atomiques. |
| Recherche et profil | `GET /dossiers?recherche=Sara&page=0&taille=25`, `GET /dossiers/{id}`, `PUT /dossiers/{id}` et `GET/PUT /moi/profil`. Les champs facultatifs du profil sont remplacés lors du PUT. |
| Référent | `GET /referents?categorie=B` puis `PUT /dossiers/{id}/referent` avec `{"moniteurId":201}`. La catégorie et l’activité du moniteur sont contrôlées. |
| Fichiers | `PUT /moi/profil/photo` et `PUT /dossiers/{id}/pieces/{nature}` utilisent `multipart/form-data`, champ `fichier`, maximum 5 Mo. JPEG ou PNG pour les photos. PDF également accepté pour les autres pièces. L’expiration facultative est au format ISO dans la requête. |
| Décision | `POST /dossiers/{id}/pieces/{nature}/decision` avec `{"revision":1,"valider":true}`. Les natures sont `IDENTITE`, `CERTIFICAT_MEDICAL`, `PHOTO` et `JUSTIFICATIF`. Un nouveau dépôt remet la pièce à l’état reçu. Une décision obsolète renvoie 409. |
| Bilan | Après évaluation, l’élève confirme `POST /lecons/{id}/signature` avec `revision` et `pngBase64`. La signature manuscrite est intégrée au PDF figé. Les deux participants peuvent lire `GET /lecons/{id}/bilan-signe.pdf`. |
| Urgence | Le moniteur envoie `POST /lecons/{id}/urgence` avec latitude et longitude pendant la séance. Le secrétaire lit `GET /urgences` et confirme par `POST /urgences/{id}/prise-en-charge`. Les coordonnées restent dans la table dédiée. |
| Statistiques | `GET /statistiques/detail?debut=2027-01-01&fin=2027-01-31` retourne les agrégats P3 par période inclusive, jusqu’à 366 jours. |
| Données personnelles | `GET /moi/donnees` exporte les informations du compte, notamment le forfait, les séances et les évaluations de l’élève. `POST /moi/suppression` demande une confirmation par mot de passe et crée une demande à traiter par l’administration. |
| Actualisation | `GET /moi/flux` ouvre une connexion SSE avec jeton Bearer. Les événements `actualiser`, `planning` et `notifications` invitent à relire les routes autorisées. Reconnecter après 60 secondes. |

## Notifications et météo

- Pour les SMS d’activation, renseigner `EDUDRIVE_TWILIO_SID`, `EDUDRIVE_TWILIO_TOKEN` et `EDUDRIVE_TWILIO_EXPEDITEUR`. Le serveur utilise [Twilio Messaging](https://www.twilio.com/docs/messaging/api/message-resource). Les codes sont valables 10 minutes.
- Pour le push, configurer `EDUDRIVE_FCM_PROJET` et les identifiants Google Application Default Credentials, par exemple avec `GOOGLE_APPLICATION_CREDENTIALS` pointant vers un fichier hors du dépôt. L’API utilise [Firebase Cloud Messaging HTTP v1](https://firebase.google.com/docs/cloud-messaging/send/v1-api). Le client envoie son jeton par `POST /moi/appareils` avec `{"jeton":"…"}` et supprime l’appareil par `DELETE /moi/appareils/{id}` avant de changer de compte. Les tentatives sont enregistrées en base, dans la limite de cinq essais. Le message affiché sur l’écran verrouillé reste générique.
- `GET /moi/notifications` donne le champ `lue`. `POST /moi/notifications/{id}/lecture` marque la notification comme lue. `GET /moi/preferences` et `PUT /moi/preferences` avec `{"push":false}` gèrent l’envoi push. Les notifications restent accessibles dans l’application.
- `PUT /admin/meteo` reçoit les coordonnées de l’école, par exemple `{"latitude":33.5,"longitude":-7.6}`. Une fois configuré, le serveur consulte [Open-Meteo](https://open-meteo.com/en/docs) toutes les 30 minutes. Les leçons des 24 prochaines heures sont vérifiées. Les codes d’orage et le brouillard avec visibilité inférieure à 200 mètres déclenchent une alerte pour les deux participants. Le seuil est une décision de projet. Le secrétaire peut appliquer l’annulation exceptionnelle pour météo. Les positions des élèves restent dans EduDrive.

## Validation et relances

L’administrateur consulte et modifie les droits du secrétariat via `GET /admin/permissions/secretariat` et `PUT /admin/permissions/secretariat/{droit}`. Les droits des autres profils sont accessibles par `GET /admin/permissions/roles` et `PUT /admin/permissions/roles/{droit}`. Le corps `{"actif":false}` révoque le droit dès la prochaine requête, même avec un jeton déjà émis.

Les horaires de connexion sont facultatifs. L’administrateur configure une plage avec `PUT /admin/horaires-connexion/MONITEUR` et `{"debut":"08:00","fin":"18:00"}`. Une connexion hors plage en heure de Casablanca produit l’événement `CONNEXION_HORS_HORAIRES`. Le compteur des tentatives de connexion est conservé cinq minutes dans PostgreSQL. Le blocage intervient après cinq échecs sur la même fenêtre.

Le point d’accès `GET /admin/comptes/{id}/roles` liste les rôles du compte. Le rôle principal du jeton reste la référence pour les autorisations. Les services PostgreSQL utilisent les dépôts `Roles`, `Permissions`, `JournalAudit`, `ListeAttente`, `Synchronisations`, `Trajets` et `Messagerie`. La lecture d’un fil de leçon tient compte de l’accès du secrétariat et des participants à la séance.

### Contrôle du journal

`GET /admin/audit` accepte les filtres `auteur`, `action`, `jour` et `page`. Le journal contient l’auteur, la date, la cible, le motif, l’IP du pair HTTP et les valeurs avant et après lorsqu’une modification suivie en possède. La migration V18 transmet le contexte à PostgreSQL pour la durée de la transaction. Les déclencheurs enregistrent les changements de compte, de planning et de forfait. L’événement métier et la modification technique peuvent avoir deux noms distincts, par exemple `SUSPENSION` et `MODIFICATION_UTILISATEUR`.

À la création d’un forfait, `avant` vaut `null`. Pour un ajustement, l’audit conserve les deux soldes. La cible d’un mouvement est son identifiant. Son champ `apres.eleveId` identifie le titulaire. Une opération interne sans requête HTTP peut avoir une IP et un auteur absents. Les données techniques se vérifient dans `PostgresTest` avec les scénarios `compteEtAttribution`, `cycleAutomatiqueEtRejeu` et `configurationEtIndicateursAdministrateur`.

### Relances

Le serveur vérifie chaque heure les alertes de dossier incomplet et de solde épuisé. Après le délai `EDUDRIVE_RELANCE_HEURES` (24 heures par défaut), il vérifie à nouveau le dossier et le solde avant l’envoi d’un courriel. Une même alerte ne déclenche qu’une relance après livraison acceptée par le serveur SMTP.

## Limites à traiter avec l’équipe

La réception réelle des e-mails, des SMS et des notifications push, la connexion Google et l’accès depuis le réseau de l’école exigent les paramètres du groupe. Les tests météo utilisent des réponses locales. Les défis TOTP et les codes d’activation sont temporaires.

La route `POST /admin/demandes-donnees/{id}/decision` enregistre la décision motivée et avertit le titulaire. L’exécution d’une suppression acceptée exige une politique de conservation validée par l’école. Les rapports PDF sont générés à la demande.

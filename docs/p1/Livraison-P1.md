# EduDrive Manager · Livraison du backend P1

## Vérifications de la version

La suite Maven a exécuté 74 tests, dont 35 avec PostgreSQL 16, sans échec ni test ignoré. Les scénarios incluent la concurrence, le contrôle des rôles, les pièces administratives, le bilan signé, la file push, les statistiques et l’actualisation du planning. Les quatre tests de contrat Flutter et les 71 assertions de la collection Postman sur 54 requêtes ont réussi sur PostgreSQL d’essai. Le profil `livraison` a également été démarré deux fois sur une base isolée avec les mêmes clés de test. Le jeton d’accès et le QCM en cours ont été réutilisés après le redémarrage.

## Exécution avec PostgreSQL

Le profil `livraison` utilise Java 21, PostgreSQL 16, Flyway et les routes de `p1`. Il démarre sur une base dédiée, sans jeu de démonstration. Les migrations préservent les données des versions précédentes. Le premier démarrage crée l’administrateur si aucun compte administrateur n’existe. Les clés, mots de passe et identifiants de messagerie restent hors du dépôt.

Depuis `backend`, lancer `.\mvnw.cmd clean verify` avec Docker Desktop démarré pour les tests. Le JAR généré se lance avec `java -jar target/edudrive-0.0.1-SNAPSHOT.jar --spring.profiles.active=livraison`. Le profil écoute sur l’interface locale. Pour une utilisation à distance, placer une terminaison HTTPS devant l’API et configurer la même origine pour la page de récupération.

| Variables d’environnement | Valeur attendue |
|---|---|
| `EDUDRIVE_DB_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Connexion JDBC à la base dédiée. Le compte de migration doit pouvoir installer `btree_gist`. |
| `EDUDRIVE_JWT_PRIVEE`, `EDUDRIVE_JWT_PUBLIQUE` | Chemins des fichiers PEM RSA PKCS#8 et X.509 d’une même paire, au moins 2048 bits. Conserver les clés entre les redémarrages. |
| `EDUDRIVE_ADMIN_CONTACT`, `EDUDRIVE_ADMIN_MOT_DE_PASSE` | Identifiants du premier administrateur. Retirer ces deux variables après initialisation. |
| `EDUDRIVE_TOTP_SECRET` | Secret Base32 d’au moins 20 octets après décodage, à configurer dans l’application d’authentification de l’administrateur. |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `EDUDRIVE_EXPEDITEUR` | SMTP authentifié avec STARTTLS, port 587 par défaut. |
| `EDUDRIVE_PAGE_RECUPERATION` | URL HTTPS complète de `recuperation.html`. |
| `EDUDRIVE_GOOGLE_CLIENT_ID` | Identifiant du client Google si la connexion Google est activée. |
| `EDUDRIVE_VALIDEURPLAGES` | Rôle habilité à valider les indisponibilités, à fixer avec l’équipe. |

Le [guide P3](../p3/Guide-P3.md) décrit la pile Docker de démonstration. La [collection Postman](../../backend/EduDrive-P1.postman_collection.json) suppose les identifiants et les créneaux de ce jeu de données. Utiliser une base d’essai distincte pour la rejouer.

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
| Créneaux | `GET /creneaux` conserve les champs existants et ajoute `moniteur`. La compatibilité est vérifiée à la consultation et à la confirmation. Les données historiques sans catégorie restent admises. |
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

Le rôle administrateur peut consulter `GET /admin/permissions/secretariat` et modifier un droit avec `PUT /admin/permissions/secretariat/{droit}` et le corps `{"actif":false}`. Les droits `AJUSTER_HEURES`, `DEROGATION`, `ANNONCE`, `ARBITRAGE` et `ANNULATION_EXCEPTIONNELLE` sont initialement accordés au secrétariat. Une révocation prend effet dès la prochaine requête, même pour un jeton existant. Les autres accès restent définis par rôle.

Le serveur vérifie chaque heure les alertes de dossier incomplet et de solde épuisé. Après le délai `EDUDRIVE_RELANCE_HEURES` (24 heures par défaut), il vérifie à nouveau le dossier et le solde avant l’envoi d’un courriel. Une même alerte ne déclenche qu’une relance après livraison acceptée par le serveur SMTP.

## Limites à traiter avec l’équipe

Le profil de livraison accepte l’activation par e-mail ou, avec Twilio configuré, par SMS. Le flux SSE et les notifications internes couvrent une application connectée. Le TOTP utilise un secret externe commun aux administrateurs. L’enrôlement individuel reste à compléter. Les codes de vérification et les défis TOTP sont temporaires. Les règles de conservation et le traitement des demandes de suppression doivent être arrêtés avant toute suppression effective. Le profil a été vérifié sur une base isolée avec des clés de test. La réception des courriels, des SMS et des push, l’authentification Google et la connexion sur le réseau de l’école nécessitent les paramètres réels du groupe. Les tests météo utilisent des réponses locales. Une demande de suppression reste en attente de traitement administratif.

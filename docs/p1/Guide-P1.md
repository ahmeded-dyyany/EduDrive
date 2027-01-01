# EduDrive Manager — P1 · Premiers pas avec l’API

**Objectif du 29 au 31 décembre 2026.** Pouvoir expliquer et démontrer une réservation depuis la connexion jusqu’au solde final, puis suivre une séance jusqu’à son évaluation. Le code est dans `backend` et le [contrat d’intégration](Contrat-P1.md) donne les réponses à partager avec P2, P3 et P4.

## 1. Démarrer sur Windows

Ouvrir PowerShell dans le dossier `EduDrive`. Java 21 est requis. Le premier lancement peut télécharger des dépendances Maven.

```powershell
cd backend
java -version
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=p1"
```

Attendre le message `Started EduDriveApplication`. Garder ce terminal ouvert. Ouvrir [Swagger UI](http://127.0.0.1:8080/swagger-ui/index.html) et [le document OpenAPI](http://127.0.0.1:8080/v3/api-docs). Le profil `p1` démarre sur l’interface locale et utilise H2 en mémoire. Après arrêt avec Ctrl+C, le prochain démarrage recharge le jeu initial.

Le lancement sans profil conserve le prototype Flutter qui affiche les deux exemples de `GET /lecons`. Avec `p1`, chaque appel au planning demande un JWT. P2 doit envoyer l’en-tête `Authorization: Bearer <accessToken>`.

## 2. Voir la réservation fonctionner

Importer la [collection Postman](../../backend/EduDrive-P1.postman_collection.json) et lancer les requêtes dans l’ordre sur une base neuve. Les scripts récupèrent les jetons automatiquement. Dans IntelliJ, les mêmes opérations principales sont disponibles dans [p1.http](../../backend/p1.http). Le scénario complet inclut une annulation et une évaluation. Pour recommencer depuis le début, redémarrer l’API.

Pour une première manipulation avec Swagger, ouvrir `POST /auth/connexion`, choisir **Try it out**, saisir les données suivantes puis **Execute**.

```json
{"contact":"eleve1@demo.test","motDePasse":"DemoEdu!26"}
```

Copier uniquement la valeur de `accessToken` dans **Authorize**. Le champ `refreshToken` sert au renouvellement de session. Les comptes de ce guide sont fictifs.

| Action | Résultat à expliquer |
|---|---|
| `GET /moi` | Le JWT identifie l’élève 101. |
| `GET /moi/forfait` | Le solde initial est de 120 minutes. |
| `GET /creneaux?moniteurId=201&dureeMinutes=60` | Le créneau 501 est proposé à J+3. |
| `POST /lecons` avec la demande ci-dessous | HTTP 201. Une leçon confirmée, 60 minutes restantes. |
| Envoyer la même demande une seconde fois | HTTP 200. Même ID de leçon, toujours 60 minutes. |
| Se connecter avec `eleve2@demo.test` et essayer le créneau 502 | HTTP 409. Même véhicule, même heure, autre moniteur. Le second élève garde 120 minutes. |
| `GET /statistiques` avec le jeton élève | HTTP 403. Le serveur vérifie le rôle. |
| Revenir au premier élève puis `POST /lecons/{id}/annulation` | Le créneau à J+3 est libéré et le solde revient à 120 minutes. |

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"demo-a-01"}
```

Pour le deuxième élève, utiliser `502`, `202`, `301`, `60` et `demo-b-01`. Les deux demandes du tableau sont successives. Le test Java lance aussi des demandes simultanées.

## 3. Comprendre le code en suivant une seule requête

Commencer par [ReservationController](../../backend/src/main/java/ma/ensmr/edudrive/planning/ReservationController.java). Le contrôleur reçoit le JSON, vérifie les champs avec `@Valid` et prend l’identifiant de l’élève depuis le JWT. Un élève ne peut pas choisir le compte à débiter.

Ensuite, lire [ReservationService](../../backend/src/main/java/ma/ensmr/edudrive/planning/ReservationService.java), méthode `reserver`. Elle vérifie le créneau et l’identifiant d’opération, le délai, les conflits, la validité et le solde du forfait. Le calcul se fait en minutes. Une confirmation de 60 minutes sur un forfait de 120 laisse 60.

Enfin, lire [PlanningH2](../../backend/src/main/java/ma/ensmr/edudrive/planning/PlanningH2.java) et [le script SQL](../../backend/src/main/resources/p1-demo.sql). La méthode `verrouiller` utilise `SELECT ... FOR UPDATE` sur une ligne de démonstration. Le deuxième appel attend la fin du premier puis relit les réservations. Avec `@Transactional`, l’écriture de la leçon et celle du débit sont dans la même transaction. Une exception d’exécution provoque leur annulation ensemble.

```mermaid
sequenceDiagram
    participant A as Élève A
    participant B as Élève B
    participant S as ReservationService
    participant D as H2
    A->>S: POST /lecons (501)
    S->>D: Verrouiller et vérifier le véhicule 301
    B->>S: POST /lecons (502)
    S->>D: Confirmer et débiter 60 minutes
    D-->>S: Commit et libération du verrou
    S-->>A: 201, solde 60
    S->>D: Relire les disponibilités pour B
    D-->>S: Véhicule occupé
    S-->>B: 409, aucun débit
```

**Question du professeur.** Pourquoi vérifier les créneaux une deuxième fois au moment de réserver ? Entre l’affichage et le clic, un autre élève peut prendre la voiture. Le serveur doit vérifier les trois ressources à l’intérieur de la transaction.

**Question du professeur.** Comment distinguer un doublon d’un conflit ? Un envoi répété avec le même `operationId` et les mêmes données retrouve la leçon existante. Deux demandes différentes qui se chevauchent sont comparées par élève, moniteur et véhicule. Une séance de 10 h à 11 h permet une autre séance à 11 h.

### Diagramme de classes et choix de conception

```mermaid
classDiagram
    class ReservationController {
        +reserver(jwt, demande)
        +annuler(jwt, id)
    }
    class ReservationService {
        +reserver(eleve, demande)
        +annuler(eleve, id)
    }
    class Planning {
        <<interface>>
        +verrouiller()
        +parOperation(eleve, operationId)
        +confirmer(eleve, creneau, operationId)
        +mouvement(eleve, lecon, minutes)
    }
    class PlanningH2 {
        +verrouiller()
        +confirmer(eleve, creneau, operationId)
        +mouvement(eleve, lecon, minutes)
    }
    class JdbcClient
    ReservationController --> ReservationService
    ReservationService --> Planning
    PlanningH2 ..|> Planning
    PlanningH2 --> JdbcClient
```

**Injection de dépendances.** Spring fournit le service au contrôleur par son constructeur. `ReservationService` dépend de l’interface `Planning`. P3 peut fournir un autre adaptateur qui respecte le contrat de persistance.

**Repository et DTO.** Le repository `PlanningH2` regroupe les requêtes SQL. Le DTO `Demande` décrit les champs acceptés à l’entrée et `Confirmation` les données publiques de sortie. Le choix du compte débité reste sous le contrôle du serveur.

## 4. Tester le moniteur et l’administrateur

La leçon 700 est déjà confirmée pour Lina, élève 104, avec le moniteur 202. Se connecter avec `moniteur2@demo.test` et le même mot de passe de démonstration. Envoyer `POST /lecons/700/demarrage`, puis `POST /lecons/700/fin` et enfin `POST /lecons/700/evaluations` avec ce JSON.

```json
{"competence":"Freinage","niveau":4,"commentaire":"Freinage progressif"}
```

Ouvrir `GET /eleves/104/livret`. Avec un niveau 5, la validation renvoie 400. Le compte `eleve3@demo.test` consulte ce livret. Un autre élève reçoit 403.

L’administrateur de démonstration est préenregistré avec un secret TOTP fourni par la variable d’environnement `EDUDRIVE_TOTP_SECRET` au démarrage. Pour le tester avec une application d’authentification, générer un secret local de 20 octets en Base32, l’ajouter manuellement à l’application et lancer le serveur depuis le même terminal. Exemple avec Python installé sous Windows.

```powershell
$env:EDUDRIVE_TOTP_SECRET = python -c "import base64,secrets; print(base64.b32encode(secrets.token_bytes(20)).decode())"
$env:EDUDRIVE_TOTP_SECRET
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=p1"
```

Dans l’application, sélectionner un code à six chiffres qui change toutes les 30 secondes. Garder le secret local. La connexion de `admin@demo.test` donne un défi HTTP 202 valable deux minutes. Envoyer son `defiId` et le code courant à `POST /auth/totp` pour obtenir les jetons. Sans secret configuré, la connexion administrateur renvoie 503. Le test automatisé fournit son propre secret fictif.

## 5. Inscrire un élève et lui attribuer un forfait

Avec le profil `p1`, ouvrir `POST /auth/inscription` dans Swagger. Utiliser une adresse fictive et un mot de passe qui respecte la politique de l’école.

```json
{"contact":"nadia@demo.test","nom":"Nadia","motDePasse":"DemoEdu!26"}
```

1. La réponse 201 contient `expiresIn: 600`. Chercher le code d’activation dans le terminal de l’API. Le profil de démonstration simule ici le message que l’élève recevrait par SMS ou e-mail.
2. Avant l’activation, la connexion retourne 401. Envoyer `POST /auth/activation` avec le contact et le code en chaîne de six chiffres. Un succès donne 204. Un second envoi du même code donne 401.
3. Se connecter et noter l’ID dans `GET /moi`. Le nouvel élève n’a pas encore de forfait. Utiliser le jeton de `secretaire@demo.test` pour appeler `POST /eleves/{id}/forfait` avec `{"modeleId":1}`.
4. Revenir au jeton de l’élève et lire `GET /moi/forfait`. Le modèle 1 fournit 120 minutes, un examen blanc et 60 jours de validité. Le [contrat](Contrat-P1.md) décrit aussi la récupération du mot de passe.

Dans [InscriptionService](../../backend/src/main/java/ma/ensmr/edudrive/auth/InscriptionService.java), suivre la normalisation du contact, le hachage BCrypt, puis la consommation du code. [ForfaitService](../../backend/src/main/java/ma/ensmr/edudrive/planning/ForfaitService.java) copie les valeurs du modèle au moment de l’attribution. Ainsi, une modification ultérieure du modèle ne change pas les heures déjà attribuées.

### Tester le lien de récupération C03

Dans Swagger, appeler `POST /auth/mot-de-passe/oublie` avec `{"contact":"eleve1@demo.test"}`. La réponse 202 ne révèle aucun code. Ouvrir le lien de la console sur le PC du serveur. Choisir un nouveau mot de passe et vérifier la connexion. Rouvrir le lien d’origine et tenter une deuxième validation pour vérifier le refus. Redémarrer le serveur pour retrouver les comptes initiaux avant les essais Postman.

### Configurer les services externes du profil p1

Configurer les variables dans l’environnement du processus Java avant le démarrage. Utiliser des comptes de test. La configuration par défaut conserve les messages en console.

| Variable | Rôle |
|---|---|
| EDUDRIVE_GOOGLE_CLIENT_ID | Audience du client serveur Google utilisée aussi par le frontend pour demander son ID token. |
| EDUDRIVE_SMTP | Mettre à true pour activer les courriels. Sur PostgreSQL, configurer Twilio pour les SMS. |
| EDUDRIVE_EXPEDITEUR | Adresse vérifiée auprès du fournisseur SMTP. |
| SPRING_MAIL_HOST et SPRING_MAIL_PORT | Hôte et port SMTP avec STARTTLS obligatoire, généralement 587. |
| SPRING_MAIL_USERNAME et SPRING_MAIL_PASSWORD | Identifiants SMTP à conserver hors du dépôt. |
| EDUDRIVE_PAGE_RECUPERATION | URL fixe de la page. Par défaut http://127.0.0.1:8080/recuperation.html sur le PC du serveur. Pour une autre machine, servir la page et l’API sur la même origine HTTPS. |

Le serveur attend la réponse SMTP avant de confirmer une demande de récupération. Une réponse 202 confirme sa prise en charge. En cas d’échec d’envoi, consulter le journal du serveur et demander un nouvel envoi. Les compteurs, les comptes et les liaisons Google de cette démo sont locaux au processus. Pour la version PostgreSQL, consulter le [guide de livraison](Livraison-P1.md).

Références pour l’oral : [Spring Security JWT Login](https://github.com/spring-projects/spring-security-samples/tree/main/servlet/spring-boot/java/jwt/login), [Spring Security OAuth2 Login](https://github.com/spring-projects/spring-security-samples/tree/main/servlet/spring-boot/java/oauth2/login) et [validation des ID tokens Google](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).

## 6. Expliquer une modification de planning

Sur une base neuve, exécuter la collection Postman jusqu’à **E33**. La leçon 501 a déjà été réservée et le solde de Sara est de 60 minutes. Le créneau 505 dure 30 minutes. Dans Swagger, utiliser l’ID de leçon renvoyé par la réservation.

| Action | Ce que l’on observe |
|---|---|
| Sara envoie `POST /lecons/{id}/modifications` avec `{"creneauId":505,"motif":"Séance plus courte"}` | La demande est `EN_ATTENTE`. Le planning et les 60 minutes restent inchangés. |
| La secrétaire consulte `GET /modifications` puis accepte via `POST /modifications/{id}/decision` | Utiliser l’ID de la demande et le corps `{"decision":"ACCEPTEE","reponse":"Créneau disponible"}`. |
| Sara consulte `GET /moi/forfait/mouvements` et `GET /moi/notifications` | Le report rend 30 minutes. Le solde passe à 90 et la notification indique le nouveau créneau. |
| Sara annule la séance à J+3 | Les 30 minutes de la nouvelle séance sont restituées. Le solde revient à 120. |

Dans [ModificationService](../../backend/src/main/java/ma/ensmr/edudrive/planning/ModificationService.java), lire `demander` puis `appliquer`. La méthode `appliquer` vérifie la cible sous verrou. Le déplacement, la différence de minutes et la notification sont enregistrés dans la même transaction.

**Question du professeur.** Pourquoi la secrétaire peut-elle recevoir un conflit lors de l’acceptation ? Un autre élève peut avoir réservé le créneau entre la demande et la décision. Le test `arbitrageEtConflitAuMomentDeLaDecision` confirme que le serveur renvoie 409, conserve la séance originale et laisse la demande en attente.

**Question du professeur.** Quelle différence entre `/report` et `/modifications` ? Le report demandé par l’élève est immédiat si la séance initiale est à au moins 24 h. À moins de 24 h, il passe en attente. Une demande explicite de modification passe toujours par le secrétariat.

## 7. Relire les tests avant le 31

Depuis `backend`, exécuter le test ciblé suivant.

```powershell
.\mvnw.cmd test "-Dtest=P1ApiTest#deuxConfirmationsConcurrentesUnSeulDebit"
```

Dans [P1ApiTest](../../backend/src/test/java/ma/ensmr/edudrive/P1ApiTest.java), la barrière synchronise deux appels HTTP. Les assertions vérifient les réponses 201 et 409 et les tables H2. La leçon 700 est un exemple préexistant. Les contrôles de la réservation portent sur les nouvelles lignes. [ReservationServiceTest](../../backend/src/test/java/ma/ensmr/edudrive/planning/ReservationServiceTest.java) vérifie la frontière entre 24 h et 23 h 59.

Le test `echecDuDebitAnnuleLaCreationDeLaLecon` provoque volontairement une erreur SQL après l’insertion de la leçon. Le journal affiche alors une erreur de persistance attendue. Le test vérifie HTTP 500, zéro nouvelle leçon pour l’élève 101 et un solde intact de 120 minutes. La contrainte temporaire est retirée à la fin du test.

| Jour | Travail à faire avec le groupe | Preuve à garder |
|---|---|---|
| 29 décembre | Rejouer la connexion, la réservation et le conflit. Envoyer le contrat aux trois membres. | Réponses 201, 409 et soldes des deux élèves. |
| 30 décembre | Raccorder P2 et P4 au profil local. Valider avec P3 les méthodes de persistance et le modèle de concurrence. | Même ID affiché dans les plannings. Décisions de mapping consignées. |
| 31 décembre | Rejouer les tests sur la base commune si elle est prête. Montrer l’évaluation et expliquer le code. | Rapport Maven, capture Swagger et résultat du test concurrent avec le moteur réellement utilisé. |

**État vérifié le 29 décembre.** 21 tests Maven réussis, dont 19 tests HTTP du profil `p1`, un test du prototype et un test de frontière horaire. Les 37 requêtes de la collection ont aussi été rejouées avec un vérificateur local et 52 assertions réussies. Ces preuves concernent H2.

## 8. Ressources pour apprendre avec un projet voisin

1. Tutoriel vidéo en français de Lionel sur une réservation de bus. Suivre les passages Spring Boot, PostgreSQL, endpoints et Swagger. Comparer un trajet à un créneau et un ticket à une leçon confirmée. [Vidéo](https://www.youtube.com/watch?v=C53eMpre9iA)
2. Projet de location de voitures. Lire les sections *Reservations* et *Notable Architecture Patterns*. Comparer la consultation des réservations du client à `GET /lecons` et le contrôle d’accès aux routes de gestion. Le projet utilise un cookie JWT et EduDrive envoie un jeton Bearer. [Code et explications](https://github.com/RRimeKS/Java-Spring-Boot-Car-Rental/blob/main/README.md)
3. Tutoriel officiel Spring. Lire *The Story so Far* puis *HTTP is the Platform*. Repérer l’équivalent de `LeconRepository` et `LeconController` dans le premier prototype. [Building REST services with Spring](https://spring.io/guides/tutorials/rest/)
4. Documentation Spring Security. Suivre le trajet du jeton depuis l’en-tête Bearer jusqu’à la validation et aux autorités. Comparer avec `ConfigurationSecurite` et `Jetons`. [JWT Resource Server](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)

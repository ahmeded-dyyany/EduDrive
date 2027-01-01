# EduDrive — Contrat d’intégration P1

Ce document décrit les routes du profil `p1` disponibles pour les essais locaux. Le [guide de démarrage](Guide-P1.md) explique comment lancer le serveur. Le [contrat de l’équipe](../equipe-par-couche/Contrat.md) couvre aussi les fonctions prévues pour la suite.

## P2 et P4 · Tester la connexion

Depuis le PC, utiliser `http://127.0.0.1:8080`. Depuis l’émulateur Android sur ce PC, utiliser `http://10.0.2.2:8080`. Les routes protégées attendent `Authorization: Bearer <accessToken>`. Les POST avec corps utilisent `Content-Type: application/json`.

| Contact fictif | ID | Rôle | Utilité |
|---|---:|---|---|
| eleve1@demo.test | 101 | ELEVE | Réservation 501 et solde de 120 minutes |
| eleve2@demo.test | 102 | ELEVE | Conflit 502 et solde de 120 minutes |
| eleve3@demo.test | 104 | ELEVE | Livret de la séance 700 |
| moniteur1@demo.test | 201 | MONITEUR | Planning de la réservation 501 |
| moniteur2@demo.test | 202 | MONITEUR | Séance 700 et évaluation |
| secretaire@demo.test | 401 | SECRETAIRE | Planning global, soldes et véhicules |
| admin@demo.test | 402 | ADMINISTRATEUR | Statistiques après TOTP |

Le mot de passe local est `DemoEdu!26` pour tous ces comptes. `suspendu@demo.test` permet d’essayer la réponse 401.

**POST /auth/connexion** accepte `{"contact":"eleve1@demo.test","motDePasse":"DemoEdu!26"}`. Réponse HTTP 200, avec valeurs factices pour les jetons.

```json
{"accessToken":"<JWT accès>","refreshToken":"<JWT renouvellement>","expiresIn":900,"id":101,"role":"ELEVE"}
```

Pour l’administrateur, la première réponse est HTTP 202 avec `{"defiId":"<identifiant>","etape":"TOTP","expiresIn":120}`. P2 ouvre l’écran de P4. Envoyer `{"defiId":"<identifiant>","code":"123456"}` à `POST /auth/totp` en remplaçant le code par celui du téléphone. La réponse de succès a le format HTTP 200 ci-dessus. La configuration du secret local est décrite dans le guide.

- `POST /auth/renouvellement` reçoit `{"refreshToken":"<JWT renouvellement>"}`. Remplacer les deux jetons à la réception. L’ancien jeton de renouvellement est consommé.
- `GET /moi` renvoie `{"id":101,"role":"ELEVE"}`.
- `POST /auth/deconnexion` renvoie HTTP 204 sans corps et ferme la session. Les jetons de la session sont ensuite refusés.

## C04 · Lier Google et se connecter

P2 récupère un ID token Google pour le client serveur configuré par P1. Sur une session EduDrive ouverte, demander à l'utilisateur de confirmer la liaison et de saisir son mot de passe EduDrive.

| Opération | Entrée | Résultat |
|---|---|---|
| POST /moi/google | Bearer EduDrive et JSON avec `idToken` et `motDePasse` | 204, y compris pour la même liaison répétée. 409 si l’un des comptes est déjà associé à un autre. |
| POST /auth/google | JSON avec `idToken` | Même réponse que /auth/connexion. 200 ou 202 pour le défi TOTP administrateur. |

La signature Google, l’émetteur HTTPS, les dates, l’audience unique et le sujet sont contrôlés. Le lien utilise le sujet Google (`sub`). Le rôle provient du compte EduDrive. Pour un jeton refusé ou une identité non liée, 401. En l’absence de configuration, 503. P3 doit conserver deux contraintes d’unicité sur la liaison, par identité Google et par compte EduDrive. Pour la démo, elle disparaît au redémarrage.

## P2 · Inscription et récupération du compte

Les routes suivantes sont publiques. Envoyer les codes comme chaînes de six chiffres pour conserver les zéros initiaux. Par défaut, le serveur affiche le code dans la console. Avec SMTP activé, les destinataires e-mail le reçoivent par courriel. Le mobile reçoit uniquement la durée de validité.

| ID | Route | Corps JSON d’exemple | Succès |
|---|---|---|---|
| E01 | `POST /auth/inscription` | `{"nom":"Nadia","contact":"nadia@demo.test","motDePasse":"DemoEdu!26"}` | 201 et `{"expiresIn":600}` |
| E02 | `POST /auth/activation` | `{"contact":"nadia@demo.test","code":"123456"}` | 204 |
| E02 | `POST /auth/activation/renvoi` | `{"contact":"nadia@demo.test"}` | 202 et durée |
| C03 | `POST /auth/mot-de-passe/oublie` | `{"contact":"nadia@demo.test"}` | 202 et durée, même pour une adresse inconnue |
| C03 | `POST /auth/mot-de-passe/reinitialisation` | `{"contact":"nadia@demo.test","code":"123456","motDePasse":"Autre!2026"}` | 204 et fermeture des sessions du compte |

Le téléphone marocain `06 00 00 00 01` est normalisé en `+212600000001`. La récupération du mot de passe utilise l’e-mail. Le mot de passe exige huit caractères au minimum, une majuscule, un chiffre et un caractère spécial, avec une limite de 72 octets UTF-8. Contact déjà pris → 409. Un code expiré, consommé ou bloqué après cinq erreurs donne 401. Un renvoi remplace le code précédent.

Pour C03, le message contient aussi un lien à usage unique. La page de récupération lit le fragment, l’efface de la barre d’adresse, puis envoie le jeton de 43 caractères dans le champ `code` à la validation du formulaire. Le code mobile et le lien expirent ensemble après 10 minutes, un nouvel envoi ou la première réussite. Le changement ferme toutes les sessions du compte.

Dans une fenêtre de cinq minutes, le profil local accepte par contact trois demandes de renvoi ou de récupération, cinq essais de connexion et cinq essais de second facteur par compte. Un succès efface le compteur du facteur validé. Le défi TOTP reste limité à trois essais par défi. En cas de HTTP 429, afficher le message et laisser l’utilisateur réessayer ultérieurement.

## P2 · Réserver et lire le planning

La [fiche planning et examens](Planning-P1.md) complète ce contrat pour la publication, les congés, la réaffectation, la synchronisation, les évaluations, le suivi GPS et les examens.

`GET /creneaux` accepte les filtres facultatifs `date`, `moniteurId`, `type` et `dureeMinutes`. Les horaires sont exprimés selon l’heure locale de l’école, zone `Africa/Casablanca`. Pour les dates, utiliser `yyyy-MM-dd`. Les exemples datés sont illustratifs. Les créneaux 501 et 502 sont générés à J+3.

```json
[{"id":501,"debut":"2027-01-01T10:00:00","dureeMinutes":60,"type":"Circuit","moniteurId":201,"vehiculeId":301,"lieu":"Circuit A","disponible":true}]
```

`GET /moi/forfait` renvoie `{"eleveId":101,"soldeMinutes":120,"finValidite":"2027-02-27","minutesInitiales":120,"examensBlancs":1}` sur le jeu initial du 29 décembre. Pour un nouveau compte, attendre l’attribution par le secrétariat. Le code `FORFAIT_ABSENT` correspond à HTTP 422.

`POST /lecons` attend les cinq champs suivants. L’élève est identifié par le JWT. Générer un `operationId` unique pour chaque intention de réservation. Conserver cette valeur en cas de coupure et de nouvel envoi.

```json
{"creneauId":501,"moniteurId":201,"vehiculeId":301,"dureeMinutes":60,"operationId":"demo-a-01"}
```

Réponse 201 à la création. Un envoi identique renvoie 200 avec le même ID, le statut actuel et le solde courant. Après un conflit, recharger les créneaux avant de proposer une autre place.

```json
{"id":701,"statut":"CONFIRMEE","dureeMinutes":60,"soldeMinutes":60}
```

`POST /lecons/701/annulation` sans corps renvoie par exemple `{"id":701,"statut":"ANNULEE","remboursementMinutes":60,"soldeMinutes":120}`. Le remboursement est de 0 minute à moins de 24 h pour une annulation ordinaire.

## P2 et P4 · Une même leçon dans trois espaces

`GET /lecons` retourne un tableau trié par heure de début. Les filtres `date`, `moniteurId` et `vehiculeId` sont facultatifs. L’élève voit ses propres leçons, le moniteur celles qui lui sont affectées et le secrétaire le calendrier global. Sur un tableau vide, afficher l’état « aucune leçon ».

Le champ `id` identifie la leçon. Le champ `creneauId` identifie son créneau courant et change après un report ou une réaffectation. Pour réaffecter la leçon 701, lire les choix par `GET /lecons/701/remplacements`. Envoyer ensuite à `POST /lecons/701/reaffectation` le corps `{"initialId":501,"creneauId":1001,"motif":"Remplacement du moniteur"}`. Dans cet exemple, 501 est le créneau lu dans le planning et 1001 le créneau de remplacement sélectionné.

```json
[{
  "id":701,"creneauId":501,"type":"Circuit","debut":"2027-01-01T10:00:00","dureeMinutes":60,
  "statut":"CONFIRMEE","eleveId":101,"eleve":"Sara","moniteurId":201,"moniteur":"Amine",
  "vehiculeId":301,"lieu":"Circuit A","debutReel":null,"finReelle":null,"dureeReelleMinutes":null
}]
```

Pour la séance du jour 700, le moniteur 202 appelle `POST /lecons/700/demarrage` puis `POST /lecons/700/fin`. Chaque action renvoie la leçon actualisée. L’action `POST /lecons/700/absence` constitue une alternative au démarrage. Avec une leçon terminée, `POST /lecons/700/evaluations` accepte `{"competence":"Freinage","niveau":4,"commentaire":"Freinage progressif"}`. La réponse HTTP 201 ajoute `leconId`. `GET /eleves/104/livret` renvoie un tableau de ces évaluations.

| Route de gestion | Rôle | Réponse du jeu de démonstration |
|---|---|---|
| `GET /eleves/soldes` | SECRETAIRE | Tableau de forfaits avec `eleveId`, `soldeMinutes`, `finValidite`. |
| `GET /vehicules/disponibles` | SECRETAIRE | Tableau de véhicules en état de service, par exemple `[{"id":301,"immatriculation":"DEMO-01"}]`. La disponibilité horaire se vérifie au moment de la réservation. |
| `GET /statistiques?debut=2026-12-29&fin=2027-01-01` | ADMINISTRATEUR | Compteurs sur la période inclusive. Exemple après réservation de 501 et avant démarrage de 700. `{"lecons":2,"confirmees":2,"enCours":0,"terminees":0,"annulees":0,"absences":0}` |

## P2 et P4 · Report, arbitrage et notifications

| ID | Route et rôle | Corps ou résultat |
|---|---|---|
| E08 | `POST /lecons/{id}/report` · élève | `{"creneauId":505,"motif":"Séance plus courte"}`. Réponse 201 avec `ACCEPTEE` si la séance initiale commence dans au moins 24 h, sinon `EN_ATTENTE`. |
| E33, M05 | `POST /lecons/{id}/modifications` · élève ou moniteur affecté | Même corps. Réponse 201 avec `EN_ATTENTE`. Une seule demande ouverte par leçon. |
| E10, S13 | `GET /modifications` et `GET /modifications/{id}` | Le demandeur consulte ses demandes. La secrétaire voit toutes les demandes. Utiliser l’ID de demande pour le suivi. |
| S13 | `POST /modifications/{id}/decision` · secrétaire | `{"decision":"ACCEPTEE","reponse":"Créneau disponible"}` ou `{"decision":"REFUSEE","reponse":"Créneau pris"}`. |
| S13 | Même route · secrétaire | `{"decision":"PROPOSEE","creneauId":506,"reponse":"Disponible à midi"}` pour une contre-proposition. |
| E10, M05 | `POST /modifications/{id}/reponse` · auteur | `{"accepter":true}` ou `{"accepter":false}` après une contre-proposition. |
| E27 | `GET /moi/notifications` | Tableau de `id`, `leconId`, `message`, `dateEnvoi`, du plus récent au plus ancien. |
| E09 | `POST /lecons/{id}/annulation-exceptionnelle` · secrétaire | `{"motif":"METEO"}` ou `{"motif":"PANNE_AUTO_ECOLE"}` pour restituer les minutes même à moins de 24 h. |

Exemple de demande créée avant la décision.

```json
{"id":1,"leconId":701,"auteurId":101,"initialId":501,"cibleId":505,"motif":"Séance plus courte","statut":"EN_ATTENTE","reponse":null,"decideurId":null,"creeLe":"2026-12-29T20:00:00"}
```

À la confirmation, le serveur vérifie à nouveau le créneau et le forfait. Un conflit renvoie 409 et laisse la demande ouverte. La leçon conserve son ID. La durée du créneau initial est créditée dans le calcul du nouveau solde. L’annulation d’une leçon clôt les demandes ouvertes.

## P4 · Forfaits et dérogations

| ID | Route secrétaire | Exemple |
|---|---|---|
| S05 | `GET /forfaits/modeles` | Modèle 1, 120 min, 1 examen blanc, 60 jours. Modèle 2, 1 200 min, 3 examens blancs, 180 jours. |
| S05 | `POST /eleves/{id}/forfait` | `{"modeleId":1}` → 201. Le serveur copie les paramètres du modèle. Une seconde attribution renvoie 409. |
| S06 | `POST /eleves/{id}/forfait/prolongation` | `{"finValidite":"2027-06-30","motif":"Congé"}` → 200 si la date prolonge la validité. |
| S07 | `POST /eleves/{id}/forfait/ajustements` | `{"minutes":30,"motif":"Correction"}` → 200. Une variation négative ordinaire ne peut pas créer un découvert. |
| S07 | `GET /eleves/{id}/forfait/mouvements` | Historique de l’élève, du plus récent au plus ancien. Droit `FORFAITS` du secrétariat exigé. |
| S08 | `POST /eleves/101/derogations` | `{"creneauId":506,"operationId":"demo-90","motif":"Accord exceptionnel"}` → 201 avec `manqueMinutes`. |
| S09 | `GET /eleves/soldes?epuises=true&echeance=2027-03-01` | Filtres facultatifs, cumulables. `epuises=true` sélectionne les soldes inférieurs ou égaux à zéro. |

La dérogation seule ne réserve rien. L’élève renvoie la même opération à `POST /lecons`. La décision couvre uniquement cet élève, ce créneau et cet identifiant. Le manque ne peut pas dépasser le montant autorisé. Exemple avec 60 minutes restantes et une leçon de 90 minutes, le solde résultant est **−30**. Ce choix de représentation du découvert est à valider avec l’équipe.

**E24** · `GET /moi/forfait/mouvements` donne à l’élève son historique du plus récent au plus ancien. Les champs sont `leconId`, `nature`, `minutes`, `dateMouvement`, `auteurId` et `motif`. Un ajustement ou une prolongation peut avoir `leconId: null`. Un montant positif est un crédit et un montant négatif un débit. L’attribution initiale et la prolongation sont tracées avec une variation de zéro.

Le secrétariat reçoit le même format avec `GET /eleves/101/forfait/mouvements`. La réponse est `[]` pour un forfait sans mouvement, HTTP 404 si le forfait est absent et HTTP 403 si l’accès est interdit. Chaque lecture autorisée est journalisée sous `LECTURE_FORFAIT`.

### Erreurs communes

```json
{"code":"VEHICULE_OCCUPE","message":"Le véhicule est déjà réservé sur cette plage.","champ":"vehiculeId"}
```

| HTTP | Que faire dans Flutter |
|---|---|
| 400 | Montrer la saisie à corriger. `champ` peut être nul. |
| 401 | Renouveler une fois si la session le permet, puis demander une nouvelle connexion en cas d’échec. |
| 403 | Afficher un refus d’accès. |
| 404 | Actualiser la ressource. |
| 409 | Afficher le message de conflit puis recharger l’état. |
| 422 | Expliquer la règle métier, par exemple un solde insuffisant ou une réservation trop proche. |
| 500 | Signaler une erreur serveur. Si la réponse est incertaine, garder le même identifiant d’opération pour une nouvelle tentative. |
| 503 | Signaler une configuration TOTP manquante au responsable de la démo. |

## P3 · Persistance et intégration

Le [guide de livraison](Livraison-P1.md) détaille le contrat PostgreSQL actuel et les nouvelles routes. Les besoins ci-dessous décrivent le travail d’intégration initial.

Les interfaces [Comptes](../../backend/src/main/java/ma/ensmr/edudrive/auth/Comptes.java) et [Planning](../../backend/src/main/java/ma/ensmr/edudrive/planning/Planning.java) donnent les signatures utilisées par le service. Les classes `ComptesDemo` et `PlanningH2` fournissent les données locales. Les tables `p1_*` servent uniquement à la démonstration. Les entités et repositories JPA définitifs relèvent de P3.

| Besoin | Accord à trouver avec P3 |
|---|---|
| Comptes | Lire par contact normalisé ou ID, avec compte actif, rôle et hachage BCrypt. Définir les liens entre compte, élève et moniteur. |
| Planning | Prévoir les recherches par titulaire et période, les créneaux validés et les véhicules affectables. Remplacer les lectures globales du prototype par des requêtes ciblées. |
| Transaction E06 | Verrouiller les ressources dans un ordre déterministe. Empêcher les chevauchements sur les intervalles actifs et rendre unique le couple élève et opération. P1 conserve la transaction métier et traduit les conflits en HTTP 409. |
| Forfait | Vérifier le solde et la date de validité sous verrou. Conserver les ajustements, les décisions de dérogation et les variations de durée par report. |
| Report | Garder le créneau initial de l’opération distinct du créneau courant. Lier la demande, les mouvements et les notifications à la transaction du report. |
| Évaluation | Conserver le lien avec le référentiel, le niveau de 0 à 4 et l’unicité par leçon et compétence. |
| Intégration | Rejouer le test concurrent avec PostgreSQL et contrôler les écritures. Utiliser des secrets de session et TOTP propres à l’environnement cible. |

## Limites de cette première version

Les comptes et les sessions de démonstration sont en mémoire. Le profil local utilise une clé JWT éphémère, un secret TOTP préconfiguré et un verrou global H2. Le secrétariat peut compléter les créneaux initiaux. Le délai de deux jours est calculé à partir de l’heure locale de l’école et la durée vient du créneau enregistré.

Le profil PostgreSQL ajoute le flux SSE et le stockage des pièces et des bilans signés. Les SMS et le push utilisent des fournisseurs configurables. Cinq permissions du secrétariat sont configurables. L’enrôlement TOTP individuel reste à intégrer.

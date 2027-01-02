# Mon oral — P2, application Flutter

## Mon travail en une minute

J'ai fait l'application mobile commune, l'inscription, la connexion, l'espace élève et l'espace moniteur. L'application affiche et envoie. Le serveur de P1 décide : droits, conflits et solde.

## Comment le code est rangé

Dans chaque dossier (`eleve`, `moniteur`, `livret`, `connexion`), il y a trois parties.

| Partie | Rôle | Exemple |
|---|---|---|
| `domain` | Les objets et la liste des actions possibles | `Forfait`, `DepotEleve` |
| `data` | Aller chercher les données | `EleveApi` (vrai serveur), `EleveFaux` (fausses données) |
| `presentation` | Les écrans | `ConfirmationPage` |

Les écrans connaissent seulement `DepotEleve`. Ils ne savent pas si les données sont vraies ou fausses. C'est `services.dart` qui choisit.

Les fichiers à savoir ouvrir :

- `app.dart` : les routes, la session en cours et la déconnexion.
- `commun/data/client_api.dart` : le seul fichier qui parle HTTP.
- `commun/presentation/composants.dart` : `Chargeur` montre chargement, vide, erreur ou succès.
- `eleve/presentation/confirmation_page.dart` : la réservation et le conflit.
- `eleve/presentation/annulation_page.dart` et `report_page.dart` : annuler ou déplacer une leçon.
- `connexion/presentation/` : connexion, inscription, activation et mot de passe oublié.

## Le parcours d'une réservation

1. **Accueil.** `GET /moi/forfait` donne 120 minutes et `GET /lecons` mes leçons.
2. **Créneaux.** `GET /creneaux` donne les places libres.
3. **Confirmation.** J'appuie sur « Confirmer ». L'application crée un `operationId` et envoie `POST /lecons`. Le bouton se bloque pendant l'attente.
4. **Résultat.** Le serveur répond 201 avec `soldeMinutes: 60`. C'est ce nombre que j'affiche.

Si la place est prise, le serveur répond 409. L'application montre le message, recharge les créneaux et le solde, puis propose un autre créneau. Rien n'est débité.

Si le réseau coupe, on ne sait pas si la leçon est créée. L'application garde le même `operationId`. En réessayant, le serveur reconnaît la demande et renvoie la même leçon, sans second débit.

## Annuler ou reporter une leçon

**Annuler.** L'application demande d'abord au serveur ce qui sera rendu (`GET /lecons/{id}/annulation`). Si c'est 0, la leçon est à moins de 24 h et j'affiche un avertissement. L'élève confirme, l'application envoie le `POST` et affiche le solde de la réponse.

**Reporter.** L'élève choisit un créneau et écrit un motif. À 24 h ou plus, le serveur répond `ACCEPTEE`. À moins de 24 h, il répond `EN_ATTENTE` : la leçon garde sa date et le secrétariat décide. « Mes demandes » montre le résultat.

## 20 questions possibles

**1. Quand affichez-vous « Leçon confirmée » ?**
Seulement après la réponse de succès du serveur. L'écran de résultat a besoin de cette réponse pour s'ouvrir.

**2. Pourquoi ne pas calculer 120 − 60 dans l'application ?**
Le solde peut changer ailleurs, par exemple au secrétariat. Un seul endroit doit calculer : le serveur.

**3. À quoi sert l'`operationId` ?**
C'est le numéro de ma demande. Si je l'envoie deux fois, le serveur comprend que c'est la même et ne débite qu'une fois.

**4. Quand change-t-il ?**
Après un succès ou un conflit. Après une coupure ou une erreur 500, il reste le même.

**5. Pourquoi un 409 alors que le créneau était affiché libre ?**
Entre l'affichage et le clic, un autre élève a pu réserver. Les créneaux 501 et 502 utilisent la même voiture à la même heure.

**6. Qui empêche la double réservation ?**
Le serveur, avec une transaction et un verrou. Mon application ne fait qu'afficher le refus.

**7. Que se passe-t-il sur une erreur 401 ?**
Le jeton d'accès dure 15 minutes. L'application le renouvelle une seule fois et refait la requête. Si c'est refusé, elle revient à la connexion.

**8. Et si deux requêtes reçoivent 401 en même temps ?**
Le jeton de renouvellement ne sert qu'une fois. Les deux requêtes attendent donc le même renouvellement (`_renouvellement` dans `client_api.dart`).

**9. Où sont gardés les jetons ?**
Dans `flutter_secure_storage`, qui les chiffre avec Android. Le mot de passe n'est jamais gardé.

**10. Pourquoi ne peut-on pas revenir en arrière après la déconnexion ?**
`pushNamedAndRemoveUntil` efface toutes les pages. En plus, chaque route privée vérifie la session et le rôle.

**11. Cette vérification du rôle suffit-elle pour la sécurité ?**
Non, elle sert au confort. La vraie sécurité est sur le serveur, qui répond 403.

**12. Pourquoi des fausses données ?**
Pour avancer et tester sans attendre le serveur. Un bandeau jaune les signale toujours à l'écran.

**13. Quelle différence entre 0 et 5 dans une évaluation ?**
0 veut dire « non abordé » et c'est accepté. 5 n'existe pas : l'écran ne le propose pas et le serveur répond 400.

**14. Comment avez-vous testé ?**
Des tests automatiques sur les écrans, des tests des mêmes classes avec le vrai serveur de P1, puis les parcours sur l'émulateur. Le détail est dans `SUIVI.md`.

**15. Que faudrait-il améliorer ?**
Passer en HTTPS, signer l'APK avec notre propre clé et garder l'`operationId` même si l'application est fermée.

**16. Comment l'application sait-elle qu'on est à moins de 24 h ?**
Elle ne le calcule pas. L'heure du téléphone peut être fausse. Le serveur répond « 0 minute rendue » et j'affiche l'avertissement.

**17. Où est le code d'activation ?**
Le serveur l'envoie par e-mail, ou l'écrit dans sa console pour la démo. L'application ne le reçoit jamais dans la réponse : sinon, il ne prouverait rien.

**18. Pourquoi dire « Si un compte existe » pour le mot de passe oublié ?**
Pour ne pas révéler qui est inscrit. Le serveur répond pareil pour une adresse inconnue.

**19. Et si le réseau coupe pendant une annulation ?**
L'application ne dit pas « annulée ». Elle demande de vérifier dans « Mes leçons ». Si l'annulation était passée, le serveur refuse la seconde avec 409, donc rien n'est rendu deux fois.

**20. Que fait l'élève si le secrétariat propose un autre créneau ?**
La demande affiche « Autre créneau proposé » avec deux boutons, Accepter et Refuser. Le serveur revérifie la place avant de déplacer la leçon.

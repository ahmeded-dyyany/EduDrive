# Modèle logique

La réservation matérialise la leçon de P1. Le livret se lit dans les évaluations. L'élève porte son dossier et chaque pièce est un document. Une clé partagée relie les profils à leur compte.

## Clés composées et dépendances

| Relation | Clé ou règle |
|---|---|
| utilisateur_role, permission_role | Paires compte et rôle, puis rôle et permission |
| habilitation, duree_autorisee | Moniteur et catégorie, type de leçon et minutes |
| derogation | Clé élève et opération. La décision précise le créneau, le manque, le motif et le secrétaire |
| reservation | Unicité élève et opération. L'origine reste stable. Le créneau courant peut changer |
| mouvement | Le couple leçon et élève référence la même réservation. Unicité leçon et nature |
| modification | Identifiant propre, deux clés de créneau et deux comptes pour auteur et décideur |
| evaluation | Une ligne par leçon et compétence. Le domaine dépend de la compétence |
| attente, reponse | Unicité élève et créneau, puis examen et question pour les réponses |
| suivi, position_gps | Suivi identifié par la leçon. Point identifié par leçon et instant |
| preference, badge, synchronisation | Compte et canal, élève et code, utilisateur et opération |
| identite_externe | Fournisseur et sujet identifient un compte |

Les minutes initiales, les examens inclus et la date de validité sont copiés lors de l'attribution. L'historique du modèle peut évoluer par ajout d'une version. Le solde stocké doit égaler les minutes initiales plus la somme des mouvements signés. [Contrôle SQL](Verification-P3.sql).

## Lecture des relations

Les 51 tables applicatives figurent dans les diagrammes, regroupées par domaine. PK et FK marquent aussi les membres des clés composées. UK marque les unicités simples. Les clés composées exactes, exclusions et index conditionnels figurent dans le [MPD](MPD.md). Les relations redondantes entre les mêmes tables distinguent une référence simple et un contrôle de cohérence composite. Une référence facultative porte la mention nullable. Le lien réservation vers mouvement accepte temporairement zéro écriture pendant la transaction. V4 impose le débit au commit.

## Comptes et accès

```mermaid
erDiagram
    utilisateur {
        bigint id PK
        varchar contact UK
        varchar nom
        varchar hachage
        boolean actif
        varchar role FK
        text photo "nullable"
        text adresse "nullable"
        timestamptz bloque_jusqua "nullable"
    }
    role ||--o{ utilisateur : role
    role {
        varchar nom PK
    }
    permission {
        text nom PK
    }
    utilisateur_role {
        bigint utilisateur_id PK, FK
        varchar role PK, FK
    }
    role ||--o{ utilisateur_role : role
    utilisateur ||--o{ utilisateur_role : utilisateur
    permission_role {
        text role PK, FK
        text permission PK, FK
    }
    permission ||--o{ permission_role : permission
    role ||--o{ permission_role : role
    session_compte {
        uuid id PK
        bigint utilisateur_id FK
        text empreinte UK
        timestamptz expiration
        timestamptz revoquee_le "nullable"
    }
    utilisateur ||--o{ session_compte : utilisateur
    verification {
        bigint id PK
        bigint utilisateur_id FK
        text usage_code
        text empreinte
        timestamptz expiration
        timestamptz utilise_le "nullable"
        integer essais
    }
    utilisateur ||--o{ verification : utilisateur
    second_facteur {
        bigint utilisateur_id PK, FK
        text reference_coffre
        timestamptz active_le "nullable"
    }
    utilisateur ||--o| second_facteur : utilisateur
    identite_externe {
        text fournisseur PK
        text sujet PK
        bigint utilisateur_id FK
    }
    utilisateur ||--o{ identite_externe : utilisateur
    demande_donnees {
        bigint id PK
        bigint utilisateur_id FK
        text action
        timestamptz demandee_le
        timestamptz traitee_le "nullable"
    }
    utilisateur ||--o{ demande_donnees : utilisateur
    audit {
        bigint id PK
        bigint auteur_id FK "nullable"
        text action
        bigint cible
        timestamptz instant
        text motif "nullable"
        inet ip "nullable"
        jsonb avant "nullable"
        jsonb apres "nullable"
    }
    utilisateur |o--o{ audit : auteur
```

## École et personnel

```mermaid
erDiagram
    auto_ecole {
        bigint id PK
        text nom
        text adresse
        jsonb horaires
    }
    lieu {
        varchar nom PK
        bigint ecole_id FK "nullable"
        integer capacite "nullable"
        text adresse "nullable"
    }
    auto_ecole |o--o{ lieu : ecole
    categorie_permis {
        varchar nom PK
    }
    type_lecon {
        varchar nom PK
        varchar categorie FK "nullable"
    }
    categorie_permis |o--o{ type_lecon : categorie
    duree_autorisee {
        varchar type_lecon PK, FK
        integer minutes PK
    }
    type_lecon ||--o{ duree_autorisee : type_lecon
    parametre {
        text cle PK
        jsonb valeur
        date effet
    }
    moniteur {
        bigint id PK, FK
        varchar role FK "nullable"
    }
    utilisateur ||--o| moniteur : id_role
    eleve {
        bigint id PK, FK
        varchar role FK "nullable"
        bigint referent_id FK "nullable"
        varchar categorie FK "nullable"
        date inscrit_le "nullable"
    }
    categorie_permis |o--o{ eleve : categorie
    utilisateur ||--o| eleve : id_role
    moniteur |o--o{ eleve : referent
    habilitation {
        bigint moniteur_id PK, FK
        text categorie PK, FK
    }
    categorie_permis ||--o{ habilitation : categorie
    moniteur ||--o{ habilitation : moniteur
    disponibilite {
        bigint id PK
        bigint moniteur_id FK
        timestamp debut
        timestamp fin
        text nature
        text statut
        bigint valideur_id FK "nullable"
        timestamptz decide_le "nullable"
    }
    moniteur ||--o{ disponibilite : moniteur
    utilisateur |o--o{ disponibilite : valideur
```

## Flotte et calendrier

```mermaid
erDiagram
    vehicule {
        bigint id PK
        varchar immatriculation UK
        boolean disponible
        text marque "nullable"
        text modele "nullable"
        text boite "nullable"
        text categorie FK "nullable"
        integer kilometrage "nullable"
        text etat
    }
    categorie_permis |o--o{ vehicule : categorie
    entretien {
        bigint id PK
        bigint vehicule_id FK
        text nature
        date effectue_le "nullable"
        date echeance "nullable"
        integer prochain_km "nullable"
        text detail "nullable"
    }
    vehicule ||--o{ entretien : vehicule
    incident {
        bigint id PK
        bigint vehicule_id FK
        bigint auteur_id FK
        text description
        boolean grave
        jsonb photos "nullable"
        text statut
        timestamptz signale_le
    }
    utilisateur ||--o{ incident : auteur
    vehicule ||--o{ incident : vehicule
    immobilisation {
        bigint id PK
        bigint vehicule_id FK
        timestamp debut
        timestamp fin
        text motif
    }
    vehicule ||--o{ immobilisation : vehicule
    creneau {
        bigint id PK
        timestamp debut
        integer duree_minutes FK
        varchar type_lecon FK
        bigint moniteur_id FK
        bigint vehicule_id FK
        varchar lieu FK
        boolean valide
    }
    lieu ||--o{ creneau : lieu
    moniteur ||--o{ creneau : moniteur
    duree_autorisee ||--o{ creneau : type_lecon_duree_minutes
    vehicule ||--o{ creneau : vehicule
    reservation {
        bigint id PK
        bigint eleve_id FK
        bigint creneau_id FK
        bigint creneau_reserve FK
        varchar operation_id
        varchar statut
        timestamp debut_reel "nullable"
        timestamp fin_reelle "nullable"
        bigint moniteur_id FK
        bigint vehicule_id FK
        timestamp debut FK
        integer duree_minutes FK
        tsrange plage "nullable"
        bigint version
        text motif "nullable"
    }
    creneau ||--o{ reservation : creneau
    creneau ||--o{ reservation : creneau_id_moniteur_id_vehicule_id_debut_duree_minutes
    creneau ||--o{ reservation : creneau_reserve
    forfait ||--o{ reservation : eleve
    modification {
        bigint id PK
        bigint lecon_id FK
        bigint auteur_id FK
        bigint initial_id FK
        bigint cible_id FK
        varchar motif
        varchar statut
        varchar reponse "nullable"
        bigint decideur_id FK "nullable"
        timestamp cree_le
    }
    utilisateur ||--o{ modification : auteur
    creneau ||--o{ modification : cible
    utilisateur |o--o{ modification : decideur
    creneau ||--o{ modification : initial
    reservation ||--o{ modification : lecon
```

## Forfaits et écritures

```mermaid
erDiagram
    modele {
        bigint id PK
        varchar nom
        integer minutes
        integer examens_blancs
        integer jours
        integer version
    }
    forfait {
        bigint eleve_id PK, FK
        integer solde
        date fin_validite
        integer minutes_initiales
        integer examens_blancs
        bigint modele_id FK "nullable"
    }
    eleve ||--o| forfait : eleve
    modele |o--o{ forfait : modele
    mouvement {
        bigint id PK
        bigint eleve_id FK
        bigint lecon_id FK "nullable"
        varchar nature
        integer minutes
        bigint auteur_id FK "nullable"
        text motif "nullable"
        timestamp date_mouvement
    }
    utilisateur |o--o{ mouvement : auteur
    forfait ||--o{ mouvement : eleve
    reservation |o--o{ mouvement : lecon_id_eleve
    reservation |o--o{ mouvement : lecon
    derogation {
        bigint eleve_id PK, FK
        varchar operation_id PK
        bigint creneau_id FK
        integer manque_minutes
        bigint secretaire_id FK
        varchar motif
        timestamp date_decision
    }
    creneau ||--o{ derogation : creneau
    forfait ||--o{ derogation : eleve
    utilisateur ||--o{ derogation : secretaire
```

## Livret et examens

```mermaid
erDiagram
    document {
        bigint id PK
        bigint eleve_id FK
        bigint lecon_id FK "nullable"
        text nature
        text statut
        text reference_stockage "nullable"
        date expiration "nullable"
    }
    eleve ||--o{ document : eleve
    reservation |o--o{ document : lecon_id_eleve
    domaine {
        varchar code PK
        text intitule
    }
    competence {
        varchar nom PK
        varchar domaine FK
    }
    domaine ||--o{ competence : domaine
    evaluation {
        bigint lecon_id FK
        bigint id PK
        varchar competence FK
        timestamp evalue_le
        integer niveau
        varchar commentaire "nullable"
    }
    competence ||--o{ evaluation : competence
    reservation ||--o{ evaluation : lecon
    examen {
        bigint id PK
        bigint eleve_id FK
        bigint moniteur_id FK "nullable"
        text nature
        timestamp debut
        integer duree_minutes "nullable"
        integer seuil "nullable"
        integer score "nullable"
        boolean admis "nullable"
        text observations "nullable"
        text fautes "nullable"
    }
    eleve ||--o{ examen : eleve
    moniteur |o--o{ examen : moniteur
    question {
        bigint id PK
        text theme
        integer difficulte
        text enonce
        text image_ref "nullable"
        jsonb choix
        jsonb correction
        text explication
    }
    reponse {
        bigint examen_id PK, FK
        bigint question_id PK, FK
        jsonb choix "nullable"
        boolean correcte "nullable"
    }
    examen ||--o{ reponse : examen
    question ||--o{ reponse : question
    badge {
        bigint eleve_id PK, FK
        text code PK
        date obtenu_le
    }
    eleve ||--o{ badge : eleve
```

## Communication et synchronisation

```mermaid
erDiagram
    preference {
        bigint utilisateur_id PK, FK
        text canal PK
        boolean active
    }
    utilisateur ||--o{ preference : utilisateur
    notification {
        bigint id PK
        bigint destinataire_id FK
        bigint lecon_id FK "nullable"
        varchar message
        timestamp date_envoi
    }
    utilisateur ||--o{ notification : destinataire
    reservation |o--o{ notification : lecon
    message {
        bigint id PK
        bigint auteur_id FK
        bigint destinataire_id FK
        bigint lecon_id FK "nullable"
        bigint dossier_id FK "nullable"
        text texte
        timestamptz envoi
    }
    utilisateur ||--o{ message : auteur
    utilisateur ||--o{ message : destinataire
    eleve |o--o{ message : dossier
    reservation |o--o{ message : lecon
    attente {
        bigint id PK
        bigint eleve_id FK
        bigint creneau_id FK
        timestamptz inscrit_le
        integer priorite
        timestamptz offre_jusqua "nullable"
    }
    creneau ||--o{ attente : creneau
    eleve ||--o{ attente : eleve
    offre_flash {
        bigint id PK
        bigint attente_id FK
        timestamptz echeance
    }
    attente ||--o{ offre_flash : attente
    synchronisation {
        bigint utilisateur_id PK, FK
        varchar operation_id PK
        jsonb resultat
        timestamptz traite_le
    }
    utilisateur ||--o{ synchronisation : utilisateur
```

## Suivi des séances

```mermaid
erDiagram
    avis {
        bigint lecon_id PK, FK
        integer note
        text commentaire "nullable"
    }
    reservation ||--o| avis : lecon
    signalement {
        bigint id PK
        bigint lecon_id FK
        bigint auteur_id FK
        text objet
        text statut
    }
    utilisateur ||--o{ signalement : auteur
    reservation ||--o{ signalement : lecon
    suivi {
        bigint lecon_id PK, FK
        timestamptz consentement "nullable"
        timestamptz retrait "nullable"
        integer km_depart "nullable"
        integer km_fin "nullable"
        integer carburant_depart "nullable"
        integer carburant_fin "nullable"
        timestamptz presence "nullable"
        text signature_ref "nullable"
    }
    reservation ||--o| suivi : lecon
    position_gps {
        bigint lecon_id PK, FK
        timestamptz instant PK
        float8 latitude
        float8 longitude
    }
    suivi ||--o{ position_gps : lecon
    urgence {
        bigint id PK
        bigint lecon_id FK
        timestamptz instant
        timestamptz point_gps FK "nullable"
    }
    reservation ||--o{ urgence : lecon
    position_gps |o--o{ urgence : lecon_id_point_gps
```

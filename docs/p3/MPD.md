# Modèle physique PostgreSQL 16

[Migration V1](../../backend/src/main/resources/db/migration/V1__planning.sql) pour le planning, V2 pour les modules, V2.1 pour la gestion et V3 facultative pour le jeu de démonstration, puis V4 à V6 pour les contrôles, les statistiques et la traçabilité. Hibernate vérifie le mapping avec `validate`. Flyway est seul responsable de créer les objets PostgreSQL.

```mermaid
flowchart TD
    C["creneau • bigint, timestamp, integer"] --> T["Trigger recopier_creneau"]
    T --> R["reservation • FK composite vers creneau"]
    R --> P["plage tsrange générée, borne de fin exclue"]
    P --> E["GiST élève et plage"]
    P --> M["GiST moniteur et plage"]
    P --> V["GiST véhicule et plage"]
    R --> U["UNIQUE eleve_id, operation_id"]
    R --> D["mouvement • UNIQUE lecon_id, nature"]
    D --> A["Trigger journal_forfait vers audit"]
```

- Les dates du planning utilisent l'heure civile de Casablanca, comme les DTO P1. Les instants GPS et d'audit utilisent `timestamptz`. La session SQL initialise le fuseau horaire.
- PostgreSQL indexe une seule ligne à la fois. Le trigger copie moniteur, véhicule, début et durée depuis le créneau. Une clé étrangère composée interdit leur désaccord avec le créneau courant. La plage est calculée par la base.
- L'extension `btree_gist` permet de combiner égalité sur un identifiant et chevauchement `&&` dans trois exclusions distinctes. Un seul conflit suffit. Comme P1, toutes les séances sauf les annulées occupent la plage historique. De 10 h à 11 h puis 11 h à 11 h 30 est permis.
- Index B-tree pour les agendas, l'historique et les échéances. Index uniques partiels pour une demande ouverte et un remboursement par leçon. Une variation de report porte le numéro de demande.
- Les vues `offre` et `flotte` écartent des disponibilités les absences validées, incidents graves ouverts et entretiens dépassés. Les vues `activite`, `progression` et `reussite` regroupent les mesures. La vue `lecon` assure la compatibilité avec l'entité du prototype.

## Concurrence

```mermaid
sequenceDiagram
    participant A as Appel A
    participant B as Appel B
    participant DB as PostgreSQL
    A->>DB: Verrou partagé puis forfait 101
    B->>DB: Verrou partagé puis attente du forfait 101
    A->>DB: Créneau, moniteur, véhicule, contrôles
    A->>DB: Réservation, débit, solde, commit
    DB-->>A: 201
    DB-->>B: Verrou obtenu et état actualisé
    B->>DB: Recherche par élève et opération
    DB-->>B: Même opération 200 ou autre intention en conflit 409
```

Le service P1 délimite la transaction au niveau PostgreSQL par défaut, READ COMMITTED. Les réservations acquièrent le verrou consultatif 31001 en mode partagé puis verrouillent les lignes dans un ordre fixe. Les autres mutations du planning prennent le verrou consultatif exclusif, ce qui simplifie les reports multi-ressources au prix d'une sérialisation ponctuelle. Les verrous tombent à la fin de la transaction. Les codes SQL 23P01 et 23505 donnent HTTP 409. Un échec de débit provoque un rollback.

## Contrôles complémentaires

[V4](../../backend/src/main/resources/db/migration/V4__integrite.sql) vérifie les écritures au commit. Un seul débit de la durée initiale doit exister. La somme des variations hors remboursement vaut l'opposé de la durée courante. Une restitution doit correspondre à une leçon annulée et à sa durée. Le solde égale le crédit initial augmenté des mouvements signés. Les mises à jour de mouvements sont rejetées. Le service P1 applique toujours le délai et les motifs d'annulation.

Le trigger de lieu verrouille le lieu puis compte le maximum de chevauchements par balayage des débuts et des fins. Un lieu sans capacité reste sans limite chiffrée. La réduction d'une capacité sous le pic historique est refusée. Les contraintes différées évaluent les lignes touchées. Utiliser [Verification-P3.sql](Verification-P3.sql) pour les données historiques.

[V5](../../backend/src/main/resources/db/migration/V5__indicateurs.sql) utilise les multiranges PostgreSQL pour fusionner les créneaux, soustraire les immobilisations et tronquer les intervalles. Les vues activite_detail, demande_horaire et progression_moniteur alimentent les indicateurs. Les périodes sont documentées dans le [guide](Guide-P3.md).

[V6](../../backend/src/main/resources/db/migration/V6__tracabilite.sql) protège les autorisations utilisées et contrôle la couverture des dettes. La décision doit correspondre au même élève, à la même opération et au créneau d'origine. Les triggers d'audit enregistrent les changements de statut ou de créneau et les changements de rôle principal ou d'activation. Ils ne déduisent ni l'auteur ni l'IP d'une transaction sans contexte. La date d'inscription par défaut ne s'applique qu'aux nouveaux élèves.

## Dictionnaire physique

Extrait du catalogue PostgreSQL après V6. Les colonnes sont obligatoires sauf mention NULL. Les clés primaires, unicités et exclusions créent leurs propres index. Les index supplémentaires sont indiqués séparément. Les expressions générées et valeurs par défaut restent définies dans les [migrations](../../backend/src/main/resources/db/migration). La table technique Flyway est exclue.

Le schéma livré applique aussi les migrations V7 à V19. Les changements récents concernant P1 sont détaillés dans le [guide de livraison](../p1/Livraison-P1.md). La migration [V18](../../backend/src/main/resources/db/migration/V18__audit_actions.sql) complète le journal des comptes, réservations et forfaits. La migration [V19](../../backend/src/main/resources/db/migration/V19__permissions_et_connexions.sql) initialise les permissions et la table des horaires de connexion.

## Comptes et accès

### utilisateur

`id bigint IDENTITY BY DEFAULT`, `contact character varying(255)`, `nom character varying(255)`, `hachage character varying(100)`, `actif boolean`, `role character varying(30)`, `photo text NULL`, `adresse text NULL`, `bloque_jusqua timestamp with time zone NULL`.

- `CHECK ((length(TRIM(BOTH FROM contact)) > 0))`
- `UNIQUE (contact)`
- `UNIQUE (id, role)`
- `PRIMARY KEY (id)`
- `CHECK (((role)::text = ANY ((ARRAY['ELEVE'::character varying, 'MONITEUR'::character varying, 'SECRETAIRE'::character varying, 'ADMINISTRATEUR'::character varying])::text[])))`
- `FOREIGN KEY (role) REFERENCES role(nom)`

### role

`nom character varying(30)`.

- `PRIMARY KEY (nom)`

### permission

`nom text`.

- `PRIMARY KEY (nom)`

### utilisateur_role

`utilisateur_id bigint`, `role character varying(30)`.

- `PRIMARY KEY (utilisateur_id, role)`
- `FOREIGN KEY (role) REFERENCES role(nom)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### permission_role

`role text`, `permission text`.

- `FOREIGN KEY (permission) REFERENCES permission(nom)`
- `PRIMARY KEY (role, permission)`
- `FOREIGN KEY (role) REFERENCES role(nom)`

### session_compte

`id uuid`, `utilisateur_id bigint`, `empreinte text`, `expiration timestamp with time zone`, `revoquee_le timestamp with time zone NULL`.

- `UNIQUE (empreinte)`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### verification

`id bigint IDENTITY ALWAYS`, `utilisateur_id bigint`, `usage_code text`, `empreinte text`, `expiration timestamp with time zone`, `utilise_le timestamp with time zone NULL`, `essais integer`.

- `CHECK ((essais >= 0))`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### second_facteur

`utilisateur_id bigint`, `reference_coffre text`, `active_le timestamp with time zone NULL`.

- `PRIMARY KEY (utilisateur_id)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### identite_externe

`fournisseur text`, `sujet text`, `utilisateur_id bigint`.

- `PRIMARY KEY (fournisseur, sujet)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### demande_donnees

`id bigint IDENTITY ALWAYS`, `utilisateur_id bigint`, `action text`, `demandee_le timestamp with time zone`, `traitee_le timestamp with time zone NULL`.

- `CHECK ((action = ANY (ARRAY['EXPORT'::text, 'SUPPRESSION'::text])))`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### audit

`id bigint IDENTITY ALWAYS`, `auteur_id bigint NULL`, `action text`, `cible bigint`, `instant timestamp with time zone`, `motif text NULL`, `ip inet NULL`, `avant jsonb NULL`, `apres jsonb NULL`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `PRIMARY KEY (id)`
- `CREATE INDEX journal ON public.audit USING btree (instant DESC)`
- `CREATE INDEX audit_auteur ON public.audit USING btree (auteur_id, instant DESC)`


## École et personnel

### auto_ecole

`id bigint IDENTITY ALWAYS`, `nom text`, `adresse text`, `horaires jsonb`.

- `PRIMARY KEY (id)`

### lieu

`nom character varying(100)`, `ecole_id bigint NULL`, `capacite integer NULL`, `adresse text NULL`.

- `CHECK ((capacite > 0))`
- `FOREIGN KEY (ecole_id) REFERENCES auto_ecole(id)`
- `PRIMARY KEY (nom)`

### categorie_permis

`nom character varying(20)`.

- `PRIMARY KEY (nom)`

### type_lecon

`nom character varying(50)`, `categorie character varying(20) NULL`.

- `FOREIGN KEY (categorie) REFERENCES categorie_permis(nom)`
- `PRIMARY KEY (nom)`

### duree_autorisee

`type_lecon character varying(50)`, `minutes integer`.

- `CHECK ((minutes = ANY (ARRAY[30, 60, 90])))`
- `PRIMARY KEY (type_lecon, minutes)`
- `FOREIGN KEY (type_lecon) REFERENCES type_lecon(nom)`

### parametre

`cle text`, `valeur jsonb`, `effet date`.

- `PRIMARY KEY (cle)`

### moniteur

`id bigint`, `role character varying(30) NULL GENERATED`.

- `FOREIGN KEY (id, role) REFERENCES utilisateur(id, role)`
- `PRIMARY KEY (id)`

### eleve

`id bigint`, `role character varying(30) NULL GENERATED`, `referent_id bigint NULL`, `categorie character varying(20) NULL`, `inscrit_le date NULL`.

- `FOREIGN KEY (categorie) REFERENCES categorie_permis(nom)`
- `FOREIGN KEY (id, role) REFERENCES utilisateur(id, role)`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (referent_id) REFERENCES moniteur(id)`

### habilitation

`moniteur_id bigint`, `categorie text`.

- `FOREIGN KEY (categorie) REFERENCES categorie_permis(nom)`
- `FOREIGN KEY (moniteur_id) REFERENCES moniteur(id)`
- `PRIMARY KEY (moniteur_id, categorie)`

### disponibilite

`id bigint IDENTITY ALWAYS`, `moniteur_id bigint`, `debut timestamp without time zone`, `fin timestamp without time zone`, `nature text`, `statut text`, `valideur_id bigint NULL`, `decide_le timestamp with time zone NULL`.

- `CHECK ((fin > debut))`
- `FOREIGN KEY (moniteur_id) REFERENCES moniteur(id)`
- `CHECK ((nature = ANY (ARRAY['TRAVAIL'::text, 'CONGE'::text, 'INDISPONIBLE'::text])))`
- `PRIMARY KEY (id)`
- `CHECK ((statut = ANY (ARRAY['EN_ATTENTE'::text, 'VALIDEE'::text, 'REFUSEE'::text])))`
- `FOREIGN KEY (valideur_id) REFERENCES utilisateur(id)`
- `CREATE INDEX horaires ON public.disponibilite USING btree (moniteur_id, debut)`


## Flotte et calendrier

### vehicule

`id bigint`, `immatriculation character varying(32)`, `disponible boolean`, `marque text NULL`, `modele text NULL`, `boite text NULL`, `categorie text NULL`, `kilometrage integer NULL`, `etat text`.

- `FOREIGN KEY (categorie) REFERENCES categorie_permis(nom)`
- `CHECK ((etat = ANY (ARRAY['SERVICE'::text, 'MAINTENANCE'::text, 'HORS_SERVICE'::text])))`
- `UNIQUE (immatriculation)`
- `CHECK ((kilometrage >= 0))`
- `PRIMARY KEY (id)`

### entretien

`id bigint IDENTITY ALWAYS`, `vehicule_id bigint`, `nature text`, `effectue_le date NULL`, `echeance date NULL`, `prochain_km integer NULL`, `detail text NULL`.

- `PRIMARY KEY (id)`
- `CHECK ((prochain_km > 0))`
- `FOREIGN KEY (vehicule_id) REFERENCES vehicule(id)`
- `CREATE INDEX maintenance ON public.entretien USING btree (vehicule_id, echeance) WHERE (effectue_le IS NULL)`

### incident

`id bigint IDENTITY ALWAYS`, `vehicule_id bigint`, `auteur_id bigint`, `description text`, `grave boolean`, `photos jsonb NULL`, `statut text`, `signale_le timestamp with time zone`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `PRIMARY KEY (id)`
- `CHECK ((statut = ANY (ARRAY['DECLARE'::text, 'EN_COURS'::text, 'RESOLU'::text])))`
- `FOREIGN KEY (vehicule_id) REFERENCES vehicule(id)`
- `CREATE INDEX pannes ON public.incident USING btree (vehicule_id) WHERE (grave AND (statut <> 'RESOLU'::text))`

### immobilisation

`id bigint IDENTITY ALWAYS`, `vehicule_id bigint`, `debut timestamp without time zone`, `fin timestamp without time zone`, `motif text`.

- `CHECK ((fin > debut))`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (vehicule_id) REFERENCES vehicule(id)`
- `CREATE INDEX immobilisation_periode ON public.immobilisation USING gist (vehicule_id, tsrange(debut, fin))`

### creneau

`id bigint`, `debut timestamp without time zone`, `duree_minutes integer`, `type_lecon character varying(50)`, `moniteur_id bigint`, `vehicule_id bigint`, `lieu character varying(100)`, `valide boolean`.

- `CHECK ((duree_minutes = ANY (ARRAY[30, 60, 90])))`
- `UNIQUE (id, moniteur_id, vehicule_id, debut, duree_minutes)`
- `FOREIGN KEY (lieu) REFERENCES lieu(nom)`
- `FOREIGN KEY (moniteur_id) REFERENCES moniteur(id)`
- `PRIMARY KEY (id)`
- `FOREIGN KEY (type_lecon, duree_minutes) REFERENCES duree_autorisee(type_lecon, minutes)`
- `FOREIGN KEY (vehicule_id) REFERENCES vehicule(id)`
- `CREATE INDEX offres ON public.creneau USING btree (debut, moniteur_id) WHERE valide`
- `CREATE INDEX creneaux_lieu ON public.creneau USING btree (lieu, id)`

### reservation

`id bigint IDENTITY BY DEFAULT`, `eleve_id bigint`, `creneau_id bigint`, `creneau_reserve bigint`, `operation_id character varying(80)`, `statut character varying(20)`, `debut_reel timestamp without time zone NULL`, `fin_reelle timestamp without time zone NULL`, `moniteur_id bigint`, `vehicule_id bigint`, `debut timestamp without time zone`, `duree_minutes integer`, `plage tsrange NULL GENERATED`, `version bigint`, `motif text NULL`.

- `CHECK (((fin_reelle IS NULL) OR ((debut_reel IS NOT NULL) AND (fin_reelle >= debut_reel))))`
- `FOREIGN KEY (creneau_id) REFERENCES creneau(id)`
- `FOREIGN KEY (creneau_id, moniteur_id, vehicule_id, debut, duree_minutes) REFERENCES creneau(id, moniteur_id, vehicule_id, debut, duree_minutes)`
- `FOREIGN KEY (creneau_reserve) REFERENCES creneau(id)`
- `FOREIGN KEY (eleve_id) REFERENCES forfait(eleve_id)`
- `UNIQUE (eleve_id, operation_id)`
- `EXCLUDE USING gist (eleve_id WITH =, plage WITH &&) WHERE (((statut)::text <> 'ANNULEE'::text))`
- `UNIQUE (id, eleve_id)`
- `EXCLUDE USING gist (moniteur_id WITH =, plage WITH &&) WHERE (((statut)::text <> 'ANNULEE'::text))`
- `PRIMARY KEY (id)`
- `CHECK (((statut)::text = ANY ((ARRAY['CONFIRMEE'::character varying, 'EN_COURS'::character varying, 'TERMINEE'::character varying, 'ANNULEE'::character varying, 'ABSENT'::character varying])::text[])))`
- `EXCLUDE USING gist (vehicule_id WITH =, plage WITH &&) WHERE (((statut)::text <> 'ANNULEE'::text))`
- `CREATE INDEX calendrier ON public.reservation USING btree (debut, id)`
- `CREATE INDEX agenda_moniteur ON public.reservation USING btree (moniteur_id, debut)`
- `CREATE INDEX agenda_eleve ON public.reservation USING btree (eleve_id, debut)`
- `CREATE INDEX agenda_vehicule ON public.reservation USING btree (vehicule_id, debut)`
- `CREATE INDEX reservations_creneau ON public.reservation USING btree (creneau_id) WHERE ((statut)::text <> 'ANNULEE'::text)`
- `CREATE INDEX reservations_origine ON public.reservation USING btree (creneau_reserve)`

### modification

`id bigint IDENTITY BY DEFAULT`, `lecon_id bigint`, `auteur_id bigint`, `initial_id bigint`, `cible_id bigint`, `motif character varying(250)`, `statut character varying(20)`, `reponse character varying(250) NULL`, `decideur_id bigint NULL`, `cree_le timestamp without time zone`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `FOREIGN KEY (cible_id) REFERENCES creneau(id)`
- `FOREIGN KEY (decideur_id) REFERENCES utilisateur(id)`
- `FOREIGN KEY (initial_id) REFERENCES creneau(id)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `PRIMARY KEY (id)`
- `CHECK (((statut)::text = ANY ((ARRAY['EN_ATTENTE'::character varying, 'PROPOSEE'::character varying, 'ACCEPTEE'::character varying, 'REFUSEE'::character varying])::text[])))`
- `CREATE UNIQUE INDEX demande_ouverte ON public.modification USING btree (lecon_id) WHERE ((statut)::text = ANY ((ARRAY['EN_ATTENTE'::character varying, 'PROPOSEE'::character varying])::text[]))`


## Forfaits et écritures

### modele

`id bigint`, `nom character varying(80)`, `minutes integer`, `examens_blancs integer`, `jours integer`, `version integer`.

- `CHECK ((examens_blancs >= 0))`
- `CHECK ((jours > 0))`
- `CHECK ((minutes > 0))`
- `UNIQUE (nom, version)`
- `PRIMARY KEY (id)`
- `CHECK ((version > 0))`

### forfait

`eleve_id bigint`, `solde integer`, `fin_validite date`, `minutes_initiales integer`, `examens_blancs integer`, `modele_id bigint NULL`.

- `FOREIGN KEY (eleve_id) REFERENCES eleve(id)`
- `CHECK ((examens_blancs >= 0))`
- `CHECK ((minutes_initiales > 0))`
- `FOREIGN KEY (modele_id) REFERENCES modele(id)`
- `PRIMARY KEY (eleve_id)`
- `CREATE INDEX echeances ON public.forfait USING btree (fin_validite)`

### mouvement

`id bigint IDENTITY BY DEFAULT`, `eleve_id bigint`, `lecon_id bigint NULL`, `nature character varying(40)`, `minutes integer`, `auteur_id bigint NULL`, `motif text NULL`, `date_mouvement timestamp without time zone`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `CHECK ((((nature)::text <> 'DEBIT'::text) OR ((lecon_id IS NOT NULL) AND (minutes < 0))))`
- `CHECK (((lecon_id IS NOT NULL) OR ((auteur_id IS NOT NULL) AND (length(TRIM(BOTH FROM motif)) > 0) AND (motif IS NOT NULL))))`
- `FOREIGN KEY (eleve_id) REFERENCES forfait(eleve_id)`
- `FOREIGN KEY (lecon_id, eleve_id) REFERENCES reservation(id, eleve_id)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `UNIQUE (lecon_id, nature)`
- `PRIMARY KEY (id)`
- `CREATE UNIQUE INDEX restitution_unique ON public.mouvement USING btree (lecon_id) WHERE ((nature)::text ~~ 'REMBOURSEMENT%'::text)`
- `CREATE INDEX historique ON public.mouvement USING btree (eleve_id, id DESC)`

### derogation

`eleve_id bigint`, `operation_id character varying(80)`, `creneau_id bigint`, `manque_minutes integer`, `secretaire_id bigint`, `motif character varying(250)`, `date_decision timestamp without time zone`.

- `FOREIGN KEY (creneau_id) REFERENCES creneau(id)`
- `FOREIGN KEY (eleve_id) REFERENCES forfait(eleve_id)`
- `CHECK ((manque_minutes > 0))`
- `PRIMARY KEY (eleve_id, operation_id)`
- `FOREIGN KEY (secretaire_id) REFERENCES utilisateur(id)`


## Livret et examens

### document

`id bigint IDENTITY ALWAYS`, `eleve_id bigint`, `lecon_id bigint NULL`, `nature text`, `statut text`, `reference_stockage text NULL`, `expiration date NULL`.

- `FOREIGN KEY (eleve_id) REFERENCES eleve(id)`
- `FOREIGN KEY (lecon_id, eleve_id) REFERENCES reservation(id, eleve_id)`
- `PRIMARY KEY (id)`
- `CHECK ((statut = ANY (ARRAY['MANQUANT'::text, 'RECU'::text, 'VALIDE'::text, 'EXPIRE'::text])))`

### domaine

`code character varying(2)`, `intitule text`.

- `PRIMARY KEY (code)`

### competence

`nom character varying(80)`, `domaine character varying(2)`.

- `CHECK (((domaine)::text = ANY ((ARRAY['D1'::character varying, 'D2'::character varying, 'D3'::character varying, 'D4'::character varying])::text[])))`
- `FOREIGN KEY (domaine) REFERENCES domaine(code)`
- `PRIMARY KEY (nom)`

### evaluation

`lecon_id bigint`, `id bigint IDENTITY ALWAYS`, `competence character varying(80)`, `evalue_le timestamp without time zone`, `niveau integer`, `commentaire character varying(1000) NULL`.

- `FOREIGN KEY (competence) REFERENCES competence(nom)`
- `UNIQUE (lecon_id, competence)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `CHECK (((niveau >= 0) AND (niveau <= 4)))`
- `PRIMARY KEY (id)`

### examen

`id bigint IDENTITY ALWAYS`, `eleve_id bigint`, `moniteur_id bigint NULL`, `nature text`, `debut timestamp without time zone`, `duree_minutes integer NULL`, `seuil integer NULL`, `score integer NULL`, `admis boolean NULL`, `observations text NULL`, `fautes text NULL`.

- `CHECK ((duree_minutes > 0))`
- `FOREIGN KEY (eleve_id) REFERENCES eleve(id)`
- `FOREIGN KEY (moniteur_id) REFERENCES moniteur(id)`
- `CHECK ((nature = ANY (ARRAY['CODE'::text, 'CONDUITE'::text, 'PRATIQUE'::text])))`
- `PRIMARY KEY (id)`
- `CHECK (((score >= 0) AND (score <= 100)))`
- `CHECK (((seuil >= 0) AND (seuil <= 100)))`
- `CREATE INDEX historique_examens ON public.examen USING btree (eleve_id, debut)`

### question

`id bigint IDENTITY ALWAYS`, `theme text`, `difficulte integer`, `enonce text`, `image_ref text NULL`, `choix jsonb`, `correction jsonb`, `explication text`.

- `PRIMARY KEY (id)`

### reponse

`examen_id bigint`, `question_id bigint`, `choix jsonb NULL`, `correcte boolean NULL`.

- `FOREIGN KEY (examen_id) REFERENCES examen(id)`
- `PRIMARY KEY (examen_id, question_id)`
- `FOREIGN KEY (question_id) REFERENCES question(id)`

### badge

`eleve_id bigint`, `code text`, `obtenu_le date`.

- `FOREIGN KEY (eleve_id) REFERENCES eleve(id)`
- `PRIMARY KEY (eleve_id, code)`


## Communication et synchronisation

### preference

`utilisateur_id bigint`, `canal text`, `active boolean`.

- `PRIMARY KEY (utilisateur_id, canal)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`

### notification

`id bigint IDENTITY BY DEFAULT`, `destinataire_id bigint`, `lecon_id bigint NULL`, `message character varying(300)`, `date_envoi timestamp without time zone`.

- `FOREIGN KEY (destinataire_id) REFERENCES utilisateur(id)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `PRIMARY KEY (id)`
- `CREATE INDEX reception ON public.notification USING btree (destinataire_id, id DESC)`

### message

`id bigint IDENTITY ALWAYS`, `auteur_id bigint`, `destinataire_id bigint`, `lecon_id bigint NULL`, `dossier_id bigint NULL`, `texte text`, `envoi timestamp with time zone`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `CHECK ((num_nonnulls(lecon_id, dossier_id) = 1))`
- `FOREIGN KEY (destinataire_id) REFERENCES utilisateur(id)`
- `FOREIGN KEY (dossier_id) REFERENCES eleve(id)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `PRIMARY KEY (id)`
- `CREATE INDEX messages_recus ON public.message USING btree (destinataire_id, envoi DESC)`

### attente

`id bigint IDENTITY ALWAYS`, `eleve_id bigint`, `creneau_id bigint`, `inscrit_le timestamp with time zone`, `priorite integer`, `offre_jusqua timestamp with time zone NULL`.

- `FOREIGN KEY (creneau_id) REFERENCES creneau(id)`
- `UNIQUE (eleve_id, creneau_id)`
- `FOREIGN KEY (eleve_id) REFERENCES eleve(id)`
- `PRIMARY KEY (id)`
- `CREATE INDEX file_attente ON public.attente USING btree (creneau_id, priorite DESC, inscrit_le)`

### offre_flash

`id bigint IDENTITY ALWAYS`, `attente_id bigint`, `echeance timestamp with time zone`.

- `FOREIGN KEY (attente_id) REFERENCES attente(id)`
- `PRIMARY KEY (id)`

### synchronisation

`utilisateur_id bigint`, `operation_id character varying(80)`, `resultat jsonb`, `traite_le timestamp with time zone`.

- `PRIMARY KEY (utilisateur_id, operation_id)`
- `FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id)`


## Suivi des séances

### avis

`lecon_id bigint`, `note integer`, `commentaire text NULL`.

- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `CHECK (((note >= 1) AND (note <= 5)))`
- `PRIMARY KEY (lecon_id)`

### signalement

`id bigint IDENTITY ALWAYS`, `lecon_id bigint`, `auteur_id bigint`, `objet text`, `statut text`.

- `FOREIGN KEY (auteur_id) REFERENCES utilisateur(id)`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `PRIMARY KEY (id)`

### suivi

`lecon_id bigint`, `consentement timestamp with time zone NULL`, `retrait timestamp with time zone NULL`, `km_depart integer NULL`, `km_fin integer NULL`, `carburant_depart integer NULL`, `carburant_fin integer NULL`, `presence timestamp with time zone NULL`, `signature_ref text NULL`.

- `CHECK (((carburant_depart >= 0) AND (carburant_depart <= 100)))`
- `CHECK (((carburant_fin >= 0) AND (carburant_fin <= 100)))`
- `CHECK ((km_fin >= km_depart))`
- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `PRIMARY KEY (lecon_id)`

### position_gps

`lecon_id bigint`, `instant timestamp with time zone`, `latitude double precision`, `longitude double precision`.

- `CHECK (((latitude >= ('-90'::integer)::double precision) AND (latitude <= (90)::double precision)))`
- `FOREIGN KEY (lecon_id) REFERENCES suivi(lecon_id)`
- `CHECK (((longitude >= ('-180'::integer)::double precision) AND (longitude <= (180)::double precision)))`
- `PRIMARY KEY (lecon_id, instant)`

### urgence

`id bigint IDENTITY ALWAYS`, `lecon_id bigint`, `instant timestamp with time zone`, `point_gps timestamp with time zone NULL`.

- `FOREIGN KEY (lecon_id) REFERENCES reservation(id)`
- `FOREIGN KEY (lecon_id, point_gps) REFERENCES position_gps(lecon_id, instant)`
- `PRIMARY KEY (id)`

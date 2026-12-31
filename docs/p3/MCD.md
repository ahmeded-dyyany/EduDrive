# Modèle conceptuel

Une leçon naît lors de la confirmation. Une proposition de créneau peut être visible plusieurs fois, y compris avec des ressources communes. L'exclusivité s'applique dès la réservation. Un forfait appartient à un seul élève. Le contrat P1 accepte au plus un forfait par élève.

Dans les sept diagrammes, RESERVATION désigne une leçon confirmée puis suivie jusqu'à son état final. Une barre double impose un parent. Un cercle permet zéro occurrence. La patte d'oie indique plusieurs occurrences. Les associations porteuses d'attributs apparaissent comme entités. Les noms des liens distinguent notamment les deux créneaux et les deux participants d'un message.

Un utilisateur possède un rôle principal obligatoire. Les associations de rôles complémentaires ne modifient pas automatiquement les droits P1. Une leçon validée possède exactement un débit et éventuellement d'autres mouvements. Un ajustement peut n'avoir aucune leçon. La capacité d'un lieu, lorsqu'elle est définie, limite le pic de séances non annulées. Un message concerne soit un dossier soit une leçon. Une urgence peut référencer un point de la même leçon.

Les décisions sur l'approche GPS, la validation des congés et l'exception flash restent ouvertes. Les associations indiquent les possibilités de stockage. Elles ne confèrent aucun droit aux utilisateurs.

## Comptes et accès

```mermaid
erDiagram
    ROLE ||--o{ UTILISATEUR : role
    ROLE ||--o{ UTILISATEUR_ROLE : role
    UTILISATEUR ||--o{ UTILISATEUR_ROLE : utilisateur
    PERMISSION ||--o{ PERMISSION_ROLE : permission
    ROLE ||--o{ PERMISSION_ROLE : role
    UTILISATEUR ||--o{ SESSION_COMPTE : utilisateur
    UTILISATEUR ||--o{ VERIFICATION : utilisateur
    UTILISATEUR ||--o| SECOND_FACTEUR : utilisateur
    UTILISATEUR ||--o{ IDENTITE_EXTERNE : utilisateur
    UTILISATEUR ||--o{ DEMANDE_DONNEES : utilisateur
    UTILISATEUR |o--o{ AUDIT : auteur
```

## École et personnel

```mermaid
erDiagram
    AUTO_ECOLE |o--o{ LIEU : ecole
    CATEGORIE_PERMIS |o--o{ TYPE_LECON : categorie
    TYPE_LECON ||--o{ DUREE_AUTORISEE : type_lecon
    PARAMETRE
    UTILISATEUR ||--o| MONITEUR : profil
    CATEGORIE_PERMIS |o--o{ ELEVE : categorie
    UTILISATEUR ||--o| ELEVE : profil
    MONITEUR |o--o{ ELEVE : referent
    CATEGORIE_PERMIS ||--o{ HABILITATION : categorie
    MONITEUR ||--o{ HABILITATION : moniteur
    MONITEUR ||--o{ DISPONIBILITE : moniteur
    UTILISATEUR |o--o{ DISPONIBILITE : valideur
```

## Flotte et calendrier

```mermaid
erDiagram
    CATEGORIE_PERMIS |o--o{ VEHICULE : categorie
    VEHICULE ||--o{ ENTRETIEN : vehicule
    UTILISATEUR ||--o{ INCIDENT : auteur
    VEHICULE ||--o{ INCIDENT : vehicule
    VEHICULE ||--o{ IMMOBILISATION : vehicule
    LIEU ||--o{ CRENEAU : lieu
    MONITEUR ||--o{ CRENEAU : moniteur
    DUREE_AUTORISEE ||--o{ CRENEAU : type_lecon_duree_minutes
    VEHICULE ||--o{ CRENEAU : vehicule
    CRENEAU ||--o{ RESERVATION : courant
    CRENEAU ||--o{ RESERVATION : origine
    FORFAIT ||--o{ RESERVATION : eleve
    UTILISATEUR ||--o{ MODIFICATION : auteur
    CRENEAU ||--o{ MODIFICATION : cible
    UTILISATEUR |o--o{ MODIFICATION : decideur
    CRENEAU ||--o{ MODIFICATION : initial
    RESERVATION ||--o{ MODIFICATION : lecon
```

## Forfaits et écritures

```mermaid
erDiagram
    ELEVE ||--o| FORFAIT : eleve
    MODELE |o--o{ FORFAIT : modele
    UTILISATEUR |o--o{ MOUVEMENT : auteur
    FORFAIT ||--o{ MOUVEMENT : eleve
    RESERVATION |o--|{ MOUVEMENT : lecon
    CRENEAU ||--o{ DEROGATION : creneau
    FORFAIT ||--o{ DEROGATION : eleve
    UTILISATEUR ||--o{ DEROGATION : secretaire
```

## Livret et examens

```mermaid
erDiagram
    ELEVE ||--o{ DOCUMENT : eleve
    RESERVATION |o--o{ DOCUMENT : lecon_id_eleve
    DOMAINE ||--o{ COMPETENCE : domaine
    COMPETENCE ||--o{ EVALUATION : competence
    RESERVATION ||--o{ EVALUATION : lecon
    ELEVE ||--o{ EXAMEN : eleve
    MONITEUR |o--o{ EXAMEN : moniteur
    EXAMEN ||--o{ REPONSE : examen
    QUESTION ||--o{ REPONSE : question
    ELEVE ||--o{ BADGE : eleve
```

## Communication et synchronisation

```mermaid
erDiagram
    UTILISATEUR ||--o{ PREFERENCE : utilisateur
    UTILISATEUR ||--o{ NOTIFICATION : destinataire
    RESERVATION |o--o{ NOTIFICATION : lecon
    UTILISATEUR ||--o{ MESSAGE : auteur
    UTILISATEUR ||--o{ MESSAGE : destinataire
    ELEVE |o--o{ MESSAGE : dossier
    RESERVATION |o--o{ MESSAGE : lecon
    CRENEAU ||--o{ ATTENTE : creneau
    ELEVE ||--o{ ATTENTE : eleve
    ATTENTE ||--o{ OFFRE_FLASH : attente
    UTILISATEUR ||--o{ SYNCHRONISATION : utilisateur
```

## Suivi des séances

```mermaid
erDiagram
    RESERVATION ||--o| AVIS : lecon
    UTILISATEUR ||--o{ SIGNALEMENT : auteur
    RESERVATION ||--o{ SIGNALEMENT : lecon
    RESERVATION ||--o| SUIVI : lecon
    SUIVI ||--o{ POSITION_GPS : lecon
    RESERVATION ||--o{ URGENCE : lecon
    POSITION_GPS |o--o{ URGENCE : lecon_id_point_gps
```

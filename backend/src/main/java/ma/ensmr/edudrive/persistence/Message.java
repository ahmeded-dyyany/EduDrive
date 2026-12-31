package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Message {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long auteurId;
    Long destinataireId;
    Long leconId;
    Long dossierId;
    String texte;
    Instant envoi;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteurId", insertable = false, updatable = false)
    Utilisateur auteur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destinataireId", insertable = false, updatable = false)
    Utilisateur destinataire;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dossierId", insertable = false, updatable = false)
    Eleve dossier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Reservation lecon;

    protected Message() {}
}

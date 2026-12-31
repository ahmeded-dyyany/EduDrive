package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDateTime;

@Entity
public class Disponibilite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long moniteurId;
    LocalDateTime debut;
    LocalDateTime fin;
    String nature;
    String statut;
    Long valideurId;
    Instant decideLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "moniteurId", insertable = false, updatable = false)
    Moniteur moniteur;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "valideurId", insertable = false, updatable = false)
    Utilisateur valideur;

    protected Disponibilite() {}
}

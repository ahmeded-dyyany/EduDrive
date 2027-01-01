package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import ma.ensmr.edudrive.planning.Planning;
import java.time.LocalDateTime;

@Entity
public class Reservation {
    @Id Long id;
    @Column(insertable = false, updatable = false) long version;
    @ManyToOne(optional = false) @JoinColumn(name = "eleve_id") Forfait forfait;
    @ManyToOne(optional = false) Creneau creneau;
    @ManyToOne(optional = false) @JoinColumn(name = "creneau_reserve") Creneau origine;
    String motif;
    String operationId;
    @Enumerated(EnumType.STRING) Planning.Statut statut;
    LocalDateTime debutReel;
    LocalDateTime finReelle;
    LocalDateTime debut;
    Long moniteurId;
    Long vehiculeId;
    protected Reservation() {}

    Planning.Lecon vue() {
        return new Planning.Lecon(id, forfait.eleveId, creneau.vue(), origine.id,
                operationId, statut, debutReel, finReelle, version);
    }
}

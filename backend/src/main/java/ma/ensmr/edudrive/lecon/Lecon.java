package ma.ensmr.edudrive.lecon;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.LocalDateTime;

@Entity
public class Lecon {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String type;
    private LocalDateTime debut;
    private int dureeMinutes;

    public Long getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public LocalDateTime getDebut() {
        return debut;
    }

    public int getDureeMinutes() {
        return dureeMinutes;
    }
}

package ma.ensmr.edudrive.planning;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ReservationServiceTest {
    @Test
    void frontiereDesVingtQuatreHeures() {
        LocalDateTime debut = LocalDateTime.of(2027, 1, 5, 10, 0);
        var c = new Planning.Creneau(501, debut, 60, "Circuit", 201, 301, "Circuit A", true);
        assertThat(ReservationService.remboursement(debut.minusHours(24), c)).isEqualTo(60);
        assertThat(ReservationService.remboursement(debut.minusHours(24).plusMinutes(1), c)).isZero();
    }
}

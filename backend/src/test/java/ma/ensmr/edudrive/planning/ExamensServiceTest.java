package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamensServiceTest {
    @Test
    void expirationEtBaremeFige() {
        var horloge = mock(Clock.class);
        var debut = Instant.parse("2026-12-31T10:00:00Z");
        when(horloge.instant()).thenReturn(debut);
        var service = new ExamensService(horloge);
        for (int i=0; i<2; i++) {
            service.ajouter(new ExamensController.Nouvelle("Test",1,"Question "+i,
                    List.of("A","B"),null,0,"Explication"));
        }
        service.configurer(50,30);
        var d = new ExamensController.Demande(ExamensService.Mode.EXAMEN,2,null,null);
        var premier = service.commencer(101,d);
        var second = service.commencer(102,d);
        service.configurer(80,60);
        when(horloge.instant()).thenReturn(debut.plusSeconds(59));
        assertThat(service.corriger(101,premier.id(),Map.of(1L,0)).reussi()).isTrue();
        when(horloge.instant()).thenReturn(debut.plusSeconds(60));
        assertThatThrownBy(() -> service.corriger(102,second.id(),Map.of(1L,0,2L,0)))
                .isInstanceOfSatisfying(ErreurApi.class, e -> assertThat(e.corps().code()).isEqualTo("QCM_EXPIRE"));
        assertThat(service.historique(102)).isEmpty();
    }
}

package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecuriteTest {
    @Test
    void googleRejetteAutreAudienceEtConfigurationAbsente() {
        Instant maintenant = Instant.now();
        var jwt = Jwt.withTokenValue("test").header("alg", "RS256").subject("456")
                .issuedAt(maintenant).expiresAt(maintenant.plusSeconds(60)).audience(List.of("client")).build();
        assertThat(IdentiteGoogle.sujet(jwt, "client")).isEqualTo("456");
        assertThatThrownBy(() -> IdentiteGoogle.sujet(jwt, "autre")).isInstanceOf(ErreurApi.class);
        assertThatThrownBy(() -> new IdentiteGoogle("").verifier("test"))
                .isInstanceOfSatisfying(ErreurApi.class, e -> assertThat(e.statut().value()).isEqualTo(503));
        assertThatThrownBy(() -> new IdentiteGoogle("client").verifier("invalide"))
                .isInstanceOfSatisfying(ErreurApi.class, e -> assertThat(e.statut().value()).isEqualTo(401));
    }

    @Test
    void fenetreDeCinqMinutes() {
        var horloge = mock(Clock.class);
        Instant debut = Instant.now();
        when(horloge.instant()).thenReturn(debut);
        var limites = new LimitesAuth(horloge);
        for (int i = 0; i < 3; i++) limites.compter(LimitesAuth.Action.ENVOI, "test");
        when(horloge.instant()).thenReturn(debut.plusSeconds(299));
        assertThatThrownBy(() -> limites.compter(LimitesAuth.Action.ENVOI, "test")).isInstanceOf(ErreurApi.class);
        when(horloge.instant()).thenReturn(debut.plusSeconds(300));
        limites.compter(LimitesAuth.Action.ENVOI, "test");
    }

    @Test
    void courrielContientLeLienEtLeCode() {
        var mail = mock(JavaMailSender.class);
        var canal = new CanalMail(mail, "ecole@demo.test");
        canal.recuperer("eleve@demo.test", "001122", "https://demo.test/#jeton=exemple");
        var capture = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(capture.capture());
        assertThat(capture.getValue().getTo()).containsExactly("eleve@demo.test");
        assertThat(capture.getValue().getText()).contains("001122", "https://demo.test/#jeton=exemple");
    }
}

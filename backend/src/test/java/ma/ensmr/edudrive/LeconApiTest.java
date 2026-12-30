package ma.ensmr.edudrive;

import ma.ensmr.edudrive.lecon.LeconDto;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LeconApiTest {
    @Test
    void retourneLesLeconsParOrdreChronologique(@LocalServerPort int port) {
        LeconDto[] lecons = RestClient.create("http://localhost:" + port)
                .get().uri("/lecons").retrieve().body(LeconDto[].class);

        assertThat(lecons).extracting(LeconDto::type)
                .containsExactly("Circuit", "Conduite en ville");
        assertThat(lecons[0].debut()).isBefore(lecons[1].debut());
        assertThat(lecons[0].dureeMinutes()).isEqualTo(30);
    }
}

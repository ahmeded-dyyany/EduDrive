package ma.ensmr.edudrive.planning;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MeteoTest {
    @Test
    void lecturePrevisionsAvecMetadonnees() {
        var json = new tools.jackson.databind.ObjectMapper();
        var previsions = json.readValue("""
                {"latitude":33.5,"timezone":"Africa/Casablanca","hourly":{
                    "time":["2027-01-01T10:00"],"weather_code":[95],"visibility":[null]}}
                """, Meteo.Previsions.class);
        assertThat(previsions.hourly().time()[0].getHour()).isEqualTo(10);
        assertThat(previsions.hourly().codes()[0]).isEqualTo(95);
    }

    @Test
    void seuilDeVisibiliteEtOrages() {
        assertThat(Meteo.risque(48, 199.0)).isEqualTo("Brouillard dense");
        assertThat(Meteo.risque(45, 200.0)).isNull();
        assertThat(Meteo.risque(95, null)).isEqualTo("Orage");
        assertThat(Meteo.risque(0, 75.0)).isNull();
        assertThat(Meteo.risque(null, null)).isNull();
    }
}

package ma.ensmr.edudrive.lecon;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.context.annotation.Profile;

import java.util.List;

@RestController
@Profile("default")
public class LeconController {
    private final LeconService service;

    public LeconController(LeconService service) {
        this.service = service;
    }

    @GetMapping("/lecons")
    public List<LeconDto> lister() {
        return service.lister();
    }
}

package ma.ensmr.edudrive.lecon;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class LeconService {
    private final LeconRepository repository;

    public LeconService(LeconRepository repository) {
        this.repository = repository;
    }

    public List<LeconDto> lister() {
        return repository.findAllByOrderByDebutAsc().stream()
                .map(LeconMapper::toDto)
                .toList();
    }
}

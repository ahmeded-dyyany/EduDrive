package ma.ensmr.edudrive.lecon;

import java.time.LocalDateTime;

public record LeconDto(Long id, String type, LocalDateTime debut, int dureeMinutes) {}

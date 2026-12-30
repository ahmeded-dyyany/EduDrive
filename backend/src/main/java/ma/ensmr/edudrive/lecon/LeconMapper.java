package ma.ensmr.edudrive.lecon;

final class LeconMapper {
    private LeconMapper() {}

    static LeconDto toDto(Lecon lecon) {
        return new LeconDto(lecon.getId(), lecon.getType(), lecon.getDebut(), lecon.getDureeMinutes());
    }
}

package ma.ensmr.edudrive.auth;

public record Compte(long id, String nom, Role role, boolean actif, String motDePasseHache) {
    public enum Role { ELEVE, MONITEUR, SECRETAIRE, ADMINISTRATEUR }
}

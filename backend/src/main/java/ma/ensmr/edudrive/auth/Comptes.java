package ma.ensmr.edudrive.auth;

import java.util.Optional;

public interface Comptes {
    java.util.List<Long> actifs(Compte.Role role);
    Optional<Compte> parContact(String contact);
    Optional<Compte> parId(long id);
    Optional<Compte> parGoogle(String sujet);
    void lierGoogle(long id, String sujet);
    Compte inscrireEleve(String contact, String nom, String hachage);
    void activer(long id);
    void suspendre(long id);
    void reactiver(long id);
    void changerMotDePasse(long id, String hachage);
}

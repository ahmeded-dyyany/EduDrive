package ma.ensmr.edudrive.auth;

import java.util.Optional;

public interface Comptes {
    Optional<Compte> parContact(String contact);
    Optional<Compte> parId(long id);
    Compte inscrireEleve(String contact, String nom, String hachage);
    void activer(long id);
    void changerMotDePasse(long id, String hachage);
}

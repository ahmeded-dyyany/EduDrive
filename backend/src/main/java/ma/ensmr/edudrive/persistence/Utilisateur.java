package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import ma.ensmr.edudrive.auth.Compte;

@Entity
class Utilisateur {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String photo;
    String adresse;
    java.time.Instant bloqueJusqua;
    String contact;
    String nom;
    String hachage;
    boolean actif;
    boolean suspendu;
    @Enumerated(EnumType.STRING)
    Compte.Role role;

    protected Utilisateur() {}

    Compte compte() {
        return new Compte(id, nom, role, actif, hachage);
    }
}

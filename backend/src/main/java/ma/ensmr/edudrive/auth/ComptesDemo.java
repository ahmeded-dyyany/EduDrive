package ma.ensmr.edudrive.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import ma.ensmr.edudrive.api.ErreurApi;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static ma.ensmr.edudrive.auth.Compte.Role.*;

@Component
@Profile("p1 & !postgres")
class ComptesDemo implements Comptes {
    private final Map<String, Compte> comptes;
    private final java.util.Set<Long> suspendus = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> identitesGoogle = new ConcurrentHashMap<>();
    private final AtomicLong identifiants = new AtomicLong(1000);

    ComptesDemo(PasswordEncoder encoder) {
        // Données fictives réservées au profil local p1.
        String hachage = encoder.encode("DemoEdu!26");
        suspendus.add(103L);
        comptes = new ConcurrentHashMap<>(Map.of(
                "eleve1@demo.test", new Compte(101, "Sara", ELEVE, true, hachage),
                "eleve2@demo.test", new Compte(102, "Yassine", ELEVE, true, hachage),
                "eleve3@demo.test", new Compte(104, "Lina", ELEVE, true, hachage),
                "moniteur1@demo.test", new Compte(201, "Amine", MONITEUR, true, hachage),
                "moniteur2@demo.test", new Compte(202, "Salma", MONITEUR, true, hachage),
                "secretaire@demo.test", new Compte(401, "Nora", SECRETAIRE, true, hachage),
                "admin@demo.test", new Compte(402, "Rania", ADMINISTRATEUR, true, hachage),
                "suspendu@demo.test", new Compte(103, "Compte suspendu", ELEVE, false, hachage)));
    }

    public Optional<Compte> parGoogle(String sujet) {
        return Optional.ofNullable(identitesGoogle.get(sujet)).flatMap(this::parId);
    }

    public synchronized void lierGoogle(long id, String sujet) {
        if (Long.valueOf(id).equals(identitesGoogle.get(sujet))) return;
        if (identitesGoogle.containsKey(sujet) || identitesGoogle.containsValue(id)) {
            throw ErreurApi.conflit("GOOGLE_DEJA_LIE", "Une liaison Google existe déjà.", null);
        }
        identitesGoogle.put(sujet, id);
    }

    public java.util.List<Long> actifs(Compte.Role role) {
        return comptes.values().stream().filter(c -> c.actif() && c.role()==role).map(Compte::id).sorted().toList();
    }

    public Optional<Compte> parContact(String contact) {
        return Optional.ofNullable(comptes.get(contact));
    }

    public Optional<Compte> parId(long id) {
        return comptes.values().stream().filter(c -> c.id() == id).findFirst();
    }

    public Compte inscrireEleve(String contact, String nom, String hachage) {
        var compte = new Compte(identifiants.incrementAndGet(), nom, ELEVE, false, hachage);
        if (comptes.putIfAbsent(contact, compte) != null) {
            throw ErreurApi.conflit("CONTACT_EXISTANT", "Ce contact est déjà utilisé.", "contact");
        }
        return compte;
    }

    public synchronized void activer(long id) {
        if (suspendus.contains(id)) throw ErreurApi.interdit();
        comptes.replaceAll((contact, c) -> c.id() == id
                ? new Compte(id, c.nom(), c.role(), true, c.motDePasseHache()) : c);
    }

    public synchronized void reactiver(long id) {
        if (!suspendus.remove(id)) throw ErreurApi.conflit("COMPTE_NON_SUSPENDU","Ce compte n’est pas suspendu.","id");
        activer(id);
    }

    public synchronized void suspendre(long id) {
        if (parId(id).filter(Compte::actif).isEmpty()) throw ErreurApi.conflit("COMPTE_INACTIF","Ce compte est déjà inactif.","id");
        suspendus.add(id);
        comptes.replaceAll((contact, c) -> c.id() == id
                ? new Compte(id, c.nom(), c.role(), false, c.motDePasseHache()) : c);
    }

    public void changerMotDePasse(long id, String hachage) {
        comptes.replaceAll((contact, c) -> c.id() == id
                ? new Compte(id, c.nom(), c.role(), c.actif(), hachage) : c);
    }
}

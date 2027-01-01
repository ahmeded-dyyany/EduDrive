package ma.ensmr.edudrive.dossier;

import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Comptes;
import ma.ensmr.edudrive.auth.InscriptionService;
import ma.ensmr.edudrive.planning.ForfaitService;
import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Profile("postgres")
@Transactional
class DossierService {
    enum Boite { MANUELLE, AUTOMATIQUE }
    enum Nature { IDENTITE, CERTIFICAT_MEDICAL, PHOTO, JUSTIFICATIF }
    enum Etat { MANQUANT, RECU, VALIDE, EXPIRE }

    record Profil(@NotBlank @Size(max=90) String nom, @NotBlank @Size(max=20) String categorie,
                  @Size(max=180) String email, @Size(max=30) String telephone,
                  @Size(max=250) String adresse, Boite boite) {}
    record Eleve(long id, String nom, String contact, String email, String telephone, String adresse,
                 String categorie, String boite, Long referentId, String referent, boolean actif, boolean photo) {}
    record Referent(long id, String nom, String categorie) {}
    record Piece(Nature nature, Etat statut, LocalDate expiration, long revision, boolean fichier) {}
    record Dossier(Eleve eleve, Planning.Forfait forfait, List<Piece> pieces) {}
    record Fichier(String mime, byte[] contenu) {}

    private static final String ELEVES = """
            SELECT u.id, u.nom, u.contact, coalesce(u.email, CASE WHEN u.contact LIKE '%@%' THEN u.contact END) AS email,
                coalesce(u.telephone, CASE WHEN u.contact LIKE '+%' THEN u.contact END) AS telephone,
                u.adresse, e.categorie, e.boite, e.referent_id, m.nom AS referent, u.actif,
                EXISTS (SELECT 1 FROM photo_profil p WHERE p.utilisateur_id = u.id) AS photo
            FROM eleve e JOIN utilisateur u ON u.id = e.id LEFT JOIN utilisateur m ON m.id = e.referent_id
            """;

    private final JdbcClient jdbc;
    private final Planning planning;
    private final Comptes comptes;
    private final InscriptionService inscription;
    private final ForfaitService forfaits;

    DossierService(JdbcClient jdbc, Planning planning, Comptes comptes,
                   InscriptionService inscription, ForfaitService forfaits) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.comptes = comptes;
        this.inscription = inscription;
        this.forfaits = forfaits;
    }

    List<Eleve> lister(String recherche, int page, int taille) {
        if (page < 0 || taille < 1 || taille > 100) throw ErreurApi.refus("PAGE_INVALIDE", "Vérifiez la pagination.", "page");
        return jdbc.sql(ELEVES + """
                WHERE position(lower(?) in lower(u.nom)) > 0 OR position(lower(?) in lower(u.contact)) > 0
                ORDER BY u.nom, u.id LIMIT ? OFFSET ?
                """).params(recherche, recherche, taille, (long)page * taille).query(Eleve.class).list();
    }

    Eleve eleve(long id) {
        return jdbc.sql(ELEVES + " WHERE u.id = ?").param(id).query(Eleve.class).optional()
                .orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    Dossier dossier(long auteur, long id) {
        var eleve = eleve(id);
        var pieces = jdbc.sql("""
                SELECT n.nature, CASE WHEN d.expiration < CURRENT_DATE THEN 'EXPIRE'
                    ELSE coalesce(d.statut, 'MANQUANT') END AS statut, d.expiration,
                    coalesce(d.revision, 0) AS revision, d.contenu IS NOT NULL AS fichier
                FROM (VALUES ('IDENTITE'),('CERTIFICAT_MEDICAL'),('PHOTO'),('JUSTIFICATIF')) n(nature)
                LEFT JOIN document d ON d.eleve_id = ? AND d.nature = n.nature AND d.lecon_id IS NULL
                ORDER BY n.nature
                """).param(id).query(Piece.class).list();
        planning.tracer(auteur, "LECTURE_DOSSIER", id, "Dossier administratif");
        return new Dossier(eleve, planning.forfait(id).orElse(null), pieces);
    }

    Dossier inscrire(long auteur, String contact, String motDePasse, Profil profil, long modeleId) {
        planning.verrouiller();
        var compte = comptes.inscrireEleve(InscriptionService.contact(contact), profil.nom().strip(),
                inscription.hacher(motDePasse));
        comptes.activer(compte.id());
        modifier(auteur, compte.id(), profil);
        forfaits.attribuer(auteur, compte.id(), modeleId);
        planning.tracer(auteur, "INSCRIPTION_GUICHET", compte.id(), "Création du dossier");
        return dossier(auteur, compte.id());
    }

    Eleve modifier(long auteur, long id, Profil profil) {
        planning.verrouiller();
        var actuel = eleve(id);
        String categorie = profil.categorie().strip().toUpperCase(java.util.Locale.ROOT);
        if (jdbc.sql("SELECT nom FROM categorie_permis WHERE nom = ?").param(categorie)
                .query(String.class).optional().isEmpty()) {
            throw ErreurApi.refus("CATEGORIE_INCONNUE", "Choisissez une catégorie proposée par l’école.", "categorie");
        }
        String email = coordonnee(profil.email(), true);
        String telephone = coordonnee(profil.telephone(), false);
        if (actuel.referentId() != null && !habilite(actuel.referentId(), categorie)) {
            throw ErreurApi.conflit("REFERENT_INCOMPATIBLE", "Choisissez un référent habilité pour cette catégorie.", "categorie");
        }
        jdbc.sql("UPDATE utilisateur SET nom=?,email=?,telephone=?,adresse=? WHERE id=?")
                .param(profil.nom().strip()).param(email).param(telephone).param(profil.adresse()).param(id).update();
        jdbc.sql("UPDATE eleve SET categorie=?,boite=? WHERE id=?").param(categorie)
                .param(profil.boite() == null ? null : profil.boite().name()).param(id).update();
        if (planning.agenda(id, null, null, null).stream().filter(l -> l.statut() == Planning.Statut.CONFIRMEE)
                .anyMatch(l -> !planning.compatible(id, l.creneau()))) {
            throw ErreurApi.conflit("LECON_INCOMPATIBLE", "Réaffectez les leçons confirmées avant de modifier le permis.", "categorie");
        }
        planning.tracer(auteur, "MODIFICATION_PROFIL", id, "Coordonnées et permis");
        return eleve(id);
    }

    private String coordonnee(String valeur, boolean email) {
        if (valeur == null || valeur.isBlank()) return null;
        String normalisee = InscriptionService.contact(valeur);
        if (normalisee.contains("@") != email) {
            throw ErreurApi.refus("COORDONNEE_INVALIDE", "Vérifiez les coordonnées.", email ? "email" : "telephone");
        }
        return normalisee;
    }

    List<Referent> referents(String categorie) {
        return jdbc.sql("""
                SELECT u.id, u.nom, h.categorie FROM habilitation h JOIN utilisateur u ON u.id=h.moniteur_id
                WHERE u.actif AND h.categorie=? ORDER BY u.nom,u.id
                """).param(categorie).query(Referent.class).list();
    }

    private boolean habilite(long moniteur, String categorie) {
        return referents(categorie).stream().anyMatch(r -> r.id() == moniteur);
    }

    Eleve affecter(long auteur, long id, long moniteur) {
        planning.verrouiller();
        var eleve = eleve(id);
        if (!habilite(moniteur, eleve.categorie())) {
            throw ErreurApi.refus("HABILITATION_ABSENTE", "Le moniteur doit être actif et habilité.", "moniteurId");
        }
        jdbc.sql("UPDATE eleve SET referent_id=? WHERE id=?").params(moniteur,id).update();
        planning.tracer(auteur, "REFERENT", id, "Moniteur " + moniteur);
        return eleve(id);
    }

    void joindre(long auteur, long id, Fichier photo) {
        if (jdbc.sql("""
                UPDATE signalement SET photo=?,mime_photo=?
                WHERE id=? AND auteur_id=? AND vehicule_id IS NOT NULL AND statut<>'RESOLU'
                """).params(photo.contenu(),photo.mime(),id,auteur).update()!=1) throw ErreurApi.introuvable("id");
        planning.tracer(auteur,"PHOTO_INCIDENT",id,"Dépôt");
    }

    Fichier incident(long auteur, long id) {
        var photo = jdbc.sql("""
                SELECT mime_photo AS mime, photo AS contenu FROM signalement
                WHERE id=? AND photo IS NOT NULL AND vehicule_id IS NOT NULL
                """).param(id).query(Fichier.class).optional().orElseThrow(() -> ErreurApi.introuvable("id"));
        planning.tracer(auteur,"PHOTO_INCIDENT",id,"Lecture");
        return photo;
    }

    void photo(long id, Fichier fichier) {
        eleve(id);
        jdbc.sql("""
                INSERT INTO photo_profil(utilisateur_id,mime,contenu) VALUES (?,?,?)
                ON CONFLICT (utilisateur_id) DO UPDATE SET mime=excluded.mime, contenu=excluded.contenu
                """).param(id).param(fichier.mime()).param(fichier.contenu()).update();
        planning.tracer(id, "PHOTO_PROFIL", id, "Photo modifiée");
    }

    Fichier photo(long id) {
        return jdbc.sql("SELECT mime, contenu FROM photo_profil WHERE utilisateur_id=?").param(id)
                .query(Fichier.class).optional().orElseThrow(() -> ErreurApi.introuvable("photo"));
    }

    void deposer(long auteur, long id, Nature nature, Fichier fichier, LocalDate expiration) {
        planning.verrouiller();
        eleve(id);
        if (expiration != null && expiration.isBefore(LocalDate.now(java.time.ZoneId.of("Africa/Casablanca")))) {
            throw ErreurApi.refus("PIECE_EXPIREE", "La pièce est déjà expirée.", "expiration");
        }
        jdbc.sql("""
                INSERT INTO document (eleve_id,nature,statut,mime,contenu,expiration,revision)
                VALUES (?,?,'RECU',?,?,?,1)
                ON CONFLICT (eleve_id,nature) WHERE lecon_id IS NULL DO UPDATE
                SET statut='RECU', mime=excluded.mime, contenu=excluded.contenu, expiration=excluded.expiration,
                    revision=document.revision+1, reference_stockage=NULL
                """).param(id).param(nature.name()).param(fichier.mime()).param(fichier.contenu()).param(expiration).update();
        planning.tracer(auteur, "DEPOT_PIECE", id, nature.name());
    }

    Fichier piece(long auteur, long id, Nature nature) {
        var fichier = jdbc.sql("""
                SELECT mime,contenu FROM document WHERE eleve_id=? AND nature=?
                AND lecon_id IS NULL AND contenu IS NOT NULL
                """).params(id,nature.name()).query(Fichier.class).optional()
                .orElseThrow(() -> ErreurApi.introuvable("nature"));
        planning.tracer(auteur, "LECTURE_PIECE", id, nature.name());
        return fichier;
    }

    void decision(long auteur, long id, Nature nature, long revision, boolean valider) {
        planning.verrouiller();
        int lignes = jdbc.sql("""
                UPDATE document SET statut=?, revision=revision+1 WHERE eleve_id=? AND nature=?
                AND lecon_id IS NULL AND statut='RECU' AND revision=?
                AND (expiration IS NULL OR expiration >= CURRENT_DATE)
                """).params(valider ? "VALIDE" : "MANQUANT", id, nature.name(), revision).update();
        if (lignes == 0) throw ErreurApi.conflit("PIECE_MODIFIEE", "Actualisez le dossier avant la décision.", "revision");
        planning.tracer(auteur, "DECISION_PIECE", id, nature.name() + (valider ? " validée" : " refusée"));
        planning.alerter(id, "PIECE-" + nature + "-" + (revision+1),
                "Pièce " + nature + (valider ? " validée." : " refusée. Merci de fournir une nouvelle pièce."));
    }
}

package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.persistence.Reservations;
import ma.ensmr.edudrive.persistence.ContexteAudit;
import ma.ensmr.edudrive.persistence.JournalAudit;
import ma.ensmr.edudrive.persistence.ListeAttente;
import ma.ensmr.edudrive.persistence.Synchronisations;
import ma.ensmr.edudrive.persistence.Trajets;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
@Profile("postgres")
class PlanningPostgres extends PlanningJdbc {
    private final Reservations reservations;
    private final org.springframework.context.ApplicationEventPublisher evenements;

    private final JournalAudit journal;
    private final ListeAttente file;
    private final Synchronisations synchronisations;
    private final Trajets trajets;
    private final tools.jackson.databind.ObjectMapper json;

    PlanningPostgres(JdbcClient jdbc, Reservations reservations, org.springframework.context.ApplicationEventPublisher evenements,
                     JournalAudit journal, ListeAttente file, Synchronisations synchronisations, Trajets trajets,
                     tools.jackson.databind.ObjectMapper json) {
        super(jdbc);
        this.evenements = evenements;
        this.reservations = reservations;
        this.journal = journal;
        this.file = file;
        this.synchronisations = synchronisations;
        this.trajets = trajets;
        this.json = json;
    }

    @Override
    protected String table(String nom) {
        return switch (nom) {
            case "lecon" -> "reservation";
            case "vehicule" -> "flotte";
            case "creneau" -> "offre";
            case "examen" -> "session_examen";
            default -> nom;
        };
    }

    @Override
    protected String disponibilite() { return "(v.disponible AND c.valide)"; }

    protected String colonneRevision() { return "version"; }

    @Override
    public int delaiReservation(int defaut) {
        return jdbc.sql("SELECT valeur::integer FROM parametre WHERE cle='delai_reservation'")
                .query(Integer.class).optional().orElse(defaut);
    }

    @Override
    public long confirmer(long eleve, long creneau, String operation) {
        long id = jdbc.sql("""
                INSERT INTO reservation(eleve_id,creneau_id,creneau_reserve,operation_id,statut)
                VALUES (?,?,?,?,'DEMANDEE') RETURNING id
                """).params(eleve,creneau,creneau,operation).query(Long.class).single();
        jdbc.sql("UPDATE reservation SET statut='PLANIFIEE' WHERE id=?").param(id).update();
        jdbc.sql("UPDATE reservation SET statut='CONFIRMEE' WHERE id=?").param(id).update();
        return id;
    }

    @Override
    public List<Attente> attente(long creneau) {
        return file.file(creneau).stream().map(ma.ensmr.edudrive.persistence.Attente::vue).toList();
    }

    @Override
    public void rejoindre(long eleve, long creneau) {
        file.inscrire(eleve,creneau,0);
    }

    @Override
    public void inviter(long eleve, long creneau) {
        jdbc.sql("""
                INSERT INTO place_flash(eleve_id,creneau_id,expiration)
                VALUES (?,?,clock_timestamp()+interval '10 minutes')
                ON CONFLICT (creneau_id,eleve_id) DO UPDATE SET expiration=excluded.expiration
                """).params(eleve,creneau).update();
    }

    @Override
    public boolean flash(long eleve, long creneau) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT FROM place_flash WHERE eleve_id=? AND creneau_id=? AND expiration>clock_timestamp())
                """).params(eleve,creneau).query(Boolean.class).single();
    }

    @Override
    public void cloreFlash(long creneau) {
        jdbc.sql("DELETE FROM place_flash WHERE creneau_id=? OR expiration<=now()").param(creneau).update();
    }

    // Les opérations multi-créneaux (report, arbitrage...) sont exclusives.
    public void verrouiller() {
        ContexteAudit.transmettre(jdbc);
        jdbc.sql("SELECT pg_advisory_xact_lock(31001)").query().listOfRows();
    }

    public void verrouillerReservation(long eleve, long creneau) {
        ContexteAudit.transmettre(jdbc);
        jdbc.sql("SELECT pg_advisory_xact_lock_shared(31001)").query().listOfRows();
        jdbc.sql("SELECT eleve_id FROM forfait WHERE eleve_id = ? FOR UPDATE").param(eleve).query(Long.class).list();
        jdbc.sql("SELECT id FROM creneau WHERE id = ? FOR SHARE").param(creneau).query(Long.class).list();
        jdbc.sql("SELECT id FROM moniteur WHERE id = (SELECT moniteur_id FROM creneau WHERE id = ?) FOR UPDATE")
                .param(creneau).query(Long.class).list();
        jdbc.sql("SELECT id FROM vehicule WHERE id = (SELECT vehicule_id FROM creneau WHERE id = ?) FOR UPDATE")
                .param(creneau).query(Long.class).list();
    }

    public List<Lecon> chevauchements(Creneau c, long eleve) {
        return sql(LECONS + """
                WHERE l.statut <> 'ANNULEE' AND l.plage && tsrange(?, ?, '[)')
                  AND (l.eleve_id = ? OR l.moniteur_id = ? OR l.vehicule_id = ?)
                """).params(c.debut(), c.fin(), eleve, c.moniteurId(), c.vehiculeId()).query(LECON).list();
    }

    @Override
    public ErreurApi conflit(Creneau c, long eleve, Long ignorer) {
        var autres = chevauchements(c, eleve).stream().filter(l -> ignorer == null || l.id() != ignorer).toList();
        var conflit = ReservationService.conflit(c, eleve, autres, false);
        if (conflit != null) return conflit;
        boolean complet = jdbc.sql("""
                SELECT coalesce(pic_lieu(nom, tsrange(?, ?, '[)'), ?) >= capacite, false)
                FROM lieu WHERE nom = ?
                """).param(c.debut()).param(c.fin()).param(ignorer).param(c.lieu()).query(Boolean.class).single();
        return complet ? ErreurApi.conflit("LIEU_OCCUPE", "La capacité du lieu est atteinte.", "lieu") : null;
    }

    @Override
    public java.util.Set<String> proches(String lieu) {
        if (lieu==null) return java.util.Set.of();
        return java.util.Set.copyOf(jdbc.sql("""
                SELECT b.nom FROM lieu a CROSS JOIN lieu b
                WHERE lower(a.nom)=lower(?) AND a.latitude IS NOT NULL AND b.latitude IS NOT NULL
                AND sin(radians(b.latitude-a.latitude)/2)^2
                    +cos(radians(a.latitude))*cos(radians(b.latitude))*sin(radians(b.longitude-a.longitude)/2)^2
                    <= sin(5.0/(2*6371))^2
                """).param(lieu).query(String.class).list());
    }

    @Override
    public Optional<Long> referent(long eleve) {
        return jdbc.sql("SELECT referent_id FROM eleve WHERE id = ? AND referent_id IS NOT NULL")
                .param(eleve).query(Long.class).optional();
    }

    // Les données historiques sans catégorie ou sans habilitation restent utilisables.
    private static final String COMPATIBILITE = """
            (e.categorie IS NULL OR t.categorie IS NULL OR e.categorie = t.categorie)
            AND (voiture.categorie IS NULL OR t.categorie IS NULL OR voiture.categorie = t.categorie)
            AND (e.categorie IS NULL OR voiture.categorie IS NULL OR e.categorie = voiture.categorie)
            AND (e.boite IS NULL OR e.boite = voiture.boite)
            AND (coalesce(t.categorie, e.categorie, voiture.categorie) IS NULL
                OR NOT EXISTS (SELECT 1 FROM habilitation h WHERE h.moniteur_id = c.moniteur_id)
                OR EXISTS (SELECT 1 FROM habilitation h WHERE h.moniteur_id = c.moniteur_id
                    AND h.categorie = coalesce(t.categorie, e.categorie, voiture.categorie)))
            """;

    public boolean compatible(long eleve, Creneau c) {
        return jdbc.sql("""
                SELECT %s FROM eleve e JOIN creneau c ON c.id = ?
                JOIN type_lecon t ON t.nom = c.type_lecon JOIN vehicule voiture ON voiture.id = c.vehicule_id
                WHERE e.id = ?
                """.formatted(COMPATIBILITE)).params(c.id(), eleve).query(Boolean.class).optional().orElse(false);
    }

    public List<Creneau> offres(long eleve, LocalDateTime minimum, LocalDate date, Long moniteur,
                                String type, Integer duree) {
        return sql(CRENEAUX + """
                JOIN lieu site ON site.nom = c.lieu
                JOIN eleve e ON e.id = :eleve JOIN type_lecon t ON t.nom = c.type_lecon
                JOIN vehicule voiture ON voiture.id = c.vehicule_id
                WHERE (site.capacite IS NULL OR pic_lieu(c.lieu, tsrange(c.debut,
                    c.debut + c.duree_minutes * interval '1 minute', '[)'), NULL) < site.capacite)
                  AND (%s)
                  AND c.valide AND v.disponible AND c.debut >= :minimum
                  AND c.debut >= :debut AND c.debut < :fin
                  AND (:moniteur::bigint IS NULL OR c.moniteur_id = :moniteur)
                  AND (:type::text IS NULL OR lower(c.type_lecon) = lower(:type))
                  AND (:duree::integer IS NULL OR c.duree_minutes = :duree)
                  AND NOT EXISTS (
                      SELECT FROM reservation r WHERE r.statut <> 'ANNULEE'
                        AND r.plage && tsrange(c.debut, c.debut + c.duree_minutes * interval '1 minute', '[)')
                        AND (r.eleve_id = :eleve OR r.moniteur_id = c.moniteur_id OR r.vehicule_id = c.vehicule_id))
                ORDER BY c.debut, c.id
                """.formatted(COMPATIBILITE)).param("minimum", minimum).param("debut", debut(date)).param("fin", fin(date))
                .param("moniteur", moniteur).param("type", type).param("duree", duree)
                .param("eleve", eleve).query(CRENEAU).list();
    }

    private LocalDateTime debut(LocalDate date) {
        return (date == null ? LocalDate.of(1, 1, 1) : date).atStartOfDay();
    }

    private LocalDateTime fin(LocalDate date) {
        return (date == null ? LocalDate.of(10000, 1, 1) : date.plusDays(1)).atStartOfDay();
    }

    public List<Lecon> agenda(Long eleve, Long moniteur, Long vehicule, LocalDate date) {
        return reservations.agenda(eleve, moniteur, vehicule, debut(date), fin(date));
    }

    public Map<Statut, Long> totaux(LocalDate debut, LocalDate fin) {
        return reservations.totaux(debut(debut), fin(fin)).stream()
                .collect(Collectors.toMap(Reservations.Total::statut, Reservations.Total::nombre));
    }

    public void attribuer(Forfait f, long modeleId) {
        jdbc.sql("""
                INSERT INTO forfait (eleve_id, solde, fin_validite, minutes_initiales, examens_blancs, modele_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(f.eleveId(), f.soldeMinutes(), f.finValidite(), f.minutesInitiales(),
                        f.examensBlancs(), modeleId).update();
    }

    public List<Forfait> soldes(boolean epuises, LocalDate echeance) {
        return jdbc.sql("""
                SELECT eleve_id, solde AS solde_minutes, fin_validite, minutes_initiales, examens_blancs
                FROM forfait WHERE (NOT ? OR solde <= 0) AND fin_validite <= ? ORDER BY eleve_id
                """).params(epuises, echeance == null ? LocalDate.of(9999, 12, 31) : echeance)
                .query(Forfait.class).list();
    }

    public List<Vehicule> vehiculesDisponibles() {
        return jdbc.sql("""
                SELECT v.id, v.immatriculation, v.categorie, v.boite, 'DISPONIBLE' AS etat
                FROM vehicule v JOIN flotte f ON f.id = v.id WHERE f.disponible ORDER BY v.id
                """).query(Vehicule.class).list();
    }

    public List<Vehicule> parc() {
        return jdbc.sql("""
                SELECT id, immatriculation, categorie, boite,
                    CASE WHEN etat = 'SERVICE' AND disponible THEN 'DISPONIBLE'
                         WHEN etat = 'SERVICE' THEN 'HORS_SERVICE' ELSE etat END AS etat
                FROM vehicule ORDER BY id
                """).query(Vehicule.class).list();
    }

    public void etatVehicule(long id, String etat) {
        boolean disponible = etat.equals("DISPONIBLE");
        jdbc.sql("UPDATE vehicule SET etat = ?, disponible = ? WHERE id = ?")
                .params(disponible ? "SERVICE" : etat, disponible, id).update();
    }

    public long publier(Creneau c) {
        if (jdbc.sql("""
                SELECT 1 FROM type_lecon t JOIN vehicule v ON v.id=?
                JOIN habilitation h ON h.categorie=t.categorie AND h.moniteur_id=?
                WHERE t.nom=? AND v.categorie=t.categorie
                """).params(c.vehiculeId(),c.moniteurId(),c.type()).query(Integer.class).optional().isEmpty()) {
            throw ErreurApi.refus("CATEGORIE_INCOMPATIBLE", "Vérifiez le véhicule et les habilitations du moniteur.", "type");
        }
        if (jdbc.sql("SELECT 1 FROM duree_autorisee WHERE type_lecon = ? AND minutes = ?")
                .params(c.type(), c.dureeMinutes()).query(Integer.class).optional().isEmpty()) {
            throw ErreurApi.refus("TYPE_INVALIDE", "Vérifiez le type de conduite et la durée.", "type");
        }
        if (jdbc.sql("SELECT 1 FROM lieu WHERE nom = ?").param(c.lieu()).query(Integer.class).optional().isEmpty()) {
            throw ErreurApi.refus("LIEU_INCONNU", "Choisissez un lieu enregistré.", "lieu");
        }
        return jdbc.sql("""
                INSERT INTO creneau (debut,duree_minutes,type_lecon,moniteur_id,vehicule_id,lieu)
                VALUES (?,?,?,?,?,?) RETURNING id
                """).params(c.debut(), c.dureeMinutes(), c.type(), c.moniteurId(), c.vehiculeId(), c.lieu())
                .query(Long.class).single();
    }

    public List<Plage> plages() {
        return jdbc.sql("""
                SELECT id, moniteur_id, debut, fin, nature = 'TRAVAIL' AS disponible, motif,
                    CASE WHEN statut = 'VALIDEE' THEN 'ACCEPTEE' ELSE statut END AS statut, valideur_id AS decideur_id
                FROM disponibilite ORDER BY debut,id
                """).query(Plage.class).list();
    }

    public long soumettre(Plage p) {
        return jdbc.sql("""
                INSERT INTO disponibilite (moniteur_id,debut,fin,nature,motif,statut)
                VALUES (?,?,?,?,?,'EN_ATTENTE') RETURNING id
                """).params(p.moniteurId(), p.debut(), p.fin(), p.disponible() ? "TRAVAIL" : "INDISPONIBLE", p.motif())
                .query(Long.class).single();
    }

    public void arbitrer(long id, Decision decision, long auteur) {
        jdbc.sql("UPDATE disponibilite SET statut = ?, valideur_id = ?, decide_le = now() WHERE id = ?")
                .params(decision == Decision.ACCEPTEE ? "VALIDEE" : decision.name(), auteur, id).update();
    }

    public void rappelerPieces(LocalDate date, int jours) {
        var incomplets = jdbc.sql("""
                SELECT e.id, n.nature, coalesce(d.revision,0) AS revision,
                    CASE WHEN d.statut = 'EXPIRE' OR d.expiration < :date THEN 'EXPIREE'
                         WHEN d.expiration <= :limite THEN 'ECHEANCE'
                         ELSE 'MANQUANTE' END AS motif
                FROM eleve e JOIN utilisateur u ON u.id=e.id
                CROSS JOIN (VALUES ('IDENTITE'),('CERTIFICAT_MEDICAL'),('PHOTO'),('JUSTIFICATIF')) n(nature)
                LEFT JOIN document d ON d.eleve_id=e.id AND d.nature=n.nature AND d.lecon_id IS NULL
                WHERE u.actif AND (d.id IS NULL OR d.statut IN ('MANQUANT','EXPIRE') OR d.expiration <= :limite)
                """).param("date",date).param("limite",date.plusDays(jours))
                .query((rs,i) -> new PieceARevoir(rs.getLong("id"),rs.getString("nature"),
                        rs.getLong("revision"),rs.getString("motif"))).list();
        for (var p : incomplets) {
            String cle = "DOSSIER-" + p.nature() + "-" + p.revision() + "-" + p.motif();
            String message = switch (p.motif()) {
                case "ECHEANCE" -> "Pièce bientôt expirée";
                case "EXPIREE" -> "Pièce expirée";
                default -> "Pièce manquante";
            };
            alerter(p.id(),cle,message + " · " + p.nature() + ". Contactez le secrétariat.");
        }
    }

    private record PieceARevoir(long id, String nature, long revision, String motif) {}

    public void tracer(long auteur, String action, long cible, String detail) {
        journal.tracer(auteur==0 ? null : auteur,action,cible,detail,ContexteAudit.ip(),null,null);
        if (FluxPlanning.CHANGEMENTS.contains(action)) evenements.publishEvent(new FluxPlanning.Changement(null));
    }

    @Override
    public List<Notification> notifications(long destinataireId) {
        return jdbc.sql("""
                SELECT id,lecon_id,message,date_envoi,lue_le IS NOT NULL AS lue
                FROM notification WHERE destinataire_id=? ORDER BY id DESC
                """).param(destinataireId).query(Notification.class).list();
    }

    @Override
    public void notifier(long destinataireId, long leconId, String message) {
        jdbc.sql("INSERT INTO notification(destinataire_id,lecon_id,message,famille) VALUES (?,?,?,'PLANNING')")
                .params(destinataireId,leconId,message).update();
        evenements.publishEvent(new FluxPlanning.Changement(destinataireId));
    }

    @Override
    public void alerter(long dest, String cle, String message) {
        if (jdbc.sql("INSERT INTO alerte (destinataire,cle) VALUES (?,?) ON CONFLICT DO NOTHING")
                .params(dest,cle).update() == 1) {
            String famille = switch (cle.split("-",2)[0]) {
                case "EXAMEN","CONVOCATION","RESULTAT","PRET" -> "EXAMEN";
                case "MESSAGE","ANNONCE" -> "MESSAGE";
                case "SOLDE","FIN" -> "FORFAIT";
                default -> "GENERAL";
            };
            jdbc.sql("INSERT INTO notification (destinataire_id,message,famille) VALUES (?,?,?)")
                    .params(dest,message,famille).update();
            evenements.publishEvent(new FluxPlanning.Changement(dest));
        }
    }

    public List<Journal> journal(int page, int taille) {
        return jdbc.sql("""
                SELECT id, coalesce(auteur_id,0) AS auteur_id, action, cible, motif AS detail,
                    instant AT TIME ZONE 'Africa/Casablanca' AS date_action
                FROM audit ORDER BY id DESC LIMIT ? OFFSET ?
                """).params(taille, (long) page * taille).query(Journal.class).list();
    }

    public Optional<Operation> operation(long moniteur, String operationId) {
        return synchronisations.operation(moniteur,operationId);
    }

    public void memoriser(long moniteur, String operationId, Operation op) {
        if (synchronisations.enregistrer(moniteur,operationId,json.writeValueAsString(op))!=1) {
            throw ErreurApi.conflit("OPERATION_REUTILISEE","Identifiant déjà utilisé.","operationId");
        }
    }

    public void noter(long id, int seance, int moniteur, String commentaire) {
        int lignes = jdbc.sql("""
                INSERT INTO avis (lecon_id,note,moniteur,commentaire) VALUES (?,?,?,?)
                ON CONFLICT (lecon_id) DO NOTHING
                """).param(id).param(seance).param(moniteur).param(commentaire).update();
        if (lignes == 0) throw ErreurApi.conflit("AVIS_EXISTANT", "Un avis existe déjà pour cette leçon.", "id");
    }

    public void produireCode(long id, String code, LocalDateTime expiration) {
        int lignes = jdbc.sql("""
                INSERT INTO suivi (lecon_id,code_presence,expiration) VALUES (?,?,?)
                ON CONFLICT (lecon_id) DO UPDATE SET code_presence = excluded.code_presence, expiration = excluded.expiration
                WHERE suivi.presence IS NULL
                """).params(id,code,expiration).update();
        if (lignes == 0) throw ErreurApi.conflit("PRESENCE_VALIDEE", "Présence déjà confirmée.", "id");
    }

    public boolean pointer(long id, String code, LocalDateTime maintenant) {
        return jdbc.sql("""
                UPDATE suivi SET presence = now(), code_presence = NULL
                WHERE lecon_id = ? AND code_presence = ? AND expiration > ? AND presence IS NULL
                """).params(id,code,maintenant).update() == 1;
    }

    public void consentir(long id, boolean actif) {
        if (actif) {
            jdbc.sql("""
                    INSERT INTO suivi (lecon_id,consentement) VALUES (?,clock_timestamp())
                    ON CONFLICT (lecon_id) DO UPDATE SET consentement = clock_timestamp(), retrait = NULL
                    WHERE suivi.consentement IS NULL OR suivi.retrait IS NOT NULL
                    """).param(id).update();
        } else {
            jdbc.sql("UPDATE suivi SET retrait = clock_timestamp() WHERE lecon_id = ? AND consentement IS NOT NULL")
                    .param(id).update();
        }
    }

    public boolean consentement(long id) {
        return jdbc.sql("SELECT consentement IS NOT NULL AND retrait IS NULL FROM suivi WHERE lecon_id = ?")
                .param(id).query(Boolean.class).optional().orElse(false);
    }

    public List<Position> positions(long id) {
        var zone = java.time.ZoneId.of("Africa/Casablanca");
        return trajets.parcours(id).stream().map(p -> new Position(
                LocalDateTime.ofInstant(p.instant(),zone),p.latitude(),p.longitude())).toList();
    }

    public void enregistrer(long id, Position p) {
        jdbc.sql("INSERT INTO position_gps (lecon_id,instant,latitude,longitude) VALUES (?,clock_timestamp(),?,?)")
                .params(id,p.latitude(),p.longitude()).update();
    }

    public List<Releve> releves(long id) {
        return jdbc.sql("""
                SELECT true AS depart, km_depart AS kilometrage, carburant_depart AS carburant
                FROM suivi WHERE lecon_id = ? AND km_depart IS NOT NULL
                UNION ALL
                SELECT false, km_fin, carburant_fin FROM suivi WHERE lecon_id = ? AND km_fin IS NOT NULL
                ORDER BY depart DESC
                """).params(id,id).query(Releve.class).list();
    }

    public int kilometrage(long vehicule) {
        return jdbc.sql("SELECT coalesce(kilometrage,0) FROM vehicule WHERE id = ?").param(vehicule).query(Integer.class).single();
    }

    public void relever(long lecon, long vehicule, Releve r) {
        String requete = r.depart() ? """
                INSERT INTO suivi (lecon_id,km_depart,carburant_depart) VALUES (?,?,?)
                ON CONFLICT (lecon_id) DO UPDATE SET km_depart = excluded.km_depart, carburant_depart = excluded.carburant_depart
                """ : "UPDATE suivi SET km_fin = ?, carburant_fin = ? WHERE lecon_id = ?";
        if (r.depart()) jdbc.sql(requete).params(lecon,r.kilometrage(),r.carburant()).update();
        else jdbc.sql(requete).params(r.kilometrage(),r.carburant(),lecon).update();
        jdbc.sql("UPDATE vehicule SET kilometrage = ?, carburant = ? WHERE id = ?")
                .params(r.kilometrage(),r.carburant(),vehicule).update();
    }

    public void annoter(long lecon, long moniteur, String texte) {
        jdbc.sql("""
                INSERT INTO note_privee (lecon_id,moniteur_id,texte) VALUES (?,?,?)
                ON CONFLICT (lecon_id) DO UPDATE SET texte = excluded.texte, moniteur_id = excluded.moniteur_id
                """).params(lecon,moniteur,texte).update();
    }

    public void evaluer(Evaluation e) {
        if (jdbc.sql("SELECT lecon_id FROM bilan_signe WHERE lecon_id=?").param(e.leconId()).query(Long.class).optional().isPresent()) {
            throw ErreurApi.conflit("BILAN_SIGNE", "Le bilan signé est figé.", "leconId");
        }
        if (jdbc.sql("SELECT nom FROM competence WHERE nom = ? AND active").param(e.competence()).query(String.class).optional().isEmpty()) {
            throw ErreurApi.refus("COMPETENCE_INCONNUE", "Choisissez une compétence du référentiel.", "competence");
        }
        super.evaluer(e);
    }
}

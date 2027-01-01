package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.persistence.Indicateurs;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class StatistiquesController {
    private final Indicateurs indicateurs;
    private final Planning planning;

    StatistiquesController(Indicateurs indicateurs, Planning planning) {
        this.indicateurs = indicateurs;
        this.planning = planning;
    }

    record Detail(LocalDate debut, LocalDate fin, Indicateurs.Jour bilan,
                  List<Indicateurs.Activite> activite, List<Indicateurs.Ressource> occupation,
                  List<Indicateurs.Demande> demandes, List<Indicateurs.Niveau> niveaux,
                  List<Indicateurs.Resultats> examens) {}

    enum Periode { JOUR, SEMAINE, MOIS }

    @GetMapping(value="/statistiques/rapport.pdf", produces="application/pdf")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    org.springframework.http.ResponseEntity<byte[]> rapport(@AuthenticationPrincipal Jwt jwt,
            @RequestParam LocalDate date, @RequestParam Periode periode) {
        if (date.getYear()<1900 || date.getYear()>9998) throw ErreurApi.refus("DATE_INVALIDE","Date hors limites.","date");
        LocalDate du = switch (periode) {
            case JOUR -> date;
            case SEMAINE -> date.with(java.time.DayOfWeek.MONDAY);
            case MOIS -> date.withDayOfMonth(1);
        };
        LocalDate au = switch (periode) {
            case JOUR -> du;
            case SEMAINE -> du.plusDays(6);
            case MOIS -> du.plusMonths(1).minusDays(1);
        };
        var bilan = indicateurs.bilan(du,au.plusDays(1));
        var sortie = new java.io.ByteArrayOutputStream();
        try (var document = new org.openpdf.text.Document()) {
            org.openpdf.text.pdf.PdfWriter.getInstance(document,sortie);
            document.open();
            document.add(new org.openpdf.text.Paragraph("EduDrive   /   Activité du " + du + " au " + au,
                    new org.openpdf.text.Font(org.openpdf.text.Font.HELVETICA,16,1)));
            document.add(new org.openpdf.text.Paragraph("Élèves participants  " + bilan.participants()
                    + "     Leçons  " + bilan.lecons() + "     Absences  " + bilan.absences()));
            document.add(new org.openpdf.text.Paragraph("Minutes réservées  " + bilan.minutesReservees()
                    + "     Minutes réalisées  " + bilan.minutesReelles().setScale(0,java.math.RoundingMode.HALF_UP)));
            var tableau = new org.openpdf.text.pdf.PdfPTable(4);
            tableau.setSpacingBefore(18);
            tableau.setWidthPercentage(100);
            for (String titre : List.of("Épreuve","Moniteur","Résultats","Réussite")) tableau.addCell(titre);
            tableau.setHeaderRows(1);
            var resultats = indicateurs.examens(du,au.plusDays(1));
            for (var r : resultats) {
                tableau.addCell(r.nature());
                tableau.addCell(r.moniteurId()==null ? "Non affecté" : r.moniteurId().toString());
                tableau.addCell(Long.toString(r.resultats()));
                tableau.addCell(r.reussitePct()+" %");
            }
            if (resultats.isEmpty()) document.add(new org.openpdf.text.Paragraph("Aucun résultat d’examen sur la période."));
            else document.add(tableau);
        }
        planning.tracer(Long.parseLong(jwt.getSubject()),"RAPPORT_PDF",0,du+" au "+au);
        return org.springframework.http.ResponseEntity.ok().header("Content-Disposition",
                "attachment; filename=edudrive-"+periode+"-"+du+".pdf").body(sortie.toByteArray());
    }

    @GetMapping("/statistiques/detail")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    Detail detail(@AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate debut, @RequestParam LocalDate fin) {
        if (fin.isBefore(debut) || fin.equals(LocalDate.MAX) || debut.until(fin, java.time.temporal.ChronoUnit.DAYS) > 365) {
            throw ErreurApi.refus("PERIODE_INVALIDE", "Choisissez une période de 366 jours maximum.", "fin");
        }
        var limite = fin.plusDays(1);
        planning.tracer(Long.parseLong(jwt.getSubject()), "LECTURE_STATISTIQUES", 0, debut + " au " + fin);
        return new Detail(debut,fin,indicateurs.bilan(debut,limite),indicateurs.activite(debut,limite,null),
                indicateurs.occupation(debut.atStartOfDay(),limite.atStartOfDay()), indicateurs.demandes(debut,limite),
                indicateurs.niveaux(debut,limite), indicateurs.examens(debut,limite));
    }
}

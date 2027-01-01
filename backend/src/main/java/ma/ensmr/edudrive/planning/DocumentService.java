package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import org.openpdf.text.*;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Profile("p1")
class DocumentService {
    private final PlanningService service;
    private final Planning planning;

    DocumentService(PlanningService service, Planning planning) {
        this.service = service;
        this.planning = planning;
    }

    @Transactional
    byte[] livret(long auteur, Compte.Role role, long eleve, Long lecon) {
        return livret(auteur, role, eleve, lecon, null);
    }

    byte[] livret(long auteur, Compte.Role role, long eleve, Long lecon, byte[] signature) {
        var notes = service.livret(auteur,role,eleve).stream().collect(Collectors.groupingBy(Planning.Evaluation::leconId));
        var lecons = service.lister(eleve,Compte.Role.ELEVE,null,null,null,null,null,Planning.Statut.TERMINEE,null,null)
                .stream().filter(l -> lecon==null || l.id()==lecon).toList();
        if (lecons.isEmpty()) throw ErreurApi.introuvable("lecon");
        planning.tracer(auteur,"EXPORT_PDF",eleve,lecon==null ? "Livret" : "Séance "+lecon);
        var sortie = new ByteArrayOutputStream();
        var titre = new Font(Font.HELVETICA,20,Font.BOLD,new Color(19,55,87));
        var rubrique = new Font(Font.HELVETICA,13,Font.BOLD,new Color(18,98,95));
        var texte = new Font(Font.HELVETICA,11);
        var date = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        try (var document = new Document(PageSize.A4,44,44,44,48)) {
            PdfWriter.getInstance(document,sortie);
            document.open();
            document.add(new Paragraph("EduDrive   /   "+(lecon==null ? "Livret de conduite" : "Bilan de séance"),titre));
            document.add(new Paragraph(lecons.getFirst().eleve()+"   •   Élève "+eleve,texte));
            for (var l : lecons) {
                var entete = new Paragraph(l.debut().format(date)+"   /   "+l.type(),rubrique);
                entete.setSpacingBefore(18);
                document.add(entete);
                document.add(new Paragraph("Moniteur : "+l.moniteur()+"   •   Véhicule "+l.vehiculeId()+"   •   "+l.lieu(),texte));
                document.add(new Paragraph("Durée réelle : "+l.dureeReelleMinutes()+" min   •   Leçon "+l.id(),texte));
                if (!notes.containsKey(l.id())) document.add(new Paragraph("Évaluation en attente",texte));
                for (var e : notes.getOrDefault(l.id(),List.of())) {
                    String niveau = e.niveau()==0 ? "non abordé" : e.niveau()+"/4";
                    document.add(new Paragraph(e.competence()+"  —  "+niveau,texte));
                    if (e.commentaire()!=null) document.add(new Paragraph(e.commentaire(),texte));
                }
                if (signature != null) {
                    document.add(new Paragraph("Signature de l’élève · Révision " + l.revision(), rubrique));
                    try {
                        var image = Image.getInstance(signature);
                        image.scaleToFit(220, 100);
                        document.add(image);
                    } catch (java.io.IOException e) {
                        throw ErreurApi.refus("SIGNATURE_INVALIDE", "Signature illisible.", "pngBase64");
                    }
                }
            }
        }
        return sortie.toByteArray();
    }

    @Transactional
    byte[] rapport(long auteur,LocalDate debut,LocalDate fin) {
        var lecons = service.periode(debut,fin);
        planning.tracer(auteur,"EXPORT_CSV",auteur,debut+" au "+fin);
        var lignes = new StringBuilder("lecon;debut;moniteur;vehicule;statut;minutes_prevues;minutes_reelles\r\n");
        for (var l : lecons) {
            var c = l.creneau();
            lignes.append(l.id()).append(';').append(c.debut()).append(';').append(c.moniteurId()).append(';')
                    .append(c.vehiculeId()).append(';').append(l.statut()).append(';').append(c.dureeMinutes())
                    .append(';').append(l.finReelle()==null ? "" : java.time.Duration.between(l.debutReel(),l.finReelle()).toMinutes())
                    .append("\r\n");
        }
        return lignes.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}

package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
class SignatureController {
    private final Planning planning;
    private final JdbcClient jdbc;
    private final DocumentService documents;

    SignatureController(Planning planning, JdbcClient jdbc, DocumentService documents) {
        this.planning = planning;
        this.jdbc = jdbc;
        this.documents = documents;
    }

    record Signature(@NotNull @PositiveOrZero Long revision, @NotBlank @Size(max=400000) String pngBase64) {}

    @PostMapping("/lecons/{id}/signature")
    @ResponseStatus(HttpStatus.CREATED)
    void signer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Signature demande) {
        long eleve = Long.parseLong(jwt.getSubject());
        planning.verrouiller();
        var lecon = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (lecon.eleveId() != eleve) throw ErreurApi.interdit();
        if (lecon.statut() != Planning.Statut.TERMINEE || lecon.revision() != demande.revision()
                || planning.evaluations(eleve).stream().noneMatch(e -> e.leconId() == id)) {
            throw ErreurApi.conflit("BILAN_NON_SIGNABLE", "Actualisez le bilan évalué avant de signer.", "revision");
        }
        var pdf = documents.livret(eleve, Compte.Role.ELEVE, eleve, id, image(demande.pngBase64()));
        int lignes = jdbc.sql("""
                INSERT INTO bilan_signe (lecon_id,revision,eleve_id,moniteur_id,pdf) VALUES (?,?,?,?,?)
                ON CONFLICT (lecon_id) DO NOTHING
                """).param(id).param(lecon.revision()).param(eleve).param(lecon.creneau().moniteurId()).param(pdf).update();
        if (lignes == 0) throw ErreurApi.conflit("BILAN_DEJA_SIGNE", "Le bilan est déjà signé.", "id");
        planning.tracer(eleve,"SIGNATURE",id,"Révision " + lecon.revision());
        planning.notifier(lecon.creneau().moniteurId(), id, "Bilan signé par l’élève.");
    }

    @GetMapping(value="/lecons/{id}/bilan-signe.pdf", produces="application/pdf")
    ResponseEntity<byte[]> lire(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        long auteur = Long.parseLong(jwt.getSubject());
        var pdf = jdbc.sql("""
                SELECT pdf FROM bilan_signe WHERE lecon_id=? AND (eleve_id=? OR moniteur_id=?)
                """).params(id,auteur,auteur).query(byte[].class).optional().orElseThrow(() -> ErreurApi.introuvable("id"));
        planning.tracer(auteur,"LECTURE_BILAN_SIGNE",id,"PDF");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=bilan-signe.pdf").body(pdf);
    }

    private byte[] image(String base64) {
        try {
            var donnees = Base64.getDecoder().decode(base64);
            try (var flux = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(donnees))) {
                var lecteurs = javax.imageio.ImageIO.getImageReaders(flux);
                if (lecteurs.hasNext()) {
                    var lecteur = lecteurs.next();
                    try {
                        lecteur.setInput(flux);
                        if ("png".equalsIgnoreCase(lecteur.getFormatName())
                                && lecteur.getWidth(0) <= 1600 && lecteur.getHeight(0) <= 800) {
                            var image = lecteur.read(0);
                            int encre = 0;
                            for (int y = 0; y < image.getHeight(); y++) {
                                for (int x = 0; x < image.getWidth(); x++) {
                                    int pixel = image.getRGB(x, y);
                                    if ((pixel >>> 24) > 32 && (pixel & 0xFFFFFF) < 0xEEEEEE) encre++;
                                }
                            }
                            if (encre >= 10) {
                                var sortie = new java.io.ByteArrayOutputStream();
                                javax.imageio.ImageIO.write(image,"png",sortie);
                                return sortie.toByteArray();
                            }
                        }
                    } finally { lecteur.dispose(); }
                }
            }
        } catch (IllegalArgumentException | IOException e) {
            throw ErreurApi.refus("SIGNATURE_INVALIDE", "Image PNG illisible.", "pngBase64");
        }
        throw ErreurApi.refus("SIGNATURE_INVALIDE", "Fournissez une signature PNG lisible.", "pngBase64");
    }
}

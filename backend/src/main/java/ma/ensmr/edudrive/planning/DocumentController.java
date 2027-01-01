package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import ma.ensmr.edudrive.auth.Compte;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class DocumentController {
    private final DocumentService documents;

    DocumentController(DocumentService documents) { this.documents = documents; }

    @GetMapping(value="/eleves/{id}/livret.pdf",produces="application/pdf")
    ResponseEntity<byte[]> livret(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                 @RequestParam(required=false) Long leconId) {
        byte[] pdf = documents.livret(Long.parseLong(jwt.getSubject()), Compte.Role.valueOf(jwt.getClaimAsString("role")),id,leconId);
        return fichier(leconId==null ? "livret.pdf" : "bilan.pdf",pdf);
    }

    @GetMapping(value="/statistiques/export.csv",produces="text/csv")
    ResponseEntity<byte[]> rapport(@AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate debut, @RequestParam LocalDate fin) {
        return fichier("activite.csv",documents.rapport(Long.parseLong(jwt.getSubject()),debut,fin));
    }

    private ResponseEntity<byte[]> fichier(String nom, byte[] contenu) {
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename="+nom)
                .header("Cache-Control","no-store").body(contenu);
    }
}

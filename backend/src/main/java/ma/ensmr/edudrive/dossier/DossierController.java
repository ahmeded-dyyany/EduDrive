package ma.ensmr.edudrive.dossier;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static ma.ensmr.edudrive.dossier.DossierService.*;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class DossierController {
    private final DossierService dossiers;

    DossierController(DossierService dossiers) { this.dossiers = dossiers; }

    record Inscription(@NotBlank @Size(max=180) String contact, @NotBlank @Size(max=72) String motDePasse,
                      @NotNull @Valid Profil profil, @Positive long modeleId) {}
    record Affectation(@Positive long moniteurId) {}
    record Decision(@Positive long revision, @NotNull Boolean valider) {}

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @GetMapping("/dossiers")
    List<Eleve> lister(@RequestParam(defaultValue="") String recherche, @RequestParam(defaultValue="0") int page,
                       @RequestParam(defaultValue="25") int taille) {
        return dossiers.lister(recherche.strip(), page, taille);
    }

    @PostMapping("/dossiers")
    @ResponseStatus(HttpStatus.CREATED)
    Dossier inscrire(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Inscription d) {
        return dossiers.inscrire(acteur(jwt), d.contact(), d.motDePasse(), d.profil(), d.modeleId());
    }

    @GetMapping("/dossiers/{id}")
    Dossier dossier(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return dossiers.dossier(acteur(jwt), id);
    }

    @PutMapping("/dossiers/{id}")
    Eleve modifier(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Profil profil) {
        return dossiers.modifier(acteur(jwt), id, profil);
    }

    @GetMapping("/referents")
    List<Referent> referents(@RequestParam String categorie) { return dossiers.referents(categorie); }

    @PutMapping("/dossiers/{id}/referent")
    Eleve affecter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Affectation d) {
        return dossiers.affecter(acteur(jwt), id, d.moniteurId());
    }

    @GetMapping("/moi/profil")
    Eleve profil(@AuthenticationPrincipal Jwt jwt) { return dossiers.eleve(acteur(jwt)); }

    @PutMapping("/moi/profil")
    Eleve modifier(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Profil profil) {
        return dossiers.modifier(acteur(jwt), acteur(jwt), profil);
    }

    @PutMapping(value="/moi/profil/photo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void photo(@AuthenticationPrincipal Jwt jwt, @RequestPart MultipartFile fichier) throws IOException {
        dossiers.photo(acteur(jwt), verifier(fichier, true));
    }

    @GetMapping("/moi/profil/photo")
    ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt) { return lire(dossiers.photo(acteur(jwt))); }

    @PutMapping(value="/dossiers/{id}/pieces/{nature}", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deposer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable Nature nature,
                 @RequestPart MultipartFile fichier, @RequestParam(required=false) LocalDate expiration) throws IOException {
        dossiers.deposer(acteur(jwt), id, nature, verifier(fichier, nature == Nature.PHOTO), expiration);
    }

    @GetMapping("/dossiers/{id}/pieces/{nature}")
    ResponseEntity<byte[]> piece(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable Nature nature) {
        return lire(dossiers.piece(acteur(jwt), id, nature));
    }

    @PostMapping("/dossiers/{id}/pieces/{nature}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decision(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable Nature nature,
                  @Valid @RequestBody Decision d) {
        dossiers.decision(acteur(jwt), id, nature, d.revision(), d.valider());
    }

    @PutMapping(value="/signalements/{id}/photo",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void joindre(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestPart MultipartFile fichier) throws IOException {
        dossiers.joindre(acteur(jwt),id,verifier(fichier,true));
    }

    @GetMapping("/signalements/{id}/photo")
    ResponseEntity<byte[]> incident(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return lire(dossiers.incident(acteur(jwt),id));
    }

    private ResponseEntity<byte[]> lire(Fichier fichier) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(fichier.mime()))
                .cacheControl(CacheControl.noStore()).header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header("X-Content-Type-Options", "nosniff").body(fichier.contenu());
    }

    private Fichier verifier(MultipartFile fichier, boolean photo) throws IOException {
        byte[] donnees = fichier.getBytes();
        String mime = fichier.getContentType();
        if (donnees.length > 0 && donnees.length <= 5 * 1024 * 1024) {
            if (!photo && MediaType.APPLICATION_PDF_VALUE.equals(mime) && donnees.length >= 12
                    && new String(donnees, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")
                    && new String(donnees, Math.max(0, donnees.length - 1024), Math.min(donnees.length, 1024),
                    java.nio.charset.StandardCharsets.US_ASCII).stripTrailing().endsWith("%%EOF")) {
                return new Fichier(mime, donnees);
            }
            if (MediaType.IMAGE_PNG_VALUE.equals(mime) || MediaType.IMAGE_JPEG_VALUE.equals(mime)) {
                try (var flux = new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(donnees))) {
                    var lecteurs = javax.imageio.ImageIO.getImageReaders(flux);
                    if (lecteurs.hasNext()) {
                        var lecteur = lecteurs.next();
                        try {
                            lecteur.setInput(flux);
                            if (mime.equalsIgnoreCase("image/" + lecteur.getFormatName())
                                    && (long)lecteur.getWidth(0) * lecteur.getHeight(0) <= 12_000_000
                                    && lecteur.read(0) != null) return new Fichier(mime, donnees);
                        } finally {
                            lecteur.dispose();
                        }
                    }
                } catch (IOException e) {
                    throw ErreurApi.refus("IMAGE_INVALIDE", "Image illisible.", "fichier");
                }
            }
        }
        throw ErreurApi.refus("FICHIER_INVALIDE", "Fournissez un fichier autorisé de 5 Mo maximum.", "fichier");
    }
}

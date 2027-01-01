package ma.ensmr.edudrive.api;

import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class ExceptionsApi {
    private static final Logger LOG = LoggerFactory.getLogger(ExceptionsApi.class);

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErreurApi.Corps> erreurPersistance(DataAccessException e) {
        if (e.getMostSpecificCause() instanceof java.sql.SQLException sql
                && ("23P01".equals(sql.getSQLState()) || "23505".equals(sql.getSQLState()))) {
            return ResponseEntity.status(409).body(
                    new ErreurApi.Corps("CONFLIT", "Une autre opération utilise déjà cette ressource.", null));
        }
        LOG.error("Échec de la persistance", e);
        return ResponseEntity.internalServerError().body(
                new ErreurApi.Corps("ERREUR_PERSISTANCE", "Impossible de terminer l’opération.", null));
    }

    @ExceptionHandler(ErreurApi.class)
    ResponseEntity<ErreurApi.Corps> traiter(ErreurApi e) {
        return ResponseEntity.status(e.statut()).body(e.corps());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErreurApi.Corps> invalide(MethodArgumentNotValidException e) {
        var erreur = e.getBindingResult().getFieldError();
        return saisie(erreur == null ? null : erreur.getField());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErreurApi.Corps> parametre(MethodArgumentTypeMismatchException e) {
        return saisie(e.getName());
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ErreurApi.Corps> tailleDepassee() {
        return ResponseEntity.status(413).body(new ErreurApi.Corps("FICHIER_TROP_VOLUMINEUX", "Limite de 5 Mo.", "fichier"));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, ServletRequestBindingException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class})
    ResponseEntity<ErreurApi.Corps> invalide() {
        return saisie(null);
    }

    private ResponseEntity<ErreurApi.Corps> saisie(String champ) {
        return ResponseEntity.badRequest().body(new ErreurApi.Corps("SAISIE_INVALIDE", "Vérifiez les données envoyées.", champ));
    }
}

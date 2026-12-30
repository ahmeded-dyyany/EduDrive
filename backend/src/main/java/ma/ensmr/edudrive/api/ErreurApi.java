package ma.ensmr.edudrive.api;

import org.springframework.http.HttpStatus;

public class ErreurApi extends RuntimeException {
    private final HttpStatus statut;
    private final String code;
    private final String champ;

    public ErreurApi(HttpStatus statut, String code, String message, String champ) {
        super(message);
        this.statut = statut;
        this.code = code;
        this.champ = champ;
    }

    public static ErreurApi refus(String code, String message, String champ) {
        return new ErreurApi(HttpStatus.UNPROCESSABLE_CONTENT, code, message, champ);
    }

    public static ErreurApi conflit(String code, String message, String champ) {
        return new ErreurApi(HttpStatus.CONFLICT, code, message, champ);
    }

    public static ErreurApi interdit() {
        return new ErreurApi(HttpStatus.FORBIDDEN, "ACCES_REFUSE", "Action interdite pour ce compte.", null);
    }

    public static ErreurApi authentification() {
        return new ErreurApi(HttpStatus.UNAUTHORIZED, "AUTH_INVALIDE", "Authentification invalide ou expirée.", null);
    }

    public static ErreurApi introuvable(String champ) {
        return new ErreurApi(HttpStatus.NOT_FOUND, "INTROUVABLE", "Ressource introuvable.", champ);
    }

    public HttpStatus statut() { return statut; }
    public Corps corps() { return new Corps(code, getMessage(), champ); }

    public record Corps(String code, String message, String champ) {}
}

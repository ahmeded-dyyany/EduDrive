package ma.ensmr.edudrive.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class ContexteAudit {
    private ContexteAudit() {}

    public static String ip() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes requete
                ? requete.getRequest().getRemoteAddr() : null;
    }

    // Limiter le contexte à la transaction pour éviter une fuite entre connexions réutilisées.
    public static void transmettre(JdbcClient jdbc) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String auteur = auth != null && auth.getPrincipal() instanceof Jwt jwt ? jwt.getSubject() : "";
        jdbc.sql("""
                SELECT set_config('edudrive.auteur', ?, true), set_config('edudrive.ip', ?, true)
                """).params(auteur, java.util.Objects.toString(ip(), "")).query().singleRow();
    }
}

package ma.ensmr.edudrive.auth;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.servlet.http.HttpServletResponse;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;

@Configuration
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
class ConfigurationSecurite {
    private final java.util.Optional<DroitsSecretariat> droits;

    ConfigurationSecurite(java.util.Optional<DroitsSecretariat> droits) {
        this.droits = droits;
    }

    private org.springframework.security.authorization.AuthorizationManager<org.springframework.security.web.access.intercept.RequestAuthorizationContext>
            secretaire(DroitsSecretariat.Droit droit) {
        return permission(Compte.Role.SECRETAIRE,droit.name());
    }

    private org.springframework.security.authorization.AuthorizationManager<org.springframework.security.web.access.intercept.RequestAuthorizationContext>
            permission(Compte.Role role, String droit) {
        return (authentication, contexte) -> {
            var principal = authentication.get();
            boolean autorise = principal != null && principal.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_"+role.name()));
            return new org.springframework.security.authorization.AuthorizationDecision(autorise
                    && droits.map(d -> d.autorise(role,droit)).orElse(true));
        };
    }

    @Bean
    Clock horloge() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder motsDePasse() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Profile("default")
    SecurityFilterChain prototype(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/lecons").permitAll()
                .anyRequest().denyAll()).build();
    }

    @Bean
    @Profile("p1")
    SecurityFilterChain api(HttpSecurity http, Jetons jetons, ObjectMapper json) throws Exception {
        JwtDecoder decodeur = jetons::verifierAcces;
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var convertisseur = new JwtAuthenticationConverter();
        convertisseur.setJwtGrantedAuthoritiesConverter(roles);

        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> erreur(res, json, ErreurApi.authentification()))
                        .accessDeniedHandler((req, res, ex) -> erreur(res, json, ErreurApi.interdit())))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/swagger-ui/**", "/v3/api-docs/**", "/recuperation.html").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/google").permitAll()
                        .requestMatchers(HttpMethod.POST, "/moi/google").authenticated()
                        .requestMatchers(HttpMethod.POST, "/auth/connexion", "/auth/totp", "/auth/renouvellement").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/inscription", "/auth/activation",
                                "/auth/activation/renvoi", "/auth/mot-de-passe/oublie", "/auth/mot-de-passe/reinitialisation").permitAll()
                        .requestMatchers(HttpMethod.POST, "/lecons/*/synchronisation")
                                .access(permission(Compte.Role.MONITEUR,"SEANCE"))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/consentement").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/positions", "/lecons/*/releves", "/lecons/*/note-privee").hasRole("MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/lecons/*/trajet").hasAnyRole("ELEVE","MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/lecons/*/note-privee").hasAnyRole("ADMINISTRATEUR","MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/creneaux/suggestions", "/moi/preparation", "/moi/conduite").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.GET, "/moniteur/eleves").hasRole("MONITEUR")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/examen-blanc").hasRole("MONITEUR")
                        .requestMatchers("/admin/preparation", "/admin/totp/**", "/admin/ecole",
                                "/admin/delai-reservation", "/admin/personnel/*",
                                "/admin/horaires-connexion/**", "/admin/permissions/roles/**").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/statistiques/rapport.pdf").access(permission(Compte.Role.ADMINISTRATEUR,"STATISTIQUES"))
                        .requestMatchers(HttpMethod.PUT,"/signalements/*/photo").hasRole("MONITEUR")
                        .requestMatchers(HttpMethod.GET,"/signalements/*/photo").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/admin/vehicules/*", "/admin/vehicules/*/reparations").access(permission(Compte.Role.ADMINISTRATEUR,"FLOTTE"))
                        .requestMatchers("/admin/lieux/*/coordonnees").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/moi/preferences/types").authenticated()
                        .requestMatchers("/moi/flash").hasRole("ELEVE")
                        .requestMatchers("/moi/messages-dossier").hasRole("ELEVE")
                        .requestMatchers("/examens", "/examens/**", "/candidats").access(secretaire(DroitsSecretariat.Droit.EXAMENS))
                        .requestMatchers(HttpMethod.POST,"/admin/comptes/*/suspension","/admin/comptes/*/reactivation").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/admin/qcm/**").access(permission(Compte.Role.ADMINISTRATEUR,"GESTION_QCM"))
                        .requestMatchers("/qcm","/qcm/**").access(permission(Compte.Role.ELEVE,"QCM"))
                        .requestMatchers(HttpMethod.GET,"/eleves/*/livret.pdf").hasAnyRole("ELEVE","MONITEUR")
                        .requestMatchers(HttpMethod.GET,"/statistiques/export.csv").access(permission(Compte.Role.ADMINISTRATEUR,"STATISTIQUES"))
                        .requestMatchers("/admin/permissions/secretariat", "/admin/permissions/secretariat/*").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.POST,"/annonces").access(secretaire(DroitsSecretariat.Droit.ANNONCE))
                        .requestMatchers("/lecons/*/messages").hasAnyRole("ELEVE","MONITEUR","SECRETAIRE")
                        .requestMatchers(HttpMethod.POST,"/lecons/*/signalements").hasAnyRole("ELEVE","MONITEUR")
                        .requestMatchers(HttpMethod.GET,"/signalements","/moi/notifications").authenticated()
                        .requestMatchers(HttpMethod.POST,"/signalements/*/avancer").hasAnyRole("ADMINISTRATEUR","SECRETAIRE")
                        .requestMatchers("/vehicules/*/echeances").access(permission(Compte.Role.ADMINISTRATEUR,"FLOTTE"))
                        .requestMatchers(HttpMethod.GET, "/journal").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.GET, "/vehicules").hasAnyRole("ADMINISTRATEUR", "SECRETAIRE")
                        .requestMatchers(HttpMethod.POST, "/vehicules/*/etat").hasAnyRole("ADMINISTRATEUR","MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/plages").hasAnyRole("ADMINISTRATEUR","SECRETAIRE","MONITEUR")
                        .requestMatchers(HttpMethod.POST, "/plages").access(permission(Compte.Role.MONITEUR,"DISPONIBILITES"))
                        .requestMatchers(HttpMethod.POST, "/plages/*/decision").hasAnyRole("SECRETAIRE","ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.POST, "/creneaux", "/lecons/*/reaffectation").access(secretaire(DroitsSecretariat.Droit.PUBLICATION))
                        .requestMatchers(HttpMethod.GET, "/lecons/*/remplacements").hasRole("SECRETAIRE")
                        .requestMatchers(HttpMethod.GET, "/lecons/*/annulation", "/moi/historique").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.POST, "/creneaux/*/attente", "/lecons/*/avis", "/lecons/*/qr").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/presence").hasRole("MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/eleves/*/progression").hasAnyRole("ELEVE","MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/moi/forfait/mouvements").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.GET, "/eleves/*/forfait/mouvements")
                                .access(secretaire(DroitsSecretariat.Droit.FORFAITS))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/modifications", "/modifications/*/reponse")
                                .hasAnyRole("ELEVE", "MONITEUR")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/report").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.GET, "/modifications", "/modifications/*")
                                .hasAnyRole("ELEVE", "MONITEUR", "SECRETAIRE")
                        .requestMatchers(HttpMethod.POST, "/modifications/*/decision").access(secretaire(DroitsSecretariat.Droit.ARBITRAGE))
                        .requestMatchers(HttpMethod.POST, "/eleves/*/forfait/ajustements").access(secretaire(DroitsSecretariat.Droit.AJUSTER_HEURES))
                        .requestMatchers(HttpMethod.POST, "/eleves/*/derogations").access(secretaire(DroitsSecretariat.Droit.DEROGATION))
                        .requestMatchers(HttpMethod.POST, "/eleves/*/forfait","/eleves/*/forfait/prolongation").access(secretaire(DroitsSecretariat.Droit.FORFAITS))
                        .requestMatchers(HttpMethod.GET, "/forfaits/modeles").hasRole("SECRETAIRE")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/annulation-exceptionnelle").access(secretaire(DroitsSecretariat.Droit.ANNULATION_EXCEPTIONNELLE))
                        .requestMatchers("/moi", "/auth/deconnexion").authenticated()
                        .requestMatchers("/moi/appareils", "/moi/appareils/**", "/moi/preferences", "/moi/notifications/*/lecture").authenticated()
                        .requestMatchers(HttpMethod.GET, "/moi/flux").authenticated()
                        .requestMatchers("/moi/profil", "/moi/profil/photo").hasRole("ELEVE")
                        .requestMatchers("/dossiers", "/dossiers/**", "/referents").access(secretaire(DroitsSecretariat.Droit.DOSSIERS))
                        .requestMatchers("/admin/demandes-donnees/*/decision", "/admin/audit",
                                "/admin/comptes/*/roles").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/moi/donnees", "/moi/suppression").authenticated()
                        .requestMatchers("/admin/demandes-donnees", "/admin/competences/**", "/admin/comptes").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.PUT, "/admin/meteo").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.POST,"/admin/vehicules").access(permission(Compte.Role.ADMINISTRATEUR,"FLOTTE"))
                        .requestMatchers(HttpMethod.POST, "/admin/categories", "/admin/personnel",
                                "/admin/lieux", "/admin/types-lecon", "/admin/forfaits/modeles").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.GET, "/statistiques/detail").access(permission(Compte.Role.ADMINISTRATEUR,"STATISTIQUES"))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/signature").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.GET, "/lecons/*/bilan-signe.pdf").hasAnyRole("ELEVE","MONITEUR")
                        .requestMatchers(HttpMethod.POST, "/lecons/*/urgence").hasRole("MONITEUR")
                        .requestMatchers("/urgences", "/urgences/**").hasRole("SECRETAIRE")
                        .requestMatchers(HttpMethod.GET, "/competences").hasAnyRole("ELEVE","MONITEUR","ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.GET, "/lecons").hasAnyRole("ELEVE", "MONITEUR", "SECRETAIRE")
                        .requestMatchers(HttpMethod.GET, "/moi/forfait", "/creneaux").hasRole("ELEVE")
                        .requestMatchers(HttpMethod.POST, "/lecons").access(permission(Compte.Role.ELEVE,"RESERVATION"))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/annulation").access(permission(Compte.Role.ELEVE,"ANNULATION"))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/demarrage", "/lecons/*/fin",
                                "/lecons/*/absence").access(permission(Compte.Role.MONITEUR,"SEANCE"))
                        .requestMatchers(HttpMethod.POST, "/lecons/*/evaluations").access(permission(Compte.Role.MONITEUR,"EVALUATION"))
                        .requestMatchers(HttpMethod.GET, "/eleves/*/livret").hasAnyRole("ELEVE", "MONITEUR")
                        .requestMatchers(HttpMethod.GET, "/eleves/soldes", "/vehicules/disponibles").hasRole("SECRETAIRE")
                        .requestMatchers(HttpMethod.GET, "/statistiques").access(permission(Compte.Role.ADMINISTRATEUR,"STATISTIQUES"))
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .authenticationEntryPoint((req, res, ex) -> erreur(res, json, ErreurApi.authentification()))
                        .jwt(jwt -> jwt.decoder(decodeur).jwtAuthenticationConverter(convertisseur)))
                .build();
    }

    private void erreur(HttpServletResponse res, ObjectMapper json, ErreurApi e) throws IOException {
        res.setStatus(e.statut().value());
        res.setContentType("application/json;charset=UTF-8");
        json.writeValue(res.getOutputStream(), e.corps());
    }
}

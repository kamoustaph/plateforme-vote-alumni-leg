package sn.alumnileg.vote.config;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres applicatifs (préfixe {@code vote.}), alimentés par variables d'environnement.
 */
@ConfigurationProperties(prefix = "vote")
public record VoteProperties(
        String timezone,
        Security security,
        Otp otp,
        Bootstrap bootstrap,
        Mail mail,
        WhatsApp whatsapp) {

    public VoteProperties {
        if (timezone == null || timezone.isBlank()) timezone = "Africa/Dakar";
        if (security == null) security = new Security(null, null, null);
        if (otp == null) otp = new Otp(null, null, null, null, null, null);
        if (bootstrap == null) bootstrap = new Bootstrap(null, null, null);
        if (mail == null) mail = new Mail(null, null);
        if (whatsapp == null) whatsapp = new WhatsApp(null, null, null, null, null, null);
    }

    static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public ZoneId zone() {
        return ZoneId.of(timezone);
    }

    public record Security(String jwtSecret, Duration adminTokenTtl, Duration voterTokenTtl) {
        public Security {
            if (adminTokenTtl == null) adminTokenTtl = Duration.ofHours(4);
            if (voterTokenTtl == null) voterTokenTtl = Duration.ofMinutes(30);
        }
    }

    /**
     * @param channels canaux activés : email, whatsapp, log (log = développement/essais uniquement)
     */
    public record Otp(List<String> channels, Duration validity, Integer maxAttempts,
                      Duration resendDelay, Integer maxPerHour, Integer length) {
        public Otp {
            if (channels == null || channels.isEmpty()) channels = List.of("email");
            if (validity == null) validity = Duration.ofMinutes(10);
            if (maxAttempts == null) maxAttempts = 5;
            if (resendDelay == null) resendDelay = Duration.ofSeconds(60);
            if (maxPerHour == null) maxPerHour = 5;
            if (length == null) length = 6;
        }
    }

    /** Premier compte administrateur créé au démarrage si aucun n'existe. */
    public record Bootstrap(String adminUsername, String adminPassword, String adminFullName) {
        public Bootstrap {
            adminUsername = blank(adminUsername);
            adminPassword = blank(adminPassword);
            adminFullName = blank(adminFullName);
        }
    }

    public record Mail(String from, String fromName) {
        public Mail {
            if (fromName == null) fromName = "Comité électoral - Réseau des Alumni du LEG";
        }
    }

    /** API WhatsApp Cloud (Meta) avec un modèle de message d'authentification. */
    public record WhatsApp(String apiBaseUrl, String phoneNumberId, String accessToken,
                           String templateName, String templateLanguage, String apiVersion) {
        public WhatsApp {
            phoneNumberId = blank(phoneNumberId);
            accessToken = blank(accessToken);
            templateName = blank(templateName);
            if (apiBaseUrl == null) apiBaseUrl = "https://graph.facebook.com";
            if (apiVersion == null) apiVersion = "v21.0";
            if (templateLanguage == null) templateLanguage = "fr";
        }
    }
}

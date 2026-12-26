package sn.alumnileg.vote.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.AdminUser;
import sn.alumnileg.vote.repository.AdminUserRepository;
import sn.alumnileg.vote.security.RateLimiter;
import sn.alumnileg.vote.security.RequestContext;
import sn.alumnileg.vote.security.TokenService;

/**
 * Comptes des administrateurs (membres du Pôle candidatures) : un mot de passe propre à chacun.
 */
@Service
public class AdminUserService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);
    public static final int MAX_FAILED = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    public static final int MIN_PASSWORD = 10;

    public record LoginResult(String token, String username, String fullName) { }

    private final AdminUserRepository admins;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final AuditService audit;
    private final RateLimiter rateLimiter;
    private final ElectionService election;
    private final VoteProperties props;
    /** Empreinte factice : même durée de vérification qu'un compte existe ou non. */
    private final String dummyHash;

    public AdminUserService(AdminUserRepository admins, PasswordEncoder encoder, TokenService tokens,
                            AuditService audit, RateLimiter rateLimiter, ElectionService election, VoteProperties props) {
        this.admins = admins;
        this.encoder = encoder;
        this.tokens = tokens;
        this.audit = audit;
        this.rateLimiter = rateLimiter;
        this.election = election;
        this.props = props;
        this.dummyHash = encoder.encode("compte-inexistant-0000");
    }

    /** Création du premier compte administrateur au démarrage (variables ADMIN_BOOTSTRAP_*). */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        VoteProperties.Bootstrap b = props.bootstrap();
        if (admins.count() == 0 && b.adminUsername() != null && b.adminPassword() != null) {
            validatePassword(b.adminPassword());
            admins.save(new AdminUser(b.adminUsername().trim().toLowerCase(),
                    b.adminFullName() != null ? b.adminFullName() : b.adminUsername(), encoder.encode(b.adminPassword())));
            audit.log(AuditService.SYSTEM, "ADMIN_INITIAL_CREE", b.adminUsername());
            log.info("Compte administrateur initial « {} » créé.", b.adminUsername());
        }
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult login(String username, String password) {
        rateLimiter.check("admin-login-ip:" + RequestContext.clientIp(), 20, Duration.ofMinutes(10));
        ApiException invalid = new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Identifiant ou mot de passe incorrect.");
        String u = username == null ? "" : username.trim().toLowerCase();
        AdminUser a = admins.findByUsernameIgnoreCase(u).orElse(null);
        Instant now = election.now();
        if (a == null || !a.isActive()) {
            encoder.matches(password == null ? "" : password, dummyHash);
            audit.log(u.isEmpty() ? "?" : u, "CONNEXION_ECHEC", a == null ? "Compte inconnu" : "Compte désactivé");
            throw invalid;
        }
        if (a.getLockedUntil() != null && a.getLockedUntil().isAfter(now)) {
            audit.log(a.getUsername(), "CONNEXION_ECHEC", "Compte temporairement verrouillé");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LOCKED",
                    "Compte temporairement verrouillé après plusieurs échecs. Réessayez dans 15 minutes.");
        }
        if (password == null || !encoder.matches(password, a.getPasswordHash())) {
            a.setFailedAttempts(a.getFailedAttempts() + 1);
            if (a.getFailedAttempts() >= MAX_FAILED) {
                a.setLockedUntil(now.plus(LOCK_DURATION));
                a.setFailedAttempts(0);
                audit.log(a.getUsername(), "COMPTE_VERROUILLE", MAX_FAILED + " échecs de connexion");
            } else {
                audit.log(a.getUsername(), "CONNEXION_ECHEC", "Mot de passe incorrect");
            }
            throw invalid;
        }
        a.setFailedAttempts(0);
        a.setLockedUntil(null);
        audit.log(a.getUsername(), "CONNEXION", null);
        return new LoginResult(tokens.adminToken(a.getUsername()), a.getUsername(), a.getFullName());
    }

    @Transactional(readOnly = true)
    public List<AdminUser> list() {
        return admins.findAllByOrderByUsernameAsc();
    }

    @Transactional(readOnly = true)
    public AdminUser get(String username) {
        return admins.findByUsernameIgnoreCase(username).orElseThrow(() -> ApiException.notFound("Compte introuvable."));
    }

    @Transactional
    public AdminUser create(String username, String fullName, String password, String actor) {
        String u = username == null ? "" : username.trim().toLowerCase();
        if (!u.matches("[a-z0-9._-]{3,60}")) {
            throw ApiException.badRequest("INVALID_USERNAME", "Identifiant invalide (3 à 60 caractères : lettres, chiffres, . _ -).");
        }
        if (fullName == null || fullName.isBlank()) throw ApiException.badRequest("REQUIRED", "Nom complet obligatoire.");
        validatePassword(password);
        if (admins.findByUsernameIgnoreCase(u).isPresent()) throw ApiException.conflict("DUPLICATE", "Cet identifiant existe déjà.");
        AdminUser a = admins.save(new AdminUser(u, fullName.trim(), encoder.encode(password)));
        audit.log(actor, "ADMIN_CREE", u + " (" + fullName.trim() + ")");
        return a;
    }

    @Transactional
    public AdminUser setActive(Long id, boolean active, String actor) {
        AdminUser a = admins.findById(id).orElseThrow(() -> ApiException.notFound("Compte introuvable."));
        if (a.getUsername().equalsIgnoreCase(actor) && !active) {
            throw ApiException.badRequest("SELF", "Vous ne pouvez pas désactiver votre propre compte.");
        }
        a.setActive(active);
        if (active) { a.setLockedUntil(null); a.setFailedAttempts(0); }
        audit.log(actor, active ? "ADMIN_ACTIVE" : "ADMIN_DESACTIVE", a.getUsername());
        return a;
    }

    @Transactional
    public void resetPassword(Long id, String newPassword, String actor) {
        AdminUser a = admins.findById(id).orElseThrow(() -> ApiException.notFound("Compte introuvable."));
        validatePassword(newPassword);
        a.setPasswordHash(encoder.encode(newPassword));
        a.setLockedUntil(null);
        a.setFailedAttempts(0);
        audit.log(actor, "MOT_DE_PASSE_REINITIALISE", a.getUsername());
    }

    @Transactional
    public void changeOwnPassword(String actor, String current, String newPassword) {
        AdminUser a = get(actor);
        if (current == null || !encoder.matches(current, a.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Mot de passe actuel incorrect.");
        }
        validatePassword(newPassword);
        a.setPasswordHash(encoder.encode(newPassword));
        audit.log(actor, "MOT_DE_PASSE_MODIFIE", null);
    }

    private static boolean isAsciiLetter(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    static void validatePassword(String p) {
        if (p == null || p.length() < MIN_PASSWORD) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Le mot de passe doit contenir au moins " + MIN_PASSWORD + " caractères.");
        }
        if (p.length() > 72) throw ApiException.badRequest("WEAK_PASSWORD", "Mot de passe trop long (72 caractères maximum).");
        if (p.chars().noneMatch(AdminUserService::isAsciiLetter) || p.chars().noneMatch(c -> c >= '0' && c <= '9')) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Le mot de passe doit contenir des lettres et des chiffres.");
        }
    }
}

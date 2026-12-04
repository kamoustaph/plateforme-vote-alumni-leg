package sn.alumnileg.vote.service.otp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.domain.OtpChallenge;
import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.repository.OtpChallengeRepository;
import sn.alumnileg.vote.repository.VoterRepository;
import sn.alumnileg.vote.security.RateLimiter;
import sn.alumnileg.vote.security.RequestContext;
import sn.alumnileg.vote.security.TokenService;
import sn.alumnileg.vote.service.ApiException;
import sn.alumnileg.vote.service.AuditService;
import sn.alumnileg.vote.service.ContactNormalizer;
import sn.alumnileg.vote.service.ElectionService;

/**
 * Codes personnels à usage unique.
 * <ul>
 *   <li>À l'inscription, le code confirme l'adresse e-mail du membre (inscription valable).</li>
 *   <li>Pendant le scrutin, le code identifie l'inscrit et lui donne accès à ses bulletins.</li>
 * </ul>
 */
@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    public static final String GENERIC_SENT_MESSAGE =
            "Si ce contact correspond à une inscription, un code personnel vient de vous être envoyé. "
            + "Il est valable %d minutes.";

    public record RequestResult(String message, String channel) { }

    /**
     * @param token          jeton d'accès aux bulletins (seulement si le vote est ouvert)
     * @param registrationConfirmed l'inscription vient d'être (ou était déjà) confirmée
     * @param electionOpen   le vote est ouvert : l'électeur est dirigé directement vers ses bulletins
     */
    public record VerifyResult(String token, boolean alreadyVoted, String firstName,
                               boolean registrationConfirmed, boolean electionOpen) { }

    private final VoterRepository voters;
    private final OtpChallengeRepository challenges;
    private final List<OtpSender> senders;
    private final ElectionService election;
    private final TokenService tokens;
    private final RateLimiter rateLimiter;
    private final AuditService audit;
    private final VoteProperties props;
    private final SecureRandom random = new SecureRandom();
    private final byte[] hmacKey;

    public OtpService(VoterRepository voters, OtpChallengeRepository challenges, List<OtpSender> senders,
                      ElectionService election, TokenService tokens, RateLimiter rateLimiter, AuditService audit,
                      VoteProperties props) {
        this.voters = voters;
        this.challenges = challenges;
        this.senders = senders;
        this.election = election;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.audit = audit;
        this.props = props;
        this.hmacKey = ("otp:" + props.security().jwtSecret()).getBytes(StandardCharsets.UTF_8);
    }

    /** Premier canal activé (dans l'ordre de la configuration) capable de joindre l'électeur. */
    Optional<OtpSender> senderFor(boolean byEmail) {
        for (String ch : props.otp().channels()) {
            Optional<OtpSender> s = senders.stream()
                    .filter(x -> x.channel().equalsIgnoreCase(ch.trim()) && x.supports(byEmail)).findFirst();
            if (s.isPresent()) return s;
        }
        return Optional.empty();
    }

    public List<String> enabledIdentifierTypes() {
        boolean email = senderFor(true).isPresent();
        boolean phone = senderFor(false).isPresent();
        return email && phone ? List.of("email", "whatsapp") : email ? List.of("email") : List.of("whatsapp");
    }

    /** Connexion d'un inscrit pour voter (vote ouvert uniquement). Réponse identique que le contact existe ou non. */
    @Transactional
    public RequestResult request(String identifier) {
        rateLimiter.check("otp-ip:" + RequestContext.clientIp(), 30, Duration.ofMinutes(10));
        assertOpen();
        boolean byEmail = ContactNormalizer.looksLikeEmail(identifier);
        OtpSender sender = senderOrFail(byEmail);
        String message = GENERIC_SENT_MESSAGE.formatted(props.otp().validity().toMinutes());
        Optional<Voter> voter = find(identifier, byEmail);
        // Inscription non confirmée alors que les inscriptions sont fermées : traitée comme inconnue.
        if (voter.isEmpty() || (!voter.get().isConfirmed() && !election.settings().registrationAllowedAt(election.now()))) {
            return new RequestResult(message, sender.channel());
        }
        send(voter.get(), sender);
        return new RequestResult(message, sender.channel());
    }

    /** Envoi du code de confirmation d'une inscription (toujours à l'adresse e-mail saisie). */
    @Transactional
    public RequestResult sendRegistrationCode(Voter v) {
        OtpSender sender = senderOrFail(true);
        send(v, sender);
        return new RequestResult("Un code de confirmation vient d'être envoyé à " + maskEmail(v.getEmail())
                + ". Il est valable " + props.otp().validity().toMinutes() + " minutes.", sender.channel());
    }

    private OtpSender senderOrFail(boolean byEmail) {
        return senderFor(byEmail).orElseThrow(() -> ApiException.badRequest("CHANNEL_DISABLED",
                byEmail ? "L'envoi de codes par e-mail n'est pas disponible. Utilisez votre numéro WhatsApp."
                        : "La connexion par numéro WhatsApp n'est pas disponible. Utilisez votre adresse e-mail."));
    }

    private void send(Voter v, OtpSender sender) {
        Instant now = election.now();
        Optional<OtpChallenge> last = challenges.findFirstByVoterIdOrderByCreatedAtDesc(v.getId());
        // Délai d'une minute entre deux envois, sauf si le code précédent vient d'être utilisé
        // (ex. inscription confirmée puis connexion pour voter).
        boolean lastUsed = last.isPresent() && last.get().isConsumed() && last.get().getAttempts() < props.otp().maxAttempts();
        if (last.isPresent() && !lastUsed && last.get().getCreatedAt().isAfter(now.minus(props.otp().resendDelay()))) {
            throw ApiException.tooMany("Un code vient d'être envoyé. Patientez une minute avant d'en redemander un.");
        }
        if (challenges.countByVoterIdAndCreatedAtAfter(v.getId(), now.minus(Duration.ofHours(1))) >= props.otp().maxPerHour()) {
            throw ApiException.tooMany("Trop de codes demandés. Réessayez dans une heure ou contactez le Comité électoral.");
        }
        challenges.findFirstByVoterIdAndConsumedFalseOrderByCreatedAtDesc(v.getId()).ifPresent(OtpChallenge::consume);
        String code = generateCode();
        challenges.save(new OtpChallenge(v.getId(), hash(v.getId(), code), sender.channel(), now,
                now.plus(props.otp().validity())));
        try {
            sender.send(v, code, props.otp().validity());
        } catch (Exception e) {
            // Cause détaillée (ex. « 535 Authentication failed », « Unauthorized IP »), sans le code ni l'électeur
            Throwable root = e;
            StringBuilder causes = new StringBuilder(String.valueOf(e.getMessage()));
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
                causes.append(" <- ").append(root.getClass().getSimpleName()).append(": ").append(root.getMessage());
            }
            log.error("Échec d'envoi du code (canal {}) : {}", sender.channel(), causes);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "SEND_FAILED",
                    "L'envoi du code a échoué. Réessayez dans quelques instants.");
        }
    }

    static String maskEmail(String email) {
        if (email == null) return "";
        int at = email.indexOf('@');
        if (at <= 1) return email;
        return email.charAt(0) + "•••" + email.substring(at - 1);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public VerifyResult verify(String identifier, String code) {
        rateLimiter.check("otp-verify-ip:" + RequestContext.clientIp(), 60, Duration.ofMinutes(10));
        ElectionStatus st = election.status();
        if (st == ElectionStatus.CLOS) throw ApiException.conflict("NOT_OPEN", "Le scrutin est clos.");
        ApiException invalid = ApiException.badRequest("INVALID_CODE", "Code incorrect ou expiré.");
        if (code == null || !code.trim().matches("\\d{4,8}")) throw invalid;
        boolean byEmail = ContactNormalizer.looksLikeEmail(identifier);
        Voter v = find(identifier, byEmail).orElseThrow(() -> invalid);
        OtpChallenge ch = challenges.findFirstByVoterIdAndConsumedFalseOrderByCreatedAtDesc(v.getId()).orElseThrow(() -> invalid);
        if (ch.getExpiresAt().isBefore(election.now())) {
            ch.consume();
            throw ApiException.badRequest("INVALID_CODE", "Ce code a expiré. Demandez un nouveau code.");
        }
        if (ch.getAttempts() >= props.otp().maxAttempts()) {
            ch.consume();
            throw ApiException.badRequest("INVALID_CODE", "Trop d'essais incorrects. Demandez un nouveau code.");
        }
        boolean ok = MessageDigest.isEqual(
                hash(v.getId(), code.trim()).getBytes(StandardCharsets.UTF_8),
                ch.getCodeHash().getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            ch.incrementAttempts();
            if (ch.getAttempts() >= props.otp().maxAttempts()) ch.consume();
            throw invalid;
        }
        ch.consume();
        Instant now = election.now();
        if (!v.isConfirmed()) {
            if (!election.settings().registrationAllowedAt(now)) {
                throw ApiException.conflict("REGISTRATION_CLOSED",
                        "Les inscriptions sont fermées : votre inscription n'a pas pu être confirmée. Contactez le Comité électoral.");
            }
            v.confirm(now);
            audit.log(AuditService.VOTER, "INSCRIPTION_CONFIRMEE", "Inscrit n°" + v.getId() + " : "
                    + v.getFirstName() + " " + v.getLastName());
        }
        boolean open = st == ElectionStatus.OUVERT;
        if (v.isHasVoted()) {
            return new VerifyResult(null, true, v.getFirstName(), true, open);
        }
        return new VerifyResult(open ? tokens.voterToken(v.getId()) : null, false, v.getFirstName(), true, open);
    }

    private Optional<Voter> find(String identifier, boolean byEmail) {
        if (identifier == null || identifier.isBlank()) {
            throw ApiException.badRequest("IDENTIFIER_REQUIRED", "Saisissez votre adresse e-mail ou votre numéro WhatsApp.");
        }
        return byEmail
                ? voters.findByEmail(ContactNormalizer.normalizeEmail(identifier))
                : voters.findByWhatsapp(ContactNormalizer.normalizePhone(identifier));
    }

    private void assertOpen() {
        ElectionStatus st = election.status();
        if (st != ElectionStatus.OUVERT) {
            throw ApiException.conflict("NOT_OPEN", st == ElectionStatus.CLOS
                    ? "Le scrutin est clos." : "Le scrutin n'est pas encore ouvert.");
        }
    }

    private String generateCode() {
        int len = props.otp().length();
        int bound = (int) Math.pow(10, len);
        return String.format("%0" + len + "d", random.nextInt(bound));
    }

    private String hash(Long voterId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((voterId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

package sn.alumnileg.vote.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.ElectionSettings;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.repository.VoterRepository;
import sn.alumnileg.vote.security.RateLimiter;
import sn.alumnileg.vote.security.RequestContext;
import sn.alumnileg.vote.service.otp.OtpService;

/**
 * Base des inscrits (prénom(s), nom, numéro WhatsApp, adresse e-mail).
 * <p>
 * Chaque membre s'inscrit lui-même en ligne ; l'inscription est confirmée par le code reçu
 * par e-mail. Les inscrits sont conservés : ils forment la base de référence des membres.
 */
@Service
public class VoterService {

    public enum StatusFilter { TOUS, CONFIRMES, EN_ATTENTE, VOTANTS, NON_VOTANTS }

    public enum SortOrder { RECENTS, NOM }

    public record VoterInput(String firstName, String lastName, String whatsapp, String email) { }

    /** Réponse à une inscription : le code de confirmation a été envoyé à {@code email}. */
    public record RegistrationResult(String message, String channel, String email) { }

    private final VoterRepository voters;
    private final ElectionService election;
    private final OtpService otp;
    private final AuditService audit;
    private final RateLimiter rateLimiter;

    public VoterService(VoterRepository voters, ElectionService election, OtpService otp,
                        AuditService audit, RateLimiter rateLimiter) {
        this.voters = voters;
        this.election = election;
        this.otp = otp;
        this.audit = audit;
        this.rateLimiter = rateLimiter;
    }

    // ------------------------------------------------------------------ Inscription en ligne

    /**
     * Inscription d'un membre. Les quatre informations sont obligatoires. L'inscription n'est
     * valable qu'après saisie du code envoyé à l'adresse e-mail (voir {@link OtpService#verify}).
     * <ul>
     *   <li>Adresse déjà confirmée : refus (« déjà inscrit(e) », il suffit de se connecter pour voter).</li>
     *   <li>Inscription commencée mais non confirmée : informations mises à jour, nouveau code envoyé.</li>
     *   <li>Numéro WhatsApp d'un autre inscrit confirmé : refus (un membre, une inscription).</li>
     * </ul>
     */
    @Transactional
    public RegistrationResult register(VoterInput in) {
        rateLimiter.check("register-ip:" + RequestContext.clientIp(), 20, Duration.ofHours(1));
        Instant now = election.now();
        ElectionSettings s = election.settings();
        if (!s.registrationAllowedAt(now)) {
            throw ApiException.conflict("REGISTRATION_CLOSED", s.statusAt(now) == ElectionStatus.CLOS
                    ? "Le scrutin est clos : les inscriptions sont terminées."
                    : "Les inscriptions sont fermées. Contactez le Comité électoral.");
        }
        Voter n = normalized(in);
        if (n.getEmail() == null) throw ApiException.badRequest("REQUIRED", "L'adresse e-mail est obligatoire : le code de confirmation y est envoyé.");
        if (n.getWhatsapp() == null) throw ApiException.badRequest("REQUIRED", "Le numéro WhatsApp est obligatoire.");

        Optional<Voter> byEmail = voters.findByEmail(n.getEmail());
        Optional<Voter> byPhone = voters.findByWhatsapp(n.getWhatsapp());
        if (byEmail.isPresent() && byEmail.get().isConfirmed()) {
            throw ApiException.conflict("ALREADY_REGISTERED",
                    "Vous êtes déjà inscrit(e) avec cette adresse e-mail. Pour voter, utilisez le bouton « Voter ».");
        }
        if (byPhone.isPresent() && byEmail.map(e -> !e.getId().equals(byPhone.get().getId())).orElse(true)) {
            if (byPhone.get().isConfirmed()) {
                throw ApiException.conflict("PHONE_TAKEN",
                        "Ce numéro WhatsApp est déjà utilisé par un autre inscrit. Contactez le Comité électoral s'il s'agit d'une erreur.");
            }
            // Inscription commencée (non confirmée) avec ce numéro : remplacée par la nouvelle demande.
            voters.delete(byPhone.get());
            voters.flush();
        }
        Voter v;
        if (byEmail.isPresent()) {
            v = byEmail.get();
            v.setFirstName(n.getFirstName());
            v.setLastName(n.getLastName());
            v.setWhatsapp(n.getWhatsapp());
            v.setRegisteredAt(now);
        } else {
            v = voters.save(n.registeredAt(now));
        }
        voters.flush();
        OtpService.RequestResult sent = otp.sendRegistrationCode(v);
        return new RegistrationResult(sent.message(), sent.channel(), v.getEmail());
    }

    // ------------------------------------------------------------------ Administration

    @Transactional(readOnly = true)
    public Page<Voter> search(String q, StatusFilter status, SortOrder sort, int page, int size) {
        Sort order = sort == SortOrder.NOM
                ? Sort.by("lastName", "firstName", "id")
                : Sort.by(Sort.Order.desc("registeredAt"), Sort.Order.desc("id"));
        return voters.search(q == null ? "" : q.trim(), (status == null ? StatusFilter.TOUS : status).name(),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200), order));
    }

    /** Correction d'une inscription (faute de frappe). Impossible pendant et après le vote. */
    @Transactional
    public Voter update(Long id, VoterInput in, String actor) {
        election.assertModifiable();
        Voter v = voters.findById(id).orElseThrow(() -> ApiException.notFound("Inscrit introuvable."));
        Voter n = normalized(in);
        if (n.getEmail() == null || n.getWhatsapp() == null) {
            throw ApiException.badRequest("REQUIRED", "Le numéro WhatsApp et l'adresse e-mail sont obligatoires.");
        }
        checkUnique(n.getEmail(), n.getWhatsapp(), id);
        boolean emailChanged = !n.getEmail().equals(v.getEmail());
        v.setFirstName(n.getFirstName());
        v.setLastName(n.getLastName());
        v.setWhatsapp(n.getWhatsapp());
        v.setEmail(n.getEmail());
        if (emailChanged) v.unconfirm(); // la nouvelle adresse doit être confirmée par l'inscrit
        audit.log(actor, "ELECTEUR_MODIFIE", "Inscrit n°" + id + " : " + v.getFirstName() + " " + v.getLastName()
                + (emailChanged ? " (adresse e-mail modifiée : nouvelle confirmation nécessaire)" : ""));
        return v;
    }

    /** Suppression d'une inscription (doublon, personne non membre). Jamais d'un électeur ayant voté. */
    @Transactional
    public void delete(Long id, String actor) {
        if (election.status() == ElectionStatus.CLOS) {
            throw ApiException.conflict("ELECTION_LOCKED", "Le scrutin est clos : la base des inscrits ne peut plus être modifiée.");
        }
        Voter v = voters.findById(id).orElseThrow(() -> ApiException.notFound("Inscrit introuvable."));
        if (v.isHasVoted()) {
            throw ApiException.conflict("HAS_VOTED", "Cet électeur a déjà voté : son inscription ne peut pas être supprimée.");
        }
        voters.delete(v);
        audit.log(actor, "ELECTEUR_SUPPRIME", "Inscrit n°" + id + " : " + v.getFirstName() + " " + v.getLastName());
    }

    // ------------------------------------------------------------------ Outils

    private Voter normalized(VoterInput in) {
        String first = clean(in.firstName());
        String last = clean(in.lastName());
        if (first.isEmpty()) throw ApiException.badRequest("REQUIRED", "Prénom(s) manquant(s).");
        if (last.isEmpty()) throw ApiException.badRequest("REQUIRED", "Nom manquant.");
        if (first.length() > 120 || last.length() > 120) throw ApiException.badRequest("TOO_LONG", "Nom ou prénom trop long.");
        String email = ContactNormalizer.normalizeEmail(in.email());
        String phone = ContactNormalizer.normalizePhone(in.whatsapp());
        return new Voter(first, last, phone, email);
    }

    private void checkUnique(String email, String phone, Long selfId) {
        voters.findByEmail(email).filter(o -> !o.getId().equals(selfId)).ifPresent(o -> {
            throw ApiException.conflict("DUPLICATE", "Cette adresse e-mail est déjà utilisée par un autre inscrit.");
        });
        voters.findByWhatsapp(phone).filter(o -> !o.getId().equals(selfId)).ifPresent(o -> {
            throw ApiException.conflict("DUPLICATE", "Ce numéro WhatsApp est déjà utilisé par un autre inscrit.");
        });
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }
}

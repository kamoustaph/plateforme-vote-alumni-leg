package sn.alumnileg.vote.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.Contest;
import sn.alumnileg.vote.domain.ElectionSettings;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.repository.*;
import sn.alumnileg.vote.security.RateLimiter;

/**
 * Cycle de vie du scrutin : programmation de l'ouverture et de la clôture automatiques,
 * clôture manuelle, scellement de l'urne et remise à zéro après le vote d'essai.
 */
@Service
public class ElectionService {

    private static final Logger log = LoggerFactory.getLogger(ElectionService.class);
    public static final String RESET_CONFIRMATION = "REMISE A ZERO";

    private final ElectionSettingsRepository settingsRepo;
    private final ContestRepository contests;
    private final VoterRepository voters;
    private final BallotRepository ballots;
    private final OtpChallengeRepository otps;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final RateLimiter rateLimiter;
    private final VoteProperties props;
    private final Clock clock;

    public ElectionService(ElectionSettingsRepository settingsRepo, ContestRepository contests,
                           VoterRepository voters, BallotRepository ballots, OtpChallengeRepository otps,
                           AuditService audit, JdbcTemplate jdbc, TransactionTemplate tx,
                           RateLimiter rateLimiter, VoteProperties props, Clock clock) {
        this.settingsRepo = settingsRepo;
        this.contests = contests;
        this.voters = voters;
        this.ballots = ballots;
        this.otps = otps;
        this.audit = audit;
        this.jdbc = jdbc;
        this.tx = tx;
        this.rateLimiter = rateLimiter;
        this.props = props;
        this.clock = clock;
    }

    public Instant now() {
        return Instant.now(clock);
    }

    @Transactional(readOnly = true)
    public ElectionSettings settings() {
        return settingsRepo.findById(ElectionSettings.SINGLETON_ID).orElseThrow();
    }

    @Transactional(readOnly = true)
    public ElectionStatus status() {
        return settings().statusAt(now());
    }

    /** Les candidat(e)s et les corrections d'inscriptions ne sont possibles qu'avant l'ouverture. */
    public void assertModifiable() {
        ElectionStatus s = status();
        if (s == ElectionStatus.OUVERT || s == ElectionStatus.CLOS) {
            throw ApiException.conflict("ELECTION_LOCKED",
                    "Le scrutin est " + (s == ElectionStatus.OUVERT ? "ouvert" : "clos")
                            + " : aucune modification n'est possible.");
        }
    }

    /** Contrôles de paramétrage, à faire valider par le Comité électoral. */
    @Transactional(readOnly = true)
    public List<String> configurationProblems() {
        List<String> problems = new ArrayList<>();
        List<Contest> all = contests.findAllByOrderByDisplayOrderAsc();
        if (all.isEmpty()) problems.add("Aucun poste n'est paramétré.");
        for (Contest c : all) {
            if (c.getCandidates().isEmpty()) {
                problems.add("Le poste « " + c.getTitle() + " » n'a aucun(e) candidat(e).");
            }
        }
        // Les membres s'inscrivent eux-mêmes (avant et pendant le vote) : une base des inscrits
        // encore vide n'empêche pas de programmer le scrutin (voir les points d'attention).
        return problems;
    }

    @Transactional(readOnly = true)
    public List<String> configurationWarnings() {
        List<String> warnings = new ArrayList<>();
        for (Contest c : contests.findAllByOrderByDisplayOrderAsc()) {
            c.getCandidates().stream().filter(k -> !k.hasPhoto()).forEach(k ->
                    warnings.add("Photo manquante : " + k.getFullName() + " (" + c.getTitle() + ")"));
        }
        if (contests.count() != 13) {
            warnings.add("Le cahier des charges prévoit 13 scrutins ; " + contests.count() + " sont paramétrés.");
        }
        long confirmed = voters.countByConfirmedAtIsNotNull();
        if (confirmed == 0) {
            warnings.add("Aucun inscrit confirmé pour l'instant : communiquez le lien d'inscription aux membres.");
        }
        long pending = voters.countByConfirmedAtIsNull();
        if (pending > 0) {
            warnings.add(pending + " inscription(s) en attente de confirmation par code (ne pourront pas voter sans confirmation).");
        }
        if (!settings().isRegistrationOpen()) {
            warnings.add("Les inscriptions sont fermées : aucun nouveau membre ne peut s'inscrire.");
        }
        return warnings;
    }

    @Transactional
    public ElectionSettings schedule(Instant openingAt, Instant closingAt, String actor) {
        if (openingAt == null || closingAt == null) {
            throw ApiException.badRequest("INVALID_SCHEDULE", "Les dates d'ouverture et de clôture sont obligatoires.");
        }
        if (!closingAt.isAfter(openingAt)) {
            throw ApiException.badRequest("INVALID_SCHEDULE", "La clôture doit être postérieure à l'ouverture.");
        }
        if (!closingAt.isAfter(now())) {
            throw ApiException.badRequest("INVALID_SCHEDULE", "La date de clôture est déjà passée.");
        }
        ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
        ElectionStatus st = s.statusAt(now());
        if (st == ElectionStatus.OUVERT || st == ElectionStatus.CLOS) {
            throw ApiException.conflict("ELECTION_LOCKED",
                    "Le scrutin est déjà ouvert ou clos : la programmation ne peut plus être modifiée.");
        }
        List<String> problems = configurationProblems();
        if (!problems.isEmpty()) {
            throw ApiException.conflict("CONFIGURATION_INCOMPLETE",
                    "Paramétrage incomplet : " + String.join(" ", problems));
        }
        s.schedule(openingAt, closingAt);
        audit.log(actor, "PROGRAMMATION", "Ouverture : " + fmt(openingAt) + " ; clôture : " + fmt(closingAt));
        return s;
    }

    @Transactional
    public ElectionSettings unschedule(String actor) {
        ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
        if (s.statusAt(now()) != ElectionStatus.PROGRAMME) {
            throw ApiException.conflict("ELECTION_LOCKED", "Seule une programmation non encore ouverte peut être annulée.");
        }
        s.schedule(null, null);
        audit.log(actor, "PROGRAMMATION_ANNULEE", null);
        return s;
    }

    @Transactional
    public ElectionSettings updateTitle(String title, String actor) {
        assertModifiable();
        if (title == null || title.isBlank() || title.length() > 200) {
            throw ApiException.badRequest("INVALID_TITLE", "Intitulé invalide.");
        }
        ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
        s.setTitle(title.trim());
        audit.log(actor, "INTITULE_MODIFIE", title.trim());
        return s;
    }

    /**
     * Ouverture ou fermeture des inscriptions en ligne (avant ou pendant le vote).
     * Après la clôture du scrutin, les inscriptions sont de toute façon terminées.
     */
    @Transactional
    public ElectionSettings setRegistrationOpen(boolean open, String actor) {
        ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
        if (s.statusAt(now()) == ElectionStatus.CLOS) {
            throw ApiException.conflict("ELECTION_LOCKED", "Le scrutin est clos : les inscriptions sont terminées.");
        }
        if (s.isRegistrationOpen() != open) {
            s.setRegistrationOpen(open);
            audit.log(actor, open ? "INSCRIPTIONS_OUVERTES" : "INSCRIPTIONS_FERMEES",
                    "Inscrits confirmés : " + voters.countByConfirmedAtIsNotNull());
        }
        return s;
    }

    /** Clôture manuelle anticipée. Les votes en cours de validation se terminent avant (verrou exclusif). */
    public ElectionSettings closeNow(String actor) {
        ElectionSettings result = tx.execute(t -> {
            ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
            if (s.statusAt(now()) != ElectionStatus.OUVERT) {
                throw ApiException.conflict("NOT_OPEN", "Le scrutin n'est pas ouvert : clôture manuelle impossible.");
            }
            s.closeManually(now(), actor);
            audit.log(actor, "CLOTURE_MANUELLE", "Clôture manuelle à " + fmt(now()));
            return s;
        });
        sealIfClosed();
        return result;
    }

    /**
     * Scellement de l'urne à la clôture : les bulletins sont réécrits dans un ordre aléatoire
     * (tri par UUID) et toutes les lignes électeurs sont réécrites dans une même transaction,
     * afin qu'aucune trace technique (ordre physique, identifiant de transaction) ne permette
     * de rapprocher un bulletin d'un électeur.
     */
    public synchronized void sealIfClosed() {
        Boolean sealed = tx.execute(t -> {
            ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
            if (s.statusAt(now()) != ElectionStatus.CLOS || s.getSealedAt() != null) return false;
            jdbc.execute("CREATE TEMP TABLE ballot_shuffle ON COMMIT DROP AS SELECT * FROM ballot");
            jdbc.execute("DELETE FROM ballot");
            jdbc.execute("INSERT INTO ballot SELECT * FROM ballot_shuffle ORDER BY id");
            jdbc.execute("UPDATE voter SET has_voted = has_voted");
            s.setSealedAt(now());
            if (s.getClosedManuallyAt() == null) {
                audit.log(AuditService.SYSTEM, "CLOTURE_AUTOMATIQUE", "Clôture programmée à " + fmt(s.getClosingAt()));
            }
            audit.log(AuditService.SYSTEM, "URNE_SCELLEE", "Bulletins : " + ballots.count()
                    + " ; votants : " + voters.countByHasVotedTrue());
            return true;
        });
        if (Boolean.TRUE.equals(sealed)) {
            try {
                jdbc.execute("VACUUM ballot");
                jdbc.execute("VACUUM voter");
            } catch (Exception e) {
                log.warn("VACUUM après scellement non effectué : {}", e.getMessage());
            }
            log.info("Urne scellée.");
        }
    }

    /** Tâche périodique : journalise l'ouverture automatique, déclenche la clôture/le scellement. */
    @Scheduled(fixedDelayString = "${vote.scheduler-delay:PT20S}", initialDelayString = "${vote.scheduler-initial-delay:PT5S}")
    public void tick() {
        try {
            tx.executeWithoutResult(t -> {
                ElectionSettings s = settingsRepo.findById(ElectionSettings.SINGLETON_ID).orElseThrow();
                ElectionStatus st = s.statusAt(now());
                if ((st == ElectionStatus.OUVERT || st == ElectionStatus.CLOS)
                        && s.getOpeningLoggedAt() == null && s.getOpeningAt() != null) {
                    s.setOpeningLoggedAt(now());
                    audit.log(AuditService.SYSTEM, "OUVERTURE_AUTOMATIQUE", "Ouverture programmée à " + fmt(s.getOpeningAt()));
                }
                otps.deleteExpired(now().minusSeconds(3600));
            });
            sealIfClosed();
        } catch (Exception e) {
            log.error("Erreur de la tâche périodique du scrutin", e);
        }
    }

    /**
     * Remise à zéro après le vote d'essai : supprime les bulletins et codes, remet les
     * inscrits à « n'a pas voté » (ou supprime les inscrits de l'essai), efface la programmation
     * et rouvre les inscriptions.
     * Les candidat(e)s, les photos, les comptes et le journal sont conservés.
     */
    @Transactional
    public void reset(String confirmation, boolean deleteVoters, String actor) {
        if (!RESET_CONFIRMATION.equals(confirmation)) {
            throw ApiException.badRequest("CONFIRMATION_REQUIRED",
                    "Pour confirmer, saisissez exactement : " + RESET_CONFIRMATION);
        }
        ElectionSettings s = settingsRepo.lockExclusive().orElseThrow();
        if (s.statusAt(now()) == ElectionStatus.OUVERT) {
            throw ApiException.conflict("ELECTION_OPEN", "Impossible de remettre à zéro pendant que le scrutin est ouvert.");
        }
        long nbBallots = ballots.count();
        ballots.deleteAllInBatch();
        otps.deleteAllInBatch();
        long nbVoters = voters.count();
        if (deleteVoters) {
            voters.deleteAllInBatch();
        } else {
            voters.resetAllVotes();
        }
        s.reset();
        rateLimiter.clear();
        audit.log(actor, "REMISE_A_ZERO", "Bulletins supprimés : " + nbBallots
                + (deleteVoters ? " ; inscrits supprimés (" + nbVoters + ")"
                                : " ; inscrits conservés (" + nbVoters + "), émargements effacés"));
    }

    public String fmt(Instant instant) {
        if (instant == null) return "-";
        return DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)
                .format(ZonedDateTime.ofInstant(instant, props.zone()));
    }
}

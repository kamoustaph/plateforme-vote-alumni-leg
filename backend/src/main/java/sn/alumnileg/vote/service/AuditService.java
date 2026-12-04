package sn.alumnileg.vote.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.AuditLogEntry;
import sn.alumnileg.vote.repository.AuditLogRepository;
import sn.alumnileg.vote.security.RequestContext;

/**
 * Journal des actions des administrateurs (connexions, modifications, ouverture, clôture...).
 * Écrit dans sa propre transaction pour que les échecs (ex. connexion refusée) soient tracés.
 */
@Service
public class AuditService {

    public static final String SYSTEM = "système";
    /** Auteur des entrées liées à l'inscription en ligne d'un membre. */
    public static final String VOTER = "inscription en ligne";

    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String actor, String action, String details) {
        String d = details == null ? null : (details.length() > 2000 ? details.substring(0, 2000) : details);
        repository.save(new AuditLogEntry(Instant.now(clock), actor, action, d, RequestContext.clientIp()));
    }
}

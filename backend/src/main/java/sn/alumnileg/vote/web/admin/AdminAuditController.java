package sn.alumnileg.vote.web.admin;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.domain.AuditLogEntry;
import sn.alumnileg.vote.repository.AuditLogRepository;

/** Journal des actions (lecture seule), paginé et filtrable. */
@RestController
@RequestMapping("/api/admin/audit")
public class AdminAuditController {

    public record Entry(Long id, Instant at, String actor, String action, String details, String ipAddress) { }

    public record PageView(List<Entry> items, long total, int page, int size) { }

    private final AuditLogRepository repo;

    public AdminAuditController(AuditLogRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public PageView list(@RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "25") int size,
                         @RequestParam(defaultValue = "") String action,
                         @RequestParam(defaultValue = "") String q) {
        Page<AuditLogEntry> p = repo.search(action.trim(), q.trim(),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)));
        return new PageView(p.getContent().stream()
                .map(e -> new Entry(e.getId(), e.getAt(), e.getActor(), e.getAction(), e.getDetails(), e.getIpAddress()))
                .toList(), p.getTotalElements(), p.getNumber(), p.getSize());
    }

    /** Types d'actions présents dans le journal (pour le filtre). */
    @GetMapping("/actions")
    public List<String> actions() {
        return repo.distinctActions();
    }
}

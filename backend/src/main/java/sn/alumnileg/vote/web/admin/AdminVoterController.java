package sn.alumnileg.vote.web.admin;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.AuditService;
import sn.alumnileg.vote.service.ElectionService;
import sn.alumnileg.vote.service.VoterService;
import sn.alumnileg.vote.service.VoterService.SortOrder;
import sn.alumnileg.vote.service.VoterService.StatusFilter;
import sn.alumnileg.vote.service.export.ExportService;

/**
 * Base des inscrits (base de référence des membres). Les contacts ne sont visibles que
 * des administrateurs authentifiés.
 */
@RestController
@RequestMapping("/api/admin/voters")
public class AdminVoterController {

    public record VoterView(Long id, String firstName, String lastName, String whatsapp, String email,
                            boolean hasVoted, boolean confirmed, Instant registeredAt) {
        static VoterView of(Voter v) {
            return new VoterView(v.getId(), v.getFirstName(), v.getLastName(), v.getWhatsapp(), v.getEmail(),
                    v.isHasVoted(), v.isConfirmed(), v.getRegisteredAt());
        }
    }

    public record PageView(List<VoterView> items, long total, int page, int size) { }

    private final VoterService service;
    private final ExportService export;
    private final ElectionService election;
    private final AuditService audit;

    public AdminVoterController(VoterService service, ExportService export, ElectionService election, AuditService audit) {
        this.service = service;
        this.export = export;
        this.election = election;
        this.audit = audit;
    }

    @GetMapping
    public PageView list(@RequestParam(defaultValue = "") String q,
                         @RequestParam(defaultValue = "TOUS") StatusFilter status,
                         @RequestParam(defaultValue = "RECENTS") SortOrder sort,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "25") int size) {
        Page<Voter> p = service.search(q, status, sort, page, size);
        return new PageView(p.getContent().stream().map(VoterView::of).toList(), p.getTotalElements(), p.getNumber(), p.getSize());
    }

    @PutMapping("/{id}")
    public VoterView update(@PathVariable Long id, @RequestBody VoterService.VoterInput in) {
        return VoterView.of(service.update(id, in, CurrentUser.adminUsername()));
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        service.delete(id, CurrentUser.adminUsername());
        return Map.of("message", "Inscription supprimée.");
    }

    /** Base de référence des membres inscrits, au format tableur (.xlsx), triée par nom. */
    @GetMapping("/export.xlsx")
    public ResponseEntity<byte[]> exportXlsx() {
        List<Voter> everyone = allPages();
        byte[] bytes = export.registrantsXlsx(everyone, election.now());
        audit.log(CurrentUser.adminUsername(), "EXPORT_INSCRITS", everyone.size() + " inscrit(s)");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("base-des-inscrits.xlsx").build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    private List<Voter> allPages() {
        java.util.ArrayList<Voter> list = new java.util.ArrayList<>();
        int page = 0;
        Page<Voter> p;
        do {
            p = service.search("", StatusFilter.TOUS, SortOrder.NOM, page++, 200);
            list.addAll(p.getContent());
        } while (p.hasNext());
        return list;
    }
}

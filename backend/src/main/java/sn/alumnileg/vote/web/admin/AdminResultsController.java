package sn.alumnileg.vote.web.admin;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.AuditService;
import sn.alumnileg.vote.service.ResultsService;
import sn.alumnileg.vote.service.export.ExportService;

/** Dépouillement : disponible uniquement après la clôture. */
@RestController
@RequestMapping("/api/admin/results")
public class AdminResultsController {

    private final ResultsService results;
    private final ExportService export;
    private final AuditService audit;

    public AdminResultsController(ResultsService results, ExportService export, AuditService audit) {
        this.results = results;
        this.export = export;
        this.audit = audit;
    }

    @GetMapping
    public ResultsService.Results get() {
        return results.results();
    }

    @GetMapping("/export.pdf")
    public ResponseEntity<byte[]> pdf() {
        ResultsService.Results r = results.results();
        byte[] body = export.pdf(r);
        audit.log(CurrentUser.adminUsername(), "EXPORT_PDF", null);
        return file(body, "resultats-election-bureau-central.pdf", MediaType.APPLICATION_PDF);
    }

    @GetMapping("/export.xlsx")
    public ResponseEntity<byte[]> xlsx() {
        ResultsService.Results r = results.results();
        byte[] body = export.xlsx(r, results.anonymousBallots());
        audit.log(CurrentUser.adminUsername(), "EXPORT_TABLEUR", null);
        return file(body, "resultats-election-bureau-central.xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    private static ResponseEntity<byte[]> file(byte[] body, String name, MediaType type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(type)
                .body(body);
    }
}

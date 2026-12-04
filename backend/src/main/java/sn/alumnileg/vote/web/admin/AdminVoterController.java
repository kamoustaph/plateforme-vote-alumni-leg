package sn.alumnileg.vote.web.admin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.VoterService;

/** Liste électorale. Les contacts ne sont visibles que des administrateurs authentifiés. */
@RestController
@RequestMapping("/api/admin/voters")
public class AdminVoterController {

    public record VoterView(Long id, String firstName, String lastName, String whatsapp, String email, boolean hasVoted) {
        static VoterView of(Voter v) {
            return new VoterView(v.getId(), v.getFirstName(), v.getLastName(), v.getWhatsapp(), v.getEmail(), v.isHasVoted());
        }
    }

    public record PageView(List<VoterView> items, long total, int page, int size) { }

    private final VoterService service;

    public AdminVoterController(VoterService service) {
        this.service = service;
    }

    @GetMapping
    public PageView list(@RequestParam(defaultValue = "") String q,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "50") int size) {
        Page<Voter> p = service.search(q, page, size);
        return new PageView(p.getContent().stream().map(VoterView::of).toList(), p.getTotalElements(), p.getNumber(), p.getSize());
    }

    @PostMapping
    public VoterView create(@RequestBody VoterService.VoterInput in) {
        return VoterView.of(service.create(in, CurrentUser.adminUsername()));
    }

    @PutMapping("/{id}")
    public VoterView update(@PathVariable Long id, @RequestBody VoterService.VoterInput in) {
        return VoterView.of(service.update(id, in, CurrentUser.adminUsername()));
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable Long id) {
        service.delete(id, CurrentUser.adminUsername());
        return Map.of("message", "Électeur supprimé.");
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VoterService.ImportReport importFile(@RequestPart("file") MultipartFile file,
                                                @RequestParam(defaultValue = "REMPLACER") VoterService.ImportMode mode)
            throws IOException {
        return service.importFile(file.getOriginalFilename(), file.getBytes(), mode, CurrentUser.adminUsername());
    }

    /** Modèle de fichier à remplir (CSV, séparateur « ; », ouvrable dans Excel). */
    @GetMapping("/template.csv")
    public ResponseEntity<byte[]> template() {
        String csv = "﻿Prénom(s);Nom;Numéro WhatsApp;Adresse e-mail\r\n"
                + "Awa;NDIAYE;+221 77 123 45 67;awa.ndiaye@exemple.sn\r\n"
                + "Moussa;FALL;+33 6 12 34 56 78;moussa.fall@exemple.fr\r\n";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("modele-liste-electorale.csv").build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}

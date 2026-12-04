package sn.alumnileg.vote.web.admin;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import sn.alumnileg.vote.domain.Candidate;
import sn.alumnileg.vote.domain.Contest;
import sn.alumnileg.vote.domain.ContestType;
import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.CandidateService;
import sn.alumnileg.vote.service.VotingService;

@RestController
@RequestMapping("/api/admin")
public class AdminContestController {

    public record CandidateView(Long id, Long contestId, String firstName, String lastName, String photoUrl) {
        static CandidateView of(Candidate k) {
            return new CandidateView(k.getId(), k.getContest().getId(), k.getFirstName(), k.getLastName(), VotingService.photoUrl(k));
        }
    }

    public record ContestView(Long id, String title, String sector, int displayOrder, ContestType type,
                              List<CandidateView> candidates) {
        static ContestView of(Contest c) {
            return new ContestView(c.getId(), c.getTitle(), c.getSector(), c.getDisplayOrder(),
                    c.getCandidates().isEmpty() ? null : c.getType(),
                    c.getCandidates().stream().map(CandidateView::of).toList());
        }
    }

    private final CandidateService service;

    public AdminContestController(CandidateService service) {
        this.service = service;
    }

    @GetMapping("/contests")
    public List<ContestView> contests() {
        return service.contests().stream().map(ContestView::of).toList();
    }

    @PostMapping("/contests")
    public Map<String, Long> createContest(@RequestBody CandidateService.ContestInput in) {
        return Map.of("id", service.createContest(in, CurrentUser.adminUsername()).getId());
    }

    @PutMapping("/contests/{id}")
    public Map<String, Long> updateContest(@PathVariable Long id, @RequestBody CandidateService.ContestInput in) {
        return Map.of("id", service.updateContest(id, in, CurrentUser.adminUsername()).getId());
    }

    @DeleteMapping("/contests/{id}")
    public Map<String, String> deleteContest(@PathVariable Long id) {
        service.deleteContest(id, CurrentUser.adminUsername());
        return Map.of("message", "Poste supprimé.");
    }

    @PostMapping("/contests/{contestId}/candidates")
    public CandidateView createCandidate(@PathVariable Long contestId, @RequestBody CandidateService.CandidateInput in) {
        return CandidateView.of(service.createCandidate(contestId, in, CurrentUser.adminUsername()));
    }

    @PutMapping("/candidates/{id}")
    public CandidateView updateCandidate(@PathVariable Long id, @RequestBody CandidateService.CandidateInput in) {
        return CandidateView.of(service.updateCandidate(id, in, CurrentUser.adminUsername()));
    }

    @DeleteMapping("/candidates/{id}")
    public Map<String, String> deleteCandidate(@PathVariable Long id) {
        service.deleteCandidate(id, CurrentUser.adminUsername());
        return Map.of("message", "Candidat(e) retiré(e).");
    }

    @PostMapping(value = "/candidates/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CandidateView uploadPhoto(@PathVariable Long id, @RequestPart("file") MultipartFile file) throws IOException {
        return CandidateView.of(service.setPhoto(id, file.getBytes(), CurrentUser.adminUsername()));
    }

    @DeleteMapping("/candidates/{id}/photo")
    public CandidateView deletePhoto(@PathVariable Long id) {
        return CandidateView.of(service.removePhoto(id, CurrentUser.adminUsername()));
    }
}

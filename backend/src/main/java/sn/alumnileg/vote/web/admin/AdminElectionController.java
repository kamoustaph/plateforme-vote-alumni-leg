package sn.alumnileg.vote.web.admin;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.domain.ElectionSettings;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.ElectionService;
import sn.alumnileg.vote.service.ResultsService;

@RestController
@RequestMapping("/api/admin/election")
public class AdminElectionController {

    public record Dashboard(String title, ElectionStatus status, Instant openingAt, Instant closingAt,
                            Instant closedManuallyAt, String closedBy, Instant serverTime,
                            ResultsService.Participation participation,
                            List<String> problems, List<String> warnings, boolean registrationOpen) { }

    public record RegistrationRequest(boolean open) { }

    public record ScheduleRequest(Instant openingAt, Instant closingAt) { }

    public record TitleRequest(String title) { }

    public record ResetRequest(String confirmation, boolean deleteVoters) { }

    private final ElectionService election;
    private final ResultsService results;

    public AdminElectionController(ElectionService election, ResultsService results) {
        this.election = election;
        this.results = results;
    }

    /**
     * Suivi en temps réel : nombre de votants et taux de participation,
     * sans aucun résultat intermédiaire.
     */
    @GetMapping
    public Dashboard dashboard() {
        ElectionSettings s = election.settings();
        ElectionStatus st = s.statusAt(election.now());
        boolean prep = st == ElectionStatus.PREPARATION || st == ElectionStatus.PROGRAMME;
        return new Dashboard(s.getTitle(), st, s.getOpeningAt(), s.getClosingAt(), s.getClosedManuallyAt(),
                s.getClosedBy(), election.now(), results.participation(),
                prep ? election.configurationProblems() : List.of(),
                prep ? election.configurationWarnings() : List.of(),
                s.registrationAllowedAt(election.now()));
    }

    /** Ouvre ou ferme les inscriptions en ligne. */
    @PutMapping("/registration")
    public Dashboard registration(@RequestBody RegistrationRequest req) {
        election.setRegistrationOpen(req.open(), CurrentUser.adminUsername());
        return dashboard();
    }

    @GetMapping("/participation")
    public ResultsService.Participation participation() {
        return results.participation();
    }

    @PutMapping("/schedule")
    public Dashboard schedule(@RequestBody ScheduleRequest req) {
        election.schedule(req.openingAt(), req.closingAt(), CurrentUser.adminUsername());
        return dashboard();
    }

    @DeleteMapping("/schedule")
    public Dashboard unschedule() {
        election.unschedule(CurrentUser.adminUsername());
        return dashboard();
    }

    @PutMapping("/title")
    public Dashboard title(@RequestBody TitleRequest req) {
        election.updateTitle(req.title(), CurrentUser.adminUsername());
        return dashboard();
    }

    @PostMapping("/close")
    public Dashboard close() {
        election.closeNow(CurrentUser.adminUsername());
        return dashboard();
    }

    @PostMapping("/reset")
    public Map<String, String> reset(@RequestBody ResetRequest req) {
        election.reset(req.confirmation(), req.deleteVoters(), CurrentUser.adminUsername());
        return Map.of("message", "La plateforme a été remise à zéro.");
    }
}

package sn.alumnileg.vote.web;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.ElectionSettings;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.service.CandidateService;
import sn.alumnileg.vote.service.ElectionService;
import sn.alumnileg.vote.service.VoterService;
import sn.alumnileg.vote.service.otp.OtpService;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    public record ElectionInfo(String title, ElectionStatus status, Instant openingAt, Instant closingAt,
                               Instant serverTime, String timezone, List<String> loginMethods,
                               boolean registrationOpen) { }

    private final ElectionService election;
    private final CandidateService candidates;
    private final OtpService otp;
    private final VoterService voters;
    private final VoteProperties props;

    public PublicController(ElectionService election, CandidateService candidates, OtpService otp,
                            VoterService voters, VoteProperties props) {
        this.election = election;
        this.candidates = candidates;
        this.otp = otp;
        this.voters = voters;
        this.props = props;
    }

    /** Page d'accueil : intitulé, dates et heures d'ouverture et de clôture, état du scrutin. */
    @GetMapping("/election")
    public ElectionInfo election() {
        ElectionSettings s = election.settings();
        Instant now = election.now();
        return new ElectionInfo(s.getTitle(), s.statusAt(now), s.getOpeningAt(), s.effectiveClosingAt(), now,
                props.timezone(), otp.enabledIdentifierTypes(), s.registrationAllowedAt(now));
    }

    /**
     * Inscription en ligne obligatoire avant de voter : prénom(s), nom, numéro WhatsApp et
     * adresse e-mail. Un code de confirmation est envoyé à l'adresse e-mail.
     */
    @PostMapping("/register")
    public VoterService.RegistrationResult register(@RequestBody VoterService.VoterInput in) {
        return voters.register(in);
    }

    @GetMapping("/candidates/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        CandidateService.Photo p = candidates.photoOf(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(p.contentType()))
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                .eTag("\"" + id + "-" + p.version() + "\"")
                .body(p.bytes());
    }
}

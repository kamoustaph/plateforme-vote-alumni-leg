package sn.alumnileg.vote.web;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.VotingService;
import sn.alumnileg.vote.service.otp.OtpService;

@RestController
@RequestMapping("/api/voter")
public class VoterController {

    public record OtpRequest(String identifier) { }

    public record OtpVerify(String identifier, String code) { }

    public record VoteRequest(List<VotingService.Choice> choices) { }

    private final OtpService otp;
    private final VotingService voting;

    public VoterController(OtpService otp, VotingService voting) {
        this.otp = otp;
        this.voting = voting;
    }

    @PostMapping("/otp/request")
    public OtpService.RequestResult request(@RequestBody OtpRequest req) {
        return otp.request(req.identifier());
    }

    @PostMapping("/otp/verify")
    public OtpService.VerifyResult verify(@RequestBody OtpVerify req) {
        return otp.verify(req.identifier(), req.code());
    }

    @GetMapping("/ballot")
    public List<VotingService.BallotContest> ballot() {
        return voting.ballotFor(CurrentUser.voterId());
    }

    /** Validation définitive : confirme l'enregistrement sans en révéler le contenu. */
    @PostMapping("/vote")
    public Map<String, Object> vote(@RequestBody VoteRequest req) {
        voting.submit(CurrentUser.voterId(), req.choices());
        return Map.of("message", "Votre vote a bien été enregistré. Merci pour votre participation !");
    }
}

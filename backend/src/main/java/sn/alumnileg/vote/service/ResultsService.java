package sn.alumnileg.vote.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.Contest;
import sn.alumnileg.vote.domain.ElectionSettings;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.repository.BallotRepository;
import sn.alumnileg.vote.repository.ContestRepository;
import sn.alumnileg.vote.repository.VoterRepository;
import sn.alumnileg.vote.service.TallyService.*;

/**
 * Dépouillement : uniquement après la clôture (aucun résultat intermédiaire).
 * Le calcul est refait à chaque demande à partir des bulletins : les résultats peuvent
 * donc être recomptés à tout moment et justifiés (inscrits, votants, bulletins par poste).
 */
@Service
public class ResultsService {

    /**
     * @param registered inscrits confirmés (base du taux de participation)
     * @param pending    inscriptions commencées mais non confirmées par le code
     */
    public record Participation(long registered, long voted, BigDecimal rate, long pending) { }

    public record ElectedRow(String contest, String sector, String firstName, String lastName,
                             long votes, BigDecimal percent) { }

    public record Results(String title, Instant openingAt, Instant closedAt, Instant generatedAt,
                          Participation participation, long totalBallots, boolean consistent,
                          List<ContestResult> contests, List<ElectedRow> elected,
                          List<ContestResult> ties, List<ContestResult> notElected) { }

    private final ElectionService election;
    private final ContestRepository contests;
    private final BallotRepository ballots;
    private final VoterRepository voters;
    private final TallyService tally;

    public ResultsService(ElectionService election, ContestRepository contests, BallotRepository ballots,
                          VoterRepository voters, TallyService tally) {
        this.election = election;
        this.contests = contests;
        this.ballots = ballots;
        this.voters = voters;
        this.tally = tally;
    }

    @Transactional(readOnly = true)
    public Participation participation() {
        long registered = voters.countByConfirmedAtIsNotNull();
        long voted = voters.countByHasVotedTrue();
        return new Participation(registered, voted, TallyService.percent(voted, registered),
                voters.countByConfirmedAtIsNull());
    }

    public Results results() {
        if (election.status() != ElectionStatus.CLOS) {
            throw ApiException.forbidden("RESULTS_LOCKED",
                    "Les résultats ne sont disponibles qu'après la clôture du scrutin.");
        }
        election.sealIfClosed();
        return compute();
    }

    @Transactional(readOnly = true)
    protected Results compute() {
        ElectionSettings s = election.settings();
        List<ContestInfo> infos = contests.findAllByOrderByDisplayOrderAsc().stream().map(ResultsService::info).toList();
        List<BallotChoice> choices = ballots.findAllShuffledByContest().stream()
                .map(b -> new BallotChoice(b.getContestId(), b.getCandidateId(), b.getAnswer())).toList();
        List<ContestResult> rs = tally.tally(infos, choices);
        Participation p = participation();
        boolean consistent = rs.stream().allMatch(r -> r.voters() == p.voted());
        List<ElectedRow> elected = rs.stream().filter(r -> r.elected() != null)
                .map(r -> new ElectedRow(r.title(), r.sector(), r.elected().firstName(), r.elected().lastName(),
                        r.elected().votes(), r.elected().percent()))
                .toList();
        List<ContestResult> ties = rs.stream().filter(r -> r.outcome() == TallyService.Outcome.EGALITE).toList();
        List<ContestResult> notElected = rs.stream()
                .filter(r -> r.outcome() == TallyService.Outcome.NON_ELU || r.outcome() == TallyService.Outcome.AUCUN_VOTE)
                .toList();
        return new Results(s.getTitle(), s.getOpeningAt(), s.effectiveClosingAt(), election.now(), p,
                choices.size(), consistent, rs, elected, ties, notElected);
    }

    static ContestInfo info(Contest c) {
        return new ContestInfo(c.getId(), c.getTitle(), c.getSector(), c.getDisplayOrder(),
                c.getCandidates().stream().map(k -> new CandidateInfo(k.getId(), k.getFirstName(), k.getLastName())).toList());
    }

    /** Bulletins anonymes (pour recomptage indépendant), dans un ordre sans lien avec le dépôt. */
    @Transactional(readOnly = true)
    public List<sn.alumnileg.vote.domain.Ballot> anonymousBallots() {
        if (election.status() != ElectionStatus.CLOS) {
            throw ApiException.forbidden("RESULTS_LOCKED", "Disponible uniquement après la clôture.");
        }
        return ballots.findAllShuffledByContest();
    }
}

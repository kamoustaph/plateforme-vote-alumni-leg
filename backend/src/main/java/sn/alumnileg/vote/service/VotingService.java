package sn.alumnileg.vote.service;

import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.*;
import sn.alumnileg.vote.repository.*;

/**
 * Dépôt des bulletins.
 * <p>
 * Un électeur, un vote : l'émargement ({@code has_voted}) est fait par une mise à jour
 * conditionnelle atomique, dans la même transaction que le dépôt des bulletins. Si l'électeur a
 * déjà voté, rien n'est enregistré. Après validation, plus aucune modification n'est possible.
 * <p>
 * Secret du vote : les bulletins sont enregistrés sans aucune référence à l'électeur, sans
 * horodatage, avec un UUID aléatoire, un bulletin indépendant par poste. Aucune trace
 * (journal applicatif compris) ne relie l'électeur au contenu de son vote.
 */
@Service
public class VotingService {

    public record Choice(Long contestId, Long candidateId, Answer answer) { }

    public record BallotCandidate(Long id, String firstName, String lastName, String photoUrl) { }

    public record BallotContest(Long id, String title, String sector, ContestType type,
                                List<BallotCandidate> candidates) { }

    private final ElectionSettingsRepository settingsRepo;
    private final ContestRepository contests;
    private final VoterRepository voters;
    private final BallotRepository ballots;
    private final OtpChallengeRepository otps;
    private final ElectionService election;

    public VotingService(ElectionSettingsRepository settingsRepo, ContestRepository contests,
                         VoterRepository voters, BallotRepository ballots, OtpChallengeRepository otps,
                         ElectionService election) {
        this.settingsRepo = settingsRepo;
        this.contests = contests;
        this.voters = voters;
        this.ballots = ballots;
        this.otps = otps;
        this.election = election;
    }

    public static String photoUrl(Candidate c) {
        return c.hasPhoto() ? "/api/public/candidates/" + c.getId() + "/photo?v=" + c.getPhotoVersion() : null;
    }

    @Transactional(readOnly = true)
    public List<BallotContest> ballotFor(Long voterId) {
        assertOpen(election.settings());
        Voter v = voters.findById(voterId).orElseThrow(() -> ApiException.forbidden("UNKNOWN_VOTER", "Électeur inconnu."));
        if (v.isHasVoted()) throw alreadyVoted();
        return contests.findAllByOrderByDisplayOrderAsc().stream()
                .map(c -> new BallotContest(c.getId(), c.getTitle(), c.getSector(), c.getType(),
                        c.getCandidates().stream()
                                .map(k -> new BallotCandidate(k.getId(), k.getFirstName(), k.getLastName(), photoUrl(k)))
                                .toList()))
                .toList();
    }

    @Transactional
    public void submit(Long voterId, List<Choice> choices) {
        // Verrou partagé : une clôture (verrou exclusif) attend la fin des votes en cours.
        ElectionSettings s = settingsRepo.lockShared().orElseThrow();
        assertOpen(s);
        List<Ballot> toSave = validate(choices);
        if (voters.markAsVoted(voterId) != 1) {
            if (!voters.existsById(voterId)) throw ApiException.forbidden("UNKNOWN_VOTER", "Électeur inconnu.");
            throw alreadyVoted();
        }
        // Mélange avant insertion : l'ordre d'écriture ne reflète pas l'ordre des postes.
        List<Ballot> shuffled = new ArrayList<>(toSave);
        Collections.shuffle(shuffled, new java.security.SecureRandom());
        ballots.saveAll(shuffled);
        otps.deleteByVoterId(voterId);
    }

    /** Un choix valide et un seul pour chacun des postes. */
    List<Ballot> validate(List<Choice> choices) {
        if (choices == null) throw ApiException.badRequest("INVALID_BALLOT", "Bulletins manquants.");
        List<Contest> all = contests.findAllByOrderByDisplayOrderAsc();
        Map<Long, Choice> byContest = new HashMap<>();
        for (Choice c : choices) {
            if (c == null || c.contestId() == null) throw ApiException.badRequest("INVALID_BALLOT", "Bulletin invalide.");
            if (byContest.put(c.contestId(), c) != null) {
                throw ApiException.badRequest("INVALID_BALLOT", "Un seul choix est permis par poste.");
            }
        }
        if (byContest.size() != all.size()) {
            throw ApiException.badRequest("INCOMPLETE_BALLOT", "Vous devez faire un choix pour chacun des "
                    + all.size() + " postes.");
        }
        List<Ballot> result = new ArrayList<>();
        for (Contest contest : all) {
            Choice ch = byContest.get(contest.getId());
            if (ch == null) {
                throw ApiException.badRequest("INCOMPLETE_BALLOT", "Choix manquant pour le poste « " + contest.getTitle() + " ».");
            }
            if (contest.getType() == ContestType.SINGLE_CANDIDATE) {
                if (ch.answer() == null || ch.candidateId() != null) {
                    throw ApiException.badRequest("INVALID_BALLOT",
                            "Pour le poste « " + contest.getTitle() + " », choisissez Pour, Contre ou Neutre.");
                }
                result.add(Ballot.forAnswer(contest.getId(), ch.answer()));
            } else {
                boolean valid = ch.answer() == null && ch.candidateId() != null
                        && contest.getCandidates().stream().anyMatch(k -> k.getId().equals(ch.candidateId()));
                if (!valid) {
                    throw ApiException.badRequest("INVALID_BALLOT",
                            "Pour le poste « " + contest.getTitle() + " », choisissez un(e) seul(e) candidat(e).");
                }
                result.add(Ballot.forCandidate(contest.getId(), ch.candidateId()));
            }
        }
        return result;
    }

    private void assertOpen(ElectionSettings s) {
        ElectionStatus st = s.statusAt(election.now());
        if (st != ElectionStatus.OUVERT) {
            throw ApiException.conflict("NOT_OPEN", st == ElectionStatus.CLOS
                    ? "Le scrutin est clos. Il n'est plus possible de voter."
                    : "Le scrutin n'est pas encore ouvert.");
        }
    }

    private static ApiException alreadyVoted() {
        return ApiException.conflict("ALREADY_VOTED", "Vous avez déjà voté. Votre vote a bien été enregistré et ne peut plus être modifié.");
    }
}

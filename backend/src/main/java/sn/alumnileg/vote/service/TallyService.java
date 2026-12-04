package sn.alumnileg.vote.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import org.springframework.stereotype.Component;

import sn.alumnileg.vote.domain.Answer;
import sn.alumnileg.vote.domain.ContestType;

/**
 * Règles de décompte (cahier des charges §6), sans dépendance à la base de données.
 *
 * <ul>
 *   <li>Candidat(e) unique : élu(e) si le nombre de « Pour » est strictement supérieur au nombre
 *       de « Contre ». Les « Neutre » sont comptés et affichés mais n'entrent pas dans la décision.</li>
 *   <li>Plusieurs candidat(e)s : est élu(e) celui ou celle qui obtient le plus grand nombre de voix.
 *       En cas d'égalité, la plateforme le signale et le Comité électoral tranche.</li>
 * </ul>
 * Les pourcentages sont calculés sur le nombre de votants du poste.
 */
@Component
public class TallyService {

    public enum Outcome { ELU, NON_ELU, EGALITE, AUCUN_VOTE }

    public record CandidateInfo(Long id, String firstName, String lastName) {
        public String fullName() { return firstName + " " + lastName; }
    }

    public record ContestInfo(Long id, String title, String sector, int displayOrder, List<CandidateInfo> candidates) {
        public ContestType type() {
            return candidates.size() == 1 ? ContestType.SINGLE_CANDIDATE : ContestType.MULTI_CANDIDATE;
        }
    }

    /** Un bulletin anonyme : candidat(e) choisi(e) ou réponse Pour/Contre/Neutre. */
    public record BallotChoice(Long contestId, Long candidateId, Answer answer) { }

    public record CandidateResult(Long candidateId, String firstName, String lastName,
                                  long votes, BigDecimal percent, boolean winner) { }

    public record AnswerResult(Answer answer, long votes, BigDecimal percent) { }

    public record ContestResult(Long contestId, String title, String sector, int displayOrder, ContestType type,
                                long voters, List<CandidateResult> candidates, List<AnswerResult> answers,
                                Outcome outcome, CandidateResult elected, List<CandidateResult> tied,
                                String decision) { }

    public List<ContestResult> tally(List<ContestInfo> contests, Collection<BallotChoice> ballots) {
        Map<Long, List<BallotChoice>> byContest = new HashMap<>();
        for (BallotChoice b : ballots) byContest.computeIfAbsent(b.contestId(), k -> new ArrayList<>()).add(b);
        List<ContestResult> results = new ArrayList<>();
        for (ContestInfo c : contests.stream().sorted(Comparator.comparingInt(ContestInfo::displayOrder)).toList()) {
            List<BallotChoice> cb = byContest.getOrDefault(c.id(), List.of());
            results.add(c.type() == ContestType.SINGLE_CANDIDATE ? single(c, cb) : multi(c, cb));
        }
        return results;
    }

    private ContestResult single(ContestInfo c, List<BallotChoice> ballots) {
        CandidateInfo cand = c.candidates().getFirst();
        long total = ballots.size();
        EnumMap<Answer, Long> counts = new EnumMap<>(Answer.class);
        for (Answer a : Answer.values()) counts.put(a, 0L);
        for (BallotChoice b : ballots) {
            if (b.answer() == null) throw new IllegalStateException("Bulletin incohérent pour le poste " + c.title());
            counts.merge(b.answer(), 1L, Long::sum);
        }
        List<AnswerResult> answers = Arrays.stream(Answer.values())
                .map(a -> new AnswerResult(a, counts.get(a), percent(counts.get(a), total))).toList();
        long pour = counts.get(Answer.POUR);
        long contre = counts.get(Answer.CONTRE);
        boolean elected = pour > contre;
        Outcome outcome = total == 0 ? Outcome.AUCUN_VOTE : (elected ? Outcome.ELU : Outcome.NON_ELU);
        CandidateResult cr = new CandidateResult(cand.id(), cand.firstName(), cand.lastName(), pour,
                percent(pour, total), elected);
        String decision = elected
                ? cand.fullName() + " est élu(e) : " + pour + " Pour contre " + contre + " Contre."
                : cand.fullName() + " n'est pas élu(e) : " + pour + " Pour, " + contre + " Contre (il faut strictement plus de Pour que de Contre).";
        return new ContestResult(c.id(), c.title(), c.sector(), c.displayOrder(), ContestType.SINGLE_CANDIDATE,
                total, List.of(cr), answers, outcome, elected ? cr : null, List.of(), decision);
    }

    private ContestResult multi(ContestInfo c, List<BallotChoice> ballots) {
        long total = ballots.size();
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (CandidateInfo k : c.candidates()) counts.put(k.id(), 0L);
        for (BallotChoice b : ballots) {
            if (b.candidateId() == null || !counts.containsKey(b.candidateId())) {
                throw new IllegalStateException("Bulletin incohérent pour le poste " + c.title());
            }
            counts.merge(b.candidateId(), 1L, Long::sum);
        }
        long max = counts.values().stream().mapToLong(Long::longValue).max().orElse(0);
        long nbAtMax = counts.values().stream().filter(v -> v == max).count();
        boolean hasWinner = total > 0 && nbAtMax == 1;
        List<CandidateResult> list = c.candidates().stream()
                .map(k -> {
                    long v = counts.get(k.id());
                    return new CandidateResult(k.id(), k.firstName(), k.lastName(), v, percent(v, total),
                            hasWinner && v == max);
                })
                .sorted(Comparator.comparingLong(CandidateResult::votes).reversed()
                        .thenComparing(CandidateResult::lastName).thenComparing(CandidateResult::firstName))
                .toList();
        Outcome outcome;
        CandidateResult elected = null;
        List<CandidateResult> tied = List.of();
        String decision;
        if (total == 0) {
            outcome = Outcome.AUCUN_VOTE;
            decision = "Aucun vote exprimé pour ce poste.";
        } else if (hasWinner) {
            outcome = Outcome.ELU;
            elected = list.stream().filter(CandidateResult::winner).findFirst().orElseThrow();
            decision = elected.firstName() + " " + elected.lastName() + " est élu(e) avec " + max + " voix.";
        } else {
            outcome = Outcome.EGALITE;
            tied = list.stream().filter(r -> r.votes() == max).toList();
            decision = "Égalité entre " + String.join(", ",
                    tied.stream().map(r -> r.firstName() + " " + r.lastName()).toList())
                    + " (" + max + " voix chacun(e)) : le Comité électoral tranche.";
        }
        return new ContestResult(c.id(), c.title(), c.sector(), c.displayOrder(), ContestType.MULTI_CANDIDATE,
                total, list, List.of(), outcome, elected, tied, decision);
    }

    static BigDecimal percent(long part, long total) {
        if (total == 0) return BigDecimal.ZERO.setScale(2);
        return BigDecimal.valueOf(part * 100L).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}

package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import sn.alumnileg.vote.domain.Answer;
import sn.alumnileg.vote.domain.ContestType;
import sn.alumnileg.vote.service.TallyService.*;

/** Règles de décompte du §6 du cahier des charges. */
class TallyServiceTest {

    private final TallyService tally = new TallyService();

    private static final ContestInfo PRESIDENT = new ContestInfo(1L, "Président(e)", null, 1,
            List.of(new CandidateInfo(10L, "Mamadou", "DIOUF")));
    private static final ContestInfo SG = new ContestInfo(7L, "Secrétaire général(e)", null, 7, List.of(
            new CandidateInfo(70L, "Adama Mbagnick", "NDOUR"),
            new CandidateInfo(71L, "Elhadji Diarga", "DIOP"),
            new CandidateInfo(72L, "Samba", "DIOUF")));

    private static List<BallotChoice> answers(long contest, int pour, int contre, int neutre) {
        List<BallotChoice> l = new ArrayList<>();
        for (int i = 0; i < pour; i++) l.add(new BallotChoice(contest, null, Answer.POUR));
        for (int i = 0; i < contre; i++) l.add(new BallotChoice(contest, null, Answer.CONTRE));
        for (int i = 0; i < neutre; i++) l.add(new BallotChoice(contest, null, Answer.NEUTRE));
        return l;
    }

    private static List<BallotChoice> votes(long contest, long candidate, int n) {
        List<BallotChoice> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(new BallotChoice(contest, candidate, null));
        return l;
    }

    private ContestResult single(int pour, int contre, int neutre) {
        return tally.tally(List.of(PRESIDENT), answers(1, pour, contre, neutre)).getFirst();
    }

    @Test
    @DisplayName("Candidat(e) unique : élu(e) si Pour > Contre")
    void singleElected() {
        ContestResult r = single(6, 3, 1);
        assertThat(r.type()).isEqualTo(ContestType.SINGLE_CANDIDATE);
        assertThat(r.outcome()).isEqualTo(Outcome.ELU);
        assertThat(r.elected().lastName()).isEqualTo("DIOUF");
        assertThat(r.voters()).isEqualTo(10);
        assertThat(r.answers()).extracting(AnswerResult::votes).containsExactly(6L, 3L, 1L);
        assertThat(r.answers()).extracting(AnswerResult::percent)
                .containsExactly(new BigDecimal("60.00"), new BigDecimal("30.00"), new BigDecimal("10.00"));
    }

    @Test
    @DisplayName("Candidat(e) unique : égalité Pour = Contre -> non élu(e) (strictement supérieur)")
    void singleTieNotElected() {
        ContestResult r = single(4, 4, 2);
        assertThat(r.outcome()).isEqualTo(Outcome.NON_ELU);
        assertThat(r.elected()).isNull();
    }

    @Test
    @DisplayName("Candidat(e) unique : Pour < Contre -> non élu(e)")
    void singleRejected() {
        assertThat(single(2, 5, 0).outcome()).isEqualTo(Outcome.NON_ELU);
    }

    @Test
    @DisplayName("Les votes Neutre sont comptés et affichés mais n'entrent pas dans la décision")
    void neutralIgnoredInDecision() {
        ContestResult r = single(1, 0, 99);
        assertThat(r.outcome()).isEqualTo(Outcome.ELU);
        assertThat(r.answers().get(2).votes()).isEqualTo(99);
        assertThat(r.answers().get(2).percent()).isEqualByComparingTo("99.00");
        // et inversement : beaucoup de neutres ne sauvent pas un Pour <= Contre
        assertThat(single(0, 1, 50).outcome()).isEqualTo(Outcome.NON_ELU);
        assertThat(single(0, 0, 10).outcome()).isEqualTo(Outcome.NON_ELU);
    }

    @Test
    @DisplayName("Candidat(e) unique sans aucun vote")
    void singleNoVotes() {
        ContestResult r = single(0, 0, 0);
        assertThat(r.outcome()).isEqualTo(Outcome.AUCUN_VOTE);
        assertThat(r.answers()).allMatch(a -> a.percent().signum() == 0);
    }

    @Test
    @DisplayName("Plusieurs candidat(e)s : le plus grand nombre de voix l'emporte, % sur les votants du poste")
    void multiWinner() {
        List<BallotChoice> b = new ArrayList<>();
        b.addAll(votes(7, 70, 5));
        b.addAll(votes(7, 71, 3));
        b.addAll(votes(7, 72, 0));
        ContestResult r = tally.tally(List.of(SG), b).getFirst();
        assertThat(r.type()).isEqualTo(ContestType.MULTI_CANDIDATE);
        assertThat(r.outcome()).isEqualTo(Outcome.ELU);
        assertThat(r.elected().candidateId()).isEqualTo(70L);
        assertThat(r.voters()).isEqualTo(8);
        assertThat(r.candidates()).extracting(CandidateResult::votes).containsExactly(5L, 3L, 0L);
        assertThat(r.candidates()).extracting(CandidateResult::percent)
                .containsExactly(new BigDecimal("62.50"), new BigDecimal("37.50"), new BigDecimal("0.00"));
        assertThat(r.candidates()).filteredOn(CandidateResult::winner).hasSize(1);
    }

    @Test
    @DisplayName("Plusieurs candidat(e)s : égalité signalée, pas de gagnant désigné")
    void multiTie() {
        List<BallotChoice> b = new ArrayList<>();
        b.addAll(votes(7, 70, 4));
        b.addAll(votes(7, 71, 4));
        b.addAll(votes(7, 72, 1));
        ContestResult r = tally.tally(List.of(SG), b).getFirst();
        assertThat(r.outcome()).isEqualTo(Outcome.EGALITE);
        assertThat(r.elected()).isNull();
        assertThat(r.tied()).extracting(CandidateResult::candidateId).containsExactlyInAnyOrder(70L, 71L);
        assertThat(r.decision()).contains("Comité électoral tranche");
        assertThat(r.candidates()).noneMatch(CandidateResult::winner);
    }

    @Test
    @DisplayName("Plusieurs candidat(e)s : aucun vote")
    void multiNoVotes() {
        ContestResult r = tally.tally(List.of(SG), List.of()).getFirst();
        assertThat(r.outcome()).isEqualTo(Outcome.AUCUN_VOTE);
        assertThat(r.elected()).isNull();
    }

    @Test
    @DisplayName("Arrondi des pourcentages au centième")
    void rounding() {
        List<BallotChoice> b = new ArrayList<>();
        b.addAll(votes(7, 70, 1));
        b.addAll(votes(7, 71, 1));
        b.addAll(votes(7, 72, 1));
        ContestResult r = tally.tally(List.of(SG), b).getFirst();
        assertThat(r.candidates()).allMatch(c -> c.percent().compareTo(new BigDecimal("33.33")) == 0);
        assertThat(r.outcome()).isEqualTo(Outcome.EGALITE);
    }

    @Test
    @DisplayName("Bulletin incohérent (réponse sur poste à plusieurs candidat(e)s) rejeté")
    void inconsistentBallot() {
        assertThatThrownBy(() -> tally.tally(List.of(SG), List.of(new BallotChoice(7L, null, Answer.POUR))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tally.tally(List.of(PRESIDENT), List.of(new BallotChoice(1L, 10L, null))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Les postes sont restitués dans l'ordre de l'annexe")
    void ordering() {
        List<ContestResult> rs = tally.tally(List.of(SG, PRESIDENT), List.of());
        assertThat(rs).extracting(ContestResult::title).containsExactly("Président(e)", "Secrétaire général(e)");
    }
}

package sn.alumnileg.vote.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import sn.alumnileg.vote.domain.Ballot;

public interface BallotRepository extends JpaRepository<Ballot, UUID> {

    /** Bulletins triés par identifiant aléatoire : ordre sans lien avec l'ordre de dépôt. */
    @Query("select b from Ballot b order by b.contestId, b.id")
    List<Ballot> findAllShuffledByContest();

    long countByContestId(Long contestId);

    boolean existsByCandidateId(Long candidateId);
}

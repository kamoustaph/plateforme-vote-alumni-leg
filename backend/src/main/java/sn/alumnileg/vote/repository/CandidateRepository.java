package sn.alumnileg.vote.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import sn.alumnileg.vote.domain.Candidate;

public interface CandidateRepository extends JpaRepository<Candidate, Long> {
    long countByContestId(Long contestId);
}

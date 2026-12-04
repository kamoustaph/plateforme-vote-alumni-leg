package sn.alumnileg.vote.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import sn.alumnileg.vote.domain.OtpChallenge;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, Long> {

    Optional<OtpChallenge> findFirstByVoterIdAndConsumedFalseOrderByCreatedAtDesc(Long voterId);

    Optional<OtpChallenge> findFirstByVoterIdOrderByCreatedAtDesc(Long voterId);

    long countByVoterIdAndCreatedAtAfter(Long voterId, Instant after);

    @Modifying
    @Query("delete from OtpChallenge o where o.voterId = :voterId")
    int deleteByVoterId(@Param("voterId") Long voterId);

    @Modifying
    @Query("delete from OtpChallenge o where o.expiresAt < :before")
    int deleteExpired(@Param("before") Instant before);
}

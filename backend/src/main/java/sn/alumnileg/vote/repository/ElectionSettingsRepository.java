package sn.alumnileg.vote.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import sn.alumnileg.vote.domain.ElectionSettings;

public interface ElectionSettingsRepository extends JpaRepository<ElectionSettings, Integer> {

    /** Verrou partagé : plusieurs votes simultanés, mais pas pendant une clôture. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from ElectionSettings s where s.id = 1")
    Optional<ElectionSettings> lockShared();

    /** Verrou exclusif : clôture, programmation, remise à zéro. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ElectionSettings s where s.id = 1")
    Optional<ElectionSettings> lockExclusive();
}

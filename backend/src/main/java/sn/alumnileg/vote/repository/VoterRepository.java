package sn.alumnileg.vote.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import sn.alumnileg.vote.domain.Voter;

public interface VoterRepository extends JpaRepository<Voter, Long> {

    Optional<Voter> findByEmail(String email);

    Optional<Voter> findByWhatsapp(String whatsapp);

    long countByHasVotedTrue();

    @Query("""
            select v from Voter v
            where (:q is null or :q = ''
                   or lower(v.firstName) like lower(concat('%', :q, '%'))
                   or lower(v.lastName)  like lower(concat('%', :q, '%'))
                   or lower(coalesce(v.email, '')) like lower(concat('%', :q, '%'))
                   or coalesce(v.whatsapp, '') like concat('%', :q, '%'))
            order by v.lastName, v.firstName, v.id
            """)
    Page<Voter> search(@Param("q") String q, Pageable pageable);

    /**
     * Émargement atomique : passe has_voted à vrai uniquement s'il était faux.
     * Retourne 1 si l'électeur pouvait voter, 0 s'il avait déjà voté.
     */
    @Modifying
    @Query("update Voter v set v.hasVoted = true where v.id = :id and v.hasVoted = false")
    int markAsVoted(@Param("id") Long id);

    @Modifying
    @Query("update Voter v set v.hasVoted = false")
    int resetAllVotes();
}

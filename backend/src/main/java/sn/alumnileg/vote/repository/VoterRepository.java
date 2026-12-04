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

    /** Inscrits confirmés : seuls ceux-là peuvent voter et comptent dans la participation. */
    long countByConfirmedAtIsNotNull();

    long countByConfirmedAtIsNull();

    /**
     * Recherche dans la base des inscrits. {@code status} : TOUS, CONFIRMES, EN_ATTENTE,
     * VOTANTS, NON_VOTANTS. Le tri est donné par le {@link Pageable}.
     */
    @Query("""
            select v from Voter v
            where (:q = ''
                   or lower(v.firstName) like lower(concat('%', :q, '%'))
                   or lower(v.lastName)  like lower(concat('%', :q, '%'))
                   or lower(coalesce(v.email, '')) like lower(concat('%', :q, '%'))
                   or coalesce(v.whatsapp, '') like concat('%', :q, '%'))
              and (:status = 'TOUS'
                   or (:status = 'CONFIRMES'   and v.confirmedAt is not null)
                   or (:status = 'EN_ATTENTE'  and v.confirmedAt is null)
                   or (:status = 'VOTANTS'     and v.hasVoted = true)
                   or (:status = 'NON_VOTANTS' and v.confirmedAt is not null and v.hasVoted = false))
            """)
    Page<Voter> search(@Param("q") String q, @Param("status") String status, Pageable pageable);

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

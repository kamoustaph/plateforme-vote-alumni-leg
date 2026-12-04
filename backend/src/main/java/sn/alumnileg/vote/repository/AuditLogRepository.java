package sn.alumnileg.vote.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import sn.alumnileg.vote.domain.AuditLogEntry;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long> {

    Page<AuditLogEntry> findAllByOrderByAtDescIdDesc(Pageable pageable);

    /** Journal filtré : type d'action exact et/ou texte (auteur, détails, adresse IP). Plus récentes d'abord. */
    @Query("""
            select e from AuditLogEntry e
            where (:action = '' or e.action = :action)
              and (:q = ''
                   or lower(e.actor) like lower(concat('%', :q, '%'))
                   or lower(coalesce(e.details, '')) like lower(concat('%', :q, '%'))
                   or coalesce(e.ipAddress, '') like concat('%', :q, '%'))
            order by e.at desc, e.id desc
            """)
    Page<AuditLogEntry> search(@Param("action") String action, @Param("q") String q, Pageable pageable);

    @Query("select distinct e.action from AuditLogEntry e order by e.action")
    List<String> distinctActions();
}

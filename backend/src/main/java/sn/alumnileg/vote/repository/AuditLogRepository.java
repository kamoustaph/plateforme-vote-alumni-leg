package sn.alumnileg.vote.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import sn.alumnileg.vote.domain.AuditLogEntry;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long> {
    Page<AuditLogEntry> findAllByOrderByAtDescIdDesc(Pageable pageable);
}

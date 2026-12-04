package sn.alumnileg.vote.domain;

import java.time.Instant;

import jakarta.persistence.*;

/** Journal des actions des administrateurs (jamais d'information sur le contenu des votes). */
@Entity
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant at;

    @Column(nullable = false)
    private String actor;

    @Column(nullable = false)
    private String action;

    private String details;

    @Column(name = "ip_address")
    private String ipAddress;

    protected AuditLogEntry() { }

    public AuditLogEntry(Instant at, String actor, String action, String details, String ipAddress) {
        this.at = at;
        this.actor = actor;
        this.action = action;
        this.details = details;
        this.ipAddress = ipAddress;
    }

    public Long getId() { return id; }
    public Instant getAt() { return at; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getDetails() { return details; }
    public String getIpAddress() { return ipAddress; }
}

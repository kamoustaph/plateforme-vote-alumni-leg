package sn.alumnileg.vote.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "election_settings")
public class ElectionSettings {

    public static final int SINGLETON_ID = 1;

    @Id
    private Integer id = SINGLETON_ID;

    @Column(nullable = false)
    private String title;

    @Column(name = "opening_at")
    private Instant openingAt;

    @Column(name = "closing_at")
    private Instant closingAt;

    @Column(name = "closed_manually_at")
    private Instant closedManuallyAt;

    @Column(name = "closed_by")
    private String closedBy;

    @Column(name = "sealed_at")
    private Instant sealedAt;

    @Column(name = "opening_logged_at")
    private Instant openingLoggedAt;

    @Column(name = "registration_open", nullable = false)
    private boolean registrationOpen = true;

    protected ElectionSettings() { }

    public ElectionStatus statusAt(Instant now) {
        if (closedManuallyAt != null) return ElectionStatus.CLOS;
        if (openingAt == null || closingAt == null) return ElectionStatus.PREPARATION;
        if (now.isBefore(openingAt)) return ElectionStatus.PROGRAMME;
        if (now.isBefore(closingAt)) return ElectionStatus.OUVERT;
        return ElectionStatus.CLOS;
    }

    /** Heure effective de clôture (manuelle si antérieure à la clôture programmée). */
    public Instant effectiveClosingAt() {
        return closedManuallyAt != null ? closedManuallyAt : closingAt;
    }

    public Integer getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Instant getOpeningAt() { return openingAt; }
    public Instant getClosingAt() { return closingAt; }
    public void schedule(Instant openingAt, Instant closingAt) {
        this.openingAt = openingAt;
        this.closingAt = closingAt;
    }
    public Instant getClosedManuallyAt() { return closedManuallyAt; }
    public String getClosedBy() { return closedBy; }
    public void closeManually(Instant at, String by) {
        this.closedManuallyAt = at;
        this.closedBy = by;
    }
    public Instant getSealedAt() { return sealedAt; }
    public void setSealedAt(Instant sealedAt) { this.sealedAt = sealedAt; }

    public Instant getOpeningLoggedAt() { return openingLoggedAt; }
    public void setOpeningLoggedAt(Instant openingLoggedAt) { this.openingLoggedAt = openingLoggedAt; }

    public boolean isRegistrationOpen() { return registrationOpen; }
    public void setRegistrationOpen(boolean registrationOpen) { this.registrationOpen = registrationOpen; }

    /** Les inscriptions sont acceptées tant que le scrutin n'est pas clos et qu'elles n'ont pas été fermées. */
    public boolean registrationAllowedAt(Instant now) {
        return registrationOpen && statusAt(now) != ElectionStatus.CLOS;
    }

    public void reset() {
        this.registrationOpen = true;
        this.openingLoggedAt = null;
        this.openingAt = null;
        this.closingAt = null;
        this.closedManuallyAt = null;
        this.closedBy = null;
        this.sealedAt = null;
    }
}

package sn.alumnileg.vote.domain;

import java.time.Instant;

import jakarta.persistence.*;

/**
 * Électeur inscrit en ligne. Ne contient que « qui a voté » (booléen),
 * jamais « ce qui a été voté » ni l'heure du vote.
 * L'inscription n'est valable qu'une fois confirmée par le code reçu par e-mail.
 */
@Entity
@Table(name = "voter")
public class Voter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    private String whatsapp;

    private String email;

    @Column(name = "has_voted", nullable = false)
    private boolean hasVoted;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected Voter() { }

    public Voter(String firstName, String lastName, String whatsapp, String email) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.whatsapp = whatsapp;
        this.email = email;
    }

    public Voter registeredAt(Instant at) {
        this.registeredAt = at;
        return this;
    }

    public Long getId() { return id; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getWhatsapp() { return whatsapp; }
    public void setWhatsapp(String whatsapp) { this.whatsapp = whatsapp; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public boolean isHasVoted() { return hasVoted; }
    public Instant getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(Instant registeredAt) { this.registeredAt = registeredAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public boolean isConfirmed() { return confirmedAt != null; }
    public void confirm(Instant at) { if (confirmedAt == null) confirmedAt = at; }
    public void unconfirm() { confirmedAt = null; }
}

package sn.alumnileg.vote.domain;

import jakarta.persistence.*;

/**
 * Électeur inscrit sur la liste électorale. Ne contient que « qui a voté »
 * (booléen), jamais « ce qui a été voté » ni l'heure du vote.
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

    protected Voter() { }

    public Voter(String firstName, String lastName, String whatsapp, String email) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.whatsapp = whatsapp;
        this.email = email;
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
}

package sn.alumnileg.vote.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "candidate")
public class Candidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contest_id")
    private Contest contest;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    /* Les octets de la photo (colonne photo) sont lus/écrits à part (CandidateService) pour ne
       pas les charger à chaque lecture des bulletins. */

    @Column(name = "photo_content_type")
    private String photoContentType;

    @Column(name = "photo_version", nullable = false)
    private int photoVersion;

    protected Candidate() { }

    public Candidate(Contest contest, String firstName, String lastName) {
        this.contest = contest;
        this.firstName = firstName;
        this.lastName = lastName;
    }

    public Long getId() { return id; }
    public Contest getContest() { return contest; }
    public void setContest(Contest contest) { this.contest = contest; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getPhotoContentType() { return photoContentType; }
    public int getPhotoVersion() { return photoVersion; }
    public boolean hasPhoto() { return photoVersion > 0; }

    /** Met à jour les métadonnées ; les octets sont écrits par CandidateService. */
    public void photoChanged(String contentType) {
        this.photoContentType = contentType;
        this.photoVersion = contentType == null ? 0 : this.photoVersion + 1;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }
}

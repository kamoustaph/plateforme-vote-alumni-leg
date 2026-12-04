package sn.alumnileg.vote.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import jakarta.persistence.*;

/** Un poste soumis au vote (un scrutin, un bulletin). */
@Entity
@Table(name = "contest")
public class Contest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String title;

    /** Bureau sectoriel, pour les vice-présidences. */
    private String sector;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @OneToMany(mappedBy = "contest")
    private List<Candidate> candidates = new ArrayList<>();

    protected Contest() { }

    public Contest(String title, String sector, int displayOrder) {
        this.title = title;
        this.sector = sector;
        this.displayOrder = displayOrder;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSector() { return sector; }
    public void setSector(String sector) { this.sector = sector; }
    public int getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(int displayOrder) { this.displayOrder = displayOrder; }

    public List<Candidate> getCandidates() {
        return candidates.stream().sorted(Comparator.comparing(Candidate::getId)).toList();
    }

    /** Le type de bulletin découle du nombre de candidat(e)s (annexe du cahier des charges). */
    public ContestType getType() {
        return candidates.size() == 1 ? ContestType.SINGLE_CANDIDATE : ContestType.MULTI_CANDIDATE;
    }
}

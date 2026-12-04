package sn.alumnileg.vote.domain;

import java.util.UUID;

import jakarta.persistence.*;

/**
 * Bulletin anonyme pour UN poste. Aucune référence à l'électeur, aucun horodatage,
 * identifiant UUID aléatoire : le bulletin ne peut pas être relié à son auteur.
 */
@Entity
@Table(name = "ballot")
public class Ballot implements org.springframework.data.domain.Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "contest_id", nullable = false)
    private Long contestId;

    @Column(name = "candidate_id")
    private Long candidateId;

    @Enumerated(EnumType.STRING)
    private Answer answer;

    @Transient
    private boolean isNew;

    protected Ballot() { }

    private Ballot(Long contestId, Long candidateId, Answer answer) {
        this.id = UUID.randomUUID();
        this.contestId = contestId;
        this.candidateId = candidateId;
        this.answer = answer;
        this.isNew = true;
    }

    @Override
    public boolean isNew() { return isNew; }

    @PostPersist
    @PostLoad
    void markNotNew() { this.isNew = false; }

    public static Ballot forCandidate(Long contestId, Long candidateId) {
        return new Ballot(contestId, candidateId, null);
    }

    public static Ballot forAnswer(Long contestId, Answer answer) {
        return new Ballot(contestId, null, answer);
    }

    public UUID getId() { return id; }
    public Long getContestId() { return contestId; }
    public Long getCandidateId() { return candidateId; }
    public Answer getAnswer() { return answer; }
}

package sn.alumnileg.vote.domain;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "otp_challenge")
public class OtpChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "voter_id", nullable = false)
    private Long voterId;

    @Column(name = "code_hash", nullable = false)
    private String codeHash;

    @Column(nullable = false)
    private String channel;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private boolean consumed;

    protected OtpChallenge() { }

    public OtpChallenge(Long voterId, String codeHash, String channel, Instant createdAt, Instant expiresAt) {
        this.voterId = voterId;
        this.codeHash = codeHash;
        this.channel = channel;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public Long getVoterId() { return voterId; }
    public String getCodeHash() { return codeHash; }
    public String getChannel() { return channel; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
    public void incrementAttempts() { this.attempts++; }
    public boolean isConsumed() { return consumed; }
    public void consume() { this.consumed = true; }
}

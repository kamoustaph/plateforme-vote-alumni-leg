package sn.alumnileg.vote.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import sn.alumnileg.vote.config.VoteProperties;

/** Émission et vérification des jetons (HMAC-SHA256) pour administrateurs et électeurs. */
@Service
public class TokenService {

    public static final String ROLE_CLAIM = "role";
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_VOTER = "VOTER";

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final VoteProperties props;
    private final Clock clock;

    public TokenService(VoteProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
        String secret = props.security().jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "vote.security.jwt-secret (JWT_SECRET) doit contenir au moins 32 caractères");
        }
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder d = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(java.time.Duration.ofSeconds(30));
        timestamps.setClock(clock);
        d.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator("vote-alumni-leg")));
        this.decoder = d;
    }

    public String adminToken(String username) {
        return issue(username, ROLE_ADMIN, props.security().adminTokenTtl().toSeconds());
    }

    public String voterToken(Long voterId) {
        return issue(String.valueOf(voterId), ROLE_VOTER, props.security().voterTokenTtl().toSeconds());
    }

    private String issue(String subject, String role, long ttlSeconds) {
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("vote-alumni-leg")
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttlSeconds))
                .claim(ROLE_CLAIM, role)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public JwtDecoder decoder() {
        return decoder;
    }
}

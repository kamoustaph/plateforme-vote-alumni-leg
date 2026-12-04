package sn.alumnileg.vote.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class TestConfig {

    public static final Instant T0 = Instant.parse("2026-12-20T07:00:00Z");

    @Bean
    @Primary
    public MutableClock mutableClock() {
        return new MutableClock(T0);
    }

    @Bean
    public CapturingOtpSender capturingOtpSender() {
        return new CapturingOtpSender();
    }
}

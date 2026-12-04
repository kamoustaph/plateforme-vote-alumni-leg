package sn.alumnileg.vote.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import sn.alumnileg.vote.service.ApiException;

/** Limiteur de débit en mémoire (fenêtre glissante), suffisant pour une instance unique. */
@Component
public class RateLimiter {

    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    public void check(String key, int max, Duration window) {
        if (key == null) return;
        Instant now = Instant.now(clock);
        Deque<Instant> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(window))) q.pollFirst();
            if (q.size() >= max) {
                throw ApiException.tooMany("Trop de tentatives. Merci de patienter quelques minutes avant de réessayer.");
            }
            q.addLast(now);
        }
    }

    public void clear() {
        hits.clear();
    }
}

package sn.alumnileg.vote.support;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.service.otp.OtpSender;

/** Canal « test » : mémorise le dernier code envoyé à chaque électeur. */
public class CapturingOtpSender implements OtpSender {

    private final Map<Long, String> codes = new ConcurrentHashMap<>();

    @Override public String channel() { return "test"; }

    @Override public boolean supports(boolean byEmail) { return true; }

    @Override
    public void send(Voter voter, String code, Duration validity) {
        codes.put(voter.getId(), code);
    }

    public String lastCode(Long voterId) { return codes.get(voterId); }

    public void clear() { codes.clear(); }
}

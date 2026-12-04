package sn.alumnileg.vote.service.otp;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import sn.alumnileg.vote.domain.Voter;

/**
 * Canal « log » : le code est écrit dans les journaux du serveur.
 * À n'activer QUE pour le développement et le vote d'essai avec de faux électeurs.
 */
@Component
public class LogOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(LogOtpSender.class);

    @Override public String channel() { return "log"; }

    @Override public boolean supports(boolean byEmail) { return true; }

    @Override
    public void send(Voter voter, String code, Duration validity) {
        log.warn("[MODE ESSAI - canal log] Code de vote pour l'électeur n°{} : {}", voter.getId(), code);
    }
}

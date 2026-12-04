package sn.alumnileg.vote.service.otp;

import java.time.Duration;

import sn.alumnileg.vote.domain.Voter;

/** Canal d'envoi du code personnel à usage unique. */
public interface OtpSender {

    /** Nom du canal : email, whatsapp ou log. */
    String channel();

    /** @param byEmail vrai si l'électeur s'identifie par e-mail, faux s'il s'identifie par numéro WhatsApp */
    boolean supports(boolean byEmail);

    void send(Voter voter, String code, Duration validity);
}

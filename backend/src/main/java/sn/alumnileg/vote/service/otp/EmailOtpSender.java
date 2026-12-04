package sn.alumnileg.vote.service.otp;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import jakarta.mail.internet.MimeMessage;
import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.Voter;

@Component
public class EmailOtpSender implements OtpSender {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final VoteProperties props;

    public EmailOtpSender(ObjectProvider<JavaMailSender> mailSender, VoteProperties props) {
        this.mailSender = mailSender;
        this.props = props;
    }

    @Override public String channel() { return "email"; }

    @Override public boolean supports(boolean byEmail) { return byEmail; }

    @Override
    public void send(Voter voter, String code, Duration validity) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) throw new IllegalStateException("Serveur e-mail (SMTP) non configuré");
        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, false, StandardCharsets.UTF_8.name());
            h.setFrom(props.mail().from(), props.mail().fromName());
            h.setTo(voter.getEmail());
            if (!voter.isConfirmed()) {
                // Inscription en cours : le code confirme l'adresse e-mail
                h.setSubject("Confirmez votre inscription : " + code);
                h.setText("""
                        Bonjour %s,

                        Vous vous inscrivez pour l'élection des membres du Bureau central \
                        du Réseau des Alumni du LEG de Diourbel.
                        Votre code de confirmation d'inscription est :

                            %s

                        Saisissez-le sur la plateforme pour valider votre inscription.
                        Ce code est valable %d minutes et ne peut être utilisé qu'une seule fois.

                        Si vous n'êtes pas à l'origine de cette inscription, ignorez ce message.

                        Le Comité électoral
                        """.formatted(voter.getFirstName(), code, validity.toMinutes()));
                sender.send(msg);
                return;
            }
            h.setSubject("Votre code de vote : " + code);
            h.setText("""
                    Bonjour %s,

                    Votre code personnel pour voter à l'élection des membres du Bureau central \
                    du Réseau des Alumni du LEG est :

                        %s

                    Ce code est valable %d minutes et ne peut être utilisé qu'une seule fois.
                    Ne le communiquez à personne.

                    Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.

                    Le Comité électoral
                    """.formatted(voter.getFirstName(), code, validity.toMinutes()));
            sender.send(msg);
        } catch (Exception e) {
            throw new IllegalStateException("Échec d'envoi de l'e-mail", e);
        }
    }
}

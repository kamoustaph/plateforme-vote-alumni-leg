package sn.alumnileg.vote.service.otp;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.Voter;

/**
 * Envoi par l'API WhatsApp Cloud (Meta) avec un modèle de message de catégorie
 * « Authentification » (bouton « Copier le code »), validé au préalable dans le
 * WhatsApp Business Manager.
 */
@Component
public class WhatsAppOtpSender implements OtpSender {

    private final VoteProperties props;
    private final RestClient http;

    public WhatsAppOtpSender(VoteProperties props) {
        this.props = props;
        this.http = RestClient.create(props.whatsapp().apiBaseUrl());
    }

    @Override public String channel() { return "whatsapp"; }

    @Override public boolean supports(boolean byEmail) { return !byEmail; }

    @Override
    public void send(Voter voter, String code, Duration validity) {
        VoteProperties.WhatsApp w = props.whatsapp();
        if (w.phoneNumberId() == null || w.accessToken() == null || w.templateName() == null) {
            throw new IllegalStateException("WhatsApp Cloud API non configurée");
        }
        Map<String, Object> body = Map.of(
                "messaging_product", "whatsapp",
                "to", voter.getWhatsapp().replace("+", ""),
                "type", "template",
                "template", Map.of(
                        "name", w.templateName(),
                        "language", Map.of("code", w.templateLanguage()),
                        "components", List.of(
                                Map.of("type", "body",
                                        "parameters", List.of(Map.of("type", "text", "text", code))),
                                Map.of("type", "button", "sub_type", "url", "index", "0",
                                        "parameters", List.of(Map.of("type", "text", "text", code))))));
        http.post()
                .uri("/{version}/{phoneId}/messages", w.apiVersion(), w.phoneNumberId())
                .header("Authorization", "Bearer " + w.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}

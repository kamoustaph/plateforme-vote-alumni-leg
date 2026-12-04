package sn.alumnileg.vote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import sn.alumnileg.vote.support.IntegrationTestBase;

/** Accès électeur par code à usage unique (§4) et secret du vote (§1, §7). */
class VoterAccessAndSecrecyIntegrationTest extends IntegrationTestBase {

    ResultActions requestCode(String id) throws Exception {
        return mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + id + "\"}"));
    }

    ResultActions verify(String id, String code) throws Exception {
        return mvc.perform(post("/api/voter/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + id + "\",\"code\":\"" + code + "\"}"));
    }

    @Test
    @DisplayName("Page d'accueil publique : intitulé, dates, état ; aucune donnée personnelle")
    void publicInfo() throws Exception {
        mvc.perform(get("/api/public/election")).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Élection des membres du Bureau central"))
                .andExpect(jsonPath("$.status").value("PREPARATION"))
                .andExpect(jsonPath("$.timezone").value("Africa/Dakar"));
        mvc.perform(get("/api/public/voters")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Code à usage unique : inscription vérifiée, message générique, essais limités, expiration")
    void otpRules() throws Exception {
        String admin = adminToken();
        importVoters(admin, 2);
        scheduleAndOpen(admin);

        // Contact absent de la liste : même réponse, aucun envoi
        requestCode("inconnu@test.sn").andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(containsString("Si ce contact correspond à une inscription")));
        verify("inconnu@test.sn", "123456").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CODE"));
        requestCode("pas-un-email@").andExpect(status().isBadRequest());

        // Identification par numéro WhatsApp, quelle que soit l'écriture
        requestCode("77 000 00 01").andExpect(status().isOk());
        Long v1 = voterIdByEmail("electeur1@test.sn");
        String code = otpSender.lastCode(v1);
        assertThat(code).matches("\\d{6}");
        // Nouvelle demande immédiate refusée (délai d'une minute)
        requestCode("+221770000001").andExpect(status().isTooManyRequests());

        // Code faux : 5 essais maximum, puis le code est invalidé
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) verify("electeur1@test.sn", wrong).andExpect(status().isBadRequest());
        verify("electeur1@test.sn", code).andExpect(status().isBadRequest());

        // Nouveau code, utilisé une seule fois
        clock.advance(Duration.ofMinutes(2));
        requestCode("electeur1@test.sn").andExpect(status().isOk());
        String code2 = otpSender.lastCode(v1);
        verify("ELECTEUR1@test.sn", code2).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.firstName").value("Électeur 1"));
        verify("electeur1@test.sn", code2).andExpect(status().isBadRequest());

        // Expiration après 10 minutes
        clock.advance(Duration.ofMinutes(2));
        requestCode("electeur2@test.sn").andExpect(status().isOk());
        String code3 = otpSender.lastCode(voterIdByEmail("electeur2@test.sn"));
        clock.advance(Duration.ofMinutes(11));
        verify("electeur2@test.sn", code3).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("expiré")));

        // Les codes ne sont jamais stockés en clair
        List<String> hashes = jdbc.queryForList("SELECT code_hash FROM otp_challenge", String.class);
        assertThat(hashes).isNotEmpty().noneMatch(h -> h.equals(code) || h.equals(code2) || h.equals(code3));
    }

    @Test
    @DisplayName("Jeton électeur expiré après 30 minutes")
    void voterTokenExpiry() throws Exception {
        String admin = adminToken();
        importVoters(admin, 1);
        scheduleAndOpen(admin);
        String tok = voterToken("electeur1@test.sn");
        clock.advance(Duration.ofMinutes(31));
        adminGet(tok, "/api/voter/ballot").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Secret du vote : bulletins séparés de l'identité, sans horodatage ni référence à l'électeur")
    void ballotSecrecy() throws Exception {
        // Structure : la table des bulletins ne contient que l'identifiant aléatoire, le poste et le choix
        List<String> ballotColumns = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'ballot' ORDER BY column_name", String.class);
        assertThat(ballotColumns).containsExactly("answer", "candidate_id", "contest_id", "id");
        // La table des électeurs ne contient ni choix ni heure de vote (seulement les dates
        // d'inscription et de confirmation, fixées avant le vote et jamais modifiées par lui)
        List<String> voterColumns = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'voter' ORDER BY column_name", String.class);
        assertThat(voterColumns).containsExactly("confirmed_at", "email", "first_name", "has_voted", "id", "last_name",
                "registered_at", "whatsapp");
        // Aucune clé étrangère de ballot vers voter
        Long fk = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.table_constraints tc
                JOIN information_schema.constraint_column_usage ccu ON tc.constraint_name = ccu.constraint_name
                WHERE tc.table_name = 'ballot' AND tc.constraint_type = 'FOREIGN KEY' AND ccu.table_name = 'voter'""", Long.class);
        assertThat(fk).isZero();

        String admin = adminToken();
        importVoters(admin, 3);
        scheduleAndOpen(admin);
        for (int i = 1; i <= 3; i++) vote(voterToken("electeur" + i + "@test.sn"), defaultChoices()).andExpect(status().isOk());
        // Les codes de l'électeur sont supprimés après le vote (pas de trace horodatée résiduelle)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM otp_challenge", Long.class)).isZero();
        // Les identifiants de bulletins sont des UUID aléatoires (version 4)
        List<String> ids = jdbc.queryForList("SELECT id::text FROM ballot", String.class);
        assertThat(ids).hasSize(39).allMatch(id -> id.charAt(14) == '4');
        // Les administrateurs n'ont aucun accès aux bulletins pendant le scrutin
        adminGet(admin, "/api/admin/results").andExpect(status().isForbidden());
        // Les journaux d'audit ne contiennent rien sur les votes
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action ILIKE '%VOTE%' AND action <> 'VOTE'", Long.class)).isZero();

        // À la clôture, l'urne est scellée : les bulletins sont réécrits et toutes les lignes
        // électeurs partagent la même transaction (aucun rapprochement technique possible)
        adminSend(admin, "POST", "/api/admin/election/close", null).andExpect(status().isOk());
        Long distinctVoterXmin = jdbc.queryForObject("SELECT count(DISTINCT xmin::text) FROM voter", Long.class);
        Long distinctBallotXmin = jdbc.queryForObject("SELECT count(DISTINCT xmin::text) FROM ballot", Long.class);
        assertThat(distinctVoterXmin).isEqualTo(1);
        assertThat(distinctBallotXmin).isEqualTo(1);
        // Ordre physique = ordre des identifiants aléatoires
        List<String> physical = jdbc.queryForList("SELECT id::text FROM ballot", String.class);
        assertThat(physical).isSorted();
    }

    @Test
    @DisplayName("Bulletin : photo, prénom, nom et poste de chaque candidat(e)")
    void ballotContent() throws Exception {
        String admin = adminToken();
        importVoters(admin, 1);
        scheduleAndOpen(admin);
        String tok = voterToken("electeur1@test.sn");
        adminGet(tok, "/api/voter/ballot").andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(13)))
                .andExpect(jsonPath("$[0].title").value("Président(e)"))
                .andExpect(jsonPath("$[0].type").value("SINGLE_CANDIDATE"))
                .andExpect(jsonPath("$[0].candidates[0].firstName").value("Mamadou"))
                .andExpect(jsonPath("$[0].candidates[0].lastName").value("DIOUF"))
                .andExpect(jsonPath("$[0].candidates[0]", hasKey("photoUrl")))
                .andExpect(jsonPath("$[4].title").value("Vice-président(e) – UN-CHK"))
                .andExpect(jsonPath("$[4].candidates[0].firstName").value("Fallou Mbaye"))
                .andExpect(jsonPath("$[11].type").value("MULTI_CANDIDATE"))
                .andExpect(jsonPath("$[11].candidates[*].lastName", contains("DIOUCK", "GNANG", "FALL")));
        // Après le vote, le bulletin n'est plus accessible
        vote(tok, defaultChoices()).andExpect(status().isOk());
        adminGet(tok, "/api/voter/ballot").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_VOTED"));
    }
}

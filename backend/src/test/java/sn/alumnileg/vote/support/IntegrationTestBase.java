package sn.alumnileg.vote.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import sn.alumnileg.vote.security.RateLimiter;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
public abstract class IntegrationTestBase {

    public static final String ADMIN = "admin";
    public static final String ADMIN_PASSWORD = "MotDePasse2026";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MutableClock clock;
    @Autowired protected CapturingOtpSender otpSender;
    @Autowired protected RateLimiter rateLimiter;

    /** Remet la base dans l'état initial (13 postes de l'annexe, aucun électeur ni bulletin). */
    @BeforeEach
    void cleanState() {
        clock.set(TestConfig.T0);
        jdbc.execute("DELETE FROM ballot");
        jdbc.execute("DELETE FROM otp_challenge");
        jdbc.execute("DELETE FROM voter");
        jdbc.execute("DELETE FROM audit_log");
        jdbc.execute("DELETE FROM admin_user WHERE username <> 'admin'");
        jdbc.execute("UPDATE admin_user SET failed_attempts = 0, locked_until = NULL, active = TRUE");
        jdbc.execute("UPDATE election_settings SET opening_at = NULL, closing_at = NULL, closed_manually_at = NULL, "
                + "closed_by = NULL, sealed_at = NULL, opening_logged_at = NULL, title = 'Élection des membres du Bureau central'");
        jdbc.execute("UPDATE candidate SET photo = NULL, photo_content_type = NULL, photo_version = 0");
        rateLimiter.clear();
        otpSender.clear();
    }

    // ------------------------------------------------------------------ helpers HTTP

    protected static String json(MvcResult r) {
        return new String(r.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    protected static <T> T read(MvcResult r, String path) {
        return JsonPath.read(json(r), path);
    }

    protected String adminToken() throws Exception {
        return login(ADMIN, ADMIN_PASSWORD);
    }

    protected String login(String user, String pwd) throws Exception {
        MvcResult r = mvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + pwd + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return read(r, "$.token");
    }

    protected ResultActions adminGet(String token, String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    protected ResultActions adminSend(String token, String method, String url, String body) throws Exception {
        var b = request(org.springframework.http.HttpMethod.valueOf(method), url)
                .header("Authorization", "Bearer " + token);
        if (body != null) b = b.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(b);
    }

    /** Importe {@code n} électeurs fictifs : electeur1@test.sn ... (numéros 77 000 00 01 ...). */
    protected void importVoters(String token, int n) throws Exception {
        StringBuilder csv = new StringBuilder("Prénom(s);Nom;Numéro WhatsApp;Adresse e-mail\n");
        for (int i = 1; i <= n; i++) {
            csv.append("Électeur ").append(i).append(";TEST;77 000 00 ").append(String.format("%02d", i))
                    .append(";electeur").append(i).append("@test.sn\n");
        }
        MockMultipartFile f = new MockMultipartFile("file", "liste.csv", "text/csv", csv.toString().getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/voters/import").file(f).param("mode", "REMPLACER")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    protected void scheduleAndOpen(String token) throws Exception {
        Instant open = clock.instant().plus(Duration.ofHours(1));
        Instant close = open.plus(Duration.ofHours(10));
        adminSend(token, "PUT", "/api/admin/election/schedule",
                "{\"openingAt\":\"" + open + "\",\"closingAt\":\"" + close + "\"}").andExpect(status().isOk());
        clock.set(open.plusSeconds(60));
    }

    protected Long voterIdByEmail(String email) {
        return jdbc.queryForObject("SELECT id FROM voter WHERE email = ?", Long.class, email);
    }

    /** Parcours électeur : demande de code puis vérification. Retourne le jeton électeur. */
    protected String voterToken(String email) throws Exception {
        mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + email + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCode(voterIdByEmail(email));
        MvcResult r = mvc.perform(post("/api/voter/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return read(r, "$.token");
    }

    /** Postes : id -> liste des id candidat(e)s (ordre d'affichage). */
    protected LinkedHashMap<Long, List<Long>> contestsWithCandidates() {
        LinkedHashMap<Long, List<Long>> m = new LinkedHashMap<>();
        jdbc.query("SELECT c.id, k.id FROM contest c JOIN candidate k ON k.contest_id = c.id ORDER BY c.display_order, k.id",
                rs -> { m.computeIfAbsent(rs.getLong(1), x -> new ArrayList<>()).add(rs.getLong(2)); });
        return m;
    }

    protected Long contestId(String title) {
        return jdbc.queryForObject("SELECT id FROM contest WHERE title = ?", Long.class, title);
    }

    protected static String choicesJson(Map<Long, Object> choices) {
        StringJoiner j = new StringJoiner(",", "{\"choices\":[", "]}");
        choices.forEach((contest, choice) -> {
            if (choice instanceof String answer) {
                j.add("{\"contestId\":" + contest + ",\"answer\":\"" + answer + "\"}");
            } else {
                j.add("{\"contestId\":" + contest + ",\"candidateId\":" + choice + "}");
            }
        });
        return j.toString();
    }

    protected ResultActions vote(String voterToken, Map<Long, Object> choices) throws Exception {
        return mvc.perform(post("/api/voter/vote").header("Authorization", "Bearer " + voterToken)
                .contentType(MediaType.APPLICATION_JSON).content(choicesJson(choices)));
    }

    /** Un bulletin complet « par défaut » : Pour partout, premier(ère) candidat(e) sinon. */
    protected Map<Long, Object> defaultChoices() {
        Map<Long, Object> m = new LinkedHashMap<>();
        contestsWithCandidates().forEach((c, ks) -> m.put(c, ks.size() == 1 ? "POUR" : ks.getFirst()));
        return m;
    }
}

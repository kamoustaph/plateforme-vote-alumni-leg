package sn.alumnileg.vote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import sn.alumnileg.vote.support.IntegrationTestBase;

/**
 * Inscription en ligne obligatoire avant de voter (demande du Pôle candidatures) :
 * plus d'import de liste ; chaque membre s'inscrit et confirme son adresse e-mail par code ;
 * les inscrits forment la base de référence visible des administrateurs.
 */
class RegistrationIntegrationTest extends IntegrationTestBase {

    @Test
    @DisplayName("Inscription avant l'ouverture : code de confirmation, inscription valable, pas encore d'accès au vote")
    void registerBeforeOpening() throws Exception {
        mvc.perform(get("/api/public/election")).andExpect(jsonPath("$.registrationOpen").value(true));

        register("Awa", "NDIAYE", "77 123 45 67", "Awa.Ndiaye@Exemple.SN").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("awa.ndiaye@exemple.sn"))
                .andExpect(jsonPath("$.message").value(containsString("a•••e@exemple.sn")));
        Long id = voterIdByEmail("awa.ndiaye@exemple.sn");
        assertThat(jdbc.queryForObject("SELECT whatsapp FROM voter WHERE id = ?", String.class, id)).isEqualTo("+221771234567");
        assertThat(jdbc.queryForObject("SELECT confirmed_at IS NULL FROM voter WHERE id = ?", Boolean.class, id)).isTrue();

        // Non confirmée : pas comptée parmi les inscrits
        String admin = adminToken();
        adminGet(admin, "/api/admin/election/participation")
                .andExpect(jsonPath("$.registered").value(0)).andExpect(jsonPath("$.pending").value(1));

        // Code faux puis bon code
        String code = otpSender.lastCode(id);
        confirm("awa.ndiaye@exemple.sn", code.equals("000000") ? "111111" : "000000").andExpect(status().isBadRequest());
        confirm("awa.ndiaye@exemple.sn", code).andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationConfirmed").value(true))
                .andExpect(jsonPath("$.electionOpen").value(false))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.firstName").value("Awa"));
        adminGet(admin, "/api/admin/election/participation")
                .andExpect(jsonPath("$.registered").value(1)).andExpect(jsonPath("$.pending").value(0));

        // Journalisé
        assertThat(jdbc.queryForList("SELECT action FROM audit_log WHERE actor = 'inscription en ligne'", String.class))
                .containsExactly("INSCRIPTION_CONFIRMEE");

        // Avant l'ouverture : on ne peut pas encore se connecter pour voter
        mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"awa.ndiaye@exemple.sn\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_OPEN"));

        // À l'ouverture : l'inscrite vote normalement (même juste après sa confirmation :
        // le délai d'une minute ne s'applique pas après un code utilisé)
        jdbc.update("UPDATE otp_challenge SET created_at = ?", java.sql.Timestamp.from(clock.instant().plus(Duration.ofHours(1))));
        scheduleAndOpen(admin);
        String tok = voterToken("awa.ndiaye@exemple.sn");
        vote(tok, defaultChoices()).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un membre, une inscription : e-mail ou numéro déjà confirmés refusés, inscription non confirmée reprise")
    void duplicates() throws Exception {
        registerAndConfirm("Awa", "NDIAYE", "77 123 45 67", "awa@exemple.sn");

        register("Awa", "NDIAYE", "77 999 99 99", "AWA@exemple.sn").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REGISTERED"))
                .andExpect(jsonPath("$.message").value(containsString("déjà inscrit(e)")));
        register("Moussa", "FALL", "+221 77 123 45 67", "moussa@exemple.sn").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_TAKEN"));

        // Inscription commencée mais non confirmée : reprise avec les nouvelles informations
        register("Ibou", "DIOP", "76 111 11 11", "ibou@exemple.sn").andExpect(status().isOk());
        Long ibou = voterIdByEmail("ibou@exemple.sn");
        register("Ibrahima", "DIOP", "76 111 11 12", "ibou@exemple.sn").andExpect(status().isTooManyRequests());
        clock.advance(Duration.ofMinutes(2));
        register("Ibrahima", "DIOP", "76 111 11 12", "ibou@exemple.sn").andExpect(status().isOk());
        assertThat(voterIdByEmail("ibou@exemple.sn")).isEqualTo(ibou);
        assertThat(jdbc.queryForObject("SELECT first_name FROM voter WHERE id = ?", String.class, ibou)).isEqualTo("Ibrahima");

        // Un numéro pris par une inscription NON confirmée est libéré au profit de la nouvelle demande
        register("Khady", "BA", "76 111 11 12", "khady@exemple.sn").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM voter WHERE email = 'ibou@exemple.sn'", Long.class)).isZero();

        // Champs obligatoires
        register("X", "Y", null, "x@exemple.sn").andExpect(status().isBadRequest());
        register("X", "Y", "77 555 55 55", null).andExpect(status().isBadRequest());
        register("", "Y", "77 555 55 55", "x@exemple.sn").andExpect(status().isBadRequest());
        register("X", "Y", "77 555 55 55", "pas-un-email").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EMAIL"));
    }

    @Test
    @DisplayName("Inscription pendant le vote : après confirmation, accès direct aux bulletins")
    void registerWhileOpen() throws Exception {
        String admin = adminToken();
        scheduleAndOpen(admin);
        register("Moussa", "FALL", "+33 6 12 34 56 78", "moussa@exemple.fr").andExpect(status().isOk());
        MvcResult r = confirm("moussa@exemple.fr", otpSender.lastCode(voterIdByEmail("moussa@exemple.fr")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.electionOpen").value(true))
                .andExpect(jsonPath("$.token").isNotEmpty()).andReturn();
        String tok = read(r, "$.token");
        adminGet(tok, "/api/voter/ballot").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(13)));
        vote(tok, defaultChoices()).andExpect(status().isOk());

        // Un inscrit qui a voté ne peut pas être supprimé
        adminSend(admin, "DELETE", "/api/admin/voters/" + voterIdByEmail("moussa@exemple.fr"), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HAS_VOTED"));
    }

    @Test
    @DisplayName("Fermeture des inscriptions par les administrateurs, et fin des inscriptions à la clôture")
    void registrationToggle() throws Exception {
        String admin = adminToken();
        register("Ibou", "DIOP", "76 111 11 11", "ibou@exemple.sn").andExpect(status().isOk());
        String pendingCode = otpSender.lastCode(voterIdByEmail("ibou@exemple.sn"));

        adminSend(admin, "PUT", "/api/admin/election/registration", "{\"open\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationOpen").value(false))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("inscriptions sont fermées"))));
        mvc.perform(get("/api/public/election")).andExpect(jsonPath("$.registrationOpen").value(false));
        register("Awa", "NDIAYE", "77 123 45 67", "awa@exemple.sn").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CLOSED"));
        // Une inscription non confirmée ne peut plus être confirmée
        confirm("ibou@exemple.sn", pendingCode).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CLOSED"));

        adminSend(admin, "PUT", "/api/admin/election/registration", "{\"open\":true}").andExpect(status().isOk());
        register("Awa", "NDIAYE", "77 123 45 67", "awa@exemple.sn").andExpect(status().isOk());
        assertThat(jdbc.queryForList("SELECT action FROM audit_log ORDER BY id", String.class))
                .contains("INSCRIPTIONS_FERMEES", "INSCRIPTIONS_OUVERTES");

        // Clôture : inscriptions terminées
        scheduleAndOpen(admin);
        adminSend(admin, "POST", "/api/admin/election/close", null).andExpect(status().isOk());
        mvc.perform(get("/api/public/election")).andExpect(jsonPath("$.registrationOpen").value(false));
        register("Khady", "BA", "76 222 22 22", "khady@exemple.sn").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("clos")));
        adminSend(admin, "PUT", "/api/admin/election/registration", "{\"open\":true}").andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Base des inscrits côté administrateurs : filtres, tri, correction, suppression, export tableur")
    void adminRegistrants() throws Exception {
        String admin = adminToken();
        registerAndConfirm("Awa", "NDIAYE", "77 123 45 67", "awa@exemple.sn");
        clock.advance(Duration.ofMinutes(5));
        registerAndConfirm("Moussa", "FALL", "+33 6 12 34 56 78", "moussa@exemple.fr");
        clock.advance(Duration.ofMinutes(5));
        register("Ibou", "DIOP", "76 111 11 11", "ibou@exemple.sn").andExpect(status().isOk());

        adminGet(admin, "/api/admin/voters").andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].lastName").value("DIOP")) // plus récents d'abord
                .andExpect(jsonPath("$.items[0].confirmed").value(false))
                .andExpect(jsonPath("$.items[0].registeredAt").isNotEmpty());
        adminGet(admin, "/api/admin/voters?sort=NOM").andExpect(jsonPath("$.items[0].lastName").value("DIOP"))
                .andExpect(jsonPath("$.items[1].lastName").value("FALL"));
        adminGet(admin, "/api/admin/voters?status=CONFIRMES").andExpect(jsonPath("$.total").value(2));
        adminGet(admin, "/api/admin/voters?status=EN_ATTENTE").andExpect(jsonPath("$.total").value(1));
        adminGet(admin, "/api/admin/voters?q=ndiaye").andExpect(jsonPath("$.total").value(1));
        adminGet(admin, "/api/admin/voters?size=2&page=1").andExpect(jsonPath("$.items", hasSize(1)));

        // Correction d'une faute : changer l'adresse impose une nouvelle confirmation
        Long awa = voterIdByEmail("awa@exemple.sn");
        adminSend(admin, "PUT", "/api/admin/voters/" + awa,
                "{\"firstName\":\"Awa\",\"lastName\":\"NDIAYE\",\"whatsapp\":\"77 123 45 67\",\"email\":\"moussa@exemple.fr\"}")
                .andExpect(status().isConflict());
        adminSend(admin, "PUT", "/api/admin/voters/" + awa,
                "{\"firstName\":\"Awa\",\"lastName\":\"NDIAYE\",\"whatsapp\":\"77 123 45 67\",\"email\":\"awa.ndiaye@exemple.sn\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.confirmed").value(false));

        // Plus d'import ni d'ajout direct par les administrateurs
        adminSend(admin, "POST", "/api/admin/voters", "{\"firstName\":\"X\",\"lastName\":\"Y\"}")
                .andExpect(status().is4xxClientError());
        adminGet(admin, "/api/admin/voters/template.csv").andExpect(status().is4xxClientError());

        // Export : base de référence complète
        MvcResult x = adminGet(admin, "/api/admin/voters/export.xlsx").andExpect(status().isOk()).andReturn();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(x.getResponse().getContentAsByteArray()))) {
            Sheet s = wb.getSheet("Inscrits");
            assertThat(s.getRow(3).getCell(1).getStringCellValue()).isEqualTo("Prénom(s)");
            assertThat(s.getLastRowNum()).isEqualTo(6);
            assertThat(s.getRow(4).getCell(2).getStringCellValue()).isEqualTo("DIOP");
            assertThat(s.getRow(4).getCell(6).getStringCellValue()).isEqualTo("En attente de confirmation");
        }

        // Suppression d'un doublon
        adminSend(admin, "DELETE", "/api/admin/voters/" + voterIdByEmail("ibou@exemple.sn"), null).andExpect(status().isOk());
        adminGet(admin, "/api/admin/voters").andExpect(jsonPath("$.total").value(2));
    }

    @Test
    @DisplayName("Journal paginé et filtrable (type d'action, texte)")
    void auditPagination() throws Exception {
        String admin = adminToken();
        for (int i = 0; i < 30; i++) {
            adminSend(admin, "PUT", "/api/admin/election/title", "{\"title\":\"Titre " + i + "\"}").andExpect(status().isOk());
        }
        MvcResult p0 = adminGet(admin, "/api/admin/audit?size=10").andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(31)) // 30 modifications + 1 connexion
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.items[0].details").value("Titre 29")).andReturn();
        adminGet(admin, "/api/admin/audit?size=10&page=3").andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].action").value("CONNEXION"));
        adminGet(admin, "/api/admin/audit?action=CONNEXION").andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/admin/audit").param("q", "titre 1").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.total").value(11)); // 1, 10..19
        MvcResult actions = adminGet(admin, "/api/admin/audit/actions").andExpect(status().isOk()).andReturn();
        List<String> list = read(actions, "$");
        assertThat(list).containsExactly("CONNEXION", "INTITULE_MODIFIE");
        assertThat((Integer) read(p0, "$.size")).isEqualTo(10);
    }
}

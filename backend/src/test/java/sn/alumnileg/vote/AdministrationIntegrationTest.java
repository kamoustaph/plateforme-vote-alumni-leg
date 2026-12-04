package sn.alumnileg.vote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import sn.alumnileg.vote.service.PhotoProcessorTest;
import sn.alumnileg.vote.support.IntegrationTestBase;

/** Fonctionnalités côté administrateurs (§5) et sécurité des accès (§7). */
class AdministrationIntegrationTest extends IntegrationTestBase {

    @Test
    @DisplayName("Accès administrateur protégé : sans jeton 401, jeton électeur 403")
    void adminEndpointsProtected() throws Exception {
        mvc.perform(get("/api/admin/election")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/voters").header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized());
        String admin = adminToken();
        importVoters(admin, 1);
        scheduleAndOpen(admin);
        String voter = voterToken("electeur1@test.sn");
        adminGet(voter, "/api/admin/voters").andExpect(status().isForbidden());
        adminGet(voter, "/api/admin/results").andExpect(status().isForbidden());
        adminGet(admin, "/api/voter/ballot").andExpect(status().isForbidden());
        mvc.perform(get("/api/voter/ballot")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Mot de passe propre à chaque membre, verrouillage après 5 échecs, connexions journalisées")
    void accountsAndLogin() throws Exception {
        String admin = adminToken();
        adminSend(admin, "POST", "/api/admin/accounts", "{\"username\":\"fatou\",\"fullName\":\"Fatou Sarr\",\"password\":\"court\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        MvcResult created = adminSend(admin, "POST", "/api/admin/accounts",
                "{\"username\":\"Fatou\",\"fullName\":\"Fatou Sarr\",\"password\":\"Diourbel2026!\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("fatou")).andReturn();
        Integer id = read(created, "$.id");
        adminSend(admin, "POST", "/api/admin/accounts", "{\"username\":\"fatou\",\"fullName\":\"X\",\"password\":\"Diourbel2026!\"}")
                .andExpect(status().isConflict());
        String fatou = login("fatou", "Diourbel2026!");
        adminGet(fatou, "/api/admin/me").andExpect(jsonPath("$.fullName").value("Fatou Sarr"));

        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"fatou\",\"password\":\"mauvais\"}")).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"fatou\",\"password\":\"Diourbel2026!\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("LOCKED"));

        // Désactivation : le jeton existant est immédiatement refusé
        adminSend(admin, "PUT", "/api/admin/accounts/" + id + "/active", "{\"active\":false}").andExpect(status().isOk());
        adminGet(fatou, "/api/admin/me").andExpect(status().isUnauthorized());
        adminSend(admin, "PUT", "/api/admin/accounts/" + id + "/active", "{\"active\":true}").andExpect(status().isOk());
        adminSend(admin, "PUT", "/api/admin/accounts/" + id + "/password", "{\"newPassword\":\"NouveauPass2026\"}").andExpect(status().isOk());
        String fatou2 = login("fatou", "NouveauPass2026");
        adminSend(fatou2, "POST", "/api/admin/me/password", "{\"currentPassword\":\"faux\",\"newPassword\":\"Encore2026abc\"}")
                .andExpect(status().isBadRequest());
        adminSend(fatou2, "POST", "/api/admin/me/password", "{\"currentPassword\":\"NouveauPass2026\",\"newPassword\":\"Encore2026abc\"}")
                .andExpect(status().isOk());
        // On ne peut pas désactiver son propre compte
        Integer adminId = jdbc.queryForObject("SELECT id FROM admin_user WHERE username='admin'", Integer.class);
        adminSend(admin, "PUT", "/api/admin/accounts/" + adminId + "/active", "{\"active\":false}").andExpect(status().isBadRequest());

        List<String> actions = jdbc.queryForList("SELECT action FROM audit_log", String.class);
        assertThat(actions).contains("CONNEXION", "CONNEXION_ECHEC", "COMPTE_VERROUILLE", "ADMIN_CREE",
                "ADMIN_DESACTIVE", "ADMIN_ACTIVE", "MOT_DE_PASSE_REINITIALISE", "MOT_DE_PASSE_MODIFIE");
        // Le mot de passe n'est jamais stocké en clair
        assertThat(jdbc.queryForObject("SELECT password_hash FROM admin_user WHERE username='fatou'", String.class))
                .startsWith("$2").doesNotContain("Encore2026abc");
    }

    @Test
    @DisplayName("Candidat(e)s : ajout, modification, retrait, photo carrée et légère")
    void candidates() throws Exception {
        String admin = adminToken();
        Long sg = jdbc.queryForObject("SELECT id FROM contest WHERE display_order = 7", Long.class);
        MvcResult c = adminSend(admin, "POST", "/api/admin/contests/" + sg + "/candidates",
                "{\"firstName\":\"  Test   Candidat \",\"lastName\":\"ESSAI\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Test Candidat")).andReturn();
        Integer id = read(c, "$.id");
        adminSend(admin, "PUT", "/api/admin/candidates/" + id, "{\"firstName\":\"Test\",\"lastName\":\"MODIFIE\"}")
                .andExpect(jsonPath("$.lastName").value("MODIFIE"));

        byte[] png = PhotoProcessorTest.noisyPng(900, 1200);
        MvcResult up = mvc.perform(multipart("/api/admin/candidates/" + id + "/photo")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", png))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photoUrl").value(containsString("/photo?v=1"))).andReturn();
        String url = read(up, "$.photoUrl");
        MvcResult photo = mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", containsString("max-age"))).andReturn();
        assertThat(photo.getResponse().getContentType()).isEqualTo("image/jpeg");
        assertThat(photo.getResponse().getContentAsByteArray().length).isLessThan(300 * 1024);
        mvc.perform(multipart("/api/admin/candidates/" + id + "/photo")
                        .file(new MockMultipartFile("file", "x.txt", "text/plain", "texte".getBytes()))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());

        // Avertissement de paramétrage pour les photos manquantes
        adminGet(admin, "/api/admin/election").andExpect(jsonPath("$.warnings", hasItem(containsString("Photo manquante"))));

        adminSend(admin, "DELETE", "/api/admin/candidates/" + id + "/photo", null).andExpect(jsonPath("$.photoUrl").value(nullValue()));
        mvc.perform(get(url)).andExpect(status().isNotFound());
        adminSend(admin, "DELETE", "/api/admin/candidates/" + id, null).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM candidate", Long.class)).isEqualTo(21);

        List<String> actions = jdbc.queryForList("SELECT action FROM audit_log", String.class);
        assertThat(actions).contains("CANDIDAT_AJOUTE", "CANDIDAT_MODIFIE", "PHOTO_MODIFIEE", "PHOTO_SUPPRIMEE", "CANDIDAT_SUPPRIME");

        // Une fois l'ouverture programmée, la composition des bulletins est figée
        importVoters(admin, 1);
        adminSend(admin, "PUT", "/api/admin/election/schedule", "{\"openingAt\":\"" + clock.instant().plusSeconds(3600)
                + "\",\"closingAt\":\"" + clock.instant().plusSeconds(7200) + "\"}").andExpect(status().isOk());
        adminSend(admin, "POST", "/api/admin/contests/" + sg + "/candidates", "{\"firstName\":\"A\",\"lastName\":\"B\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SCHEDULED"));
        adminSend(admin, "DELETE", "/api/admin/election/schedule", null).andExpect(jsonPath("$.status").value("PREPARATION"));
    }
}

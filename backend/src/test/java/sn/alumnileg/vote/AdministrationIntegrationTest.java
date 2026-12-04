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
    @DisplayName("Import de la liste électorale : tout ou rien, rapport d'erreurs, CSV et XLSX")
    void voterImport() throws Exception {
        String admin = adminToken();
        String bad = "Prénom(s);Nom;Numéro WhatsApp;Adresse e-mail\n"
                + "Awa;NDIAYE;77 123 45 67;awa@exemple.sn\n"
                + ";FALL;77 222 22 22;fall@exemple.sn\n"
                + "Moussa;SECK;123;moussa@exemple.sn\n"
                + "Ibou;DIOP;77 123 45 67;ibou@exemple.sn\n";
        MvcResult r = mvc.perform(multipart("/api/admin/voters/import")
                        .file(new MockMultipartFile("file", "liste.csv", "text/csv", bad.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.imported").value(0))
                .andExpect(jsonPath("$.errors", hasSize(3)))
                .andExpect(jsonPath("$.errors[0].line").value(3))
                .andExpect(jsonPath("$.errors[2].message").value(containsString("double")))
                .andReturn();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM voter", Long.class)).isZero();

        // XLSX avec numéros saisis comme nombres
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet s = wb.createSheet("Liste");
            Row h = s.createRow(0);
            String[] hs = {"Prénom(s)", "Nom", "Numéro WhatsApp", "Adresse e-mail"};
            for (int i = 0; i < 4; i++) h.createCell(i).setCellValue(hs[i]);
            Row a = s.createRow(1);
            a.createCell(0).setCellValue("Awa");
            a.createCell(1).setCellValue("NDIAYE");
            a.createCell(2).setCellValue(771234567d);
            a.createCell(3).setCellValue("Awa@Exemple.SN");
            Row b = s.createRow(2);
            b.createCell(0).setCellValue("Moussa");
            b.createCell(1).setCellValue("FALL");
            b.createCell(2).setCellValue("+33 6 12 34 56 78");
            wb.write(out);
        }
        mvc.perform(multipart("/api/admin/voters/import")
                        .file(new MockMultipartFile("file", "liste.xlsx", "application/octet-stream", out.toByteArray()))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.imported").value(2));
        assertThat(jdbc.queryForObject("SELECT whatsapp FROM voter WHERE last_name='NDIAYE'", String.class)).isEqualTo("+221771234567");
        assertThat(jdbc.queryForObject("SELECT email FROM voter WHERE last_name='NDIAYE'", String.class)).isEqualTo("awa@exemple.sn");

        // Ajout : doublon avec la liste existante refusé
        String add = "Prénom;Nom;WhatsApp;E-mail\nIbou;DIOP;;awa@exemple.sn\nKhady;BA;76 111 11 11;\n";
        mvc.perform(multipart("/api/admin/voters/import").param("mode", "AJOUTER")
                        .file(new MockMultipartFile("file", "ajout.csv", "text/csv", add.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("déjà dans la liste")));
        String add2 = "Prénom;Nom;WhatsApp;E-mail\nKhady;BA;76 111 11 11;\n";
        mvc.perform(multipart("/api/admin/voters/import").param("mode", "AJOUTER")
                        .file(new MockMultipartFile("file", "ajout.csv", "text/csv", add2.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.totalAfter").value(3));

        // Mauvais en-têtes
        mvc.perform(multipart("/api/admin/voters/import")
                        .file(new MockMultipartFile("file", "x.csv", "text/csv", "a;b\n1;2".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("En-têtes attendus")));
        // Format non pris en charge
        mvc.perform(multipart("/api/admin/voters/import")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", new byte[] {1, 2}))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());

        // Recherche, modification, suppression unitaires
        adminGet(admin, "/api/admin/voters?q=ndiaye").andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].whatsapp").value("+221771234567"));
        Long id = jdbc.queryForObject("SELECT id FROM voter WHERE last_name='BA'", Long.class);
        adminSend(admin, "PUT", "/api/admin/voters/" + id,
                "{\"firstName\":\"Khady\",\"lastName\":\"BA\",\"whatsapp\":\"76 111 11 11\",\"email\":\"khady@exemple.sn\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("khady@exemple.sn"));
        adminSend(admin, "POST", "/api/admin/voters", "{\"firstName\":\"X\",\"lastName\":\"Y\",\"email\":\"khady@exemple.sn\"}")
                .andExpect(status().isConflict());
        adminSend(admin, "POST", "/api/admin/voters", "{\"firstName\":\"X\",\"lastName\":\"Y\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CONTACT_REQUIRED"));
        adminSend(admin, "DELETE", "/api/admin/voters/" + id, null).andExpect(status().isOk());
        adminGet(admin, "/api/admin/voters").andExpect(jsonPath("$.total").value(2));
        adminGet(admin, "/api/admin/voters/template.csv").andExpect(status().isOk());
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

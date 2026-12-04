package sn.alumnileg.vote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import sn.alumnileg.vote.service.ElectionService;
import sn.alumnileg.vote.support.IntegrationTestBase;

/**
 * Vote d'essai complet avec de faux électeurs (cahier des charges §8) : chaque scrutin,
 * les règles de décompte et les exports sont vérifiés.
 */
class ElectionFlowIntegrationTest extends IntegrationTestBase {

    @Autowired ElectionService electionService;

    static final String PRESIDENT = "Président(e)";
    static final String VP_DIASPORA = "Vice-président(e) – Diaspora";
    static final String SG = "Secrétaire général(e)";
    static final String SGA = "Secrétaire général(e) adjoint(e)";

    /**
     * Bulletin de l'électeur i (0 à 9) :
     *  - Président(e)  : 6 Pour, 3 Contre, 1 Neutre        -> élu
     *  - VP Diaspora   : 4 Pour, 4 Contre, 2 Neutre        -> non élu (égalité Pour/Contre)
     *  - SG            : 5 / 3 / 2                          -> 1er candidat élu
     *  - SGA           : 4 / 4 / 2                          -> égalité signalée
     *  - autres postes : Pour, ou 1er(ère) candidat(e)
     */
    Map<Long, Object> ballotOf(int i) {
        Map<Long, Object> m = defaultChoices();
        var cs = contestsWithCandidates();
        m.put(contestId(PRESIDENT), i < 6 ? "POUR" : i < 9 ? "CONTRE" : "NEUTRE");
        m.put(contestId(VP_DIASPORA), i < 4 ? "POUR" : i < 8 ? "CONTRE" : "NEUTRE");
        List<Long> sg = cs.get(contestId(SG));
        m.put(contestId(SG), i < 5 ? sg.get(0) : i < 8 ? sg.get(1) : sg.get(2));
        List<Long> sga = cs.get(contestId(SGA));
        m.put(contestId(SGA), i < 4 ? sga.get(0) : i < 8 ? sga.get(1) : sga.get(2));
        return m;
    }

    @Test
    @DisplayName("Les 13 scrutins de l'annexe sont paramétrés avec le bon type de bulletin")
    void annexContests() throws Exception {
        String t = adminToken();
        MvcResult r = adminGet(t, "/api/admin/contests").andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(13)))
                .andExpect(jsonPath("$[0].title").value(PRESIDENT))
                .andExpect(jsonPath("$[0].type").value("SINGLE_CANDIDATE"))
                .andExpect(jsonPath("$[0].candidates[0].lastName").value("DIOUF"))
                .andExpect(jsonPath("$[1].sector").value("Diaspora"))
                .andExpect(jsonPath("$[6].title").value(SG))
                .andExpect(jsonPath("$[6].type").value("MULTI_CANDIDATE"))
                .andExpect(jsonPath("$[6].candidates", hasSize(3)))
                .andExpect(jsonPath("$[12].title").value("Président(e) de la Commission des organisations"))
                .andReturn();
        List<String> types = read(r, "$[*].type");
        assertThat(types.stream().filter("SINGLE_CANDIDATE"::equals).count()).isEqualTo(9);
        assertThat(types.stream().filter("MULTI_CANDIDATE"::equals).count()).isEqualTo(4);
        List<String> multi = read(r, "$[?(@.type == 'MULTI_CANDIDATE')].title");
        assertThat(multi).containsExactly(SG, SGA, "Trésorier(ère)", "Président(e) de la Commission pédagogique");
    }

    @Test
    @DisplayName("Vote d'essai complet : 10 électeurs, résultats, règles, exports, journal, remise à zéro")
    void fullTrialElection() throws Exception {
        String admin = adminToken();
        importVoters(admin, 12);

        // Avant ouverture : programmée mais fermée
        java.time.Instant open = clock.instant().plus(Duration.ofHours(1));
        java.time.Instant close = open.plus(Duration.ofHours(10));
        adminSend(admin, "PUT", "/api/admin/election/schedule",
                "{\"openingAt\":\"" + open + "\",\"closingAt\":\"" + close + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROGRAMME"));
        mvc.perform(get("/api/public/election")).andExpect(jsonPath("$.status").value("PROGRAMME"))
                .andExpect(jsonPath("$.openingAt").value(open.toString()));
        mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"electeur1@test.sn\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_OPEN"));

        // Ouverture automatique à l'heure programmée
        clock.set(open.plusSeconds(1));
        mvc.perform(get("/api/public/election")).andExpect(jsonPath("$.status").value("OUVERT"));

        // Plus de modification possible une fois ouvert
        adminSend(admin, "POST", "/api/admin/contests/" + contestId(SG) + "/candidates",
                "{\"firstName\":\"Intrus\",\"lastName\":\"X\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ELECTION_LOCKED"));
        adminSend(admin, "PUT", "/api/admin/voters/" + voterIdByEmail("electeur1@test.sn"),
                "{\"firstName\":\"A\",\"lastName\":\"B\",\"whatsapp\":\"77 000 00 01\",\"email\":\"z@z.sn\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ELECTION_LOCKED"));

        // 10 électeurs votent
        for (int i = 0; i < 10; i++) {
            String tok = voterToken("electeur" + (i + 1) + "@test.sn");
            adminGet(tok, "/api/voter/ballot").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(13)))
                    .andExpect(jsonPath("$[0].candidates[0].firstName").value("Mamadou"));
            vote(tok, ballotOf(i)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value(containsString("bien été enregistré")))
                    // la confirmation ne révèle pas le contenu du vote
                    .andExpect(jsonPath("$.choices").doesNotExist());
            // Un électeur, un vote : plus aucune modification possible
            vote(tok, defaultChoices()).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ALREADY_VOTED"));
        }

        // Un électeur qui a voté et se reconnecte : pas de nouveau jeton
        clock.advance(Duration.ofMinutes(2));
        mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"77 000 00 01\"}")).andExpect(status().isOk());
        String code = otpSender.lastCode(voterIdByEmail("electeur1@test.sn"));
        mvc.perform(post("/api/voter/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"+221770000001\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyVoted").value(true))
                .andExpect(jsonPath("$.token").value(nullValue()));

        // Suivi en temps réel : votants et participation, aucun résultat intermédiaire
        adminGet(admin, "/api/admin/election").andExpect(status().isOk())
                .andExpect(jsonPath("$.participation.registered").value(12))
                .andExpect(jsonPath("$.participation.voted").value(10))
                .andExpect(jsonPath("$.participation.rate").value(83.33))
                .andExpect(jsonPath("$.contests").doesNotExist());
        adminGet(admin, "/api/admin/results").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESULTS_LOCKED"));
        adminGet(admin, "/api/admin/results/export.pdf").andExpect(status().isForbidden());
        adminGet(admin, "/api/admin/results/export.xlsx").andExpect(status().isForbidden());

        // Clôture manuelle
        adminSend(admin, "POST", "/api/admin/election/close", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOS"))
                .andExpect(jsonPath("$.closedBy").value("admin"));
        String late = "electeur11@test.sn";
        mvc.perform(post("/api/voter/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + late + "\"}")).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT sealed_at IS NOT NULL FROM election_settings", Boolean.class)).isTrue();

        // Dépouillement automatique
        MvcResult res = adminGet(admin, "/api/admin/results").andExpect(status().isOk())
                .andExpect(jsonPath("$.participation.registered").value(12))
                .andExpect(jsonPath("$.participation.voted").value(10))
                .andExpect(jsonPath("$.totalBallots").value(130))
                .andExpect(jsonPath("$.consistent").value(true))
                .andExpect(jsonPath("$.contests", hasSize(13)))
                // Président : 6 Pour / 3 Contre / 1 Neutre -> élu
                .andExpect(jsonPath("$.contests[0].voters").value(10))
                .andExpect(jsonPath("$.contests[0].answers[0].answer").value("POUR"))
                .andExpect(jsonPath("$.contests[0].answers[0].votes").value(6))
                .andExpect(jsonPath("$.contests[0].answers[0].percent").value(60.0))
                .andExpect(jsonPath("$.contests[0].answers[1].votes").value(3))
                .andExpect(jsonPath("$.contests[0].answers[2].votes").value(1))
                .andExpect(jsonPath("$.contests[0].answers[2].percent").value(10.0))
                .andExpect(jsonPath("$.contests[0].outcome").value("ELU"))
                .andExpect(jsonPath("$.contests[0].elected.lastName").value("DIOUF"))
                // VP Diaspora : 4 Pour / 4 Contre -> non élu
                .andExpect(jsonPath("$.contests[1].outcome").value("NON_ELU"))
                .andExpect(jsonPath("$.contests[1].elected").value(nullValue()))
                // SG : 5 / 3 / 2 -> Adama Mbagnick NDOUR élu avec 50 %
                .andExpect(jsonPath("$.contests[6].outcome").value("ELU"))
                .andExpect(jsonPath("$.contests[6].elected.lastName").value("NDOUR"))
                .andExpect(jsonPath("$.contests[6].candidates[0].votes").value(5))
                .andExpect(jsonPath("$.contests[6].candidates[0].percent").value(50.0))
                .andExpect(jsonPath("$.contests[6].candidates[1].percent").value(30.0))
                .andExpect(jsonPath("$.contests[6].candidates[2].percent").value(20.0))
                // SGA : 4 / 4 / 2 -> égalité, le Comité tranche
                .andExpect(jsonPath("$.contests[7].outcome").value("EGALITE"))
                .andExpect(jsonPath("$.contests[7].tied", hasSize(2)))
                .andExpect(jsonPath("$.ties", hasSize(1)))
                .andExpect(jsonPath("$.ties[0].title").value(SGA))
                // Liste récapitulative des élu(e)s : 13 - 1 (non élu) - 1 (égalité) = 11
                .andExpect(jsonPath("$.elected", hasSize(11)))
                .andReturn();
        // Aucune donnée personnelle d'électeur dans les résultats
        assertThat(json(res)).doesNotContain("@test.sn").doesNotContain("+22177");

        // Recomptage : un second calcul donne exactement les mêmes chiffres
        MvcResult again = adminGet(admin, "/api/admin/results").andReturn();
        assertThat(json(again).replaceAll("\"generatedAt\":\"[^\"]+\"", ""))
                .isEqualTo(json(res).replaceAll("\"generatedAt\":\"[^\"]+\"", ""));

        // Export PDF
        MvcResult pdf = adminGet(admin, "/api/admin/results/export.pdf").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", containsString("resultats-election-bureau-central.pdf")))
                .andReturn();
        byte[] pdfBytes = pdf.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5)).isEqualTo("%PDF-");
        assertThat(pdfBytes.length).isGreaterThan(5000);
        // Conservé comme artefact du vote d'essai (CI)
        java.nio.file.Files.write(java.nio.file.Path.of("target", "resultats-vote-essai.pdf"), pdfBytes);

        // Export tableur
        MvcResult xlsx = adminGet(admin, "/api/admin/results/export.xlsx").andExpect(status().isOk()).andReturn();
        java.nio.file.Files.write(java.nio.file.Path.of("target", "resultats-vote-essai.xlsx"), xlsx.getResponse().getContentAsByteArray());
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx.getResponse().getContentAsByteArray()))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(4);
            assertThat(wb.getSheetName(0)).isEqualTo("Synthèse");
            Sheet elus = wb.getSheet("Élu(e)s");
            assertThat(elus.getLastRowNum()).isEqualTo(13);
            assertThat(elus.getRow(1).getCell(3).getStringCellValue()).isEqualTo("DIOUF");
            Sheet bulletins = wb.getSheet("Bulletins anonymes");
            assertThat(bulletins.getLastRowNum()).isEqualTo(130);
            // Recomptage indépendant à partir des bulletins anonymes : Président = 6 Pour
            int pour = 0;
            for (int i = 1; i <= bulletins.getLastRowNum(); i++) {
                var row = bulletins.getRow(i);
                if (row.getCell(1).getStringCellValue().equals(PRESIDENT) && row.getCell(2).getStringCellValue().equals("Pour")) pour++;
            }
            assertThat(pour).isEqualTo(6);
        }

        // Journal des actions des administrateurs
        MvcResult audit = adminGet(admin, "/api/admin/audit?size=200").andExpect(status().isOk()).andReturn();
        List<String> actions = read(audit, "$.items[*].action");
        assertThat(actions).contains("CONNEXION", "INSCRIPTION_CONFIRMEE", "PROGRAMMATION",
                "CLOTURE_MANUELLE", "URNE_SCELLEE", "EXPORT_PDF", "EXPORT_TABLEUR");
        // Le journal ne contient aucune information sur le contenu des votes ni sur les électeurs votants
        assertThat(json(audit)).doesNotContain("electeur1@").doesNotContain("NDOUR");

        // Remise à zéro après les essais
        adminSend(admin, "POST", "/api/admin/election/reset", "{\"confirmation\":\"oui\",\"deleteVoters\":false}")
                .andExpect(status().isBadRequest());
        adminSend(admin, "POST", "/api/admin/election/reset", "{\"confirmation\":\"REMISE A ZERO\",\"deleteVoters\":false}")
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ballot", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM voter WHERE has_voted", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM voter", Long.class)).isEqualTo(12);
        adminGet(admin, "/api/admin/election").andExpect(jsonPath("$.status").value("PREPARATION"))
                .andExpect(jsonPath("$.participation.voted").value(0));
        adminSend(admin, "POST", "/api/admin/election/reset", "{\"confirmation\":\"REMISE A ZERO\",\"deleteVoters\":true}")
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM voter", Long.class)).isZero();
        // les 13 postes et 21 candidat(e)s sont conservés
        assertThat(jdbc.queryForObject("SELECT count(*) FROM candidate", Long.class)).isEqualTo(21);
    }

    @Test
    @DisplayName("Un électeur, un vote : 8 envois simultanés du même électeur -> un seul enregistré")
    void concurrentDoubleVote() throws Exception {
        String admin = adminToken();
        importVoters(admin, 3);
        scheduleAndOpen(admin);
        String tok = voterToken("electeur1@test.sn");
        Map<Long, Object> ballot = defaultChoices();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            fs.add(pool.submit(() -> {
                start.await();
                int st = vote(tok, ballot).andReturn().getResponse().getStatus();
                if (st == 200) ok.incrementAndGet();
                else if (st == 409) conflict.incrementAndGet();
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : fs) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertThat(ok.get()).isEqualTo(1);
        assertThat(conflict.get()).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ballot", Long.class)).isEqualTo(13);
    }

    @Test
    @DisplayName("Bulletins invalides refusés sans émarger l'électeur")
    void invalidBallots() throws Exception {
        String admin = adminToken();
        importVoters(admin, 2);
        scheduleAndOpen(admin);
        String tok = voterToken("electeur1@test.sn");

        Map<Long, Object> incomplete = defaultChoices();
        incomplete.remove(contestId(SG));
        vote(tok, incomplete).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INCOMPLETE_BALLOT"));

        Map<Long, Object> answerOnMulti = defaultChoices();
        answerOnMulti.put(contestId(SG), "POUR");
        vote(tok, answerOnMulti).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_BALLOT"));

        Map<Long, Object> candidateOnSingle = defaultChoices();
        candidateOnSingle.put(contestId(PRESIDENT), contestsWithCandidates().get(contestId(PRESIDENT)).getFirst());
        vote(tok, candidateOnSingle).andExpect(status().isBadRequest());

        Map<Long, Object> foreignCandidate = defaultChoices();
        foreignCandidate.put(contestId(SG), contestsWithCandidates().get(contestId(SGA)).getFirst());
        vote(tok, foreignCandidate).andExpect(status().isBadRequest());

        mvc.perform(post("/api/voter/vote").header("Authorization", "Bearer " + tok).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"choices\":[{\"contestId\":" + contestId(PRESIDENT) + ",\"answer\":\"POUR\"},"
                                + "{\"contestId\":" + contestId(PRESIDENT) + ",\"answer\":\"CONTRE\"}]}"))
                .andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM ballot", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT has_voted FROM voter WHERE email = 'electeur1@test.sn'", Boolean.class)).isFalse();
        vote(tok, defaultChoices()).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Ouverture et clôture automatiques programmées, journalisées ; vote refusé après la clôture")
    void automaticOpeningAndClosing() throws Exception {
        String admin = adminToken();
        importVoters(admin, 2);
        scheduleAndOpen(admin);
        electionService.tick();
        clock.advance(Duration.ofHours(9).plusMinutes(50));
        String tok = voterToken("electeur1@test.sn");
        clock.advance(Duration.ofMinutes(11)); // juste après la clôture programmée
        vote(tok, defaultChoices()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_OPEN"));
        electionService.tick();
        assertThat(jdbc.queryForObject("SELECT sealed_at IS NOT NULL FROM election_settings", Boolean.class)).isTrue();
        admin = adminToken(); // le jeton administrateur (4 h) a expiré entre-temps
        List<String> actions = jdbc.queryForList("SELECT action FROM audit_log", String.class);
        assertThat(actions).contains("OUVERTURE_AUTOMATIQUE", "CLOTURE_AUTOMATIQUE", "URNE_SCELLEE");
        adminGet(admin, "/api/admin/results").andExpect(status().isOk())
                .andExpect(jsonPath("$.participation.voted").value(0))
                .andExpect(jsonPath("$.contests[0].outcome").value("AUCUN_VOTE"));
        // Clôture manuelle impossible si déjà clos ; reprogrammation impossible
        adminSend(admin, "POST", "/api/admin/election/close", null).andExpect(status().isConflict());
        adminSend(admin, "PUT", "/api/admin/election/schedule",
                "{\"openingAt\":\"" + clock.instant().plusSeconds(60) + "\",\"closingAt\":\"" + clock.instant().plusSeconds(3600) + "\"}")
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Programmation : dates cohérentes et paramétrage complet exigés (pas d'inscrits requis)")
    void scheduleValidation() throws Exception {
        String admin = adminToken();
        String now = clock.instant().toString();
        String later = clock.instant().plus(Duration.ofHours(2)).toString();
        // Un poste sans candidat(e) bloque la programmation
        jdbc.update("INSERT INTO contest (title, sector, display_order) VALUES ('Poste vide', NULL, 99)");
        adminSend(admin, "PUT", "/api/admin/election/schedule", "{\"openingAt\":\"" + now + "\",\"closingAt\":\"" + later + "\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFIGURATION_INCOMPLETE"))
                .andExpect(jsonPath("$.message").value(containsString("Poste vide")));
        jdbc.update("DELETE FROM contest WHERE title = 'Poste vide'");
        // Aucun inscrit : simple point d'attention, la programmation reste possible
        adminGet(admin, "/api/admin/election").andExpect(jsonPath("$.problems", hasSize(0)))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("Aucun inscrit confirmé"))));
        adminSend(admin, "PUT", "/api/admin/election/schedule", "{\"openingAt\":\"" + later + "\",\"closingAt\":\"" + now + "\"}")
                .andExpect(status().isBadRequest());
        adminSend(admin, "PUT", "/api/admin/election/schedule", "{\"openingAt\":\"" + now + "\",\"closingAt\":\"" + later + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OUVERT"));
    }
}

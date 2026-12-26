package sn.alumnileg.vote.service;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.Candidate;
import sn.alumnileg.vote.domain.Contest;
import sn.alumnileg.vote.domain.ElectionStatus;
import sn.alumnileg.vote.repository.BallotRepository;
import sn.alumnileg.vote.repository.CandidateRepository;
import sn.alumnileg.vote.repository.ContestRepository;

/** Postes et candidat(e)s : ajout, modification, retrait et photo, uniquement avant l'ouverture. */
@Service
public class CandidateService {

    public record ContestInput(String title, String sector, Integer displayOrder) { }

    public record CandidateInput(String firstName, String lastName, Long contestId) { }

    private final ContestRepository contests;
    private final CandidateRepository candidates;
    private final BallotRepository ballots;
    private final ElectionService election;
    private final AuditService audit;
    private final JdbcTemplate jdbc;

    public record Photo(byte[] bytes, String contentType, int version) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Photo p && version == p.version && java.util.Arrays.equals(bytes, p.bytes)
                    && java.util.Objects.equals(contentType, p.contentType);
        }

        @Override
        public int hashCode() {
            return 31 * java.util.Objects.hash(contentType, version) + java.util.Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "Photo[" + contentType + ", " + (bytes == null ? 0 : bytes.length) + " octets, version " + version + "]";
        }
    }

    public CandidateService(ContestRepository contests, CandidateRepository candidates, BallotRepository ballots,
                            ElectionService election, AuditService audit, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.contests = contests;
        this.candidates = candidates;
        this.ballots = ballots;
        this.election = election;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Contest> contests() {
        return contests.findAllByOrderByDisplayOrderAsc();
    }

    @Transactional(readOnly = true)
    public Photo photoOf(Long candidateId) {
        List<Photo> rows = jdbc.query(
                "SELECT photo, photo_content_type, photo_version FROM candidate WHERE id = ? AND photo IS NOT NULL",
                (rs, i) -> new Photo(rs.getBytes(1), rs.getString(2), rs.getInt(3)), candidateId);
        if (rows.isEmpty()) throw ApiException.notFound("Pas de photo.");
        return rows.getFirst();
    }

    @Transactional
    public Contest createContest(ContestInput in, String actor) {
        election.assertModifiable();
        String title = required(in.title(), "Intitulé du poste");
        int order = in.displayOrder() != null ? in.displayOrder()
                : contests.findAll().stream().mapToInt(Contest::getDisplayOrder).max().orElse(0) + 1;
        Contest c = contests.save(new Contest(title, blankToNull(in.sector()), order));
        audit.log(actor, "POSTE_AJOUTE", title);
        return c;
    }

    @Transactional
    public Contest updateContest(Long id, ContestInput in, String actor) {
        election.assertModifiable();
        Contest c = contests.findById(id).orElseThrow(() -> ApiException.notFound("Poste introuvable."));
        String old = c.getTitle();
        c.setTitle(required(in.title(), "Intitulé du poste"));
        c.setSector(blankToNull(in.sector()));
        if (in.displayOrder() != null) c.setDisplayOrder(in.displayOrder());
        audit.log(actor, "POSTE_MODIFIE", old + " → " + c.getTitle() + (c.getSector() != null ? " (" + c.getSector() + ")" : ""));
        return c;
    }

    @Transactional
    public void deleteContest(Long id, String actor) {
        election.assertModifiable();
        assertNotScheduled("retirer un poste");
        Contest c = contests.findById(id).orElseThrow(() -> ApiException.notFound("Poste introuvable."));
        if (ballots.countByContestId(id) > 0) {
            throw ApiException.conflict("HAS_BALLOTS", "Des bulletins existent pour ce poste : remettez d'abord la plateforme à zéro.");
        }
        candidates.deleteAll(c.getCandidates());
        contests.delete(c);
        audit.log(actor, "POSTE_SUPPRIME", c.getTitle());
    }

    @Transactional
    public Candidate createCandidate(Long contestId, CandidateInput in, String actor) {
        election.assertModifiable();
        Contest c = contests.findById(contestId).orElseThrow(() -> ApiException.notFound("Poste introuvable."));
        assertNotScheduled("modifier le nombre de candidat(e)s");
        Candidate k = candidates.save(new Candidate(c, required(in.firstName(), "Prénom(s)"), required(in.lastName(), "Nom")));
        audit.log(actor, "CANDIDAT_AJOUTE", k.getFullName() + " — " + c.getTitle());
        return k;
    }

    @Transactional
    public Candidate updateCandidate(Long id, CandidateInput in, String actor) {
        election.assertModifiable();
        Candidate k = candidates.findById(id).orElseThrow(() -> ApiException.notFound("Candidat(e) introuvable."));
        String before = k.getFullName() + " — " + k.getContest().getTitle();
        k.setFirstName(required(in.firstName(), "Prénom(s)"));
        k.setLastName(required(in.lastName(), "Nom"));
        if (in.contestId() != null && !in.contestId().equals(k.getContest().getId())) {
            assertNotScheduled("changer un(e) candidat(e) de poste");
            k.setContest(contests.findById(in.contestId()).orElseThrow(() -> ApiException.notFound("Poste introuvable.")));
        }
        audit.log(actor, "CANDIDAT_MODIFIE", before + " → " + k.getFullName() + " — " + k.getContest().getTitle());
        return k;
    }

    @Transactional
    public void deleteCandidate(Long id, String actor) {
        election.assertModifiable();
        assertNotScheduled("retirer un(e) candidat(e)");
        Candidate k = candidates.findById(id).orElseThrow(() -> ApiException.notFound("Candidat(e) introuvable."));
        if (ballots.existsByCandidateId(id)) {
            throw ApiException.conflict("HAS_BALLOTS", "Des bulletins existent pour ce(tte) candidat(e) : remettez d'abord la plateforme à zéro.");
        }
        candidates.delete(k);
        audit.log(actor, "CANDIDAT_SUPPRIME", k.getFullName() + " — " + k.getContest().getTitle());
    }

    @Transactional
    public Candidate setPhoto(Long id, byte[] content, String actor) {
        election.assertModifiable();
        Candidate k = candidates.findById(id).orElseThrow(() -> ApiException.notFound("Candidat(e) introuvable."));
        byte[] jpeg = PhotoProcessor.toSquareJpeg(content);
        k.photoChanged("image/jpeg");
        candidates.flush();
        jdbc.update("UPDATE candidate SET photo = ? WHERE id = ?", jpeg, id);
        audit.log(actor, "PHOTO_MODIFIEE", k.getFullName() + " (" + (jpeg.length / 1024) + " Ko)");
        return k;
    }

    @Transactional
    public Candidate removePhoto(Long id, String actor) {
        election.assertModifiable();
        Candidate k = candidates.findById(id).orElseThrow(() -> ApiException.notFound("Candidat(e) introuvable."));
        k.photoChanged(null);
        candidates.flush();
        jdbc.update("UPDATE candidate SET photo = NULL WHERE id = ?", id);
        audit.log(actor, "PHOTO_SUPPRIMEE", k.getFullName());
        return k;
    }

    /**
     * Une fois l'ouverture programmée, la composition des bulletins (nombre de candidat(e)s par
     * poste, donc le type de bulletin) est figée : il faut annuler la programmation pour la changer.
     */
    private void assertNotScheduled(String what) {
        if (election.status() == ElectionStatus.PROGRAMME) {
            throw ApiException.conflict("SCHEDULED",
                    "L'ouverture est programmée : annulez la programmation pour " + what + ".");
        }
    }

    private static String required(String v, String label) {
        if (v == null || v.isBlank()) throw ApiException.badRequest("REQUIRED", label + " obligatoire.");
        String t = v.trim().replaceAll("\\s+", " ");
        if (t.length() > 150) throw ApiException.badRequest("TOO_LONG", label + " trop long.");
        return t;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}

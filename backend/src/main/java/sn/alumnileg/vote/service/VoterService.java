package sn.alumnileg.vote.service;

import java.util.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.alumnileg.vote.domain.Voter;
import sn.alumnileg.vote.repository.VoterRepository;

/** Gestion de la liste électorale (prénom(s), nom, numéro WhatsApp, adresse e-mail). */
@Service
public class VoterService {

    public enum ImportMode { REMPLACER, AJOUTER }

    public record VoterInput(String firstName, String lastName, String whatsapp, String email) { }

    public record ImportError(int line, String message) { }

    public record ImportReport(boolean success, int imported, int totalAfter, List<ImportError> errors) { }

    private final VoterRepository voters;
    private final ElectionService election;
    private final AuditService audit;

    public VoterService(VoterRepository voters, ElectionService election, AuditService audit) {
        this.voters = voters;
        this.election = election;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Voter> search(String q, int page, int size) {
        return voters.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)));
    }

    @Transactional
    public Voter create(VoterInput in, String actor) {
        election.assertModifiable();
        Voter v = normalized(in, null);
        checkUnique(v.getEmail(), v.getWhatsapp(), null);
        Voter saved = voters.save(v);
        audit.log(actor, "ELECTEUR_AJOUTE", "Électeur n°" + saved.getId() + " : " + saved.getFirstName() + " " + saved.getLastName());
        return saved;
    }

    @Transactional
    public Voter update(Long id, VoterInput in, String actor) {
        election.assertModifiable();
        Voter v = voters.findById(id).orElseThrow(() -> ApiException.notFound("Électeur introuvable."));
        Voter n = normalized(in, null);
        checkUnique(n.getEmail(), n.getWhatsapp(), id);
        v.setFirstName(n.getFirstName());
        v.setLastName(n.getLastName());
        v.setEmail(n.getEmail());
        v.setWhatsapp(n.getWhatsapp());
        audit.log(actor, "ELECTEUR_MODIFIE", "Électeur n°" + id + " : " + v.getFirstName() + " " + v.getLastName());
        return v;
    }

    @Transactional
    public void delete(Long id, String actor) {
        election.assertModifiable();
        Voter v = voters.findById(id).orElseThrow(() -> ApiException.notFound("Électeur introuvable."));
        voters.delete(v);
        audit.log(actor, "ELECTEUR_SUPPRIME", "Électeur n°" + id + " : " + v.getFirstName() + " " + v.getLastName());
    }

    /**
     * Import depuis un tableur. Tout ou rien : si une seule ligne est invalide, rien n'est
     * importé et le rapport liste toutes les erreurs à corriger.
     */
    @Transactional
    public ImportReport importFile(String filename, byte[] content, ImportMode mode, String actor) {
        election.assertModifiable();
        List<SpreadsheetParser.Row> rows = SpreadsheetParser.parse(filename, content);
        List<ImportError> errors = new ArrayList<>();
        int headerIdx = -1;
        for (int i = 0; i < rows.size(); i++) if (!rows.get(i).isBlank()) { headerIdx = i; break; }
        if (headerIdx < 0) {
            return new ImportReport(false, 0, (int) voters.count(), List.of(new ImportError(0, "Le fichier est vide.")));
        }
        SpreadsheetParser.Row header = rows.get(headerIdx);
        int iFirst = -1, iLast = -1, iPhone = -1, iEmail = -1;
        for (int c = 0; c < header.cells().size(); c++) {
            String h = SpreadsheetParser.normalizeHeader(header.get(c));
            if (h.startsWith("prenom") || h.equals("firstname")) iFirst = c;
            else if (h.equals("nom") || h.equals("nomdefamille") || h.equals("lastname")) iLast = c;
            else if (h.contains("whatsapp") || h.contains("telephone") || h.startsWith("tel")
                    || h.startsWith("numero") || h.contains("portable") || h.equals("phone")) iPhone = c;
            else if (h.contains("mail") || h.equals("courriel")) iEmail = c;
        }
        if (iFirst < 0 || iLast < 0 || iPhone < 0 || iEmail < 0) {
            return new ImportReport(false, 0, (int) voters.count(), List.of(new ImportError(header.lineNumber(),
                    "En-têtes attendus : « Prénom(s) », « Nom », « Numéro WhatsApp », « Adresse e-mail ». "
                            + "En-têtes trouvés : " + String.join(" | ", header.cells()))));
        }
        Map<String, Integer> seenEmail = new HashMap<>();
        Map<String, Integer> seenPhone = new HashMap<>();
        if (mode == ImportMode.AJOUTER) {
            for (Voter v : voters.findAll()) {
                if (v.getEmail() != null) seenEmail.put(v.getEmail(), 0);
                if (v.getWhatsapp() != null) seenPhone.put(v.getWhatsapp(), 0);
            }
        }
        List<Voter> toSave = new ArrayList<>();
        for (int i = headerIdx + 1; i < rows.size(); i++) {
            SpreadsheetParser.Row r = rows.get(i);
            if (r.isBlank()) continue;
            try {
                Voter v = normalized(new VoterInput(r.get(iFirst), r.get(iLast), r.get(iPhone), r.get(iEmail)), r.lineNumber());
                if (v.getEmail() != null) {
                    Integer prev = seenEmail.putIfAbsent(v.getEmail(), r.lineNumber());
                    if (prev != null) throw ApiException.badRequest("DUPLICATE", "Adresse e-mail en double ("
                            + v.getEmail() + ")" + (prev == 0 ? " : déjà dans la liste" : " : déjà présente ligne " + prev));
                }
                if (v.getWhatsapp() != null) {
                    Integer prev = seenPhone.putIfAbsent(v.getWhatsapp(), r.lineNumber());
                    if (prev != null) throw ApiException.badRequest("DUPLICATE", "Numéro WhatsApp en double ("
                            + v.getWhatsapp() + ")" + (prev == 0 ? " : déjà dans la liste" : " : déjà présent ligne " + prev));
                }
                toSave.add(v);
            } catch (ApiException e) {
                errors.add(new ImportError(r.lineNumber(), e.getMessage()));
            }
        }
        if (toSave.isEmpty() && errors.isEmpty()) {
            errors.add(new ImportError(header.lineNumber(), "Aucun électeur trouvé sous la ligne d'en-têtes."));
        }
        if (!errors.isEmpty()) {
            return new ImportReport(false, 0, (int) voters.count(), errors);
        }
        long before = voters.count();
        if (mode == ImportMode.REMPLACER) {
            voters.deleteAllInBatch();
            voters.flush();
        }
        voters.saveAll(toSave);
        long after = voters.count();
        audit.log(actor, "LISTE_ELECTORALE_IMPORTEE", "Fichier « " + filename + " » (" + mode.name().toLowerCase()
                + ") : " + toSave.size() + " électeurs importés ; avant : " + before + " ; après : " + after);
        return new ImportReport(true, toSave.size(), (int) after, List.of());
    }

    private Voter normalized(VoterInput in, Integer line) {
        String first = clean(in.firstName());
        String last = clean(in.lastName());
        if (first.isEmpty()) throw ApiException.badRequest("REQUIRED", "Prénom(s) manquant(s).");
        if (last.isEmpty()) throw ApiException.badRequest("REQUIRED", "Nom manquant.");
        if (first.length() > 120 || last.length() > 120) throw ApiException.badRequest("TOO_LONG", "Nom ou prénom trop long.");
        String email = ContactNormalizer.normalizeEmail(in.email());
        String phone = ContactNormalizer.normalizePhone(in.whatsapp());
        if (email == null && phone == null) {
            throw ApiException.badRequest("CONTACT_REQUIRED", "Il faut au moins un numéro WhatsApp ou une adresse e-mail.");
        }
        return new Voter(first, last, phone, email);
    }

    private void checkUnique(String email, String phone, Long selfId) {
        if (email != null) voters.findByEmail(email).filter(o -> !o.getId().equals(selfId)).ifPresent(o -> {
            throw ApiException.conflict("DUPLICATE", "Cette adresse e-mail est déjà utilisée par un autre électeur.");
        });
        if (phone != null) voters.findByWhatsapp(phone).filter(o -> !o.getId().equals(selfId)).ifPresent(o -> {
            throw ApiException.conflict("DUPLICATE", "Ce numéro WhatsApp est déjà utilisé par un autre électeur.");
        });
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }
}

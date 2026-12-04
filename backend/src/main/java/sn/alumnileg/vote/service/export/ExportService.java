package sn.alumnileg.vote.service.export;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import sn.alumnileg.vote.config.VoteProperties;
import sn.alumnileg.vote.domain.Answer;
import sn.alumnileg.vote.domain.Ballot;
import sn.alumnileg.vote.domain.ContestType;
import sn.alumnileg.vote.service.ResultsService;
import sn.alumnileg.vote.service.ResultsService.Results;
import sn.alumnileg.vote.service.TallyService.*;

/** Export des résultats en PDF et en tableur (.xlsx). */
@Service
public class ExportService {

    private final VoteProperties props;

    public ExportService(VoteProperties props) {
        this.props = props;
    }

    private String fmt(Instant i) {
        if (i == null) return "-";
        return DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE)
                .format(ZonedDateTime.ofInstant(i, props.zone()));
    }

    private static String pct(BigDecimal p) {
        return p.toPlainString().replace('.', ',') + " %";
    }

    private static String answerLabel(Answer a) {
        return switch (a) { case POUR -> "Pour"; case CONTRE -> "Contre"; case NEUTRE -> "Neutre"; };
    }

    private static String outcomeLabel(ContestResult r) {
        return switch (r.outcome()) {
            case ELU -> "Élu(e)";
            case NON_ELU -> "Non élu(e)";
            case EGALITE -> "Égalité — le Comité électoral tranche";
            case AUCUN_VOTE -> "Aucun vote";
        };
    }

    // =================================================================== PDF

    public byte[] pdf(Results r) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 36, 40);
            PdfWriter.getInstance(doc, out);
            doc.addTitle("Résultats — " + r.title());
            doc.addAuthor("Comité électoral — Réseau des Alumni du LEG");
            doc.open();

            Font small = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.BLACK);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);
            Font h1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 17, Brand.NAVY);
            Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Brand.NAVY);
            Font network = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Brand.NAVY);
            Font white = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);

            // En-tête : logo + identité du Réseau
            PdfPTable head = new PdfPTable(new float[] {1.1f, 5f});
            head.setWidthPercentage(100);
            PdfPCell logoCell = new PdfPCell();
            logoCell.setBorder(Rectangle.NO_BORDER);
            Image logo = logo();
            if (logo != null) {
                logo.scaleToFit(64, 64);
                logoCell.addElement(logo);
            }
            head.addCell(logoCell);
            PdfPCell id = new PdfPCell();
            id.setBorder(Rectangle.NO_BORDER);
            id.setVerticalAlignment(Element.ALIGN_MIDDLE);
            id.addElement(new Paragraph("RÉSEAU DES ALUMNI DU LEG", network));
            id.addElement(new Paragraph("Lycée d'Enseignement Général de Diourbel", FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9, Color.DARK_GRAY)));
            id.addElement(new Paragraph("Comité électoral — Pôle candidatures", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Brand.BLUE)));
            head.addCell(id);
            doc.add(head);
            doc.add(rule(Brand.RED, 2f));

            Paragraph title = new Paragraph("Résultats du scrutin", h1);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingBefore(8);
            doc.add(title);
            Paragraph sub = new Paragraph(r.title(), FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 11, Color.DARK_GRAY));
            sub.setAlignment(Element.ALIGN_CENTER);
            doc.add(sub);

            // Synthèse
            PdfPTable sum = new PdfPTable(new float[] {3f, 2f});
            sum.setWidthPercentage(70);
            sum.setSpacingBefore(12);
            sum.setSpacingAfter(6);
            addKv(sum, "Ouverture", fmt(r.openingAt()), bold, body);
            addKv(sum, "Clôture", fmt(r.closedAt()), bold, body);
            addKv(sum, "Électeurs inscrits (confirmés)", String.valueOf(r.participation().registered()), bold, body);
            addKv(sum, "Votants", String.valueOf(r.participation().voted()), bold, body);
            addKv(sum, "Taux de participation", pct(r.participation().rate()), bold, body);
            addKv(sum, "Bulletins dans l'urne (tous postes)", String.valueOf(r.totalBallots()), bold, body);
            addKv(sum, "Contrôle : bulletins par poste = votants", r.consistent() ? "Conforme" : "ÉCART À VÉRIFIER", bold,
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, r.consistent() ? Brand.GREEN : Brand.RED));
            doc.add(sum);

            // Liste récapitulative des élu(e)s
            doc.add(sectionTitle("Liste récapitulative des élu(e)s", h2));
            PdfPTable el = new PdfPTable(new float[] {4f, 4f, 1.5f, 1.5f});
            el.setWidthPercentage(100);
            el.setHeaderRows(1);
            for (String h : List.of("Poste", "Élu(e)", "Voix / Pour", "%")) el.addCell(headerCell(h, white));
            for (ContestResult c : r.contests()) {
                el.addCell(cell(c.title(), body));
                if (c.elected() != null) {
                    el.addCell(cell(c.elected().firstName() + " " + c.elected().lastName(), bold));
                    el.addCell(cellRight(String.valueOf(c.elected().votes()), body));
                    el.addCell(cellRight(pct(c.elected().percent()), body));
                } else {
                    PdfPCell x = cell(outcomeLabel(c), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Brand.RED));
                    x.setColspan(3);
                    el.addCell(x);
                }
            }
            doc.add(el);
            if (!r.ties().isEmpty()) {
                Paragraph p = new Paragraph("Égalité(s) signalée(s) : le Comité électoral tranche pour "
                        + String.join(", ", r.ties().stream().map(ContestResult::title).toList()) + ".",
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Brand.RED));
                p.setSpacingBefore(4);
                doc.add(p);
            }

            // Tableau par poste
            doc.add(sectionTitle("Résultats détaillés par poste", h2));
            for (ContestResult c : r.contests()) {
                PdfPTable t = new PdfPTable(new float[] {5f, 1.5f, 1.5f});
                t.setWidthPercentage(100);
                t.setSpacingBefore(8);
                t.setKeepTogether(true);
                PdfPCell cap = new PdfPCell(new Phrase(c.title() + "  —  " + c.voters() + " votant(s) pour ce poste",
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Brand.NAVY)));
                cap.setColspan(3);
                cap.setBackgroundColor(Brand.SKY);
                cap.setPadding(5);
                cap.setBorderColor(Brand.NAVY);
                t.addCell(cap);
                if (c.type() == ContestType.SINGLE_CANDIDATE) {
                    CandidateResult k = c.candidates().getFirst();
                    for (String h : List.of("Candidat(e) unique : " + k.firstName() + " " + k.lastName(), "Votes", "%")) {
                        t.addCell(headerCell(h, white));
                    }
                    for (AnswerResult a : c.answers()) {
                        t.addCell(cell(answerLabel(a.answer()) + (a.answer() == Answer.NEUTRE ? " (non décisif)" : ""), body));
                        t.addCell(cellRight(String.valueOf(a.votes()), body));
                        t.addCell(cellRight(pct(a.percent()), body));
                    }
                } else {
                    for (String h : List.of("Candidat(e)", "Voix", "%")) t.addCell(headerCell(h, white));
                    for (CandidateResult k : c.candidates()) {
                        Font f = k.winner() ? bold : body;
                        t.addCell(cell(k.firstName() + " " + k.lastName() + (k.winner() ? "  — élu(e)" : ""), f));
                        t.addCell(cellRight(String.valueOf(k.votes()), f));
                        t.addCell(cellRight(pct(k.percent()), f));
                    }
                }
                PdfPCell dec = new PdfPCell(new Phrase("Décision : " + c.decision(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9,
                        c.outcome() == Outcome.ELU ? Brand.GREEN : Brand.RED)));
                dec.setColspan(3);
                dec.setPadding(5);
                t.addCell(dec);
                doc.add(t);
            }

            Paragraph rules = new Paragraph("""
                    Règles de décompte : candidat(e) unique élu(e) si les votes Pour sont strictement supérieurs \
                    aux votes Contre (les votes Neutre sont comptés et affichés mais n'entrent pas dans la décision). \
                    Poste à plusieurs candidat(e)s : est élu(e) celui ou celle qui obtient le plus grand nombre de voix ; \
                    en cas d'égalité, le Comité électoral tranche. Pourcentages calculés sur le nombre de votants du poste.""", small);
            rules.setSpacingBefore(12);
            doc.add(rules);
            Paragraph gen = new Paragraph("Document généré le " + fmt(r.generatedAt()) + " (heure de Dakar).", small);
            doc.add(gen);
            doc.close();
            return out.toByteArray();
        } catch (IOException | DocumentException e) {
            throw new IllegalStateException("Génération du PDF impossible", e);
        }
    }

    private Image logo() {
        try (InputStream in = new ClassPathResource("static-assets/logo.jpg").getInputStream()) {
            return Image.getInstance(in.readAllBytes());
        } catch (Exception e) {
            return null;
        }
    }

    private static Paragraph sectionTitle(String text, Font f) {
        Paragraph p = new Paragraph(text, f);
        p.setSpacingBefore(14);
        p.setSpacingAfter(4);
        return p;
    }

    private static PdfPTable rule(Color color, float height) {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        PdfPCell c = new PdfPCell();
        c.setFixedHeight(height);
        c.setBackgroundColor(color);
        c.setBorder(Rectangle.NO_BORDER);
        t.addCell(c);
        return t;
    }

    private static void addKv(PdfPTable t, String k, String v, Font fk, Font fv) {
        PdfPCell a = new PdfPCell(new Phrase(k, fk));
        a.setPadding(4);
        a.setBorderColor(Color.LIGHT_GRAY);
        t.addCell(a);
        PdfPCell b = new PdfPCell(new Phrase(v, fv));
        b.setPadding(4);
        b.setHorizontalAlignment(Element.ALIGN_RIGHT);
        b.setBorderColor(Color.LIGHT_GRAY);
        t.addCell(b);
    }

    private static PdfPCell headerCell(String text, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBackgroundColor(Brand.NAVY);
        c.setPadding(5);
        c.setBorderColor(Brand.NAVY);
        return c;
    }

    private static PdfPCell cell(String text, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setPadding(4);
        c.setBorderColor(Color.LIGHT_GRAY);
        return c;
    }

    private static PdfPCell cellRight(String text, Font f) {
        PdfPCell c = cell(text, f);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return c;
    }

    // =================================================================== XLSX

    public byte[] xlsx(Results r, List<Ballot> anonymousBallots) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFCellStyle header = wb.createCellStyle();
            XSSFFont hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(new XSSFColor(Color.WHITE, null));
            header.setFont(hf);
            header.setFillForegroundColor(new XSSFColor(Brand.NAVY, null));
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            XSSFCellStyle titleStyle = wb.createCellStyle();
            XSSFFont tf = wb.createFont();
            tf.setBold(true);
            tf.setFontHeightInPoints((short) 14);
            tf.setColor(new XSSFColor(Brand.NAVY, null));
            titleStyle.setFont(tf);
            XSSFCellStyle boldStyle = wb.createCellStyle();
            XSSFFont bf = wb.createFont();
            bf.setBold(true);
            boldStyle.setFont(bf);
            XSSFCellStyle pctStyle = wb.createCellStyle();
            pctStyle.setDataFormat(wb.createDataFormat().getFormat("0.00\" %\""));
            XSSFCellStyle caption = wb.createCellStyle();
            XSSFFont cf = wb.createFont();
            cf.setBold(true);
            cf.setColor(new XSSFColor(Brand.NAVY, null));
            caption.setFont(cf);
            caption.setFillForegroundColor(new XSSFColor(Brand.SKY, null));
            caption.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // --- Synthèse
            Sheet s = wb.createSheet("Synthèse");
            int row = 0;
            setCell(s, row++, 0, "Réseau des Alumni du LEG — Comité électoral", titleStyle);
            setCell(s, row++, 0, "Résultats : " + r.title(), boldStyle);
            row++;
            Object[][] kv = {
                    {"Ouverture", fmt(r.openingAt())},
                    {"Clôture", fmt(r.closedAt())},
                    {"Électeurs inscrits (confirmés)", r.participation().registered()},
                    {"Votants", r.participation().voted()},
                    {"Taux de participation (%)", r.participation().rate()},
                    {"Bulletins dans l'urne (tous postes)", r.totalBallots()},
                    {"Contrôle bulletins par poste = votants", r.consistent() ? "Conforme" : "ÉCART À VÉRIFIER"},
                    {"Généré le", fmt(r.generatedAt())}};
            for (Object[] e : kv) {
                Row x = s.createRow(row++);
                Cell k = x.createCell(0);
                k.setCellValue((String) e[0]);
                k.setCellStyle(boldStyle);
                writeValue(x.createCell(1), e[1], e[1] instanceof BigDecimal ? pctStyle : null);
            }
            s.setColumnWidth(0, 45 * 256);
            s.setColumnWidth(1, 25 * 256);

            // --- Élu(e)s
            Sheet e = wb.createSheet("Élu(e)s");
            Row eh = e.createRow(0);
            String[] ehs = {"Poste", "Bureau sectoriel", "Prénom(s)", "Nom", "Voix / Pour", "%", "Décision"};
            for (int i = 0; i < ehs.length; i++) setCell(eh, i, ehs[i], header);
            int er = 1;
            for (ContestResult c : r.contests()) {
                Row x = e.createRow(er++);
                x.createCell(0).setCellValue(c.title());
                x.createCell(1).setCellValue(c.sector() == null ? "" : c.sector());
                if (c.elected() != null) {
                    x.createCell(2).setCellValue(c.elected().firstName());
                    x.createCell(3).setCellValue(c.elected().lastName());
                    x.createCell(4).setCellValue(c.elected().votes());
                    writeValue(x.createCell(5), c.elected().percent(), pctStyle);
                }
                x.createCell(6).setCellValue(outcomeLabel(c));
            }
            for (int i = 0; i < ehs.length; i++) e.setColumnWidth(i, (i == 0 ? 45 : i == 6 ? 40 : 16) * 256);

            // --- Résultats par poste
            Sheet d = wb.createSheet("Résultats par poste");
            int dr = 0;
            for (ContestResult c : r.contests()) {
                Row cap = d.createRow(dr++);
                setCell(cap, 0, c.title() + " — " + c.voters() + " votant(s)", caption);
                d.addMergedRegion(new CellRangeAddress(cap.getRowNum(), cap.getRowNum(), 0, 2));
                Row h = d.createRow(dr++);
                if (c.type() == ContestType.SINGLE_CANDIDATE) {
                    CandidateResult k = c.candidates().getFirst();
                    setCell(h, 0, "Candidat(e) unique : " + k.firstName() + " " + k.lastName(), header);
                    setCell(h, 1, "Votes", header);
                    setCell(h, 2, "%", header);
                    for (AnswerResult a : c.answers()) {
                        Row x = d.createRow(dr++);
                        x.createCell(0).setCellValue(answerLabel(a.answer()));
                        x.createCell(1).setCellValue(a.votes());
                        writeValue(x.createCell(2), a.percent(), pctStyle);
                    }
                } else {
                    setCell(h, 0, "Candidat(e)", header);
                    setCell(h, 1, "Voix", header);
                    setCell(h, 2, "%", header);
                    for (CandidateResult k : c.candidates()) {
                        Row x = d.createRow(dr++);
                        Cell n = x.createCell(0);
                        n.setCellValue(k.firstName() + " " + k.lastName() + (k.winner() ? " (élu(e))" : ""));
                        if (k.winner()) n.setCellStyle(boldStyle);
                        x.createCell(1).setCellValue(k.votes());
                        writeValue(x.createCell(2), k.percent(), pctStyle);
                    }
                }
                Row dec = d.createRow(dr++);
                setCell(dec, 0, "Décision : " + c.decision(), boldStyle);
                dr++;
            }
            d.setColumnWidth(0, 70 * 256);
            d.setColumnWidth(1, 12 * 256);
            d.setColumnWidth(2, 12 * 256);

            // --- Bulletins anonymes (recomptage indépendant)
            Sheet b = wb.createSheet("Bulletins anonymes");
            Row bh = b.createRow(0);
            String[] bhs = {"N° de bulletin (aléatoire)", "Poste", "Choix"};
            for (int i = 0; i < bhs.length; i++) setCell(bh, i, bhs[i], header);
            Map<Long, String> contestNames = new HashMap<>();
            Map<Long, String> candidateNames = new HashMap<>();
            for (ContestResult c : r.contests()) {
                contestNames.put(c.contestId(), c.title());
                for (CandidateResult k : c.candidates()) candidateNames.put(k.candidateId(), k.firstName() + " " + k.lastName());
            }
            int br = 1;
            for (Ballot x : anonymousBallots) {
                Row row1 = b.createRow(br++);
                row1.createCell(0).setCellValue(x.getId().toString());
                row1.createCell(1).setCellValue(contestNames.getOrDefault(x.getContestId(), "?"));
                row1.createCell(2).setCellValue(x.getAnswer() != null ? answerLabel(x.getAnswer())
                        : candidateNames.getOrDefault(x.getCandidateId(), "?"));
            }
            b.setColumnWidth(0, 40 * 256);
            b.setColumnWidth(1, 45 * 256);
            b.setColumnWidth(2, 30 * 256);
            b.setAutoFilter(new CellRangeAddress(0, Math.max(br - 1, 0), 0, 2));

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Génération du tableur impossible", ex);
        }
    }

    private static void setCell(Sheet s, int row, int col, String v, CellStyle st) {
        Row r = s.getRow(row) != null ? s.getRow(row) : s.createRow(row);
        setCell(r, col, v, st);
    }

    private static void setCell(Row r, int col, String v, CellStyle st) {
        Cell c = r.createCell(col);
        c.setCellValue(v);
        if (st != null) c.setCellStyle(st);
    }

    private static void writeValue(Cell c, Object v, CellStyle st) {
        if (v instanceof Number n) c.setCellValue(n.doubleValue());
        else c.setCellValue(String.valueOf(v));
        if (st != null) c.setCellStyle(st);
    }

    // =================================================================== Base des inscrits

    /**
     * Base de référence des membres inscrits (tableur). Ne contient que « qui a voté »,
     * jamais ce qui a été voté.
     */
    public byte[] registrantsXlsx(List<sn.alumnileg.vote.domain.Voter> list, Instant generatedAt) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFCellStyle header = wb.createCellStyle();
            XSSFFont hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(new XSSFColor(Color.WHITE, null));
            header.setFont(hf);
            header.setFillForegroundColor(new XSSFColor(Brand.NAVY, null));
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            XSSFCellStyle titleStyle = wb.createCellStyle();
            XSSFFont tf = wb.createFont();
            tf.setBold(true);
            tf.setFontHeightInPoints((short) 14);
            tf.setColor(new XSSFColor(Brand.NAVY, null));
            titleStyle.setFont(tf);

            Sheet s = wb.createSheet("Inscrits");
            setCell(s, 0, 0, "Réseau des Alumni du LEG — Base des inscrits", titleStyle);
            setCell(s, 1, 0, "Extraction du " + fmt(generatedAt) + " (heure de Dakar) — " + list.size() + " inscrit(s)", null);
            String[] cols = {"N°", "Prénom(s)", "Nom", "Numéro WhatsApp", "Adresse e-mail", "Inscrit(e) le",
                    "Inscription", "A voté"};
            Row h = s.createRow(3);
            for (int i = 0; i < cols.length; i++) setCell(h, i, cols[i], header);
            int row = 4;
            for (sn.alumnileg.vote.domain.Voter v : list) {
                Row r = s.createRow(row++);
                writeValue(r.createCell(0), v.getId(), null);
                setCell(r, 1, v.getFirstName(), null);
                setCell(r, 2, v.getLastName(), null);
                setCell(r, 3, v.getWhatsapp() == null ? "" : v.getWhatsapp(), null);
                setCell(r, 4, v.getEmail() == null ? "" : v.getEmail(), null);
                setCell(r, 5, fmt(v.getRegisteredAt()), null);
                setCell(r, 6, v.isConfirmed() ? "Confirmée" : "En attente de confirmation", null);
                setCell(r, 7, v.isHasVoted() ? "Oui" : "Non", null);
            }
            int[] widths = {8, 22, 20, 20, 34, 20, 26, 10};
            for (int i = 0; i < widths.length; i++) s.setColumnWidth(i, widths[i] * 256);
            s.createFreezePane(0, 4);
            s.setAutoFilter(new CellRangeAddress(3, Math.max(3, row - 1), 0, cols.length - 1));
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Génération du tableur impossible", ex);
        }
    }

    public static String filenameBase(ResultsService.Results r) {
        return "resultats-election-bureau-central";
    }
}

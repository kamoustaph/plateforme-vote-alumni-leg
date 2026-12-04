package sn.alumnileg.vote.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.*;

/**
 * Lecture d'un tableur (.xlsx, .xls ou .csv) en lignes de texte.
 * Chaque ligne renvoyée conserve son numéro dans le fichier (1 = première ligne).
 */
public final class SpreadsheetParser {

    public record Row(int lineNumber, List<String> cells) {
        public String get(int index) {
            return index >= 0 && index < cells.size() ? cells.get(index) : "";
        }
        public boolean isBlank() {
            return cells.stream().allMatch(c -> c == null || c.isBlank());
        }
    }

    private SpreadsheetParser() { }

    public static List<Row> parse(String filename, byte[] content) {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        try {
            if (name.endsWith(".csv") || name.endsWith(".txt")) return parseCsv(content);
            if (name.endsWith(".xlsx") || name.endsWith(".xls")) return parseWorkbook(content);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException ae) throw ae;
            throw ApiException.badRequest("INVALID_FILE", "Fichier illisible : " + e.getMessage());
        }
        throw ApiException.badRequest("INVALID_FILE", "Format non pris en charge. Utilisez un fichier .xlsx, .xls ou .csv.");
    }

    private static List<Row> parseWorkbook(byte[] content) throws IOException {
        List<Row> rows = new ArrayList<>();
        DataFormatter fmt = new DataFormatter(Locale.FRANCE);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            Sheet sheet = wb.getSheetAt(0);
            FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
            for (org.apache.poi.ss.usermodel.Row r : sheet) {
                List<String> cells = new ArrayList<>();
                short last = r.getLastCellNum();
                for (int i = 0; i < Math.max(last, 0); i++) {
                    Cell c = r.getCell(i, org.apache.poi.ss.usermodel.Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    String v;
                    if (c == null) v = "";
                    else if (c.getCellType() == CellType.NUMERIC) {
                        // Numéros de téléphone saisis comme nombres : pas de notation scientifique.
                        double d = c.getNumericCellValue();
                        v = d == Math.rint(d) ? String.valueOf((long) d) : fmt.formatCellValue(c, eval);
                    } else v = fmt.formatCellValue(c, eval);
                    cells.add(v.trim());
                }
                rows.add(new Row(r.getRowNum() + 1, cells));
            }
        }
        return rows;
    }

    private static List<Row> parseCsv(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) text = text.substring(1);
        String[] lines = text.split("\\r?\\n", -1);
        char sep = detectSeparator(lines.length > 0 ? lines[0] : "");
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].isEmpty() && i == lines.length - 1) break;
            rows.add(new Row(i + 1, splitCsvLine(lines[i], sep)));
        }
        return rows;
    }

    private static char detectSeparator(String header) {
        int semi = header.length() - header.replace(";", "").length();
        int comma = header.length() - header.replace(",", "").length();
        int tab = header.length() - header.replace("\t", "").length();
        if (tab > semi && tab > comma) return '\t';
        return semi >= comma ? ';' : ',';
    }

    static List<String> splitCsvLine(String line, char sep) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (ch == '"') quoted = false;
                else cur.append(ch);
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == sep) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        out.add(cur.toString().trim());
        return out;
    }

    /** "Prénom(s)" -> "prenoms" : minuscules, sans accents ni ponctuation. */
    public static String normalizeHeader(String h) {
        if (h == null) return "";
        String n = Normalizer.normalize(h, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }
}

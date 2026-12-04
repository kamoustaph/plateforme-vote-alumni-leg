package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class SpreadsheetParserTest {

    @Test
    void csvWithSemicolonQuotesAndBom() {
        String csv = "﻿Prénom(s);Nom;Numéro WhatsApp;Adresse e-mail\r\n\"Awa; Marie\";NDIAYE;771234567;awa@x.sn\r\n";
        List<SpreadsheetParser.Row> rows = SpreadsheetParser.parse("liste.csv", csv.getBytes(StandardCharsets.UTF_8));
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get(0)).isEqualTo("Prénom(s)");
        assertThat(rows.get(1).cells()).containsExactly("Awa; Marie", "NDIAYE", "771234567", "awa@x.sn");
        assertThat(rows.get(1).lineNumber()).isEqualTo(2);
    }

    @Test
    void csvWithComma() {
        List<SpreadsheetParser.Row> rows = SpreadsheetParser.parse("l.csv", "a,b,c\n1,2,3".getBytes(StandardCharsets.UTF_8));
        assertThat(rows.get(1).cells()).containsExactly("1", "2", "3");
    }

    @Test
    void headerNormalization() {
        assertThat(SpreadsheetParser.normalizeHeader("Prénom(s)")).isEqualTo("prenoms");
        assertThat(SpreadsheetParser.normalizeHeader("Adresse e-mail")).isEqualTo("adresseemail");
        assertThat(SpreadsheetParser.normalizeHeader("Numéro WhatsApp")).isEqualTo("numerowhatsapp");
    }
}

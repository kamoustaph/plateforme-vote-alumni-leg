package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ContactNormalizerTest {

    @ParameterizedTest
    @CsvSource({
            "'77 123 45 67', +221771234567",
            "'771234567', +221771234567",
            "'771234567.0', +221771234567",
            "'+221 77 123 45 67', +221771234567",
            "'00221771234567', +221771234567",
            "'221771234567', +221771234567",
            "'33 812 34 56', +221338123456",
            "'+33 6 12 34 56 78', +33612345678",
            "'0033612345678', +33612345678",
            "'(+1) 202-555-0143', +12025550143"
    })
    void phones(String raw, String expected) {
        assertThat(ContactNormalizer.normalizePhone(raw)).isEqualTo(expected);
    }

    @Test
    void invalidPhones() {
        assertThatThrownBy(() -> ContactNormalizer.normalizePhone("12345")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ContactNormalizer.normalizePhone("0612345678")).isInstanceOf(ApiException.class);
        assertThat(ContactNormalizer.normalizePhone("  ")).isNull();
    }

    @Test
    void emails() {
        assertThat(ContactNormalizer.normalizeEmail("  Awa.Ndiaye@Gmail.COM ")).isEqualTo("awa.ndiaye@gmail.com");
        assertThat(ContactNormalizer.normalizeEmail("")).isNull();
        assertThatThrownBy(() -> ContactNormalizer.normalizeEmail("awa@gmail")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ContactNormalizer.normalizeEmail("awa gmail.com")).isInstanceOf(ApiException.class);
    }

    @Test
    void emailRules() {
        for (String ok : new String[] {"a@b.sn", "a.b+vote@sous.domaine.org", "awa@exemple.co.uk"}) {
            assertThat(ContactNormalizer.isEmail(ok)).as(ok).isTrue();
        }
        for (String ko : new String[] {"@b.sn", "a@b", "a@b.c", "a@.sn", "a@@b.sn", "a@b@c.sn", "a b@c.sn", "a@b.sn ", "a@b.sn."}) {
            assertThat(ContactNormalizer.isEmail(ko)).as(ko).isFalse();
        }
    }

    @Test
    void emailCheckIsLinear() {
        String piege = "a".repeat(200_000) + "@" + ".".repeat(200_000);
        long t = System.nanoTime();
        assertThat(ContactNormalizer.isEmail(piege)).isFalse();
        assertThat((System.nanoTime() - t) / 1_000_000).isLessThan(500);
    }

    @Test
    void masking() {
        assertThat(ContactNormalizer.mask("awa@gmail.com")).isEqualTo("a***@gmail.com");
        assertThat(ContactNormalizer.mask("+221771234567")).startsWith("+221").endsWith("4567");
    }
}

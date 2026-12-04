package sn.alumnileg.vote.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalisation des contacts de la liste électorale.
 * Les numéros sénégalais à 9 chiffres (7X XXX XX XX ou 3X XXX XX XX) reçoivent l'indicatif +221.
 * Les numéros de la diaspora doivent être saisis avec leur indicatif (+33..., 0033...).
 */
public final class ContactNormalizer {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    private ContactNormalizer() { }

    public static String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String e = raw.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(e).matches() || e.length() > 190) {
            throw ApiException.badRequest("INVALID_EMAIL", "Adresse e-mail invalide : " + raw.trim());
        }
        return e;
    }

    public static String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.trim();
        // Les tableurs transforment parfois les numéros en nombres : "771234567.0"
        if (s.matches("\\d+\\.0+")) s = s.substring(0, s.indexOf('.'));
        s = s.replaceAll("[\\s().\\-/]", "");
        boolean international = s.startsWith("+") || s.startsWith("00");
        String digits = s.replaceAll("[^0-9]", "");
        if (s.startsWith("00")) digits = digits.substring(2);
        String result;
        if (international) {
            result = "+" + digits;
        } else if (digits.length() == 9 && (digits.startsWith("7") || digits.startsWith("3"))) {
            result = "+221" + digits;
        } else if (digits.length() == 12 && digits.startsWith("221")) {
            result = "+" + digits;
        } else {
            throw ApiException.badRequest("INVALID_PHONE",
                    "Numéro WhatsApp invalide : " + raw.trim()
                            + " (hors Sénégal, commencez par + et l'indicatif, ex. +33 7 12 34 56 78)");
        }
        if (result.length() < 9 || result.length() > 16) {
            throw ApiException.badRequest("INVALID_PHONE", "Numéro WhatsApp invalide : " + raw.trim());
        }
        return result;
    }

    public static boolean looksLikeEmail(String identifier) {
        return identifier != null && identifier.contains("@");
    }

    /** Masque un contact pour l'affichage à l'électeur (ex. a***@gmail.com, +221 ** *** 45 67). */
    public static String mask(String contact) {
        if (contact == null) return "";
        if (contact.contains("@")) {
            int at = contact.indexOf('@');
            return contact.charAt(0) + "***" + contact.substring(at);
        }
        int n = contact.length();
        return contact.substring(0, Math.min(4, n)) + " ••• •• " + contact.substring(Math.max(n - 4, 0));
    }
}

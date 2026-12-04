package sn.alumnileg.vote.service.export;

import java.awt.Color;

/** Couleurs reprises du logo du Réseau et du cahier des charges. */
public final class Brand {

    private Brand() { }

    /** Bleu marine de l'anneau du logo. */
    public static final Color NAVY = new Color(0x00, 0x20, 0x60);
    /** Bleu des titres. */
    public static final Color BLUE = new Color(0x01, 0x2C, 0x82);
    /** Rouge du filet d'en-tête (drapeau). */
    public static final Color RED = new Color(0xD0, 0x10, 0x18);
    /** Vert du drapeau. */
    public static final Color GREEN = new Color(0x00, 0x70, 0x38);
    /** Jaune du drapeau. */
    public static final Color YELLOW = new Color(0xF8, 0xE0, 0x00);
    /** Bleu très clair du fond du logo. */
    public static final Color SKY = new Color(0xE8, 0xF1, 0xF8);

    public static String hex(Color c) {
        return String.format("%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }
}

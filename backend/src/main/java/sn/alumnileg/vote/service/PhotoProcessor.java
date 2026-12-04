package sn.alumnileg.vote.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Normalisation des photos des candidat(e)s (cahier des charges §3) :
 * format carré (recadrage centré), même taille pour tous, JPEG léger (bien moins de 300 Ko).
 */
public final class PhotoProcessor {

    public static final int SIZE = 400;
    public static final int MAX_OUTPUT_BYTES = 300 * 1024;
    public static final int MAX_INPUT_BYTES = 10 * 1024 * 1024;

    private PhotoProcessor() { }

    public static byte[] toSquareJpeg(byte[] input) {
        if (input == null || input.length == 0) throw ApiException.badRequest("INVALID_PHOTO", "Photo manquante.");
        if (input.length > MAX_INPUT_BYTES) throw ApiException.badRequest("INVALID_PHOTO", "Photo trop volumineuse (10 Mo maximum).");
        BufferedImage src;
        try {
            src = ImageIO.read(new ByteArrayInputStream(input));
        } catch (IOException e) {
            src = null;
        }
        if (src == null) {
            throw ApiException.badRequest("INVALID_PHOTO", "Format d'image non reconnu. Utilisez une photo JPEG ou PNG.");
        }
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2;
        // Recadrage légèrement vers le haut pour les portraits (le visage est en haut de l'image).
        int y = src.getHeight() > src.getWidth() ? (int) ((src.getHeight() - side) * 0.3) : (src.getHeight() - side) / 2;
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, SIZE, SIZE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        g.dispose();
        for (float q : new float[] {0.85f, 0.75f, 0.6f, 0.45f}) {
            byte[] jpeg = writeJpeg(out, q);
            if (jpeg.length <= MAX_OUTPUT_BYTES) return jpeg;
        }
        throw ApiException.badRequest("INVALID_PHOTO", "Impossible de réduire la photo sous 300 Ko.");
    }

    private static byte[] writeJpeg(BufferedImage img, float quality) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            p.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(img, null, null), p);
            } finally {
                writer.dispose();
            }
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

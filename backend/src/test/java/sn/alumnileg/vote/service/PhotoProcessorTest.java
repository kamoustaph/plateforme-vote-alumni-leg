package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

public class PhotoProcessorTest {

    public static byte[] noisyPng(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random r = new Random(42);
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) img.setRGB(x, y, r.nextInt(0xFFFFFF));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void portraitBecomesLightSquareJpeg() throws Exception {
        byte[] src = noisyPng(1200, 1800); // bruit aléatoire : pire cas pour la compression
        assertThat(src.length).isGreaterThan(300 * 1024);
        byte[] out = PhotoProcessor.toSquareJpeg(src);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(out));
        assertThat(img.getWidth()).isEqualTo(PhotoProcessor.SIZE);
        assertThat(img.getHeight()).isEqualTo(PhotoProcessor.SIZE);
        assertThat(out.length).isLessThan(300 * 1024);
        assertThat(out[0] & 0xFF).isEqualTo(0xFF);
        assertThat(out[1] & 0xFF).isEqualTo(0xD8); // signature JPEG
    }

    @Test
    void landscapeAlsoSquare() throws Exception {
        byte[] out = PhotoProcessor.toSquareJpeg(noisyPng(640, 200));
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(out));
        assertThat(img.getWidth()).isEqualTo(img.getHeight());
    }

    @Test
    void rejectsNonImages() {
        assertThatThrownBy(() -> PhotoProcessor.toSquareJpeg("pas une image".getBytes()))
                .isInstanceOf(ApiException.class).hasMessageContaining("Format d'image");
        assertThatThrownBy(() -> PhotoProcessor.toSquareJpeg(new byte[0])).isInstanceOf(ApiException.class);
    }
}

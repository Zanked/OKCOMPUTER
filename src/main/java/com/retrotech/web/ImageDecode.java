package com.retrotech.web;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Картинки страниц: PNG, JPEG, GIF, BMP через ImageIO, WebP — встроенным декодером (TwelveMonkeys). */
public final class ImageDecode {
    public static BufferedImage decode(byte[] b) throws Exception {
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            ImageReader r = new com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi().createReaderInstance();
            try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
                r.setInput(in);
                return r.read(0);
            } finally {
                r.dispose();
            }
        }
        return ImageIO.read(new ByteArrayInputStream(b));
    }

    private ImageDecode() {}
}

package com.neonandwood.studio;

import com.neonandwood.studio.Design.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Дизайн ↔ байты (мир, сеть) и строка «VS1…» (отправить другу). Испорченные данные дают null, а не ошибку. */
public final class SignCode {
    public static final int MAX_BYTES = 30_000;
    private static final int VERSION = 1, MAX_RAW = 400_000;
    private static final String PREFIX = "VS1:";
    public static final Design EMPTY = new Design(1, 1, List.of());

    public static byte[] encode(Design d) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Deflater def = new Deflater(Deflater.BEST_COMPRESSION);
        try (DataOutputStream o = new DataOutputStream(new DeflaterOutputStream(bytes, def))) {
            o.writeByte(VERSION);
            o.writeByte(d.w());
            o.writeByte(d.h());
            o.writeByte(d.layers().size());
            for (Layer l : d.layers()) {
                switch (l) {
                    case Board b -> {
                        o.writeByte(0);
                        o.writeUTF(b.shape().name());
                        shorts(o, b.x(), b.y(), b.bw(), b.bh());
                        o.writeUTF(b.sprite().name());
                        o.writeInt(b.color());
                        o.writeUTF(b.edge().name());
                        o.writeInt(b.edgeColor());
                    }
                    case Text t -> {
                        o.writeByte(1);
                        o.writeUTF(t.font());
                        o.writeUTF(t.text());
                        shorts(o, t.x(), t.y(), t.size());
                        o.writeUTF(t.look().name());
                        o.writeInt(t.color());
                        o.writeInt(t.outline());
                        shorts(o, t.arc(), t.spacing(), t.maxW());
                        o.writeBoolean(t.vertical());
                        o.writeBoolean(t.rainbow());
                    }
                    case Icon i -> {
                        o.writeByte(2);
                        o.writeUTF(i.icon());
                        shorts(o, i.x(), i.y(), i.scale());
                    }
                    case Pixels p -> {
                        o.writeByte(3);
                        shorts(o, p.x(), p.y(), p.pw(), p.ph(), p.raise());
                        o.writeBoolean(p.glow());
                        o.writeByte(p.palette().length);
                        for (int c : p.palette()) o.writeInt(c);
                        o.write(p.data());
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            def.end();
        }
        return bytes.toByteArray();
    }

    private static void shorts(DataOutputStream o, int... v) throws IOException {
        for (int x : v) o.writeShort(x);
    }

    /** null — данные испорчены или от более новой версии. */
    public static Design decode(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return null;
        try (InflaterInputStream inf = new InflaterInputStream(new ByteArrayInputStream(data));
             DataInputStream in = new DataInputStream(new ByteArrayInputStream(inf.readNBytes(MAX_RAW)))) {
            if (in.readUnsignedByte() != VERSION) return null;
            int w = in.readUnsignedByte(), h = in.readUnsignedByte(), n = in.readUnsignedByte();
            if (n > Design.MAX_LAYERS) return null;
            List<Layer> layers = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                layers.add(switch (in.readUnsignedByte()) {
                    case 0 -> new Board(Shape.valueOf(in.readUTF()), in.readShort(), in.readShort(), in.readShort(), in.readShort(),
                            Sprite.valueOf(in.readUTF()), in.readInt(), Edge.valueOf(in.readUTF()), in.readInt());
                    case 1 -> {
                        String font = in.readUTF(), text = in.readUTF();
                        int x = in.readShort(), y = in.readShort(), size = in.readShort();
                        Look look = Look.valueOf(in.readUTF());
                        int color = in.readInt(), outline = in.readInt(), arc = in.readShort(), spacing = in.readShort(), maxW = in.readShort();
                        yield new Text(font, text, x, y, size, look, color, outline, arc, spacing, maxW, in.readBoolean(), in.readBoolean());
                    }
                    case 2 -> new Icon(in.readUTF(), in.readShort(), in.readShort(), in.readShort());
                    case 3 -> {
                        int x = in.readShort(), y = in.readShort(), pw = Design.clamp(in.readShort(), 1, 256), ph = Design.clamp(in.readShort(), 1, 192), raise = in.readShort();
                        boolean glow = in.readBoolean();
                        int[] pal = new int[Math.min(32, in.readUnsignedByte())];
                        for (int k = 0; k < pal.length; k++) pal[k] = in.readInt();
                        byte[] px = new byte[pw * ph];
                        in.readFully(px);
                        yield new Pixels(x, y, pw, ph, pal, px, raise, glow);
                    }
                    default -> throw new IOException("слой");
                });
            }
            return new Design(w, h, layers);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    public static Design decodeOrEmpty(byte[] data) {
        Design d = decode(data);
        return d == null ? EMPTY : d;
    }

    public static String toText(Design d) {
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(encode(d));
    }

    public static Design fromText(String s) {
        if (s == null) return null;
        s = s.strip();
        if (!s.startsWith(PREFIX) || s.length() > MAX_BYTES * 2) return null;
        try {
            return decode(Base64.getUrlDecoder().decode(s.substring(PREFIX.length())));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private SignCode() {}
}

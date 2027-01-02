package com.neonandwood.client.studio;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.neonandwood.NeonAndWood;
import com.neonandwood.studio.Canvas;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.Painter;
import com.neonandwood.studio.SignIcons;
import com.neonandwood.studio.Sprite;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Плоская картинка вывески для меню: те же пиксели, что в мире. Видеопамять освобождает close(). */
final class SignPicture implements AutoCloseable {
    private static int counter;

    /** Фактуры, прочитанные один раз на открытие меню. */
    static final class Textures implements AutoCloseable {
        private final Map<Sprite, NativeImage> images = new EnumMap<>(Sprite.class);

        Textures() {
            for (Sprite s : Sprite.values()) {
                ResourceLocation at = SignMeshes.id(s).withPath(p -> "textures/" + p + ".png");
                try (InputStream in = Minecraft.getInstance().getResourceManager().open(at)) {
                    images.put(s, NativeImage.read(in));
                } catch (IOException e) {
                    com.mojang.logging.LogUtils.getLogger().warn("Нет фактуры вывески {}", at);
                }
            }
        }

        private int abgr(Canvas.Surface f, int x, int y) {
            NativeImage im = images.get(f.sprite());
            if (im == null) return 0xFF000000 | (f.rgb() & 255) << 16 | f.rgb() & 0xFF00 | f.rgb() >> 16 & 255;
            if (f.sprite() == Sprite.ICONS) {
                int u = Math.max(0, Math.min(31, (x - f.iconX()) / f.scale())), v = Math.max(0, Math.min(31, (y - f.iconY()) / f.scale()));
                return im.getPixelRGBA((f.icon() % SignIcons.PER_ROW * 32 + u) % im.getWidth(), (f.icon() / SignIcons.PER_ROW * 32 + v) % im.getHeight()) | 0xFF000000;
            }
            int t = im.getPixelRGBA(x & 31, y & 31), c = f.rgb();
            int r = (t & 255) * (c >> 16 & 255) / 255, g = (t >> 8 & 255) * (c >> 8 & 255) / 255, b = (t >> 16 & 255) * (c & 255) / 255;
            return 0xFF000000 | b << 16 | g << 8 | r;
        }

        @Override
        public void close() {
            images.values().forEach(NativeImage::close);
            images.clear();
        }
    }

    final int w, h;
    private final ResourceLocation id;

    SignPicture(Textures tex, Design d, boolean lit) {
        Canvas c = Painter.paint(d, lit);
        w = c.w;
        h = c.h;
        NativeImage im = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) im.setPixelRGBA(x, y, c.z(x, y) == 0 ? 0 : tex.abgr(c.at(x, y), x, y));
        id = ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "studio_picture_" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(im));
    }

    void draw(GuiGraphics g, float x, float y, float scale) {
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.blit(id, 0, 0, w, h, 0F, 0F, w, h, w, h);
        g.pose().popPose();
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}

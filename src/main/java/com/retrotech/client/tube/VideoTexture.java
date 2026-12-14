package com.retrotech.client.tube;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.retrotech.tube.Player;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

/**
 * Текстура кадра видео: кадр (RGBA) заливается прямо в уже созданную текстуру (glTexSubImage2D), без
 * промежуточных картинок и выделения памяти на каждый кадр. Сглаживание линейное — видео не пиксельное.
 */
final class VideoTexture extends AbstractTexture {
    private int w, h;
    private Player.VideoFrame last;
    private long lastPts = Long.MIN_VALUE;

    void upload(Player.VideoFrame f) {
        RenderSystem.assertOnRenderThread();
        if (f == last && f.ptsUs == lastPts) return;     // кадры переиспользуются, поэтому сравниваем и время
        last = f;
        lastPts = f.ptsUs;
        if (f.w != w || f.h != h) {
            w = f.w;
            h = f.h;
            TextureUtil.prepareImage(getId(), 0, w, h);
            setFilter(true, false);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        bind();
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GlStateManager._texSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, f.w, f.h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MemoryUtil.memAddress(f.rgba));
    }

    int width() {
        return w;
    }

    int height() {
        return h;
    }

    @Override
    public void load(ResourceManager manager) {}
}

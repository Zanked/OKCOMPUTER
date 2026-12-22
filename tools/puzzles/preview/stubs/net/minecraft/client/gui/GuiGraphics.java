package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;

/** Холст вместо экрана игры: пиксели в памяти. */
public class GuiGraphics {
    public final int w, h;
    public final int[] px;
    public int quads, texts;
    private final PoseStack pose = new PoseStack();

    public GuiGraphics(int w, int h) {
        this.w = w;
        this.h = h;
        px = new int[w * h];
    }

    public PoseStack pose() {
        return pose;
    }

    public void flush() {}
}

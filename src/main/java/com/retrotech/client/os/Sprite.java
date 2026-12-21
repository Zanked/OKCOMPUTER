package com.retrotech.client.os;

import net.minecraft.resources.ResourceLocation;

/** Участок атласа ParanoidOS (в пикселях) или, если задан tex, — квадратной картинки аддона size x size. */
public record Sprite(int u, int v, int w, int h, ResourceLocation tex, int size) {
    public Sprite(int u, int v, int w, int h) {
        this(u, v, w, h, null, 0);
    }
}

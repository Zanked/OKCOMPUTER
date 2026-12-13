package com.retrotech.client.os;

/** Участок атласа Lagoon OS (пиксели текстуры 256x256); border > 0 — растягиваемая 9-slice рамка. */
public record Sprite(int u, int v, int w, int h, int border) {}

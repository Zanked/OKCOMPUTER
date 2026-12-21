package com.retrotech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.retrotech.RetroTech;
import com.retrotech.entity.CourierCat;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class CourierRenderer extends MobRenderer<CourierCat, CourierModel> {
    private static final String[] SHOPS = {"food", "tools", "games"}, FURS = {"ginger", "grey", "cream", "tuxedo"};
    private static final ResourceLocation[][] TEXTURES = new ResourceLocation[3][4];
    static {
        for (int s = 0; s < 3; s++)
            for (int f = 0; f < 4; f++)
                TEXTURES[s][f] = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/entity/courier_" + SHOPS[s] + "_" + FURS[f] + ".png");
    }
    /** Сетка в 1/32 блока + котик чуть меньше блока ростом. */
    private static final float SCALE = 0.5F * 0.86F;

    public CourierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CourierModel(ctx.bakeLayer(CourierModel.LAYER)), 0.32F);
    }

    @Override
    public ResourceLocation getTextureLocation(CourierCat cat) {
        return TEXTURES[Math.min(2, cat.shop())][cat.fur()];
    }

    @Override
    protected void scale(CourierCat cat, PoseStack pose, float partialTick) {
        pose.scale(SCALE, SCALE, SCALE);
    }
}

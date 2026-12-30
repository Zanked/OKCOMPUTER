package com.garage.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Пустая рука вместо предмета, пока игрок держит пистолет колонки. */
@Mixin(ItemInHandRenderer.class)
public interface HandInvoker {
    @Invoker("renderArmWithItem")
    void garage$arm(AbstractClientPlayer p, float pt, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose, MultiBufferSource buf, int light);
}

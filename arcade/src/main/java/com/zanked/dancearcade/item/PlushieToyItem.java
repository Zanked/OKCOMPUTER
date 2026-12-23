package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.RetroToysAnimState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

public class PlushieToyItem extends Item {
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.00f, 0.88f, 0.36f), 0.90f);
    public final int variant;

    public PlushieToyItem(Properties properties, int variant) {
        super(variant == 8 ? properties.stacksTo(1).rarity(Rarity.EPIC) : properties.stacksTo(1));
        this.variant = variant;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }
    @Override public boolean isFoil(ItemStack stack) { return false; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (level.isClientSide) {
            RetroToysAnimState.triggerPlushSquish(hand);
        } else {
            float pitch = (variant == 8) ? 1.18f : (0.94f + level.random.nextFloat() * 0.14f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.PLUSH_SQUEAK.get(), SoundSource.PLAYERS, 0.74f, pitch);
            if (level instanceof ServerLevel sl) {
                Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.14, 0);
                Vec3 far = player.getLookAngle().scale(1.3);   // не вплотную к глазам: сердечко закрывало весь экран
                sl.sendParticles(ParticleTypes.HEART, p.x + far.x, p.y + far.y, p.z + far.z, variant == 8 ? 4 : 2, 0.14, 0.10, 0.14, 0.02);
                if (variant == 8) {
                    sl.sendParticles(GOLD_SPARK, p.x, p.y + 0.04, p.z, 6, 0.16, 0.12, 0.16, 0.02);
                }
            }
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (variant == 8) {
            tooltip.add(Component.translatable("tooltip.dancearcade.jackpot_plush"));
        }
        tooltip.add(Component.translatable("tooltip.dancearcade.fidget_hint"));
    }
}

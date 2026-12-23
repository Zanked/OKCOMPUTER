package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.RetroToysAnimState;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class WaterRingGameItem extends Item {
    public WaterRingGameItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                RetroToysAnimState.resetWaterRings();
            } else {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.WATER_GAME_JET.get(), SoundSource.PLAYERS, 0.72f, 0.85f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        player.startUsingItem(hand);
        if (level.isClientSide) {
            RetroToysAnimState.triggerWaterJet(hand);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.WATER_GAME_JET.get(), SoundSource.PLAYERS, 0.80f, 0.94f + level.random.nextFloat() * 0.12f);
            spawnBubbles(level, player, 3);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (!(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used > 0 && used % 7 == 0) {
            if (level.isClientSide) {
                RetroToysAnimState.triggerWaterJet(player.getUsedItemHand());
            } else {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.WATER_GAME_JET.get(), SoundSource.PLAYERS, 0.68f, 0.94f + level.random.nextFloat() * 0.14f);
                spawnBubbles(level, player, 2);
            }
        }
    }

    private static void spawnBubbles(Level level, Player player, int count) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.16, 0);
        sl.sendParticles(ParticleTypes.BUBBLE_POP, p.x, p.y, p.z, count, 0.12, 0.10, 0.12, 0.02);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.water_game_hint"));
    }
}

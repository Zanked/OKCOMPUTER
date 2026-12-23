package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.RetroToysAnimState;
import net.minecraft.core.particles.DustParticleOptions;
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
import org.joml.Vector3f;

import java.util.List;

public class KineticSandItem extends Item {
    private static final DustParticleOptions[] SAND_DUST = {
            new DustParticleOptions(new Vector3f(0.97f, 0.65f, 0.78f), 0.85f),
            new DustParticleOptions(new Vector3f(0.99f, 0.89f, 0.56f), 0.85f),
            new DustParticleOptions(new Vector3f(0.58f, 0.92f, 0.81f), 0.85f),
            new DustParticleOptions(new Vector3f(0.78f, 0.67f, 0.97f), 0.85f)
    };

    public KineticSandItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (level.isClientSide) {
            RetroToysAnimState.triggerSandCut(hand);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.KINETIC_SAND_CUT.get(), SoundSource.PLAYERS, 0.85f, 0.94f + level.random.nextFloat() * 0.12f);
            spawnSand(level, player, 6);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used > 0 && used % 11 == 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.KINETIC_SAND_CUT.get(), SoundSource.PLAYERS, 0.76f, 0.93f + level.random.nextFloat() * 0.14f);
            spawnSand(level, player, 4);
        }
    }

    private static void spawnSand(Level level, Player player, int count) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.18, 0);
        sl.sendParticles(SAND_DUST[level.random.nextInt(SAND_DUST.length)], p.x, p.y, p.z, count, 0.14, 0.10, 0.14, 0.02);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.kinetic_sand_hint"));
    }
}

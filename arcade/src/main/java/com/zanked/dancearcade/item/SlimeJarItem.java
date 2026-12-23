package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.SweetToysAnimState;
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

public class SlimeJarItem extends Item {
    private static final DustParticleOptions LAVENDER_DUST = new DustParticleOptions(new Vector3f(0.76f, 0.52f, 0.98f), 0.85f);
    private static final DustParticleOptions STAR_DUST = new DustParticleOptions(new Vector3f(1.00f, 0.90f, 0.36f), 0.75f);

    public SlimeJarItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (level.isClientSide) {
            SweetToysAnimState.triggerSlimePull(hand);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.SLIME_JAR_OPEN.get(), SoundSource.PLAYERS, 0.82f, 0.95f + level.random.nextFloat() * 0.12f);
            spawnSparkles(level, player, 5);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used >= 6 && (used - 6) % 11 == 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.SLIME_JAR_STRETCH.get(), SoundSource.PLAYERS, 0.76f, 0.94f + level.random.nextFloat() * 0.14f);
            spawnSparkles(level, player, 3);
        }
    }

    private static void spawnSparkles(Level level, Player player, int count) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.16, 0);
        sl.sendParticles(LAVENDER_DUST, p.x, p.y, p.z, count, 0.14, 0.10, 0.14, 0.02);
        if (level.random.nextFloat() < 0.55f) {
            sl.sendParticles(STAR_DUST, p.x, p.y + 0.04, p.z, 2, 0.12, 0.10, 0.12, 0.02);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.slime_jar_hint"));
    }
}

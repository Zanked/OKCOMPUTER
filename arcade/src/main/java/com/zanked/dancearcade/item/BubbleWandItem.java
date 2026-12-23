package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.entity.SoapBubbleEntity;
import net.minecraft.network.chat.Component;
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

public class BubbleWandItem extends Item {
    public final int variant; // 0=Pink Seahorse, 1=Mint Starfish, 2=Yellow Crab, 3=Blue Jellyfish

    public BubbleWandItem(Properties properties, int variant) {
        super(properties.stacksTo(1));
        this.variant = variant;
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
        if (!level.isClientSide) {
            spawnBubbles(level, player, 2);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.BUBBLE_BLOW.get(), SoundSource.PLAYERS, 0.55f, 0.95f + level.random.nextFloat() * 0.2f);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used > 0 && used % 5 == 0) {
            spawnBubbles(level, player, 1);
            if (used % 10 == 0) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.BUBBLE_BLOW.get(), SoundSource.PLAYERS, 0.42f, 0.92f + level.random.nextFloat() * 0.25f);
            }
        }
    }

    private void spawnBubbles(Level level, Player player, int count) {
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() > 1e-4) right = right.normalize();
        Vec3 origin = player.getEyePosition().add(look.scale(0.65)).add(0, -0.10, 0);

        for (int i = 0; i < count; i++) {
            double rx = (level.random.nextDouble() - 0.5) * 0.22;
            double ry = (level.random.nextDouble() - 0.5) * 0.14;
            double rz = (level.random.nextDouble() - 0.5) * 0.22;
            Vec3 spawnPos = origin.add(right.scale(rx)).add(0, ry, 0);
            Vec3 vel = look.scale(0.16 + level.random.nextDouble() * 0.08)
                    .add(rx * 0.18, 0.04 + level.random.nextDouble() * 0.04, rz * 0.18);
            float size = 0.15f + level.random.nextFloat() * 0.17f;
            SoapBubbleEntity bubble = SoapBubbleEntity.create(level, spawnPos, vel, size, this.variant);
            level.addFreshEntity(bubble);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.bubble_hint"));
    }
}

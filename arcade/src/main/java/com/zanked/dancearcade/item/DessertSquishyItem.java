package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.RetroToysAnimState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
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

public class DessertSquishyItem extends Item {
    public enum DessertType {
        MACARON_VANILLA(0, new Vector3f(0.96f, 0.88f, 0.77f)),
        MACARON_MATCHA(1,  new Vector3f(0.65f, 0.84f, 0.43f)),
        MACARON_STRAWBERRY(2, new Vector3f(0.97f, 0.64f, 0.76f)),
        OREO(3,            new Vector3f(0.28f, 0.20f, 0.18f)),
        CHEESE(4,          new Vector3f(1.00f, 0.89f, 0.24f));

        public final int id;
        public final DustParticleOptions dust;

        DessertType(int id, Vector3f rgb) {
            this.id = id;
            this.dust = new DustParticleOptions(rgb, 0.85f);
        }
    }

    public final DessertType dessertType;

    public DessertSquishyItem(DessertType dessertType, Properties properties) {
        super(properties.stacksTo(1));
        this.dessertType = dessertType;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    private SoundEvent getSquishSound() {
        return switch (dessertType) {
            case OREO   -> DanceArcadeMod.FIDGET_CHOCOLATE.get();
            case CHEESE -> DanceArcadeMod.FIDGET_BUTTER.get();
            default     -> DanceArcadeMod.FIDGET_SQUISH.get();
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (level.isClientSide) {
            RetroToysAnimState.triggerDessertPress(hand);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), getSquishSound(), SoundSource.PLAYERS, 0.86f, 0.94f + level.random.nextFloat() * 0.14f);
            spawnDust(level, player, 4);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used > 0 && used % 10 == 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), getSquishSound(), SoundSource.PLAYERS, 0.72f, 0.92f + level.random.nextFloat() * 0.16f);
            spawnDust(level, player, 2);
        }
    }

    private void spawnDust(Level level, Player player, int count) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.18, 0);
        sl.sendParticles(dessertType.dust, p.x, p.y, p.z, count, 0.14, 0.10, 0.14, 0.02);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.fidget_hint"));
    }
}

package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.FidgetAnimState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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

public class FidgetToyItem extends Item {
    public enum FidgetType {
        MESH_SLIME(new Vector3f(0.42f, 0.82f, 1.00f)),
        POP_IT(new Vector3f(0.84f, 0.64f, 1.00f)),
        TABA_PAW(new Vector3f(1.00f, 0.68f, 0.82f)),
        BUTTER_SQUISHY(new Vector3f(1.00f, 0.86f, 0.25f)),
        CHOCOLATE_SQUISHY(new Vector3f(0.50f, 0.30f, 0.22f));

        public final DustParticleOptions dust;

        FidgetType(Vector3f rgb) {
            this.dust = new DustParticleOptions(rgb, 0.85f);
        }
    }

    public final FidgetType fidgetType;

    public FidgetToyItem(Properties properties, FidgetType fidgetType) {
        super(properties.stacksTo(1));
        this.fidgetType = fidgetType;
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
            FidgetAnimState.triggerPress(hand, fidgetType);
        } else {
            performAction(level, player, stack, true);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (!(entity instanceof Player player)) return;
        int usedTicks = getUseDuration(stack, entity) - remainingUseDuration;
        if (usedTicks <= 0) return;

        if (fidgetType == FidgetType.POP_IT) {
            if (usedTicks % 4 == 0) {
                if (level.isClientSide) {
                    FidgetAnimState.triggerPress(player.getUsedItemHand(), fidgetType);
                } else {
                    performAction(level, player, stack, false);
                }
            }
        } else {
            // Unhurried, cozy ASMR breathing cadence while squeezing
            int interval = (fidgetType == FidgetType.BUTTER_SQUISHY || fidgetType == FidgetType.CHOCOLATE_SQUISHY) ? 10 : 9;
            if (!level.isClientSide && usedTicks % interval == 0) {
                spawnHandParticles(level, player, 2);
                float pitch = 0.93f + level.random.nextFloat() * 0.11f;
                level.playSound(null, player.getX(), player.getY(), player.getZ(), getSquishSound(), SoundSource.PLAYERS, 0.68f, pitch);
            }
        }
    }

    private void performAction(Level level, Player player, ItemStack stack, boolean initialClick) {
        if (fidgetType == FidgetType.POP_IT) {
            int mask = stack.getOrDefault(DanceArcadeMod.POP_MASK.get(), 0);
            int nextBit = -1;
            for (int i = 0; i < 16; i++) {
                if ((mask & (1 << i)) == 0) {
                    nextBit = i;
                    break;
                }
            }
            if (nextBit == -1) {
                stack.set(DanceArcadeMod.POP_MASK.get(), 0);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.FIDGET_POP.get(), SoundSource.PLAYERS, 0.85f, 1.04f);
                spawnHandParticles(level, player, 8);
                if (level instanceof ServerLevel sl) {
                    Vec3 p = handPos(player);
                    Vec3 far = player.getLookAngle().scale(1.3);   // не вплотную к глазам: сердечко закрывало весь экран
                    sl.sendParticles(ParticleTypes.HEART, p.x + far.x, p.y + far.y, p.z + far.z, 3, 0.15, 0.12, 0.15, 0.02);
                }
            } else {
                mask |= (1 << nextBit);
                int count = Integer.bitCount(mask);
                if (count >= 16) {
                    stack.set(DanceArcadeMod.POP_MASK.get(), 0);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.FIDGET_POP.get(), SoundSource.PLAYERS, 0.90f, 1.08f);
                    spawnHandParticles(level, player, 9);
                    if (level instanceof ServerLevel sl) {
                        Vec3 p = handPos(player);
                        sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 5, 0.18, 0.14, 0.18, 0.03);
                    }
                } else {
                    stack.set(DanceArcadeMod.POP_MASK.get(), mask);
                    float pitch = 0.88f + (count % 4) * 0.04f + level.random.nextFloat() * 0.04f;
                    level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.FIDGET_POP.get(), SoundSource.PLAYERS, 0.85f, pitch);
                    spawnHandParticles(level, player, 3);
                }
            }
        } else {
            float pitch = 0.93f + level.random.nextFloat() * 0.11f;
            level.playSound(null, player.getX(), player.getY(), player.getZ(), getSquishSound(), SoundSource.PLAYERS, 0.86f, pitch);
            spawnHandParticles(level, player, initialClick ? 5 : 2);
            if ((fidgetType == FidgetType.TABA_PAW || fidgetType == FidgetType.CHOCOLATE_SQUISHY)
                    && level.random.nextFloat() < 0.28f && level instanceof ServerLevel sl) {
                Vec3 p = handPos(player);
                Vec3 far = player.getLookAngle().scale(1.3);   // не вплотную к глазам: сердечко закрывало весь экран
                sl.sendParticles(ParticleTypes.HEART, p.x + far.x, p.y + far.y, p.z + far.z, 1, 0.12, 0.10, 0.12, 0.01);
            }
        }
    }

    private SoundEvent getSquishSound() {
        return switch (fidgetType) {
            case MESH_SLIME -> DanceArcadeMod.FIDGET_SLIME.get();
            case POP_IT -> DanceArcadeMod.FIDGET_POP.get();
            case TABA_PAW -> DanceArcadeMod.FIDGET_SQUISH.get();
            case BUTTER_SQUISHY -> DanceArcadeMod.FIDGET_BUTTER.get();
            case CHOCOLATE_SQUISHY -> DanceArcadeMod.FIDGET_CHOCOLATE.get();
        };
    }

    private static Vec3 handPos(Player player) {
        Vec3 look = player.getLookAngle();
        return player.getEyePosition().add(look.scale(0.55)).add(0, -0.18, 0);
    }

    private void spawnHandParticles(Level level, Player player, int count) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = handPos(player);
        sl.sendParticles(fidgetType.dust, p.x, p.y, p.z, count, 0.14, 0.10, 0.14, 0.02);
    }

    /** Счётчик внутри предмета меняется на каждое нажатие — рука из-за этого больше не «перехватывает» игрушку заново. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(oldStack.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (fidgetType == FidgetType.POP_IT) {
            int count = Integer.bitCount(stack.getOrDefault(DanceArcadeMod.POP_MASK.get(), 0));
            tooltip.add(Component.translatable("tooltip.dancearcade.popit_hint", count));
        } else {
            tooltip.add(Component.translatable("tooltip.dancearcade.fidget_hint"));
        }
    }
}

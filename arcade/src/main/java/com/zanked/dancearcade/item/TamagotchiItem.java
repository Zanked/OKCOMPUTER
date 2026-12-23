package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.SweetToysAnimState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Packed TAMA_DATA integer layout:
 *   bits 0..1 : selected button / mode (0=Feed, 1=Play, 2=Pet)
 *   bits 2..7 : happiness / care level (0..63)
 *
 * Variants: 0=Sky Blue (Cat), 1=Sakura Pink (Bunny), 2=Lavender (Bear), 3=Mint (Frog), 4=Honey Lemon (Chick)
 */
public class TamagotchiItem extends Item {
    public final int variant;

    public TamagotchiItem(Properties properties, int variant) {
        super(properties.stacksTo(1));
        this.variant = variant;
    }

    public static int getMode(ItemStack stack) {
        return stack.getOrDefault(DanceArcadeMod.TAMA_DATA.get(), 0) & 3;
    }

    public static int getHearts(ItemStack stack) {
        return (stack.getOrDefault(DanceArcadeMod.TAMA_DATA.get(), 0) >> 2) & 63;
    }

    public static void setState(ItemStack stack, int mode, int hearts) {
        int m = Math.floorMod(mode, 3);
        int h = Math.max(0, Math.min(63, hearts));
        stack.set(DanceArcadeMod.TAMA_DATA.get(), (h << 2) | m);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int mode = getMode(stack);
        int hearts = getHearts(stack);

        if (player.isShiftKeyDown()) {
            int nextMode = (mode + 1) % 3;
            if (level.isClientSide) {
                SweetToysAnimState.triggerTamaButton(hand, nextMode, 1);
            } else {
                setState(stack, nextMode, hearts);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.TAMA_BEEP.get(), SoundSource.PLAYERS, 0.55f, 0.95f + nextMode * 0.14f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        int lcdPose = (mode == 0) ? 2 : 3;
        if (level.isClientSide) {
            SweetToysAnimState.triggerTamaButton(hand, mode, lcdPose);
        } else {
            int newHearts = Math.min(63, hearts + 1);
            setState(stack, mode, newHearts);
            boolean celebrate = (mode != 0) || (newHearts % 3 == 0);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    celebrate ? DanceArcadeMod.TAMA_HAPPY.get() : DanceArcadeMod.TAMA_BEEP.get(),
                    SoundSource.PLAYERS, 0.65f, 1.0f);

            if (level instanceof ServerLevel sl) {
                Vec3 p = player.getEyePosition().add(player.getLookAngle().scale(0.55)).add(0, -0.15, 0);
                Vec3 far = player.getLookAngle().scale(1.3);   // не вплотную к глазам: сердечко закрывало весь экран
                sl.sendParticles(mode == 1 ? ParticleTypes.NOTE : ParticleTypes.HEART, p.x + far.x, p.y + far.y, p.z + far.z, 3, 0.14, 0.12, 0.14, 0.02);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Счётчик внутри предмета меняется на каждое нажатие — рука из-за этого больше не «перехватывает» игрушку заново. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(oldStack.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int mode = getMode(stack);
        int hearts = getHearts(stack);
        String modeKey = switch (mode) {
            case 0 -> "tooltip.dancearcade.tama_mode_feed";
            case 1 -> "tooltip.dancearcade.tama_mode_play";
            default -> "tooltip.dancearcade.tama_mode_pet";
        };
        tooltip.add(Component.translatable("tooltip.dancearcade.tama_status", Component.translatable(modeKey), hearts));
    }
}

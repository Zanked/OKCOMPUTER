package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.client.RetroToysAnimState;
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

import java.util.List;

public class KeycapClickerItem extends Item {
    public final boolean isBlack;

    public KeycapClickerItem(Properties properties, boolean isBlack) {
        super(properties.stacksTo(1));
        this.isBlack = isBlack;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (level.isClientSide) {
            RetroToysAnimState.triggerKeycapClick(hand);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.KEYCAP_THOCK.get(), SoundSource.PLAYERS, 0.88f, 0.94f + level.random.nextFloat() * 0.12f);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (!(entity instanceof Player player)) return;
        int used = getUseDuration(stack, entity) - remainingUseDuration;
        if (used > 0 && used % 4 == 0) {
            if (level.isClientSide) {
                RetroToysAnimState.triggerKeycapClick(player.getUsedItemHand());
            } else {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.KEYCAP_THOCK.get(), SoundSource.PLAYERS, 0.80f, 0.93f + level.random.nextFloat() * 0.14f);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.keycap_hint"));
    }
}

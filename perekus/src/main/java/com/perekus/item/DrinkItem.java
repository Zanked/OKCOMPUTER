package com.perekus.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/** Банка: ПКМ — пьёшь (как зелье, с поднятием ко рту), Shift+ПКМ по блоку — ставишь на стол. */
public class DrinkItem extends BlockItem {
    private final String effect;
    private final boolean cure;
    private final boolean drink;

    public DrinkItem(Block block, Properties props, String effect, boolean cure) {
        this(block, props, effect, cure, true);
    }

    /** drink=false — еда: обычная анимация и звук поедания. */
    public DrinkItem(Block block, Properties props, String effect, boolean cure, boolean drink) {
        super(block, props);
        this.effect = effect;
        this.cure = cure;
        this.drink = drink;
    }

    /** Молоко снимает эффекты, как ведро молока. */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity) {
        if (cure && !level.isClientSide) entity.removeEffectsCuredBy(net.neoforged.neoforge.common.EffectCures.MILK);
        return super.finishUsingItem(stack, level, entity);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() != null && !ctx.getPlayer().isSecondaryUseActive()) return InteractionResult.PASS;   // — пить
        return super.useOn(ctx);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return drink ? UseAnim.DRINK : UseAnim.EAT;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return drink ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        if (drink) {
            tooltip.add(Component.translatable("tooltip.perekus.effect." + effect).withStyle(ChatFormatting.BLUE));
            tooltip.add(Component.translatable("tooltip.perekus.can").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.perekus.food").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}

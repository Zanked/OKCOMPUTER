package com.cash.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.UseAnim;

/** Банка газировки из торгового автомата: пьётся, а не ешь. */
public class SodaItem extends Item {
    public SodaItem(Properties props) {
        super(props);
    }

    @Override
    public UseAnim getUseAnimation(net.minecraft.world.item.ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.GENERIC_DRINK;
    }
}

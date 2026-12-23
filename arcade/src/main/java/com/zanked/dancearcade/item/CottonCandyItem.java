package com.zanked.dancearcade.item;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

public class CottonCandyItem extends Item {
    private static final FoodProperties CANDY_FOOD = new FoodProperties.Builder()
            .nutrition(4)
            .saturationModifier(0.45f)
            .alwaysEdible()
            .fast()
            .effect(() -> new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 240, 0), 1.0f)
            .build();

    private static final DustParticleOptions[] FLAVOR_DUST = {
            new DustParticleOptions(new Vector3f(1.00f, 0.68f, 0.85f), 0.90f),
            new DustParticleOptions(new Vector3f(0.55f, 0.86f, 1.00f), 0.90f),
            new DustParticleOptions(new Vector3f(0.55f, 0.96f, 0.84f), 0.90f),
            new DustParticleOptions(new Vector3f(1.00f, 0.88f, 0.68f), 0.90f)
    };

    public final int flavor; // 0=Pink, 1=Sky Blue, 2=Mint, 3=Rainbow

    public CottonCandyItem(Properties properties, int flavor) {
        super(properties.stacksTo(16).food(CANDY_FOOD));
        this.flavor = flavor;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(FLAVOR_DUST[Math.floorMod(flavor, FLAVOR_DUST.length)],
                    entity.getX(), entity.getEyeY() - 0.15, entity.getZ(), 10, 0.22, 0.15, 0.22, 0.03);
        }
        return super.finishUsingItem(stack, level, entity);
    }
}

package com.poyav.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAccessor {
    @Accessor("speedOld") float poyavlenie$speedOld();
    @Accessor("speedOld") void poyavlenie$speedOld(float v);
    @Accessor("speed") float poyavlenie$speed();
    @Accessor("speed") void poyavlenie$speed(float v);
    @Accessor("position") float poyavlenie$position();
    @Accessor("position") void poyavlenie$position(float v);
}

package com.cinematicspawn.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAccessor {
    @Accessor("speedOld") float cinematic_spawn$speedOld();
    @Accessor("speedOld") void cinematic_spawn$speedOld(float v);
    @Accessor("speed") float cinematic_spawn$speed();
    @Accessor("speed") void cinematic_spawn$speed(float v);
    @Accessor("position") float cinematic_spawn$position();
    @Accessor("position") void cinematic_spawn$position(float v);
}

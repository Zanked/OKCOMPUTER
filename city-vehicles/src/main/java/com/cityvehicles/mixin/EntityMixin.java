package com.cityvehicles.mixin;

import com.cityvehicles.entity.BusSolid;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Сквозь автобус не пройти. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void city_vehicles$bus(Vec3 want, CallbackInfoReturnable<Vec3> ci) {
        Vec3 v = ci.getReturnValue(), n = BusSolid.clip((Entity) (Object) this, v);
        if (n != v) ci.setReturnValue(n);
    }
}

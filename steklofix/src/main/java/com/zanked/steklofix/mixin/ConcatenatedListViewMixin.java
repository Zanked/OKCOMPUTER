package com.zanked.steklofix.mixin;

import net.neoforged.neoforge.common.util.ConcatenatedListView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * У блоков из нескольких частей (панели, заборы, стены) NeoForge отдаёт грани склеенным списком, а subList у него
 * не сделан и бросает UnsupportedOperationException. Отдаём обычную копию нужного куска.
 */
@Mixin(ConcatenatedListView.class)
public abstract class ConcatenatedListViewMixin {
    @Inject(method = "subList(II)Ljava/util/List;", at = @At("HEAD"), cancellable = true)
    private void steklofix$subList(int from, int to, CallbackInfoReturnable<List<Object>> cir) {
        List<?> self = (List<?>) (Object) this;
        Objects.checkFromToIndex(from, to, self.size());
        List<Object> part = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) part.add(self.get(i));
        cir.setReturnValue(part);
    }
}

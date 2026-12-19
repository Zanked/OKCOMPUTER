package com.vyveski;

import com.vyveski.block.LetterBlock;
import com.vyveski.gen.SignSpecs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** Цвет букв: серые текстуры окрашиваются палитрой своего стиля по номеру красителя (у предметов — цвет по умолчанию). */
@EventBusSubscriber(modid = Vyveski.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VyveskiClient {
    public static int[] palette(String style) {
        return switch (style) {
            case "neon" -> SignSpecs.NEON;
            case "marquee" -> SignSpecs.MARQUEE;
            default -> SignSpecs.PASTEL;
        };
    }

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        Vyveski.TINTED.forEach(h -> {
            if (!(h.get() instanceof LetterBlock lb)) return;
            int[] pal = palette(Vyveski.STYLE.get(h.getId().getPath()));
            event.register((state, level, pos, tint) -> tint == 0 ? 0xFF000000 | pal[state.getValue(LetterBlock.COLOR)] : -1, lb);
        });
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        Vyveski.TINTED.forEach(h -> {
            if (!(h.get() instanceof LetterBlock lb)) return;
            int c = 0xFF000000 | palette(Vyveski.STYLE.get(h.getId().getPath()))[lb.defColor];
            event.register((stack, tint) -> tint == 0 ? c : -1, lb.asItem());
        });
    }

    private VyveskiClient() {}
}

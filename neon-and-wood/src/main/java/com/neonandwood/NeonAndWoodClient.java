package com.neonandwood;

import com.neonandwood.block.LetterBlock;
import com.neonandwood.gen.SignSpecs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** Цвет букв: серые текстуры окрашиваются палитрой своего стиля по номеру красителя (у предметов — цвет по умолчанию). */
@EventBusSubscriber(modid = NeonAndWood.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeonAndWoodClient {
    /** Цвет для превью в меню (блок рисуется без мира); −1 — по умолчанию. */
    public static int previewColor = -1;

    /** Светлая сердцевина неоновой трубки: цвет красителя, разбавленный белым. */
    static int pale(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return 0xFF000000 | (r + (255 - r) * 62 / 100) << 16 | (g + (255 - g) * 62 / 100) << 8 | (b + (255 - b) * 62 / 100);
    }

    public static int[] palette(String style) {
        return switch (style) {
            case "neon" -> SignSpecs.NEON;
            case "marquee" -> SignSpecs.MARQUEE;
            default -> SignSpecs.PASTEL;
        };
    }

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        NeonAndWood.TINTED.forEach(h -> {
            if (!(h.get() instanceof LetterBlock lb)) return;
            int[] pal = palette(NeonAndWood.STYLE.get(h.getId().getPath()));
            event.register((state, level, pos, tint) -> {
                if (tint != 0 && tint != 1) return -1;
                int c = (level == null || pos == null) && previewColor >= 0 ? previewColor : LetterBlock.colorAt(level, pos, state);
                return tint == 1 ? pale(pal[c]) : 0xFF000000 | pal[c];
            }, lb);
        });
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        NeonAndWood.TINTED.forEach(h -> {
            if (!(h.get() instanceof LetterBlock lb)) return;
            int c = 0xFF000000 | palette(NeonAndWood.STYLE.get(h.getId().getPath()))[lb.defColor];
            event.register((stack, tint) -> tint == 0 ? c : tint == 1 ? pale(c) : -1, lb.asItem());
        });
    }

    private NeonAndWoodClient() {}
}

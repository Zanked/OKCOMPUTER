package com.zanked.dancearcade.game;

import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Что стоит на полках лавки. Набор получается из места лавки и номера игровых суток, поэтому у сервера и у игроков
 * он одинаковый сам собой: ничего не надо ни хранить, ни пересылать.
 */
public final class PrizeShelf {
    public static final int SIZE = 14, TOP = 5, MIDDLE = 5, STAR = 2;
    public static final long PERIOD = 24000;

    /** Место на полке: приз, цена сейчас, обычная цена. */
    public record Offer(ItemStack stack, int price, int usual) {
        public boolean sale() { return price < usual; }
    }

    /** Семейство похожих игрушек: на полке стоит что-нибудь одно из него. */
    private record Kind(int price, List<Supplier<? extends ItemLike>> items) {
        @SafeVarargs
        static Kind of(int price, Supplier<? extends ItemLike>... items) { return new Kind(price, List.of(items)); }
    }

    private static final Kind STAR_CAT = Kind.of(500, DanceArcadeMod.PLUSH_STAR_CAT);
    private static final List<Kind> PLUSH = List.of(
            Kind.of(120, DanceArcadeMod.PLUSH_CAT_BLUE), Kind.of(120, DanceArcadeMod.PLUSH_CAT_WHITE), Kind.of(120, DanceArcadeMod.PLUSH_CAT_PURPLE), Kind.of(120, DanceArcadeMod.PLUSH_CHICK),
            Kind.of(150, DanceArcadeMod.PLUSH_CAPYBARA), Kind.of(150, DanceArcadeMod.PLUSH_BUNNY), Kind.of(120, DanceArcadeMod.PLUSH_FROG), Kind.of(150, DanceArcadeMod.PLUSH_PENGUIN));
    private static final List<Kind> TOYS = List.of(
            Kind.of(80, DanceArcadeMod.TAMAGOTCHI, DanceArcadeMod.TAMAGOTCHI_PINK, DanceArcadeMod.TAMAGOTCHI_LAVENDER, DanceArcadeMod.TAMAGOTCHI_MINT, DanceArcadeMod.TAMAGOTCHI_YELLOW),
            Kind.of(60, DanceArcadeMod.WATER_RING_GAME), Kind.of(40, DanceArcadeMod.SLIME_JAR), Kind.of(30, DanceArcadeMod.POP_IT), Kind.of(35, DanceArcadeMod.TABA_PAW), Kind.of(30, DanceArcadeMod.MESH_SLIME_BALL),
            Kind.of(45, DanceArcadeMod.KEYCAP_CLICKER_WHITE, DanceArcadeMod.KEYCAP_CLICKER_BLACK), Kind.of(50, DanceArcadeMod.KINETIC_SAND),
            Kind.of(25, DanceArcadeMod.BUBBLE_WAND_PINK, DanceArcadeMod.BUBBLE_WAND_MINT, DanceArcadeMod.BUBBLE_WAND_YELLOW, DanceArcadeMod.BUBBLE_WAND_BLUE));
    private static final List<Kind> SWEETS = List.of(
            Kind.of(20, DanceArcadeMod.BUTTER_SQUISHY), Kind.of(20, DanceArcadeMod.CHEESE_SQUISHY), Kind.of(25, DanceArcadeMod.CHOCOLATE_SQUISHY), Kind.of(20, DanceArcadeMod.CROISSANT_SQUISHY), Kind.of(15, DanceArcadeMod.OREO_SQUISHY),
            Kind.of(15, DanceArcadeMod.MACARON_VANILLA_SQUISHY, DanceArcadeMod.MACARON_MATCHA_SQUISHY, DanceArcadeMod.MACARON_STRAWBERRY_SQUISHY),
            Kind.of(10, DanceArcadeMod.GUMMY_BEAR_BLUE, DanceArcadeMod.GUMMY_BEAR_PINK, DanceArcadeMod.GUMMY_BEAR_MINT, DanceArcadeMod.GUMMY_BEAR_PEACH),
            Kind.of(10, DanceArcadeMod.COTTON_CANDY_PINK, DanceArcadeMod.COTTON_CANDY_BLUE, DanceArcadeMod.COTTON_CANDY_MINT, DanceArcadeMod.COTTON_CANDY_RAINBOW));

    private PrizeShelf() {}

    /** Номер завоза для этого времени мира. */
    public static long turn(long gameTime) { return Math.floorDiv(gameTime, PERIOD); }

    public static Offer[] stock(BlockPos pos, long turn) {
        Random r = new Random(pos.asLong() * 0x9E3779B97F4A7C15L ^ turn * 0xC2B2AE3D27D4EB4FL);
        for (int i = 0; i < 3; i++) r.nextLong();
        Kind[] k = new Kind[SIZE];
        int[] a = pick(r, PLUSH.size(), TOP - 1), b = pick(r, TOYS.size(), MIDDLE), c = pick(r, SWEETS.size(), SIZE - TOP - MIDDLE);
        for (int i = 0; i < TOP; i++) k[i] = i == STAR ? STAR_CAT : PLUSH.get(a[i < STAR ? i : i - 1]);
        for (int i = 0; i < b.length; i++) k[TOP + i] = TOYS.get(b[i]);
        for (int i = 0; i < c.length; i++) k[TOP + MIDDLE + i] = SWEETS.get(c[i]);
        int sale = r.nextInt(SIZE);
        Offer[] out = new Offer[SIZE];
        for (int i = 0; i < SIZE; i++) {
            Item item = k[i].items.get(r.nextInt(k[i].items.size())).get().asItem();
            int usual = k[i].price, price = i == sale ? Math.max(5, Math.round(usual * 0.6f / 5f) * 5) : usual;
            out[i] = new Offer(new ItemStack(item), price, usual);
        }
        return out;
    }

    private static int[] pick(Random r, int from, int n) {
        int[] a = new int[from], out = new int[n];
        for (int i = 0; i < from; i++) a[i] = i;
        for (int i = 0; i < n; i++) {
            int j = i + r.nextInt(from - i), t = a[i];
            a[i] = a[j];
            a[j] = t;
            out[i] = a[i];
        }
        return out;
    }
}

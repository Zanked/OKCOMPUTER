package com.neonandwood.studio;

import com.neonandwood.studio.Design.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Готовые вывески. Любую можно поставить сразу или открыть в мастерской и поменять слово, цвета, значок. */
public final class Presets {
    private static final int WALNUT = 0x7C4B2E, OAK = 0xC09A66, CREAM = 0xF0E4CE, FOREST = 0x33573A, WINE = 0x8A3344, NAVY = 0x2D5873,
            RUST = 0xB5452F, MINT = 0x8DBBA4, PINK = 0xE2A0B0, SLATE = 0x3A3240, OCHRE = 0xE1B050, INK = 0x4A2A20;
    public static final Map<String, Design> ALL = new LinkedHashMap<>();

    private static Board board(Shape s, int x, int y, int w, int h, Sprite sp, int c, Edge e, int ec) {
        return new Board(s, x, y, w, h, sp, c, e, ec);
    }

    /** Надпись в промежутке от x0 до x1: по центру, не шире него. */
    private static Text text(String font, String t, int x0, int x1, int y, int size, Look look, int c, int outline) {
        return new Text(font, t, (x0 + x1) / 2, y, size, look, c, outline, 0, 0, x1 - x0, false, false);
    }

    private static void add(String id, int w, int h, Layer... l) {
        ALL.put(id, new Design(w, h, List.of(l)));
    }

    static {
        add("cafe", 5, 2, board(Shape.PLAQUE, 2, 4, 156, 56, Sprite.WOOD, FOREST, Edge.GOLD, 0),
                new Icon("cup", 27, 31, 1), text("lobster", "Coffee House", 48, 148, 33, 24, Look.GOLD, 0, INK));
        add("bakery", 5, 2, board(Shape.ROUND, 2, 6, 156, 52, Sprite.WOOD, OAK, Edge.WIDE, WALNUT),
                new Icon("bread", 28, 32, 1), text("lobster", "Bakery", 50, 148, 30, 24, Look.RAISED, RUST, CREAM));
        add("books", 5, 2, board(Shape.RECT, 2, 8, 156, 48, Sprite.WOOD, WALNUT, Edge.WIDE, 0x5F3722),
                text("abril", "BOOKS", 12, 112, 32, 27, Look.GOLD, 0, INK), new Icon("book", 132, 31, 1));
        add("pharmacy", 5, 2, board(Shape.ROUND, 2, 8, 156, 48, Sprite.PAINT, CREAM, Edge.WIDE, FOREST),
                new Icon("mortar", 26, 32, 1), text("abril", "Pharmacy", 49, 149, 30, 24, Look.RAISED, 0x3E7A4C, -1));
        add("florist", 4, 2, board(Shape.OVAL, 2, 4, 124, 56, Sprite.PAINT, 0xF3D6D6, Edge.WIDE, PINK),
                new Icon("tulips", 30, 30, 1), text("lobster", "Flowers", 50, 114, 32, 22, Look.RAISED, WINE, -1));
        add("icecream", 4, 2, board(Shape.ARCH, 2, 2, 124, 60, Sprite.PAINT, MINT, Edge.WIDE, CREAM),
                new Icon("icecream", 27, 38, 1), text("fredoka", "Gelato", 46, 116, 36, 20, Look.RAISED, 0xF6E9D2, WINE));
        add("burger", 5, 2, board(Shape.ROUND, 2, 2, 156, 60, Sprite.PAINT, RUST, Edge.BULBS, SLATE),
                new Icon("burger", 31, 32, 1), text("fredoka", "Burgers", 52, 146, 31, 24, Look.RAISED, OCHRE, INK));
        add("cinema", 6, 2, board(Shape.RECT, 2, 2, 188, 60, Sprite.PAINT, WINE, Edge.BULBS, OCHRE),
                text("limelight", "CINEMA", 16, 176, 32, 30, Look.LIT, 0xFFD98A, INK));
        add("hotel", 2, 5, board(Shape.ROUND, 12, 2, 40, 156, Sprite.PAINT, NAVY, Edge.GOLD, 0),
                new Text("limelight", "HOTEL", 32, 80, 21, Look.LIT, 0xFFE2A0, -1, 0, 3, 0, true, false));
        add("pizza", 4, 2, new Icon("pizza", 18, 32, 1), text("lobster", "Pizza", 40, 124, 32, 30, Look.NEON, 0xFF4A38, SLATE));
        add("bar", 4, 2, board(Shape.ROUND, 2, 8, 124, 48, Sprite.WOOD, SLATE, Edge.WIDE, 0x5F3722),
                new Icon("beer", 24, 31, 1), text("lobster", "Open Bar", 46, 116, 32, 22, Look.NEON, 0xFFA02A, -1));
        add("saloon", 5, 2, board(Shape.PLAQUE, 2, 8, 156, 48, Sprite.WOOD, 0xA8753F, Edge.WIDE, 0x5F3722),
                text("rye", "SALOON", 16, 144, 32, 24, Look.PAINT, 0x4A1F18, -1));
        add("barber", 4, 2, board(Shape.ROUND, 2, 8, 124, 48, Sprite.PAINT, CREAM, Edge.WIDE, NAVY),
                text("bebas", "BARBER", 11, 81, 32, 26, Look.RAISED, RUST, -1), new Icon("scissors", 101, 32, 1));
        add("fish", 4, 2, board(Shape.ROUND, 2, 8, 124, 48, Sprite.WOOD, NAVY, Edge.WIDE, CREAM),
                new Icon("fish", 26, 32, 1), text("rye", "FISH", 48, 116, 32, 24, Look.RAISED, CREAM, -1));
        add("toys", 4, 2, new Text("fredoka", "TOYS", 64, 33, 40, Look.RAISED, 0, INK, 0, 1, 0, false, true));
        add("open", 2, 1, board(Shape.ROUND, 3, 4, 58, 24, Sprite.PAINT, SLATE, Edge.THIN, WALNUT),
                text("comfortaa", "OPEN", 9, 55, 16, 11, Look.NEON, 0x38D8B8, -1));
        for (String e : List.of("cafe", "bakery", "books", "florist", "fishmarket", "pharmacy", "barber", "music"))
            add("emblem_" + e, 1, 1, new Icon(e, 16, 16, 1));
    }

    private Presets() {}
}

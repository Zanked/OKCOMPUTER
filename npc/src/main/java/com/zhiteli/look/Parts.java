package com.zhiteli.look;

import java.util.List;

/** Из чего собирается житель. Файл делает notes/g65/export.py. */
public final class Parts {
    public static final List<String> TOPS = List.of("tee", "heart", "stripes", "shirt", "flannel", "hoodie", "sweater", "cardigan", "denim", "suit", "vest", "overall", "apron", "blouse", "sailor", "kimono", "chef", "uniform", "worker", "parka", "leather", "track", "dress", "pinafore"),
            BOTS = List.of("jeans", "trousers", "shorts", "sweat", "cargo", "skirt", "plaid", "long", "stripe"),
            SHOES = List.of("sneakers", "boots", "loafers", "sandals", "high", "galoshes"),
            HATS = List.of("", "cap", "beanie", "beret", "straw", "scarf", "chef", "officer", "ribbon", "flowers", "phones", "hood", "helmet"),
            EXTRAS = List.of("glasses", "shades", "freckles", "beard", "mustache", "scarf", "bag", "pack", "apron", "badge"),
            HAIRS = List.of("", "short", "crop", "bob", "long", "tail", "side", "curly", "braids", "spiky", "bald", "parted", "bun", "wavy", "mop"),
            EYES = List.of("calm", "soft", "round", "star", "lash", "sleepy", "sharp", "old"),
            BROWS = List.of("none", "thin", "thick", "high", "flat"),
            FACES = List.of("calm", "joy", "sad", "angry", "wow", "shy", "sleep");
    public static final int[] SKINS = {0xFCE2CC, 0xF6D2B4, 0xE6B892, 0xC28E6A, 0x94664E, 0x6E4C3E};
    public static final int[] HAIR_COLORS = {0x684838, 0x8E5C3C, 0xE2BA76, 0xCC7042, 0x423A44, 0xBAB6BC, 0xECE6E0, 0xE8A0B0, 0x8294C4, 0x96C4B0, 0xF0DAB0, 0x865C80};
    public static final int[] EYE_COLORS = {0x68966C, 0x6896C4, 0xA87042, 0x8C74BA, 0xD6964A, 0x848EA0, 0x509C9C, 0xD0748C};
    public static final int[] CLOTH = {0xF8F3E8, 0xEEDEBE, 0xDEB058, 0xE08852, 0xC4504E, 0x8A424E, 0xE29A96, 0xEEBABA, 0xB2A4CE, 0x425076, 0x6884AC, 0x96BAD8, 0x548C90, 0xA4BEA0, 0x5C8668, 0x865E44, 0x96949C, 0x46404A};

    /** Глаз: строки с шестой по двенадцатую, шесть столбцов от края лица; [вид][выражение][строка]. */
    static final String[][][] EYE = {
        {{"......", ".sdddd", ".wipmi", ".whpmm", ".wllll", "......", ".rrr.."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"......", "..dddd", ".diimi", ".whpim", ".wlhll", "......", ".rr..."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{".sddd.", ".dipid", ".wipmi", ".whpmm", ".wllll", "......", "rrr..."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"d.ddd.", ".dipid", ".wipmi", ".hhpmm", ".wlhll", "......", "rrr..."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"......", "..dddd", "ddipmi", ".whpmm", ".wllll", "......", "rrr..."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"......", "......", ".ddddd", ".wipmi", ".wllll", "......", ".rrr.."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"......", "d.....", ".ddddd", ".wipmi", ".whpll", "......", "......"}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
        {{"......", ".ssddd", ".dwipm", ".swllm", "..sss.", "......", ".rr..."}, {"......", "......", "..ddd.", ".d...d", "......", "......", "rrrr.."}, {"......", "...sdd", ".dddds", ".wipmi", ".whpmm", ".wllll", ".s...."}, {"......", "sdd...", ".ddddd", ".wipmi", ".wlpll", "......", "......"}, {".dddd.", ".wwwww", ".wipmw", ".wipmw", ".whllw", "......", "......"}, {"......", "......", ".ddddd", ".whpim", ".wllll", "rrrr..", "rrrr.."}, {"......", "......", "......", ".d...d", "..ddd.", "......", ".rr..."}},
    };

    public record Preset(String id, String eye, String brow, String hair, String top, String bot, String shoe, String hat, String[] ext, int[] c, float size) {}

    public static final List<Preset> PRESETS = List.of(
        new Preset("otto", "soft", "thick", "short", "chef", "trousers", "loafers", "chef", new String[]{"mustache", "apron"}, new int[]{0xF6D2B4, 0xA87042, 0x8E5C3C, 0xF8F3E8, 0xE08852, 0x425076, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xE08852, 0xF8F3E8}, 1F),
        new Preset("lina", "lash", "thin", "braids", "pinafore", "skirt", "boots", "flowers", new String[]{"freckles"}, new int[]{0xFCE2CC, 0x68966C, 0xCC7042, 0x86A482, 0xF8F3E8, 0x86A482, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("toma", "calm", "thin", "bun", "shirt", "jeans", "sneakers", "", new String[]{"apron"}, new int[]{0xE6B892, 0xD6964A, 0x684838, 0xEEDEBE, 0xF8F3E8, 0x6884AC, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0x548C90, 0xF8F3E8}, 1F),
        new Preset("rei", "sleepy", "thin", "side", "leather", "jeans", "boots", "phones", new String[]{}, new int[]{0xFCE2CC, 0x6896C4, 0x8294C4, 0x46404A, 0xF8F3E8, 0x46404A, 0xF8F3E8, 0x46404A, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("yuna", "star", "thin", "tail", "sailor", "skirt", "loafers", "", new String[]{}, new int[]{0xFCE2CC, 0x8C74BA, 0x423A44, 0x425076, 0xF8F3E8, 0x425076, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("mark", "sharp", "flat", "crop", "uniform", "trousers", "boots", "officer", new String[]{}, new int[]{0xF6D2B4, 0x848EA0, 0x684838, 0x6078A6, 0xF8F3E8, 0x3E425A, 0xF8F3E8, 0x46404A, 0xF8F3E8, 0x4C608E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("pasha", "old", "thick", "bald", "worker", "cargo", "galoshes", "cap", new String[]{"mustache"}, new int[]{0xC28E6A, 0xA87042, 0xBAB6BC, 0x86A482, 0xE08852, 0x70685C, 0xF8F3E8, 0x5C8668, 0xF8F3E8, 0xE08852, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("nori", "sharp", "thin", "spiky", "kimono", "trousers", "sandals", "scarf", new String[]{}, new int[]{0xFCE2CC, 0xD6964A, 0x423A44, 0x425076, 0xC4504E, 0x46404A, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("zlata", "round", "thin", "wavy", "hoodie", "plaid", "high", "", new String[]{"glasses"}, new int[]{0xF6D2B4, 0x509C9C, 0xE2BA76, 0xB2A4CE, 0xF8F3E8, 0x8A424E, 0xEEDEBE, 0x46404A, 0xC4504E, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("gosha", "calm", "thick", "mop", "overall", "jeans", "boots", "", new String[]{"beard"}, new int[]{0xE6B892, 0x68966C, 0x423A44, 0x6884AC, 0xDEB058, 0x6884AC, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("albert", "old", "thin", "bald", "suit", "trousers", "loafers", "", new String[]{"beard", "glasses"}, new int[]{0xFCE2CC, 0x6896C4, 0xECE6E0, 0x807062, 0xC4504E, 0x685C54, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("mia", "lash", "thin", "long", "track", "sweat", "sneakers", "", new String[]{}, new int[]{0xF6D2B4, 0xD0748C, 0xE8A0B0, 0x548C90, 0xDEB058, 0x46404A, 0x548C90, 0xE29A96, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("vera", "soft", "thin", "bob", "cardigan", "long", "loafers", "", new String[]{"glasses"}, new int[]{0xFCE2CC, 0x848EA0, 0x865C80, 0x8A424E, 0xF8F3E8, 0xC4B096, 0x8A424E, 0x8A424E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("dan", "calm", "thin", "curly", "tee", "shorts", "high", "cap", new String[]{"pack"}, new int[]{0xC28E6A, 0xD6964A, 0x423A44, 0xDEB058, 0xF8F3E8, 0x425076, 0xF8F3E8, 0xF8F3E8, 0xC4504E, 0xDEB058, 0xF8F3E8, 0xDEB058, 0xF8F3E8}, 1F),
        new Preset("karl", "sleepy", "thick", "short", "parka", "trousers", "galoshes", "beanie", new String[]{"beard"}, new int[]{0xF6D2B4, 0x6896C4, 0xBAB6BC, 0xDEB058, 0xF8F3E8, 0x425076, 0xF8F3E8, 0x425076, 0xF8F3E8, 0x425076, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("kira", "round", "thin", "bob", "stripes", "jeans", "sneakers", "beret", new String[]{}, new int[]{0xFCE2CC, 0xA87042, 0x423A44, 0xF8F3E8, 0x425076, 0x6884AC, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("leo", "calm", "thin", "crop", "vest", "trousers", "loafers", "", new String[]{}, new int[]{0x94664E, 0xA87042, 0x423A44, 0x46404A, 0x8A424E, 0x46404A, 0xF8F3E8, 0x46404A, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("asha", "lash", "thin", "braids", "dress", "skirt", "sandals", "ribbon", new String[]{}, new int[]{0xC28E6A, 0xD6964A, 0x423A44, 0xE08852, 0xEEDEBE, 0xE08852, 0xEEDEBE, 0x865E44, 0xF8F3E8, 0xDEB058, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("fred", "soft", "thick", "mop", "flannel", "jeans", "galoshes", "straw", new String[]{"freckles"}, new int[]{0xF6D2B4, 0x68966C, 0xCC7042, 0xC4504E, 0x425076, 0x6884AC, 0xF8F3E8, 0x5C8668, 0xF8F3E8, 0xC4504E, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("nina", "old", "thin", "bun", "sweater", "long", "loafers", "", new String[]{"scarf"}, new int[]{0xFCE2CC, 0x6896C4, 0xECE6E0, 0xE29A96, 0xF8F3E8, 0xB2A4CE, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xC85A5A, 0xF0E6D2, 0x548C90, 0xF8F3E8}, 1F),
        new Preset("bob", "calm", "flat", "short", "worker", "cargo", "boots", "helmet", new String[]{"beard"}, new int[]{0xE6B892, 0x848EA0, 0x684838, 0x96949C, 0xDEB058, 0x968060, 0xF8F3E8, 0x865E44, 0xF8F3E8, 0xDEB058, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 1F),
        new Preset("eva", "star", "thin", "parted", "denim", "shorts", "high", "straw", new String[]{"bag"}, new int[]{0xF6D2B4, 0x509C9C, 0xF0DAB0, 0x96BAD8, 0xF8F3E8, 0xEEDEBE, 0xF8F3E8, 0x548C90, 0xF8F3E8, 0x548C90, 0xF8F3E8, 0x865E44, 0xF8F3E8}, 1F),
        new Preset("tim", "round", "thin", "mop", "heart", "shorts", "galoshes", "hood", new String[]{}, new int[]{0xF6D2B4, 0xA87042, 0x8E5C3C, 0xDEB058, 0xC4504E, 0x6884AC, 0xF8F3E8, 0xDEB058, 0xF8F3E8, 0xD6B260, 0xF8F3E8, 0xC85A5A, 0xF0E6D2}, 0.62F),
        new Preset("frau", "calm", "thin", "parted", "shirt", "trousers", "sneakers", "", new String[]{"badge"}, new int[]{0xFCE2CC, 0x6896C4, 0xE2BA76, 0xF0F0EE, 0xF8F3E8, 0x548C90, 0xF8F3E8, 0xF8F3E8, 0x548C90, 0xC85A5A, 0xF0E6D2, 0x548C90, 0xF8F3E8}, 1F));

    public static String[] eye(String style, int face) { return EYE[Math.max(0, EYES.indexOf(style))][Math.max(0, Math.min(FACES.size() - 1, face))]; }

    private Parts() {}
}

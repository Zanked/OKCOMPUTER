package com.npclive.client.ui;

import com.npclive.NpcLive;
import com.npclive.client.Hud;
import com.npclive.entity.Anim;
import com.npclive.look.Parts;
import com.npclive.talk.Act;
import com.npclive.talk.Cond;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Листки поверх альбома: выбор движения, звука, предмета, жителя и список действий. */
final class Sheets {
    static String tr(String k, Object... a) { return Paper.tr(k, a); }

    static String icon(Act.Kind k) {
        return switch (k) {
            case ANIM, TURN -> "i_pose";
            case FACE -> "i_face";
            case SAY, TALK, NAME -> "i_talk";
            case SOUND -> "i_note";
            case WAIT -> "i_clock";
            case WALK, HOME -> "i_path";
            case QUEST -> "i_quest";
            case GIVE, TAKE, MONEY -> "i_bag";
            case HIDE, SHOW -> "i_eye";
            case COMMAND -> "i_when";
        };
    }

    static void hear(String id, float vol, float pitch) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        if (r != null && !id.isEmpty()) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(r), Mth.clamp(pitch, 0.5F, 2), Math.min(1, vol)));
    }

    static String soundName(String id) {
        if (id.isEmpty()) return tr("sound.npc_live.none");
        return id.startsWith("npc_live:") ? tr("sound.npc_live." + id.substring("npc_live:".length())) : id.replace("minecraft:", "");
    }

    /** Коротко, что делает действие: для строк событий. */
    static String brief(Album a, Act q) {
        String s = tr("act.npc_live." + q.kind.name().toLowerCase(Locale.ROOT));
        return switch (q.kind) {
            case ANIM -> tr("anim.npc_live." + Anim.of(q.s).id);
            case FACE -> tr("mood.npc_live." + (Parts.FACES.contains(q.s) ? q.s : "calm"));
            case SAY -> "«" + q.s + "»";
            case SOUND -> soundName(q.s);
            case WAIT -> Math.round(q.f) + " " + tr("unit.npc_live.sec");
            case WALK -> q.n >= 0 && q.n < a.b.routes.size() ? a.routeNames().get(q.n) : s;
            case QUEST -> a.b.quest(q.n) == null ? s : a.b.quest(q.n).title;
            case GIVE, TAKE -> s + (q.item.isEmpty() ? "" : " " + q.item.getHoverName().getString());
            case MONEY -> (q.n > 0 ? "+" : "") + q.n;
            default -> s;
        };
    }

    // ---------------------------------------------------------------- действия по порядку
    record Acts(Album a, List<Act> l, String title) implements Paper.Sheet {
        @Override public int w() { return 392; }
        @Override public int h() { return 236; }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, title, x + 14, y + 13, Ink.INK, 0);
            if (l.isEmpty()) Ink.text(g, tr("acts.npc_live.none"), x + 14, y + 40, Ink.SOFT, 0);
            int o = p.begin(g, "acts" + title, x + 12, y + 30, w() - 30, h() - 62, l.size() * 25), del = -1, up = -1;
            List<String> kinds = new ArrayList<>();
            for (Act.Kind k : Act.Kind.values()) kinds.add(tr("act.npc_live." + k.name().toLowerCase(Locale.ROOT)));
            for (int i = 0; i < l.size(); i++) {
                Act q = l.get(i);
                int yy = y + 32 + i * 25 - o, xx = x + 34;
                if (!p.visible(yy, 25)) continue;
                g.fill(x + 12, yy + 20, x + w() - 18, yy + 21, 0xFF000000 | Ink.LINE);
                Ink.icon(g, icon(q.kind), x + 20, yy + 9);
                p.pick(g, xx, yy, 92, q.kind.ordinal(), kinds, k -> {
                    Act n = new Act(Act.Kind.values()[k]);
                    int at = l.indexOf(q);
                    if (at >= 0) l.set(at, n);
                });
                xx += 97;
                params(p, g, a, q, i, xx, yy, x + w() - 58 - xx);
                if (i > 0 && p.bare(g, "i_up", x + w() - 44, yy + 8, tr("acts.npc_live.up"))) up = i;
                if (p.bare(g, "i_cross", x + w() - 28, yy + 8, tr("album.npc_live.remove"))) del = i;
            }
            p.end(g);
            if (up > 0) java.util.Collections.swap(l, up, up - 1);
            if (del >= 0) l.remove(del);
            if (l.size() < Act.MAX && p.btn(g, tr("acts.npc_live.add"), x + 12, y + h() - 26, 110, 17, false)) p.open(new Paper.ListSheet(kinds, -1, k -> {
                l.add(new Act(Act.Kind.values()[k]));
                p.scrollTo("acts" + title, 9999);
            }));
            Ink.text(g, tr("acts.npc_live.name"), x + 130, y + h() - 21, Ink.SOFT, 0);
            if (p.btn(g, tr("album.npc_live.close"), x + w() - 82, y + h() - 26, 70, 17, false)) p.close();
        }

        private static void params(Paper p, GuiGraphics g, Album a, Act q, int i, int x, int y, int w) {
            String id = "act" + i;
            String sec = " " + tr("unit.npc_live.sec");
            switch (q.kind) {
                case ANIM -> {
                    if (p.btn(g, tr("anim.npc_live." + Anim.of(q.s).id), x, y, w - 74, 16, false)) p.open(new Anims(a, q.s, v -> q.s = v));
                    q.f = p.step(g, x + w - 70, y, 70, Math.round(q.f), 1, 600, 1, v -> v + sec);
                }
                case FACE -> {
                    List<String> n = new ArrayList<>();
                    for (String f : Parts.FACES) n.add(tr("mood.npc_live." + f));
                    p.pick(g, x, y, w - 74, Math.max(0, Parts.FACES.indexOf(q.s)), n, v -> q.s = Parts.FACES.get(v));
                    q.f = p.step(g, x + w - 70, y, 70, Math.round(q.f), 0, 600, 1, v -> v == 0 ? tr("unit.npc_live.always") : v + sec);
                }
                case SAY -> {
                    q.s = p.field(g, id, q.s, x, y, w - 74, 160, tr("acts.npc_live.say"));
                    q.f = p.step(g, x + w - 70, y, 70, Math.round(q.f), 1, 60, 1, v -> v + sec);
                }
                case SOUND -> {
                    if (p.btn(g, soundName(q.s), x, y, w - 96, 16, false)) p.open(new Sounds(q.s, v -> q.s = v));
                    if (p.bare(g, "i_play", x + w - 84, y + 8, tr("sound.npc_live.hear"))) hear(q.s, q.n / 100F, q.f);
                    q.f = p.step(g, x + w - 70, y, 70, Math.round(q.f * 10), 5, 20, 1, v -> tr("acts.npc_live.pitch", v / 10F)) / 10F;
                }
                case WAIT -> q.f = p.step(g, x, y, 90, Math.round(q.f), 1, 600, 1, v -> v + sec);
                case WALK -> {
                    if (a.b.routes.isEmpty()) Ink.text(g, tr("route.npc_live.none"), x, y + 5, Ink.SOFT, 0);
                    else p.pick(g, x, y, w, Mth.clamp(q.n, 0, a.b.routes.size() - 1), a.routeNames(), v -> q.n = v);
                }
                case TALK -> {
                    List<String> n = new ArrayList<>();
                    int cur = -1;
                    for (int j = 0; j < a.b.lines.size(); j++) {
                        n.add(j + 1 + ". " + a.b.lines.get(j).text);
                        if (a.b.lines.get(j).id == q.n) cur = j;
                    }
                    if (n.isEmpty()) Ink.text(g, tr("talk.npc_live.none"), x, y + 5, Ink.SOFT, 0);
                    else p.pick(g, x, y, w, cur, n, v -> q.n = a.b.lines.get(v).id);
                }
                case QUEST -> quest(p, g, a, x, y, w, q.n, v -> q.n = v);
                case GIVE, TAKE -> {
                    q.item = a.slot(g, x, y - 3, q.item, tr("acts.npc_live.item"), v -> q.item = v);
                    if (!q.item.isEmpty()) q.item.setCount(p.step(g, x + 28, y, 80, q.item.getCount(), 1, 64, 1, v -> "×" + v));
                }
                case MONEY -> q.n = p.step(g, x, y, 110, q.n, -100000, 100000, 1, v -> v > 0 ? tr("acts.npc_live.pay", v) : tr("acts.npc_live.charge", -v));
                case NAME -> q.s = p.field(g, id, q.s, x, y, w, 32, tr("album.npc_live.name"));
                case COMMAND -> q.s = p.field(g, id, q.s, x, y, w, 256, "say {player}");
                default -> {}
            }
        }
    }

    static void quest(Paper p, GuiGraphics g, Album a, int x, int y, int w, int cur, Consumer<Integer> to) {
        List<String> n = new ArrayList<>();
        int at = -1;
        for (int j = 0; j < a.b.quests.size(); j++) {
            n.add(a.b.quests.get(j).title.isBlank() ? tr("quest.npc_live.n", j + 1) : a.b.quests.get(j).title);
            if (a.b.quests.get(j).id == cur) at = j;
        }
        if (n.isEmpty()) Ink.text(g, tr("quest.npc_live.none"), x, y + 5, Ink.SOFT, 0);
        else p.pick(g, x, y, w, at, n, v -> to.accept(a.b.quests.get(v).id));
    }

    // ---------------------------------------------------------------- движения
    record Anims(Album a, String cur, Consumer<String> to) implements Paper.Sheet {
        @Override public int w() { return 372; }
        @Override public int h() { return 262; }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("act.npc_live.anim"), x + 14, y + 13, Ink.INK, 0);
            Anim[] all = Anim.values();
            int o = p.begin(g, "allanims", x + 12, y + 30, w() - 30, h() - 42, (all.length + 6) / 7 * 64);
            for (int i = 0; i < all.length; i++) {
                Anim q = all[i];
                int xx = x + 12 + i % 7 * 49, yy = y + 30 + i / 7 * 64 - o;
                if (a.sticker(g, "b" + i, xx, yy, 47, 61, cur.equals(q.id), a.b.look, q, 0, 0, a.b.main)) {
                    to.accept(q.id);
                    p.close();
                }
                p.tip(tr("anim.npc_live." + q.id), xx, yy, 47, 61);
            }
            p.end(g);
        }
    }

    // ---------------------------------------------------------------- звуки
    static final class Sounds implements Paper.Sheet {
        private final String cur;
        private final Consumer<String> to;
        private String find = "";
        private List<String> found;

        Sounds(String cur, Consumer<String> to) {
            this.cur = cur;
            this.to = to;
        }

        @Override public int w() { return 330; }
        @Override public int h() { return 250; }

        private void search() {
            found = new ArrayList<>();
            String f = find.toLowerCase(Locale.ROOT).trim();
            for (String s : NpcLive.SOUND_NAMES) if (f.isEmpty() || s.contains(f) || tr("sound.npc_live." + s).toLowerCase(Locale.ROOT).contains(f)) found.add("npc_live:" + s);
            if (f.length() < 2) return;
            for (ResourceLocation r : BuiltInRegistries.SOUND_EVENT.keySet()) if (!r.getNamespace().equals("npc_live") && r.toString().contains(f) && found.size() < 400) found.add(r.toString());
        }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("act.npc_live.sound"), x + 14, y + 13, Ink.INK, 0);
            String was = find;
            find = p.field(g, "findsound", find, x + 90, y + 9, 226, 40, tr("sound.npc_live.find"));
            if (found == null || !was.equals(find)) search();
            int per = 2, cw = 146, o = p.begin(g, "sounds", x + 14, y + 32, 294, h() - 68, (found.size() + per - 1) / per * 19);
            for (int i = 0; i < found.size(); i++) {
                String s = found.get(i);
                int xx = x + 14 + i % per * (cw + 2), yy = y + 32 + i / per * 19 - o;
                if (!p.visible(yy, 19)) continue;
                boolean ov = p.over(xx + 16, yy, cw - 16, 17);
                if (ov || s.equals(cur)) g.fill(xx + 16, yy, xx + cw, yy + 17, ov ? 0x55E8B878 : 0x33E8B878);
                if (p.bare(g, "i_play", xx + 7, yy + 8, tr("sound.npc_live.hear"))) hear(s, 1, 1);
                Ink.text(g, Ink.fit(soundName(s), cw - 22), xx + 19, yy + 5, s.equals(cur) ? Ink.RED : Ink.INK, 0);
                if (p.tap(xx + 16, yy, cw - 16, 17)) {
                    to.accept(s);
                    hear(s, 1, 1);
                    p.close();
                }
            }
            p.end(g);
            Ink.text(g, tr("sound.npc_live.hint"), x + 14, y + h() - 22, Ink.SOFT, 0);
            if (p.btn(g, tr("sound.npc_live.none"), x + w() - 84, y + h() - 27, 70, 17, cur.isEmpty())) {
                to.accept("");
                p.close();
            }
        }
    }

    // ---------------------------------------------------------------- предметы
    static final class Items implements Paper.Sheet {
        private final Consumer<ItemStack> to;
        private String find = "";
        private List<ItemStack> found;

        Items(Consumer<ItemStack> to) { this.to = to; }

        @Override public int w() { return 250; }
        @Override public int h() { return 246; }

        private void search() {
            found = new ArrayList<>();
            String f = find.toLowerCase(Locale.ROOT).trim();
            if (f.isEmpty()) {
                for (var i : NpcLive.PROPS) found.add(new ItemStack(i.get()));
                var inv = Minecraft.getInstance().player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) found.add(inv.getItem(i).copy());
                return;
            }
            for (Item i : BuiltInRegistries.ITEM) {
                if (found.size() >= 270) break;
                ItemStack s = new ItemStack(i);
                if (!s.isEmpty() && (s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(f) || BuiltInRegistries.ITEM.getKey(i).toString().contains(f))) found.add(s);
            }
        }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("item.npc_live.pick"), x + 14, y + 13, Ink.INK, 0);
            String was = find;
            find = p.field(g, "finditem", find, x + 90, y + 9, 146, 40, tr("sound.npc_live.find"));
            if (found == null || !was.equals(find)) search();
            int o = p.begin(g, "items", x + 14, y + 34, 216, h() - 66, (found.size() + 8) / 9 * 24);
            for (int i = 0; i < found.size(); i++) {
                ItemStack s = found.get(i);
                int xx = x + 14 + i % 9 * 24, yy = y + 34 + i / 9 * 24 - o;
                if (!p.visible(yy, 24)) continue;
                Ink.pic(g, "slot", xx, yy, 22, 22);
                if (p.over(xx, yy, 22, 22)) g.fill(xx + 1, yy + 1, xx + 21, yy + 21, 0x50E8B878);
                g.renderItem(s, xx + 3, yy + 3);
                p.tip(s.getHoverName().getString(), xx, yy, 22, 22);
                if (p.tap(xx, yy, 22, 22)) {
                    Paper.sound("pen", 1.1F);
                    to.accept(s.copy());
                    p.close();
                }
            }
            p.end(g);
            Ink.text(g, tr("item.npc_live.hint"), x + 14, y + h() - 22, Ink.SOFT, 0);
        }
    }

    // ---------------------------------------------------------------- жители и мобы
    record People(BiConsumer<UUID, String> to) implements Paper.Sheet {
        @Override public int w() { return 220; }
        @Override public int h() { return 220; }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("town.npc_live.who"), x + 14, y + 13, Ink.INK, 0);
            var l = TownScreen.ALL;
            int o = p.begin(g, "people", x + 12, y + 30, w() - 30, h() - 42, l.size() * 19);
            for (int i = 0; i < l.size(); i++) {
                TownScreen.One q = l.get(i);
                int yy = y + 30 + i * 19 - o;
                if (!p.visible(yy, 19)) continue;
                if (p.over(x + 12, yy, w() - 30, 18)) g.fill(x + 12, yy, x + w() - 18, yy + 18, 0x55E8B878);
                Ink.text(g, Ink.fit(q.label(), w() - 40), x + 17, yy + 6, Ink.INK, 0);
                if (p.tap(x + 12, yy, w() - 30, 18)) {
                    Paper.sound("pen", 1.1F);
                    to.accept(q.id(), q.name());
                    p.close();
                }
            }
            p.end(g);
        }
    }

    static final class Mobs implements Paper.Sheet {
        private final Consumer<String> to;
        private String find = "";

        Mobs(Consumer<String> to) { this.to = to; }

        @Override public int w() { return 220; }
        @Override public int h() { return 236; }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("mob.npc_live.pick"), x + 14, y + 13, Ink.INK, 0);
            find = p.field(g, "findmob", find, x + 90, y + 9, 116, 30, tr("sound.npc_live.find"));
            String f = find.toLowerCase(Locale.ROOT).trim();
            List<EntityType<?>> l = new ArrayList<>();
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) if (t.getCategory() != MobCategory.MISC && (f.isEmpty() || t.getDescription().getString().toLowerCase(Locale.ROOT).contains(f))) l.add(t);
            int o = p.begin(g, "mobs", x + 12, y + 32, w() - 30, h() - 44, l.size() * 17);
            for (int i = 0; i < l.size(); i++) {
                int yy = y + 32 + i * 17 - o;
                if (!p.visible(yy, 17)) continue;
                String id = BuiltInRegistries.ENTITY_TYPE.getKey(l.get(i)).toString();
                if (p.over(x + 12, yy, w() - 30, 17)) g.fill(x + 12, yy, x + w() - 18, yy + 16, 0x55E8B878);
                Ink.text(g, Hud.mob(id), x + 17, yy + 5, Ink.INK, 0);
                if (p.tap(x + 12, yy, w() - 30, 17)) {
                    to.accept(id);
                    p.close();
                }
            }
            p.end(g);
        }
    }

    // ---------------------------------------------------------------- условие
    static List<String> conds(boolean link) {
        List<String> l = new ArrayList<>();
        for (Cond.Kind k : Cond.Kind.values()) if (link || k != Cond.Kind.LINK) l.add(tr("cond.npc_live." + k.name().toLowerCase(Locale.ROOT)));
        return l;
    }

    record When(Album a, Cond c, boolean link) implements Paper.Sheet {
        @Override public int w() { return 250; }
        @Override public int h() { return 90; }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            Ink.title(g, tr("cond.npc_live.title"), x + 14, y + 13, Ink.INK, 0);
            List<Cond.Kind> k = new ArrayList<>(List.of(Cond.Kind.values()));
            if (!link) k.remove(Cond.Kind.LINK);
            p.pick(g, x + 14, y + 32, 116, k.indexOf(c.kind), conds(link), v -> c.kind = k.get(v));
            switch (c.kind) {
                case NEW, ACTIVE, DONE -> quest(p, g, a, x + 136, y + 32, 100, c.n, v -> c.n = v);
                case MONEY -> c.n = p.step(g, x + 136, y + 32, 100, c.n, 0, 100000, 1, String::valueOf);
                case ITEM -> {
                    c.item = a.slot(g, x + 136, y + 29, c.item, tr("acts.npc_live.item"), v -> c.item = v);
                    if (!c.item.isEmpty()) c.item.setCount(p.step(g, x + 164, y + 32, 72, c.item.getCount(), 1, 64, 1, v -> "×" + v));
                }
                default -> {}
            }
            if (p.btn(g, tr("album.npc_live.close"), x + w() - 84, y + h() - 27, 70, 17, false)) p.close();
        }
    }

    private Sheets() {}
}

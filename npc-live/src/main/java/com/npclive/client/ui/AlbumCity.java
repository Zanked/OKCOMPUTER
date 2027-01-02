package com.npclive.client.ui;

import com.npclive.client.Hud;
import com.npclive.client.RouteTool;
import com.npclive.entity.Anim;
import com.npclive.look.Parts;
import com.npclive.talk.Act;
import com.npclive.talk.Bio;
import com.npclive.talk.Cond;
import com.npclive.talk.Line;
import com.npclive.talk.Quest;
import com.npclive.talk.Route;
import com.npclive.talk.Rule;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** Страницы про дела: маршруты, разговор, поручения, события. */
final class AlbumCity {
    private final Album a;
    private final Bio b;
    private int route, point = -1, line, quest;
    private boolean sure;

    AlbumCity(Album a) {
        this.a = a;
        b = a.b;
    }

    private static String tr(String k, Object... v) { return Paper.tr(k, v); }
    private static String low(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }

    /** Ярлычки: выбрать одну из записей или добавить новую; возвращает выбранную, -2 — «добавить». */
    private int chips(GuiGraphics g, int x, int y, int w, List<String> names, int cur, int max, String add) {
        int xx = x;
        for (int i = 0; i < names.size(); i++) {
            int cw = Math.min(92, Paper.wide(names.get(i)));
            if (xx + cw > x + w - 20) {
                xx = x;
                y += 19;
            }
            if (a.btn(g, names.get(i), xx, y, cw, 17, i == cur)) return i;
            xx += cw + 3;
        }
        if (names.size() < max && a.icon(g, "i_plus", xx, y, 18, 17, add)) return -2;
        return cur;
    }

    private boolean trash(GuiGraphics g, int x, int y, String tip) {
        boolean r = false;
        if (a.icon(g, "i_trash", x, y, 18, 17, tr(sure ? "album.npc_live.sure" : tip))) {
            r = sure;
            sure = !sure;
        }
        if (!a.over(x - 3, y - 3, 24, 23)) sure = false;
        return r;
    }

    // ---------------------------------------------------------------- 4. маршруты
    void routes(GuiGraphics g, int x, int y) {
        a.head(g, x, y, "page.npc_live.route", 0);
        int n = b.routes.size(), now = chips(g, x + Ink.wide(tr("page.npc_live.route")) + 10, y, 286 - Ink.wide(tr("page.npc_live.route")), a.routeNames(), route, 6, tr("route.npc_live.new"));
        if (now >= 0) {
            if (now != route) point = -1;
            route = now;
        } else {
            Route r = new Route();
            r.name = tr("route.npc_live.n", n + 1);
            b.routes.add(r);
            route = n;
            point = -1;
        }
        if (b.routes.isEmpty()) {
            route = 0;
            int i = 0;
            for (String s : Ink.wrap(tr("route.npc_live.hint"), 290)) Ink.text(g, s, x, y + 50 + i++ * 14, Ink.SOFT, 0);
            return;
        }
        route = Math.min(route, b.routes.size() - 1);
        Route r = b.routes.get(route);
        int yy = y + 42;
        RouteMap.draw(a, g, x, yy, 132, r, point, a.who);
        if (a.clicked && a.over(x, yy, 132, 132)) point = RouteMap.hit(a, x, yy, 132, r);
        int xx = x + 142, w = 154;
        r.name = a.field(g, "rname", r.name, xx, yy, w - 22, 32, tr("route.npc_live.name"));
        if (trash(g, xx + w - 18, yy, "album.npc_live.remove")) {
            b.routes.remove(route);
            route = Math.max(0, route - 1);
            return;
        }
        if (a.stamp(g, tr("route.npc_live.draw"), xx, yy + 21, w, 25)) {
            a.leave();
            RouteTool.start(a.me(), r, r.name);
            return;
        }
        List<String> modes = new ArrayList<>(), gaits = new ArrayList<>(), when = List.of(tr("route.npc_live.always"), tr("route.npc_live.hours"), tr("route.npc_live.order"));
        for (Route.Mode m : Route.Mode.values()) modes.add(tr("route.npc_live.mode." + low(m)));
        for (Route.Gait m : Route.Gait.values()) gaits.add(tr("route.npc_live.gait." + low(m)));
        a.pick(g, xx, yy + 51, 76, r.mode.ordinal(), modes, v -> r.mode = Route.Mode.values()[v]);
        a.pick(g, xx + 78, yy + 51, 76, r.gait.ordinal(), gaits, v -> r.gait = Route.Gait.values()[v]);
        a.pick(g, xx, yy + 71, w, r.from == -1 ? 0 : r.from == -2 ? 2 : 1, when, v -> {
            r.from = v == 0 ? -1 : v == 2 ? -2 : 8;
            r.to = v == 1 ? 18 : 24;
        });
        if (r.from >= 0) {
            r.from = a.step(g, xx, yy + 91, 76, r.from, 0, 23, 1, v -> tr("route.npc_live.from", v));
            r.to = a.step(g, xx + 78, yy + 91, 76, r.to, 0, 24, 1, v -> tr("route.npc_live.to", v));
        }
        r.doors = a.check(g, tr("route.npc_live.doors"), xx, yy + 114, r.doors);
        // точки
        yy += 140;
        if (r.points.isEmpty()) {
            Ink.text(g, tr("route.npc_live.empty"), x, yy + 4, Ink.SOFT, 0);
            return;
        }
        int o = a.begin(g, "points", x, yy, 296, 90, r.points.size() * 22), del = -1;
        for (int i = 0; i < r.points.size(); i++) {
            Route.Point p = r.points.get(i);
            int c = yy + i * 22 - o;
            if (!a.visible(c, 22)) continue;
            if (i == point) g.fill(x, c, x + 296, c + 20, 0x33E8B878);
            Ink.pic(g, i == point ? "btn_on" : "btn", x + 1, c + 1, 20, 17);
            Ink.text(g, String.valueOf(i + 1), x + 11, c + 6, Ink.RED, 1);
            if (a.tap(x, c, 22, 20)) point = i;
            p.wait = a.step(g, x + 25, c + 2, 66, p.wait, 0, 3600, 1, v -> v == 0 ? tr("route.npc_live.pass") : v + " " + tr("unit.npc_live.sec"));
            if (p.wait > 0 || r.points.size() == 1) {
                if (a.btn(g, tr("anim.npc_live." + Anim.of(p.anim).id), x + 94, c + 2, 76, 16, false)) a.open(new Sheets.Anims(a, p.anim, v -> p.anim = v));
                int dir = Float.isNaN(p.yaw) ? 0 : Math.floorMod(Math.round(p.yaw / 45), 8) + 1, d2 = a.step(g, x + 173, c + 2, 48, dir, 0, 8, 1, v -> tr("dir.npc_live." + v));
                if (d2 != dir) p.yaw = d2 == 0 ? Float.NaN : (d2 - 1) * 45;
            }
            if (a.btn(g, p.acts.isEmpty() ? tr("acts.npc_live.more") : tr("acts.npc_live.count", p.acts.size()), x + 224, c + 2, 54, 16, !p.acts.isEmpty())) a.open(new Sheets.Acts(a, p.acts, tr("route.npc_live.point", i + 1)));
            if (a.bare(g, "i_cross", x + 288, c + 10, tr("album.npc_live.remove"))) del = i;
        }
        a.end(g);
        if (del >= 0) r.points.remove(del);
    }

    // ---------------------------------------------------------------- 5. разговор
    void talk(GuiGraphics g, int x, int y) {
        a.head(g, x, y, "page.npc_live.talk", 0);
        if (a.btn(g, tr("talk.npc_live.add"), x + 206, y, 90, 17, false) && b.lines.size() < Line.MAX) add("");
        Ink.text(g, tr("talk.npc_live.marks"), x, y + 25, Ink.SOFT, 0);
        if (b.lines.isEmpty()) {
            int i = 0;
            for (String s : Ink.wrap(tr("talk.npc_live.hint"), 290)) Ink.text(g, s, x, y + 50 + i++ * 14, Ink.SOFT, 0);
            return;
        }
        int all = 0;
        for (int i = 0; i < b.lines.size(); i++) all += height(b.lines.get(i), i == line) + 8;
        int o = a.begin(g, "lines", x, y + 40, 296, 234, all), c = y + 40 - o, del = -1;
        for (int i = 0; i < b.lines.size(); i++) {
            Line l = b.lines.get(i);
            int h = height(l, i == line);
            if (a.visible(c, h) && one(g, x, c, h, i, l)) del = i;
            c += h + 8;
        }
        a.end(g);
        if (del >= 0) {
            int id = b.lines.get(del).id;
            b.lines.remove(del);
            for (Line l : b.lines) for (Line.Answer q : l.answers) if (q.to == id) q.to = Line.END;
            line = Math.max(0, Math.min(line, b.lines.size() - 1));
        }
    }

    private Line add(String text) {
        Line l = new Line();
        l.id = b.newLine();
        l.text = text;
        if (!b.lines.isEmpty()) l.when.kind = Cond.Kind.LINK;
        b.lines.add(l);
        line = b.lines.size() - 1;
        a.scrollTo("lines", 99999);
        return l;
    }

    private int height(Line l, boolean open) {
        if (!open) return 34 + (l.answers.isEmpty() ? 0 : l.answers.size() * 13 + 2);
        return 120 + l.answers.size() * 21 + 22;
    }

    private String where(Line.Answer q) {
        if (q.to == Line.END) {
            Quest k = q.quest() < 0 ? null : b.quest(q.quest());
            return k == null ? tr("talk.npc_live.end") : tr("talk.npc_live.quest", k.title);
        }
        for (int i = 0; i < b.lines.size(); i++) if (b.lines.get(i).id == q.to) return tr("talk.npc_live.to", i + 1);
        return tr("talk.npc_live.end");
    }

    /** Одна фраза; true — убрать. */
    private boolean one(GuiGraphics g, int x, int y, int h, int i, Line l) {
        boolean open = i == line;
        Ink.pic(g, open ? "bubble_on" : "bubble", x + 18, y, 276, h);
        Ink.title(g, String.valueOf(i + 1), x + 9, y + 9, open ? Ink.RED : Ink.SOFT, 1);
        if (!open) {
            Ink.text(g, Ink.fit(l.text.isBlank() ? "…" : l.text.replace('\n', ' '), 250), x + 30, y + 8, Ink.INK, 0);
            Ink.text(g, Ink.fit(tr("cond.npc_live." + low(l.when.kind)), 250), x + 30, y + 20, l.when.kind == Cond.Kind.ALWAYS ? Ink.GREEN : Ink.SOFT, 0);
            for (int j = 0; j < l.answers.size(); j++) {
                Line.Answer q = l.answers.get(j);
                Ink.icon(g, "i_right", x + 34, y + 38 + j * 13);
                int w = Ink.text(g, Ink.fit(q.text, 150), x + 42, y + 34 + j * 13, Ink.INK, 0);
                Ink.text(g, Ink.fit(where(q), 236 - w), x + 48 + w, y + 34 + j * 13, Ink.SOFT, 0);
            }
            if (a.tap(x + 18, y, 276, h)) {
                line = i;
                Paper.sound("page", 1.1F);
            }
            return false;
        }
        l.text = a.area(g, "line" + l.id, l.text, x + 30, y + 5, 240, 4, 600, tr("talk.npc_live.text"));
        boolean del = a.bare(g, "i_cross", x + 283, y + 11, tr("album.npc_live.remove"));
        if (i > 0 && a.bare(g, "i_up", x + 283, y + 28, tr("acts.npc_live.up"))) {
            java.util.Collections.swap(b.lines, i, i - 1);
            line = i - 1;
            return false;
        }
        int yy = y + 66;
        if (a.btn(g, tr("anim.npc_live." + Anim.of(l.anim).id), x + 30, yy, 80, 16, false)) a.open(new Sheets.Anims(a, l.anim, v -> l.anim = v));
        a.tip(tr("act.npc_live.anim"), x + 30, yy, 80, 16);
        List<String> f = new ArrayList<>(), cam = new ArrayList<>();
        for (String s : Parts.FACES) f.add(tr("mood.npc_live." + s));
        for (Line.Cam s : Line.Cam.values()) cam.add(tr("cam.npc_live." + low(s)));
        a.pick(g, x + 114, yy, 82, Math.max(0, Parts.FACES.indexOf(l.face)), f, v -> l.face = Parts.FACES.get(v));
        a.tip(tr("act.npc_live.face"), x + 114, yy, 82, 16);
        a.pick(g, x + 200, yy, 84, l.cam.ordinal(), cam, v -> l.cam = Line.Cam.values()[v]);
        a.tip(tr("cam.npc_live.title"), x + 200, yy, 84, 16);
        yy += 20;
        if (a.btn(g, l.sound.isEmpty() ? tr("talk.npc_live.sound") : Sheets.soundName(l.sound), x + 30, yy, 80, 16, !l.sound.isEmpty())) a.open(new Sheets.Sounds(l.sound, v -> l.sound = v));
        if (a.btn(g, tr("cond.npc_live." + low(l.when.kind)), x + 114, yy, 104, 16, l.when.kind != Cond.Kind.ALWAYS)) a.open(new Sheets.When(a, l.when, true));
        a.tip(tr("cond.npc_live.title"), x + 114, yy, 104, 16);
        if (a.btn(g, l.acts.isEmpty() ? tr("acts.npc_live.more") : tr("acts.npc_live.count", l.acts.size()), x + 222, yy, 62, 16, !l.acts.isEmpty())) a.open(new Sheets.Acts(a, l.acts, tr("talk.npc_live.with", i + 1)));
        yy += 24;
        g.fill(x + 30, yy - 5, x + 284, yy - 4, 0xFF000000 | Ink.LINE);
        int gone = -1;
        for (int j = 0; j < l.answers.size(); j++) {
            Line.Answer q = l.answers.get(j);
            q.text = a.field(g, "ans" + l.id + "_" + j, q.text, x + 30, yy, 118, 120, tr("talk.npc_live.answer"));
            target(g, x + 152, yy, 82, l, q);
            boolean set = !q.acts.isEmpty() || q.when.kind != Cond.Kind.ALWAYS;
            if (a.icon(g, set ? "i_star" : "i_plus", x + 237, yy, 16, 16, tr("talk.npc_live.also"))) a.open(new Sheets.Acts(a, q.acts, tr("talk.npc_live.after", q.text.isBlank() ? j + 1 : q.text)));
            if (a.icon(g, "i_eye", x + 255, yy, 16, 16, tr("cond.npc_live.title") + ": " + tr("cond.npc_live." + low(q.when.kind)))) a.open(new Sheets.When(a, q.when, false));
            if (a.bare(g, "i_cross", x + 281, yy + 8, tr("album.npc_live.remove"))) gone = j;
            yy += 21;
        }
        if (gone >= 0) l.answers.remove(gone);
        if (l.answers.size() < Line.ANSWERS && a.btn(g, tr("talk.npc_live.more"), x + 30, yy, 90, 16, false)) {
            l.answers.add(new Line.Answer("", Line.END));
            a.focus("ans" + l.id + "_" + (l.answers.size() - 1), 0);
        }
        return del;
    }

    /** Куда ведёт ответ: конец, поручение, фраза или новая фраза. */
    private void target(GuiGraphics g, int x, int y, int w, Line from, Line.Answer q) {
        List<String> n = new ArrayList<>();
        n.add(tr("talk.npc_live.end"));
        int cur = 0;
        for (int i = 0; i < b.quests.size(); i++) {
            n.add(tr("talk.npc_live.quest", b.quests.get(i).title));
            if (q.to == Line.END && q.quest() == b.quests.get(i).id) cur = n.size() - 1;
        }
        for (int i = 0; i < b.lines.size(); i++) {
            n.add(tr("talk.npc_live.to", i + 1) + ": " + Ink.fit(b.lines.get(i).text.replace('\n', ' '), 170));
            if (q.to == b.lines.get(i).id) cur = n.size() - 1;
        }
        n.add(tr("talk.npc_live.fresh"));
        a.tip(n.get(cur), x, y, w, 16);
        a.pick(g, x, y, w, cur, n, v -> {
            int k = v - 1;
            if (v == 0) {
                q.to = Line.END;
                q.acts.removeIf(t -> t.kind == Act.Kind.QUEST);
            } else if (k < b.quests.size()) {
                q.to = Line.END;
                q.acts.removeIf(t -> t.kind == Act.Kind.QUEST);
                Act t = new Act(Act.Kind.QUEST);
                t.n = b.quests.get(k).id;
                q.acts.add(t);
            } else if (k - b.quests.size() < b.lines.size()) q.to = b.lines.get(k - b.quests.size()).id;
            else if (b.lines.size() < Line.MAX) {
                q.to = add("").id;
            }
        });
    }

    // ---------------------------------------------------------------- 6. поручения
    void quests(GuiGraphics g, int x, int y) {
        a.head(g, x, y, "page.npc_live.quest", 0);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < b.quests.size(); i++) names.add(b.quests.get(i).title.isBlank() ? tr("quest.npc_live.n", i + 1) : b.quests.get(i).title);
        int now = chips(g, x + Ink.wide(tr("page.npc_live.quest")) + 10, y, 286 - Ink.wide(tr("page.npc_live.quest")), names, quest, 6, tr("quest.npc_live.new"));
        if (now == -2) {
            List<String> t = new ArrayList<>();
            for (int i = 0; i < 7; i++) t.add(tr("idea.npc_live." + i));
            a.open(new Paper.ListSheet(t, -1, v -> {
                b.quests.add(idea(v));
                quest = b.quests.size() - 1;
            }));
        } else quest = now;
        if (b.quests.isEmpty()) {
            int i = 0;
            for (String s : Ink.wrap(tr("quest.npc_live.hint"), 290)) Ink.text(g, s, x, y + 50 + i++ * 14, Ink.SOFT, 0);
            return;
        }
        quest = Math.min(quest, b.quests.size() - 1);
        Quest q = b.quests.get(quest);
        String id = "q" + q.id;
        int o = a.begin(g, "quest" + q.id, x, y + 40, 296, 234, 196 + q.steps.size() * 44), c = y + 40 - o;
        q.title = a.field(g, id + "t", q.title, x, c, 270, 60, tr("quest.npc_live.title"), true, Ink.INK);
        if (trash(g, x + 278, c, "album.npc_live.remove")) {
            b.quests.remove(q);
            for (Line l : b.lines) for (Line.Answer w : l.answers) w.acts.removeIf(t -> t.kind == Act.Kind.QUEST && t.n == q.id);
            quest = 0;
            a.end(g);
            return;
        }
        q.text = a.area(g, id + "x", q.text, x, c + 20, 292, 2, 300, tr("quest.npc_live.text"));
        c += 56;
        List<String> kinds = new ArrayList<>();
        for (Quest.Step.Kind k : Quest.Step.Kind.values()) kinds.add(tr("task.npc_live." + low(k)));
        int del = -1;
        for (int i = 0; i < q.steps.size(); i++) {
            Quest.Step s = q.steps.get(i);
            if (a.visible(c, 44)) {
                Ink.title(g, String.valueOf(i + 1), x + 6, c + 5, Ink.RED, 1);
                a.pick(g, x + 16, c, 96, s.kind.ordinal(), kinds, v -> {
                    s.kind = Quest.Step.Kind.values()[v];
                    if (s.kind == Quest.Step.Kind.ESCORT) s.n = 0;
                    else if (s.n < 1) s.n = 1;
                });
                step(g, x + 116, c, s);
                if (a.bare(g, "i_cross", x + 288, c + 8, tr("album.npc_live.remove"))) del = i;
                s.text = a.field(g, id + "s" + i, s.text, x + 16, c + 20, 130, 80, Hud.words(s, b.name.isBlank() ? tr("talk.npc_live.nobody") : b.name));
                s.say = a.field(g, id + "y" + i, s.say, x + 150, c + 20, 142, 300, tr("quest.npc_live.say"));
            }
            c += 44;
        }
        if (del >= 0) q.steps.remove(del);
        if (q.steps.size() < Quest.STEPS && a.btn(g, tr("quest.npc_live.step"), x + 16, c, 90, 16, false)) q.steps.add(new Quest.Step());
        c += 24;
        g.fill(x, c - 4, x + 292, c - 3, 0xFF000000 | Ink.LINE);
        Ink.text(g, tr("quest.npc_live.time"), x, c + 5, Ink.INK, 0);
        q.time = a.step(g, x + 54, c, 84, q.time, 0, 7200, 10, v -> v == 0 ? tr("quest.npc_live.slow") : v / 60 + ":" + (v % 60 < 10 ? "0" : "") + v % 60);
        List<String> again = new ArrayList<>();
        for (Quest.Again w : Quest.Again.values()) again.add(tr("quest.npc_live." + low(w)));
        a.pick(g, x + 140, c, 152, q.again.ordinal(), again, v -> q.again = Quest.Again.values()[v]);
        c += 24;
        Ink.text(g, tr("quest.npc_live.prize"), x, c + 6, Ink.INK, 0);
        q.money = a.step(g, x + 54, c + 1, 72, q.money, 0, 100000, 5, v -> tr("quest.npc_live.money", v));
        q.xp = a.step(g, x + 129, c + 1, 70, q.xp, 0, 10000, 5, v -> tr("quest.npc_live.xp", v));
        for (int i = 0; i < 4; i++) {
            int k = i;
            ItemStack was2 = i < q.prize.size() ? q.prize.get(i) : ItemStack.EMPTY, st = a.slot(g, x + 202 + i * 23, c - 2, was2, tr("quest.npc_live.item"), v -> {
                while (q.prize.size() <= k) q.prize.add(ItemStack.EMPTY);
                q.prize.set(k, v);
            });
            if (st != was2 && i < q.prize.size()) q.prize.set(i, st);
            if (!st.isEmpty()) a.count(st, x + 202 + i * 23, c - 2);
        }
        c += 26;
        q.thanks = a.area(g, id + "z", q.thanks, x, c, 292, 2, 300, tr("quest.npc_live.thanks"));
        c += 36;
        if (a.btn(g, q.acts.isEmpty() ? tr("quest.npc_live.after") : tr("acts.npc_live.count", q.acts.size()), x, c, 150, 16, !q.acts.isEmpty())) a.open(new Sheets.Acts(a, q.acts, tr("quest.npc_live.after")));
        if (b.lines.stream().noneMatch(l -> l.answers.stream().anyMatch(w -> w.quest() == q.id)) && b.rules.stream().noneMatch(u -> u.acts.stream().anyMatch(w -> w.kind == Act.Kind.QUEST && w.n == q.id))) {
            if (a.btn(g, tr("quest.npc_live.link"), x + 154, c, 138, 16, false)) link(q);
            a.tip(tr("quest.npc_live.link.tip"), x + 154, c, 138, 16);
        }
        a.end(g);
    }

    /** Поручение само добавляется в разговор: фраза-просьба и два ответа. */
    private void link(Quest q) {
        Line l = new Line();
        l.id = b.newLine();
        l.text = q.text.isBlank() ? q.title : q.text;
        l.when = new Cond(Cond.Kind.NEW, q.id);
        Line.Answer yes = new Line.Answer(tr("talk.npc_live.yes"), Line.END);
        Act t = new Act(Act.Kind.QUEST);
        t.n = q.id;
        yes.acts.add(t);
        l.answers.add(yes);
        l.answers.add(new Line.Answer(tr("talk.npc_live.no"), Line.END));
        b.lines.add(l);
        line = b.lines.size() - 1;
        Paper.sound("tick", 1);
    }

    private void step(GuiGraphics g, int x, int y, Quest.Step s) {
        switch (s.kind) {
            case BRING -> {
                s.item = a.slot(g, x, y - 3, s.item, tr("acts.npc_live.item"), v -> s.item = v.copyWithCount(1));
                s.n = a.step(g, x + 26, y, 70, s.n, 1, 999, 1, v -> "×" + v);
            }
            case CARRY -> {
                s.item = a.slot(g, x, y - 3, s.item, tr("acts.npc_live.item"), v -> s.item = v.copyWithCount(1));
                s.n = a.step(g, x + 26, y, 50, s.n, 1, 64, 1, v -> "×" + v);
                who(g, x + 80, y, 84, s);
            }
            case TALK -> who(g, x, y, 164, s);
            case GO, USE -> {
                if (a.btn(g, s.pos == null ? tr("quest.npc_live.place") : s.pos.getX() + " " + s.pos.getY() + " " + s.pos.getZ(), x, y, s.kind == Quest.Step.Kind.GO ? 96 : 164, 16, s.pos != null)) {
                    a.leave();
                    RouteTool.ask(a.me(), tr("quest.npc_live.place"), p -> s.pos = s.kind == Quest.Step.Kind.GO ? p.above() : p);
                }
                if (s.kind == Quest.Step.Kind.GO) s.radius = a.step(g, x + 100, y, 64, s.radius, 1, 64, 1, v -> tr("hud.npc_live.far", v));
            }
            case KILL -> {
                if (a.btn(g, Hud.mob(s.name), x, y, 96, 16, false)) a.open(new Sheets.Mobs(v -> s.name = v));
                s.n = a.step(g, x + 100, y, 64, s.n, 1, 999, 1, v -> "×" + v);
            }
            case ESCORT -> {
                if (b.routes.isEmpty()) Ink.text(g, tr("route.npc_live.none"), x, y + 5, Ink.SOFT, 0);
                else a.pick(g, x, y, 164, Math.min(s.n, b.routes.size() - 1), a.routeNames(), v -> s.n = v);
            }
        }
    }

    private void who(GuiGraphics g, int x, int y, int w, Quest.Step s) {
        if (a.btn(g, s.who == null ? tr(s.kind == Quest.Step.Kind.CARRY ? "quest.npc_live.whom" : "quest.npc_live.me") : s.name.isBlank() ? tr("talk.npc_live.nobody") : s.name, x, y, w, 16, s.who != null)) a.open(new Sheets.People((id, name) -> {
            s.who = id.equals(a.who.getUUID()) ? null : id;
            s.name = s.who == null ? "" : name;
        }));
    }

    /** Готовые идеи: остаётся только подставить своё. */
    private Quest idea(int i) {
        Quest q = new Quest();
        q.id = b.newQuest();
        q.title = i == 0 ? tr("quest.npc_live.n", b.quests.size() + 1) : tr("idea.npc_live." + i);
        q.text = i == 0 ? "" : tr("idea.npc_live." + i + ".text");
        q.thanks = i == 0 ? "" : tr("idea.npc_live." + i + ".thanks");
        q.money = i == 0 ? 0 : 20;
        q.xp = i == 0 ? 0 : 10;
        switch (i) {
            case 1 -> step(q, Quest.Step.Kind.CARRY, net.minecraft.world.item.Items.CAKE, 1);          // доставка
            case 2 -> {                                                      // гонец на время
                step(q, Quest.Step.Kind.CARRY, net.minecraft.world.item.Items.PAPER, 1);
                step(q, Quest.Step.Kind.TALK, null, 1);
                q.time = 120;
            }
            case 3 -> {                                                      // проводи меня
                step(q, Quest.Step.Kind.ESCORT, null, 0);
                q.again = Quest.Again.DAILY;
            }
            case 4 -> {                                                      // пропажа: найти место, забрать, вернуть
                step(q, Quest.Step.Kind.USE, null, 1);
                step(q, Quest.Step.Kind.TALK, null, 1);
            }
            case 5 -> {                                                      // помощь по хозяйству
                step(q, Quest.Step.Kind.BRING, net.minecraft.world.item.Items.WHEAT, 16);
                q.again = Quest.Again.DAILY;
            }
            case 6 -> {                                                      // обход соседей
                for (int k = 0; k < 3; k++) step(q, Quest.Step.Kind.TALK, null, 1);
            }
            default -> q.steps.add(new Quest.Step());
        }
        return q;
    }

    private static void step(Quest q, Quest.Step.Kind k, net.minecraft.world.item.Item item, int n) {
        Quest.Step s = new Quest.Step();
        s.kind = k;
        s.n = n;
        if (item != null) s.item = new ItemStack(item);
        q.steps.add(s);
    }

    // ---------------------------------------------------------------- 7. события
    void rules(GuiGraphics g, int x, int y) {
        a.head(g, x, y, "page.npc_live.rule", 0);
        List<String> when = new ArrayList<>();
        for (Rule.When w : Rule.When.values()) when.add(tr("when.npc_live." + low(w)));
        if (b.rules.size() < Rule.MAX && a.btn(g, tr("rule.npc_live.add"), x + 206, y, 90, 17, false)) a.open(new Paper.ListSheet(when, -1, v -> {
            Rule u = new Rule();
            u.when = Rule.When.values()[v];
            u.n = u.when == Rule.When.NEAR || u.when == Rule.When.FAR ? 4 : u.when == Rule.When.HOUR ? 12 : 0;
            u.rest = u.when == Rule.When.EVERY ? 30 : u.when == Rule.When.CLICK || u.when == Rule.When.HIT ? 2 : 10;
            b.rules.add(u);
            a.scrollTo("rules", 99999);
        }));
        if (b.rules.isEmpty()) {
            int i = 0;
            for (String s : Ink.wrap(tr("rule.npc_live.hint"), 290)) Ink.text(g, s, x, y + 50 + i++ * 14, Ink.SOFT, 0);
            return;
        }
        int o = a.begin(g, "rules", x, y + 26, 296, 248, b.rules.size() * 68), del = -1;
        for (int i = 0; i < b.rules.size(); i++) {
            Rule u = b.rules.get(i);
            int c = y + 28 + i * 68 - o;
            if (!a.visible(c, 68)) continue;
            Ink.pic(g, "sticker", x, c, 294, 63);
            Ink.pic(g, i % 2 == 0 ? "tape" : "tape_sky", x + 230, c - 4, 40, 11);
            Ink.icon(g, "i_when", x + 14, c + 14);
            a.pick(g, x + 26, c + 7, 122, u.when.ordinal(), when, v -> u.when = Rule.When.values()[v]);
            switch (u.when) {
                case NEAR, FAR -> u.n = a.step(g, x + 152, c + 7, 60, u.n, 1, 32, 1, v -> tr("hud.npc_live.far", v));
                case HOUR -> u.n = a.step(g, x + 152, c + 7, 60, u.n, 0, 23, 1, v -> v + ":00");
                case TAKEN, DONE, FAILED -> {
                    if (!b.quests.isEmpty()) Sheets.quest(a, g, a, x + 152, c + 7, 100, u.n, v -> u.n = v);
                }
                default -> {}
            }
            if (a.bare(g, "i_cross", x + 282, c + 16, tr("album.npc_live.remove"))) del = i;
            int xx = x + 10;
            Ink.icon(g, "i_right", xx + 2, c + 35);
            xx += 9;
            for (int j = 0; j < u.acts.size(); j++) {
                String s = Ink.fit(Sheets.brief(a, u.acts.get(j)), 84);
                int w = Ink.width(s) + 21;
                if (xx + w > x + 270) {
                    Ink.text(g, "…", xx + 2, c + 32, Ink.SOFT, 0);
                    break;
                }
                Ink.icon(g, Sheets.icon(u.acts.get(j).kind), xx + 7, c + 35);
                Ink.text(g, s, xx + 15, c + 32, Ink.INK, 0);
                xx += w;
            }
            if (a.tap(x + 8, c + 26, 262, 18) || a.btn(g, u.acts.isEmpty() ? tr("rule.npc_live.what") : tr("rule.npc_live.edit"), x + 10, c + 43, 110, 15, false)) a.open(new Sheets.Acts(a, u.acts, when.get(u.when.ordinal())));
            Ink.text(g, tr(u.when == Rule.When.EVERY ? "rule.npc_live.every" : "rule.npc_live.rest"), x + 206, c + 47, Ink.SOFT, 2);
            u.rest = a.step(g, x + 211, c + 43, 76, u.rest, u.when == Rule.When.EVERY ? 2 : 0, 3600, 1, v -> v + " " + tr("unit.npc_live.sec"));
        }
        a.end(g);
        if (del >= 0) b.rules.remove(del);
    }
}

package com.npclive.client;

import com.mojang.math.Axis;
import com.npclive.client.ui.Ink;
import com.npclive.client.ui.Paper;
import com.npclive.talk.Quest;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Записка с поручением в углу экрана. */
public final class Hud {
    /** Поручение так, как его видит игрок. */
    public record Task(String key, String title, String text, String who, int step, int count, long end, @Nullable BlockPos at, List<Quest.Step> steps) {}

    public static final List<Task> TASKS = new ArrayList<>();
    /** Какое показывать; -1 — спрятано. */
    public static int shown;
    private static String done = "";
    private static int what;
    private static long doneAt = -1, newAt;

    static void take(CompoundTag t) {
        int was = TASKS.size(), step = shown >= 0 && shown < was ? TASKS.get(shown).step : -1;
        String key = shown >= 0 && shown < was ? TASKS.get(shown).key : "";
        TASKS.clear();
        var reg = Minecraft.getInstance().level.registryAccess();
        for (Tag e : t.getList("tasks", Tag.TAG_COMPOUND)) {
            CompoundTag q = (CompoundTag) e;
            Quest full = Quest.load(q, reg);
            TASKS.add(new Task(q.getString("key"), full.title, full.text, q.getString("who"), q.getInt("step"), q.getInt("count"), q.getLong("end"), q.contains("at") ? BlockPos.of(q.getLong("at")) : null, full.steps));
        }
        if (TASKS.size() > was) {
            shown = TASKS.size() - 1;
            newAt = Util.getMillis();
        } else if (shown >= 0) {
            shown = Math.min(shown, Math.max(0, TASKS.size() - 1));
            for (int i = 0; i < TASKS.size(); i++) if (TASKS.get(i).key.equals(key)) {
                shown = i;
                if (TASKS.get(i).step != step) newAt = Util.getMillis();
            }
        }
        what = t.getInt("what") == 0 && doneAt >= 0 ? what : t.getInt("what");
        if (t.getInt("what") != 0) {
            done = t.getString("title");
            doneAt = Util.getMillis();
        }
    }

    static void clear() {
        TASKS.clear();
        shown = 0;
        doneAt = -1;
    }

    /** Слова шага: свои или готовые. */
    public static String words(Quest.Step s, String who) {
        if (!s.text.isBlank()) return s.text;
        String item = s.item.isEmpty() ? "…" : s.item.getHoverName().getString() + (s.n > 1 ? " ×" + s.n : ""), name = s.name.isEmpty() ? who : s.name;
        return switch (s.kind) {
            case BRING -> Paper.tr("step.npc_live.bring", item, who);
            case CARRY -> Paper.tr("step.npc_live.carry", item, name);
            case TALK -> Paper.tr("step.npc_live.talk", name);
            case GO -> Paper.tr("step.npc_live.go", s.name.isEmpty() ? s.pos == null ? "…" : s.pos.getX() + " " + s.pos.getZ() : s.name);
            case USE -> Paper.tr("step.npc_live.use", s.name.isEmpty() ? s.pos == null ? "…" : s.pos.getX() + " " + s.pos.getZ() : s.name);
            case KILL -> Paper.tr("step.npc_live.kill", mob(s.name), s.n);
            case ESCORT -> Paper.tr("step.npc_live.escort", who);
        };
    }

    public static String mob(String id) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        return r == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(r) ? "…" : BuiltInRegistries.ENTITY_TYPE.get(r).getDescription().getString();
    }

    static void draw(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || mc.screen != null && !(mc.screen instanceof TalkScreen) && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen) || mc.getDebugOverlay().showDebugScreen()) return;
        boolean ready = doneAt >= 0 && Util.getMillis() - doneAt < 4200;
        if (TASKS.isEmpty() && !ready) return;
        var win = mc.getWindow();
        double s = Math.max(1, Math.floor(Math.min(win.getWidth() / 640.0, win.getHeight() / 360.0)));
        float k = (float) (s / win.getGuiScale());
        int W = Mth.ceil(win.getWidth() / s);
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        int top = 12 + Math.round(24 * Cam.bars());
        if (ready) done(g, W, top);
        else if (shown >= 0 && shown < TASKS.size()) note(g, TASKS.get(shown), W, top, p, pt);
        g.pose().popPose();
    }

    private static void note(GuiGraphics g, Task t, int W, int top, LocalPlayer p, float pt) {
        int from = Math.max(0, Math.min(t.step - 1, t.steps.size() - 3)), to = Math.min(t.steps.size(), from + 3), w = 126;
        List<List<String>> l = new ArrayList<>();
        int h = 27;
        for (int i = from; i < to; i++) {
            Quest.Step s = t.steps.get(i);
            String x = words(s, t.who);
            if (i == t.step && s.kind == Quest.Step.Kind.KILL) x += "  " + t.count + "/" + s.n;
            List<String> q = Ink.wrap(x, w - 36);
            l.add(q);
            h += q.size() * 12 + 5;
        }
        boolean foot = t.end > 0 || t.at != null;
        if (foot) h += 15;
        float in = Mth.clamp((Util.getMillis() - newAt) / 320F, 0, 1);
        in = 1 - (1 - in) * (1 - in) * (1 - in);
        int x = W - w - 12 + Math.round((1 - in) * (w + 16)), y = top;
        Ink.pic(g, "note", x, y, w, h);
        Ink.icon(g, "pin", x + w / 2F, y);
        Ink.title(g, cut(t.title, w - 18), x + 9, y + 12, Ink.INK, 0);
        y += 25;
        for (int i = from; i < to; i++) {
            boolean ok = i < t.step;
            Ink.pic(g, ok ? "box_on" : "box", x + 8, y - 1, 13, 13);
            for (String q : l.get(i - from)) {
                int tw = Ink.text(g, q, x + 25, y + 3, ok || i > t.step ? Ink.SOFT : Ink.INK, 0);
                if (ok) g.fill(x + 25, y + 7, x + 25 + tw, y + 8, 0xFF000000 | Ink.SOFT);
                y += 12;
            }
            y += 5;
        }
        if (!foot) return;
        int fx = x + 9;
        if (t.end > 0) {
            long left = Math.max(0, (t.end - Minecraft.getInstance().level.getGameTime()) / 20);
            Ink.icon(g, "i_clock", fx + 5, y + 5);
            fx += 14 + Ink.text(g, left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60, fx + 14, y + 2, left < 20 ? Ink.RED : Ink.INK, 0) + 8;
        }
        if (t.at != null) {
            Vec3 d = Vec3.atBottomCenterOf(t.at).subtract(p.getPosition(pt));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)) - Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
            g.pose().pushPose();
            g.pose().translate(fx + 5, y + 5, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180));
            Ink.icon(g, "arrow", 0, 0);
            g.pose().popPose();
            Ink.text(g, Paper.tr("hud.npc_live.far", Math.round(d.horizontalDistance())), fx + 14, y + 2, Ink.INK, 0);
        }
    }

    private static String cut(String s, int w) {
        while (s.length() > 1 && Ink.wide(s) > w) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Поручение закрыто: листок и штамп с размаху. */
    private static void done(GuiGraphics g, int W, int top) {
        float t = (Util.getMillis() - doneAt) / 1000F, in = Mth.clamp(t / 0.25F, 0, 1), out = Mth.clamp((t - 3.7F) / 0.4F, 0, 1);
        int w = Math.max(126, Ink.wide(done) + 24), x = W - w - 12 + Math.round(((1 - in) * (1 - in) + out * out) * (w + 20));
        Ink.pic(g, "note", x, top, w, 58);
        Ink.icon(g, "pin", x + w / 2F, top);
        Ink.title(g, done, x + w / 2F, top + 14, Ink.INK, 1);
        float k = Mth.clamp((t - 0.35F) / 0.13F, 0, 1);
        if (k <= 0) return;
        String s = Paper.tr(what == 1 ? "hud.npc_live.done" : "hud.npc_live.late");
        int sw = Ink.wide(s) + 18, c = (int) (255 * Math.min(1, k * 1.2F)) << 24;
        g.pose().pushPose();
        g.pose().translate(x + w / 2F, top + 40, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-5));
        float z = 2.1F - 1.1F * k;
        g.pose().scale(z, z, 1);
        Ink.pic(g, "stamp", -sw / 2, -11, sw, 22, c | (what == 1 ? 0xFFFFFF : 0x9A9A9A));
        Ink.title(g, s, 0, -4, c | (what == 1 ? Ink.RED : Ink.SOFT), 1);
        g.pose().popPose();
    }

    private Hud() {}
}

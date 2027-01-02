package com.npclive.talk;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Фраза жителя и ответы на неё. */
public final class Line {
    public enum Cam { AUTO, CLOSE, SHOULDER, SIDE, WIDE, LOW, ORBIT, NONE }

    public static final int MAX = 64, ANSWERS = 5, END = -1;
    public int id;
    public String text = "", anim = "talk", face = "calm", sound = "";
    public Cam cam = Cam.AUTO;
    public Cond when = new Cond();
    public final List<Act> acts = new ArrayList<>();
    public final List<Answer> answers = new ArrayList<>();

    public static final class Answer {
        public String text = "";
        /** Номер следующей фразы или END. */
        public int to = END;
        public Cond when = new Cond();
        public final List<Act> acts = new ArrayList<>();

        public Answer() {}
        public Answer(String text, int to) {
            this.text = text;
            this.to = to;
        }

        /** Берёт ли этот ответ задание: рядом с ним рисуется листок. */
        public int quest() {
            for (Act a : acts) if (a.kind == Act.Kind.QUEST) return a.n;
            return -1;
        }
    }

    CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("text", text);
        t.putString("anim", anim);
        t.putString("face", face);
        t.putString("sound", sound);
        t.putString("cam", cam.name());
        t.put("when", when.save(r));
        t.put("acts", Act.save(acts, r));
        ListTag l = new ListTag();
        for (Answer a : answers) {
            CompoundTag q = new CompoundTag();
            q.putString("text", a.text);
            q.putInt("to", a.to);
            q.put("when", a.when.save(r));
            q.put("acts", Act.save(a.acts, r));
            l.add(q);
        }
        t.put("answers", l);
        return t;
    }

    static Line load(CompoundTag t, HolderLookup.Provider r) {
        Line n = new Line();
        n.id = t.getInt("id");
        n.text = Tags.cut(t.getString("text"), 600);
        n.anim = Tags.cut(t.getString("anim"), 32);
        n.face = Tags.cut(t.getString("face"), 16);
        n.sound = com.npclive.Legacy.sound(Tags.cut(t.getString("sound"), 128));
        n.cam = Tags.of(Cam.class, t.getString("cam"), Cam.AUTO);
        n.when = Cond.load(t.getCompound("when"), r);
        Act.load(n.acts, t, "acts", r);
        for (Tag e : t.getList("answers", Tag.TAG_COMPOUND)) {
            if (n.answers.size() >= ANSWERS) break;
            CompoundTag q = (CompoundTag) e;
            Answer a = new Answer(Tags.cut(q.getString("text"), 120), q.getInt("to"));
            a.when = Cond.load(q.getCompound("when"), r);
            Act.load(a.acts, q, "acts", r);
            n.answers.add(a);
        }
        return n;
    }
}

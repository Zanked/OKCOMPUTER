package com.zhiteli.talk;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Поручение: шаги по порядку, награда, время и можно ли брать снова. */
public final class Quest {
    public static final int MAX = 16, STEPS = 12;
    public enum Again { ONCE, DAILY, ALWAYS }

    public int id;
    public String title = "", text = "", thanks = "";
    public final List<Step> steps = new ArrayList<>();
    /** Секунды на всё; 0 — без спешки. */
    public int time;
    public Again again = Again.ONCE;
    public int money, xp;
    public final List<ItemStack> prize = new ArrayList<>();
    public final List<Act> acts = new ArrayList<>();

    public static final class Step {
        /** Принести хозяину, отнести другому жителю, поговорить, дойти, нажать на блок, победить, проводить хозяина. */
        public enum Kind { BRING, CARRY, TALK, GO, USE, KILL, ESCORT }

        public Kind kind = Kind.BRING;
        /** Свои слова в записке; пусто — подставятся готовые. */
        public String text = "";
        /** Что скажет житель, когда шаг сделан. */
        public String say = "";
        public ItemStack item = ItemStack.EMPTY;
        /** Сколько предметов, врагов, или номер маршрута, по которому провожать. */
        public int n = 1;
        @Nullable public UUID who;
        /** Имя жителя или вид моба. */
        public String name = "";
        @Nullable public BlockPos pos;
        public int radius = 4;

        public CompoundTag save(HolderLookup.Provider r) {
            CompoundTag t = new CompoundTag();
            t.putString("k", kind.name());
            t.putString("text", text);
            t.putString("say", say);
            t.putString("name", name);
            t.putInt("n", n);
            t.putInt("r", radius);
            if (!item.isEmpty()) t.put("i", item.save(r));
            if (who != null) t.putUUID("who", who);
            if (pos != null) t.putLong("pos", pos.asLong());
            return t;
        }

        static Step load(CompoundTag t, HolderLookup.Provider r) {
            Step s = new Step();
            s.kind = Tags.of(Kind.class, t.getString("k"), Kind.BRING);
            s.text = Tags.cut(t.getString("text"), 80);
            s.say = Tags.cut(t.getString("say"), 300);
            s.name = Tags.cut(t.getString("name"), 80);
            s.n = Math.max(s.kind == Kind.ESCORT ? 0 : 1, Math.min(9999, t.getInt("n")));
            s.radius = Math.max(1, Math.min(64, t.getInt("r")));
            if (t.contains("i")) s.item = ItemStack.parseOptional(r, t.getCompound("i"));
            if (t.hasUUID("who")) s.who = t.getUUID("who");
            if (t.contains("pos")) s.pos = BlockPos.of(t.getLong("pos"));
            return s;
        }
    }

    public CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("title", title);
        t.putString("text", text);
        t.putString("thanks", thanks);
        t.putInt("time", time);
        t.putString("again", again.name());
        t.putInt("money", money);
        t.putInt("xp", xp);
        ListTag l = new ListTag();
        for (Step s : steps) l.add(s.save(r));
        t.put("steps", l);
        l = new ListTag();
        for (ItemStack s : prize) if (!s.isEmpty()) l.add(s.save(r));
        t.put("prize", l);
        t.put("acts", Act.save(acts, r));
        return t;
    }

    public static Quest load(CompoundTag t, HolderLookup.Provider r) {
        Quest q = new Quest();
        q.id = t.getInt("id");
        q.title = Tags.cut(t.getString("title"), 60);
        q.text = Tags.cut(t.getString("text"), 300);
        q.thanks = Tags.cut(t.getString("thanks"), 300);
        q.time = Math.max(0, Math.min(86400, t.getInt("time")));
        q.again = Tags.of(Again.class, t.getString("again"), Again.ONCE);
        q.money = Math.max(0, Math.min(1_000_000, t.getInt("money")));
        q.xp = Math.max(0, Math.min(100_000, t.getInt("xp")));
        for (Tag e : t.getList("steps", Tag.TAG_COMPOUND)) if (q.steps.size() < STEPS) q.steps.add(Step.load((CompoundTag) e, r));
        for (Tag e : t.getList("prize", Tag.TAG_COMPOUND)) if (q.prize.size() < 4) q.prize.add(ItemStack.parseOptional(r, (CompoundTag) e));
        Act.load(q.acts, t, "acts", r);
        return q;
    }
}

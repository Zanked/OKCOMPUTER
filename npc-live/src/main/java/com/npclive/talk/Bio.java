package com.npclive.talk;

import com.npclive.look.Look;
import com.npclive.look.Parts;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Всё о жителе: как выглядит, что делает, куда ходит, о чём говорит. Страница альбома. */
public final class Bio {
    public String name = "", job = "";
    public boolean showName = true, blink = true, watch = true, soft = true;
    public float size = 1;
    /** Голос: какой из своих и насколько высокий. */
    public int voice = 1;
    public float pitch = 1;
    public Look look = new Look();
    public ItemStack main = ItemStack.EMPTY, off = ItemStack.EMPTY, head = ItemStack.EMPTY;
    public String face = "calm";
    /** Что делает дома, по очереди: только движения, звуки и слова. */
    public final List<Act> idle = new ArrayList<>();
    public final List<Route> routes = new ArrayList<>();
    public final List<Line> lines = new ArrayList<>();
    public final List<Quest> quests = new ArrayList<>();
    public final List<Rule> rules = new ArrayList<>();

    public static Bio preset(Parts.Preset p, String name, String job) {
        Bio b = new Bio();
        b.look.set(p);
        b.size = p.size();
        b.name = name;
        b.job = job;
        b.voice = Math.floorMod(p.id().hashCode(), 6);
        return b;
    }

    @Nullable
    public Line line(int id) {
        for (Line l : lines) if (l.id == id) return l;
        return null;
    }

    @Nullable
    public Quest quest(int id) {
        for (Quest q : quests) if (q.id == id) return q;
        return null;
    }

    public int newLine() { return lines.stream().mapToInt(l -> l.id).max().orElse(0) + 1; }
    public int newQuest() { return quests.stream().mapToInt(l -> l.id).max().orElse(0) + 1; }

    public CompoundTag save(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("job", job);
        t.putBoolean("showName", showName);
        t.putBoolean("blink", blink);
        t.putBoolean("watch", watch);
        t.putBoolean("soft", soft);
        t.putFloat("size", size);
        t.putInt("voice", voice);
        t.putFloat("pitch", pitch);
        t.putString("face", face);
        t.put("look", look.save());
        if (!main.isEmpty()) t.put("main", main.save(r));
        if (!off.isEmpty()) t.put("off", off.save(r));
        if (!head.isEmpty()) t.put("head", head.save(r));
        t.put("idle", Act.save(idle, r));
        ListTag a = new ListTag(), b = new ListTag(), c = new ListTag(), d = new ListTag();
        for (Route o : routes) a.add(o.save(r));
        for (Line o : lines) b.add(o.save(r));
        for (Quest o : quests) c.add(o.save(r));
        for (Rule o : rules) d.add(o.save(r));
        t.put("routes", a);
        t.put("lines", b);
        t.put("quests", c);
        t.put("rules", d);
        return t;
    }

    public static Bio load(CompoundTag t, HolderLookup.Provider r) {
        Bio b = new Bio();
        if (t.isEmpty()) return b;
        b.name = Tags.cut(t.getString("name"), 32);
        b.job = Tags.cut(t.getString("job"), 32);
        b.showName = t.getBoolean("showName");
        b.blink = t.getBoolean("blink");
        b.watch = t.getBoolean("watch");
        b.soft = t.getBoolean("soft");
        b.size = Tags.num(t.getFloat("size"), 0.3F, 2);
        b.voice = Math.max(0, Math.min(8, t.getInt("voice")));
        b.pitch = Tags.num(t.getFloat("pitch"), 0.6F, 1.6F);
        b.face = Tags.cut(t.getString("face"), 16);
        b.look = Look.load(t.getCompound("look"));
        b.main = ItemStack.parseOptional(r, t.getCompound("main"));
        b.off = ItemStack.parseOptional(r, t.getCompound("off"));
        b.head = ItemStack.parseOptional(r, t.getCompound("head"));
        Act.load(b.idle, t, "idle", r);
        for (Tag e : t.getList("routes", Tag.TAG_COMPOUND)) if (b.routes.size() < Route.MAX) b.routes.add(Route.load((CompoundTag) e, r));
        for (Tag e : t.getList("lines", Tag.TAG_COMPOUND)) if (b.lines.size() < Line.MAX) b.lines.add(Line.load((CompoundTag) e, r));
        for (Tag e : t.getList("quests", Tag.TAG_COMPOUND)) if (b.quests.size() < Quest.MAX) b.quests.add(Quest.load((CompoundTag) e, r));
        for (Tag e : t.getList("rules", Tag.TAG_COMPOUND)) if (b.rules.size() < Rule.MAX) b.rules.add(Rule.load((CompoundTag) e, r));
        return b;
    }

    /** Команды может вписывать только тот, кому и так разрешено их вводить. */
    public void noCommands() {
        idle.removeIf(Bio::command);
        for (Route o : routes) for (Route.Point p : o.points) p.acts.removeIf(Bio::command);
        for (Line l : lines) {
            l.acts.removeIf(Bio::command);
            for (Line.Answer a : l.answers) a.acts.removeIf(Bio::command);
        }
        for (Quest q : quests) q.acts.removeIf(Bio::command);
        for (Rule u : rules) u.acts.removeIf(Bio::command);
    }

    private static boolean command(Act a) { return a.kind == Act.Kind.COMMAND; }
}

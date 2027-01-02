package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.PedalBlock;
import com.soundgarden.music.Wah;
import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.FiniteAudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Педали: какие включены под ногами у музыканта и что они делают со звуком. */
final class Fx {
    static final int ECHO = 1, WAH = 2, OCTAVE = 4;
    /** Повторов эха и сколько таких звуков может звучать разом во всём мире. */
    static final int REPEATS = 3, MANY = 24;
    /** Как далеко от музыканта педаль ещё его. */
    private static final int REACH = 3;

    private record Later(long at, Runnable what) {}

    private static final List<Later> QUEUE = new ArrayList<>();
    private static final List<ToneSound> ECHOES = new ArrayList<>();

    static void clear() {
        QUEUE.clear();
        ECHOES.clear();
    }

    /** Включённые педали рядом с этим местом. */
    static int around(Vec3 at) {
        var level = Minecraft.getInstance().level;
        int fx = 0;
        if (level == null) return 0;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(at.x, at.y + 0.1, at.z).offset(-REACH, -1, -REACH), BlockPos.containing(at.x, at.y + 0.1, at.z).offset(REACH, 1, REACH))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof PedalBlock b && s.getValue(PedalBlock.ON)) fx |= 1 << b.kind;
        }
        return fx;
    }

    /** «Педали: эхо, вау» или «Педали выключены». */
    static Component name(int fx) {
        if (fx == 0) return Component.translatable("pedal.soundgarden.none");
        MutableComponent c = Component.empty();
        for (int k = 0; k < 3; k++) if ((fx >> k & 1) != 0) {
            if (!c.getSiblings().isEmpty()) c.append(", ");
            c.append(Component.translatable("pedal.soundgarden." + PedalBlock.NAMES[k]));
        }
        return Component.translatable("pedal.soundgarden.on", c);
    }

    // ---------------------------------------------------------------- эхо
    /** Сделать это чуть позже, точно к мигу, а не к такту игры. */
    static void later(long at, Runnable what) { QUEUE.add(new Later(at, what)); }

    static boolean room() { return ECHOES.size() < MANY; }

    static void repeat(ToneSound t) {
        ECHOES.add(t);
        Minecraft.getInstance().getSoundManager().play(t);
    }

    static void frame(long now) {
        for (int i = 0; i < QUEUE.size(); i++) if (QUEUE.get(i).at <= now) {
            Later l = QUEUE.remove(i--);
            l.what.run();
        }
        ECHOES.removeIf(t -> t.isStopped() || t.born + 8000 < now);
    }

    /** Пауза эха: три шестнадцатых — повторы ложатся между долями. */
    static int delay() {
        double step = 15000.0 / Groove.tempo, now = Show.stepHere();
        if (now > 0) step = now;
        double d = step * 3;
        while (d > 460) d /= 2;
        while (d < 200) d *= 2;
        return (int) Math.round(d);
    }

    // ---------------------------------------------------------------- вау
    /** Та же запись, пропущенная через педаль: считается один раз и хранится там же, где остальные звуки игры. */
    static Sound wah(Sound s, boolean loop) {
        if (!s.getLocation().getNamespace().equals(Soundgarden.ID) || s.getLocation().getPath().startsWith("wah/")) return s;
        ResourceLocation id = Soundgarden.id("wah/" + s.getLocation().getPath());
        Sound w = new Sound(id, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, s.getAttenuationDistance());
        Minecraft mc = Minecraft.getInstance();
        Map<ResourceLocation, CompletableFuture<SoundBuffer>> cache = mc.getSoundManager().soundEngine.soundBuffers.cache;
        cache.computeIfAbsent(w.getPath(), k -> CompletableFuture.supplyAsync(() -> {
            try (InputStream in = mc.getResourceManager().open(s.getPath()); FiniteAudioStream a = new JOrbisAudioStream(in)) {
                ByteBuffer b = a.readAll().order(ByteOrder.nativeOrder());
                short[] pcm = new short[b.remaining() / 2];
                for (int i = 0; i < pcm.length; i++) pcm[i] = b.getShort(b.position() + i * 2);
                pcm = Wah.apply(pcm, (int) a.getFormat().getSampleRate(), loop);
                for (int i = 0; i < pcm.length; i++) b.putShort(b.position() + i * 2, pcm[i]);
                return new SoundBuffer(b, a.getFormat());
            } catch (java.io.IOException e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool()));
        return w;
    }

    private Fx() {}
}

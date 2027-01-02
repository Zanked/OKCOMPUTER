package com.cinematicspawn;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «poyavlenie»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("poyavlenie", path); }

    static void copy(Path from, Path to) {
        if (!Files.isRegularFile(from) || Files.exists(to)) return;
        try {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            LogUtils.getLogger().info("Cinematic Spawn: {} is now {}", from.getFileName(), to);
        } catch (IOException e) {
            LogUtils.getLogger().error("Cinematic Spawn: cannot carry over {}", from, e);
        }
    }

    /** Клавиши, которые игрок назначил сам: строки options.txt повторяем под новыми именами. Файл общий у всех модов, поэтому замок тоже общий. */
    static void keys(String from, String to) {
        synchronized (FMLPaths.class) {
            Path f = FMLPaths.GAMEDIR.get().resolve("options.txt");
            if (!Files.isRegularFile(f)) return;
            try {
                List<String> l = new ArrayList<>(Files.readAllLines(f)), add = new ArrayList<>();
                for (String s : l) {
                    if (!s.startsWith("key_" + from) || s.indexOf(':') < 0) continue;
                    String n = "key_" + to + s.substring(4 + from.length());
                    if (l.stream().noneMatch(q -> q.startsWith(n.substring(0, n.indexOf(':') + 1)))) add.add(n);
                }
                if (add.isEmpty()) return;
                l.addAll(add);
                Files.write(f, l);
            } catch (IOException | RuntimeException e) {
                LogUtils.getLogger().warn("Cinematic Spawn: cannot carry over the key bindings", e);
            }
        }
    }

    /** Пометка на игроке под старым именем. */
    static void tag(CompoundTag t, String from, String to) {
        if (!t.contains(from)) return;
        if (!t.contains(to)) t.put(to, t.get(from).copy());
        t.remove(from);
    }

    private Legacy() {}
}

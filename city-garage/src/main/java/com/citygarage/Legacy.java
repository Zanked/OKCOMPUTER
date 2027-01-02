package com.citygarage;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «garage»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("garage", path); }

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
                LogUtils.getLogger().warn("City Garage: cannot carry over the key bindings", e);
            }
        }
    }

    private Legacy() {}
}

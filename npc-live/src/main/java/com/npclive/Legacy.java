package com.npclive;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «zhiteli»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("zhiteli", path); }

    /** Сохранённое в папке мира: пары «старое имя, новое имя». Копируем до загрузки измерений, старый файл остаётся. */
    static void data(MinecraftServer s, String... names) {
        Path root = s.getWorldPath(LevelResource.ROOT);
        List<Path> dirs = new ArrayList<>(List.of(root.resolve("data"), root.resolve("DIM-1/data"), root.resolve("DIM1/data")));
        if (Files.isDirectory(root.resolve("dimensions"))) try (Stream<Path> w = Files.walk(root.resolve("dimensions"), 4)) {
            w.filter(p -> p.endsWith("data") && Files.isDirectory(p)).forEach(dirs::add);
        } catch (IOException | UncheckedIOException e) {
            LogUtils.getLogger().warn("NPC Live: cannot look for old data", e);
        }
        for (Path d : dirs) for (int i = 0; i < names.length; i += 2) copy(d.resolve(names[i] + ".dat"), d.resolve(names[i + 1] + ".dat"));
    }

    static void copy(Path from, Path to) {
        if (!Files.isRegularFile(from) || Files.exists(to)) return;
        try {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            LogUtils.getLogger().info("NPC Live: {} is now {}", from.getFileName(), to);
        } catch (IOException e) {
            LogUtils.getLogger().error("NPC Live: cannot carry over {}", from, e);
        }
    }

    /** Папка игрока переезжает целиком; если её держит другая программа — копируем. */
    static void move(Path from, Path to) {
        if (!Files.isDirectory(from) || Files.exists(to)) return;
        try {
            Files.createDirectories(to.toAbsolutePath().getParent());
            try {
                Files.move(from, to);
            } catch (IOException e) {
                Path part = to.resolveSibling(to.getFileName() + ".part");
                List<Path> all;
                try (Stream<Path> w = Files.walk(from)) { all = w.toList(); }
                for (Path p : all) {
                    Path q = part.resolve(from.relativize(p).toString());
                    if (Files.isDirectory(p)) Files.createDirectories(q);
                    else Files.copy(p, q, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
                Files.move(part, to);
            }
            LogUtils.getLogger().info("NPC Live: folder {} is now {}", from, to);
        } catch (IOException | UncheckedIOException e) {
            LogUtils.getLogger().error("NPC Live: cannot carry over the folder {}", from, e);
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
                LogUtils.getLogger().warn("NPC Live: cannot carry over the key bindings", e);
            }
        }
    }

    /** Звук по записанному имени: если его мод сменил id, вернётся новый. */
    public static String sound(String id) {
        ResourceLocation r = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        return r == null ? id : BuiltInRegistries.SOUND_EVENT.getOptional(r).map(BuiltInRegistries.SOUND_EVENT::getKey).map(ResourceLocation::toString).orElse(id);
    }

    public static String entity(String id) {
        ResourceLocation r = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        return r == null ? id : BuiltInRegistries.ENTITY_TYPE.getOptional(r).map(BuiltInRegistries.ENTITY_TYPE::getKey).map(ResourceLocation::toString).orElse(id);
    }

    private Legacy() {}
}

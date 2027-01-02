package com.soundgarden;

import com.mojang.logging.LogUtils;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «gruppa»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("gruppa", path); }

    static void copy(Path from, Path to) {
        if (!Files.isRegularFile(from) || Files.exists(to)) return;
        try {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            LogUtils.getLogger().info("Soundgarden: {} is now {}", from.getFileName(), to);
        } catch (IOException e) {
            LogUtils.getLogger().error("Soundgarden: cannot carry over {}", from, e);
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
            LogUtils.getLogger().info("Soundgarden: folder {} is now {}", from, to);
        } catch (IOException | UncheckedIOException e) {
            LogUtils.getLogger().error("Soundgarden: cannot carry over the folder {}", from, e);
        }
    }

    private static void rename(Path from, Path to) {
        try {
            if (Files.isRegularFile(from) && !Files.exists(to)) Files.move(from, to);
        } catch (IOException e) {
            LogUtils.getLogger().warn("Soundgarden: {} keeps its old name", from, e);
        }
    }

    /** Папка игры и настройки. */
    static void files() {
        Path game = FMLPaths.GAMEDIR.get(), dir = game.resolve("soundgarden"), conf = FMLPaths.CONFIGDIR.get();
        move(game.resolve("gruppa"), dir);
        rename(dir.resolve("ryvki.txt"), dir.resolve("jerks.txt"));
        rename(dir.resolve("ryvki-old.txt"), dir.resolve("jerks-old.txt"));
        copy(conf.resolve("gruppa-client.toml"), conf.resolve("soundgarden-client.toml"));
    }

    /** Песни, записанные пластинками на сервере, лежат в папке мира. */
    static void world(MinecraftServer s) {
        Path root = s.getWorldPath(LevelResource.ROOT);
        move(root.resolve("gruppa"), root.resolve("soundgarden"));
    }

    /** Путь к песне, запомненный до переезда папки. */
    public static String path(Path game, String s) {
        String was = game.resolve("gruppa") + File.separator;
        return s.startsWith(was) ? game.resolve("soundgarden") + File.separator + s.substring(was.length()) : s;
    }

    /** И обратно: под каким путём эту песню запоминали раньше. */
    public static String was(Path game, String s) {
        String now = game.resolve("soundgarden") + File.separator;
        return s.startsWith(now) ? game.resolve("gruppa") + File.separator + s.substring(now.length()) : s;
    }

    private Legacy() {}
}

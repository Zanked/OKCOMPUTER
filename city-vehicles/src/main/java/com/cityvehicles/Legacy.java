package com.cityvehicles;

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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «marshrut»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("marshrut", path); }

    /** Сохранённое в папке мира: пары «старое имя, новое имя». Копируем до загрузки измерений, старый файл остаётся. */
    static void data(MinecraftServer s, String... names) {
        Path root = s.getWorldPath(LevelResource.ROOT);
        List<Path> dirs = new ArrayList<>(List.of(root.resolve("data"), root.resolve("DIM-1/data"), root.resolve("DIM1/data")));
        if (Files.isDirectory(root.resolve("dimensions"))) try (Stream<Path> w = Files.walk(root.resolve("dimensions"), 4)) {
            w.filter(p -> p.endsWith("data") && Files.isDirectory(p)).forEach(dirs::add);
        } catch (IOException | UncheckedIOException e) {
            LogUtils.getLogger().warn("City Vehicles: cannot look for old data", e);
        }
        for (Path d : dirs) for (int i = 0; i < names.length; i += 2) copy(d.resolve(names[i] + ".dat"), d.resolve(names[i + 1] + ".dat"));
    }

    static void copy(Path from, Path to) {
        if (!Files.isRegularFile(from) || Files.exists(to)) return;
        try {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            LogUtils.getLogger().info("City Vehicles: {} is now {}", from.getFileName(), to);
        } catch (IOException e) {
            LogUtils.getLogger().error("City Vehicles: cannot carry over {}", from, e);
        }
    }

    /** Пометка на игроке под старым именем. */
    static void tag(CompoundTag t, String from, String to) {
        if (!t.contains(from)) return;
        if (!t.contains(to)) t.put(to, t.get(from).copy());
        t.remove(from);
    }

    /** Блок по записанному имени: если его мод сменил id, вернётся новый. */
    public static ResourceLocation block(ResourceLocation id) { return BuiltInRegistries.BLOCK.getOptional(id).map(BuiltInRegistries.BLOCK::getKey).orElse(id); }

    private Legacy() {}
}

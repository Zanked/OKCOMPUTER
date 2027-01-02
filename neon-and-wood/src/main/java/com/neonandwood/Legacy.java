package com.neonandwood;

import com.mojang.logging.LogUtils;
import com.neonandwood.paint.ArtistBoxItem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.Painting;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Раньше мод звался иначе (id «vyveski»). Старые миры и настройки открываются под новым именем: блоки, вещи и файлы находят себя сами. */
public final class Legacy {
    /** Зовётся до регистрации: всё, что есть в мире под старым id, становится тем же самым под новым. */
    static void alias(DeferredRegister<?>... all) {
        for (DeferredRegister<?> r : all) for (DeferredHolder<?, ?> e : r.getEntries()) r.addAlias(old(e.getId().getPath()), e.getId());
    }

    static ResourceLocation old(String path) { return ResourceLocation.fromNamespaceAndPath("vyveski", path); }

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
            LogUtils.getLogger().info("Neon & Wood: folder {} is now {}", from, to);
        } catch (IOException | UncheckedIOException e) {
            LogUtils.getLogger().error("Neon & Wood: cannot carry over the folder {}", from, e);
        }
    }

    /** Картина под старым именем — та же под новым. */
    public static ResourceLocation painting(ResourceLocation id) { return id.getNamespace().equals("vyveski") ? ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, id.getPath()) : id; }

    /** Картины, висевшие до переименования, при загрузке получают новый сюжет — тот же рисунок и размер. */
    static void hang(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof Painting p)) return;
        p.getVariant().unwrapKey().filter(k -> k.location().getNamespace().equals("vyveski")).flatMap(k -> ArtistBoxItem.variant(e.getLevel(), painting(k.location()))).ifPresent(p::setVariant);
    }

    private Legacy() {}
}

package com.cinematicspawn;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Красивое появление: вход в мир, смерть, возрождение, телепорт, порталы и пробуждение. */
@Mod(CinematicSpawn.ID)
public final class CinematicSpawn {
    public static final String ID = "cinematic_spawn";
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BY_NAME = new HashMap<>();
    /** Что умеет только клиент; на сервере — ничего. */
    public static Side CLIENT = v -> {};

    public interface Side { void show(Show v); }

    static {
        for (String s : List.of("gather", "scatter", "land", "veil", "descend", "birds", "farewell", "fold", "ring", "lift", "ding", "slide_open", "slide_close", "car_open", "car_close", "taxi_in", "taxi_out", "wake", "page", "tick", "stamp", "tear"))
            BY_NAME.put(s, SOUNDS.register(s, () -> SoundEvent.createVariableRangeEvent(id(s))));
    }

    public CinematicSpawn(IEventBus bus) {
        Legacy.alias(SOUNDS);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            java.nio.file.Path d = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get();
            Legacy.copy(d.resolve("poyavlenie.json"), d.resolve("cinematic_spawn.json"));
            Legacy.keys("key.poyavlenie.", "key.cinematic_spawn.");
        }
        SOUNDS.register(bus);
        bus.addListener(Net::register);
        Stage.listen();
    }

    public static ResourceLocation id(String s) { return ResourceLocation.fromNamespaceAndPath(ID, s); }
    public static SoundEvent sound(String s) { return BY_NAME.get(s).get(); }
}

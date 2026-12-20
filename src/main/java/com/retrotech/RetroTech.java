package com.retrotech;

import com.retrotech.config.OsConfig;
import com.retrotech.net.ModNetwork;
import com.retrotech.registry.ModBlockEntities;
import com.retrotech.registry.ModBlocks;
import com.retrotech.registry.ModComponents;
import com.retrotech.registry.ModRecipes;
import com.retrotech.registry.ModEntities;
import com.retrotech.registry.ModItems;
import com.retrotech.registry.ModTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(RetroTech.MODID)
public class RetroTech {
    public static final String MODID = "retrotech";

    public RetroTech(IEventBus modBus, ModContainer container) {
        ModBlocks.BLOCKS.register(modBus);
        ModComponents.COMPONENTS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        modBus.addListener(ModEntities::attributes);
        ModTabs.TABS.register(modBus);
        modBus.addListener(ModNetwork::register);
        container.registerConfig(ModConfig.Type.CLIENT, OsConfig.SPEC);
        modBus.addListener(OsConfig::onReload);
    }
}

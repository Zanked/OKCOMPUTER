package com.retrotech;

import com.retrotech.registry.ModBlocks;
import com.retrotech.registry.ModItems;
import com.retrotech.registry.ModTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(RetroTech.MODID)
public class RetroTech {
    public static final String MODID = "retrotech";

    public RetroTech(IEventBus modBus) {
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModTabs.TABS.register(modBus);
    }
}

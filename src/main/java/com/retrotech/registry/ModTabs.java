package com.retrotech.registry;

import com.retrotech.RetroTech;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RetroTech.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.retrotech"))
                    .icon(() -> new ItemStack(ModBlocks.COMPUTER_HONEY.get()))
                    .displayItems((params, out) -> {
                        ModItems.COMPUTERS.forEach(item -> out.accept(item.get()));
                        ModItems.PHONES.forEach(item -> out.accept(item.get()));
                        ModItems.CAMERAS.forEach(item -> out.accept(item.get()));
                    })
                    .build());

    private ModTabs() {}
}

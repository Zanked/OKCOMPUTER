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
                    .icon(() -> new ItemStack(ModItems.PHONE.get()))
                    // свой пастельный фон с той же раскладкой ячеек, лавандовый заголовок
                    .backgroundTexture(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/gui/creative_tab.png"))
                    .withLabelColor(0x6A4F9E)
                    .withSlotColor(0x80FFFFFF)
                    .displayItems((params, out) -> {
                        ModItems.COMPUTERS.forEach(item -> out.accept(item.get()));
                        ModItems.PHONES.forEach(item -> out.accept(item.get()));
                        ModItems.CAMERAS.forEach(item -> out.accept(item.get()));
                    })
                    .build());

    private ModTabs() {}
}

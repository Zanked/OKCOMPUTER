package com.retrotech.registry;

import com.mojang.serialization.Codec;
import com.retrotech.RetroTech;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Свои данные предметов. */
public final class ModComponents {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RetroTech.MODID);

    /** Номер телефона: по нему у каждого телефона свои настройки, приложения и заметки. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PHONE_ID = COMPONENTS.registerComponentType("phone_id",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Собранный пазл-картина: какая картинка и как нарезана. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.retrotech.jigsaw.Picture>> PICTURE = COMPONENTS.registerComponentType("picture",
            b -> b.persistent(com.retrotech.jigsaw.Picture.CODEC).networkSynchronized(com.retrotech.jigsaw.Picture.STREAM));

    /** Сломанный компьютер помнит свой номер, обои и кто на нём входил. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.retrotech.block.ComputerData>> COMPUTER = COMPONENTS.registerComponentType("computer",
            b -> b.persistent(com.retrotech.block.ComputerData.CODEC).networkSynchronized(com.retrotech.block.ComputerData.STREAM));

    private ModComponents() {}
}

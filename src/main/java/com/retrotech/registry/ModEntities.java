package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.entity.CourierCat;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, RetroTech.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<CourierCat>> COURIER = ENTITIES.register("courier",
            () -> EntityType.Builder.<CourierCat>of(CourierCat::new, MobCategory.MISC)
                    .sized(0.6F, 0.95F)
                    .clientTrackingRange(10)
                    .fireImmune()
                    .build("courier"));

    /** Собранный пазл на стене. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.retrotech.jigsaw.PictureEntity>> PICTURE = ENTITIES.register("picture",
            () -> EntityType.Builder.<com.retrotech.jigsaw.PictureEntity>of(com.retrotech.jigsaw.PictureEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build("picture"));

    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(COURIER.get(), CourierCat.attributes().build());
    }

    private ModEntities() {}
}

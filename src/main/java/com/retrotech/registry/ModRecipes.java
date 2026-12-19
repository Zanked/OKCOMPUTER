package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.item.PhoneDyeRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, RetroTech.MODID);

    /** Перекраска телефона красителем — с сохранением его номера (и всех данных). */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<PhoneDyeRecipe>> PHONE_DYE = SERIALIZERS.register("phone_dye",
            () -> new SimpleCraftingRecipeSerializer<>(PhoneDyeRecipe::new));

    private ModRecipes() {}
}

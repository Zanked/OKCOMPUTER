package com.retrotech.item;

import com.retrotech.registry.ModItems;
import com.retrotech.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Любой телефон + краситель (розовый, голубой, жёлтый, белый, бирюзовый) = телефон этого цвета с тем же номером и данными. */
public class PhoneDyeRecipe extends CustomRecipe {
    public PhoneDyeRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Item target(ItemStack dye) {
        if (dye.is(Items.PINK_DYE)) return ModItems.PHONE.get();
        if (dye.is(Items.LIGHT_BLUE_DYE)) return ModItems.PHONE_SKY.get();
        if (dye.is(Items.YELLOW_DYE)) return ModItems.PHONE_HONEY.get();
        if (dye.is(Items.WHITE_DYE)) return ModItems.PHONE_CREAM.get();
        if (dye.is(Items.CYAN_DYE)) return ModItems.PHONE_MINT.get();
        return null;
    }

    /** {телефон, краситель} или null, если в сетке что-то другое. */
    private static ItemStack[] parts(CraftingInput in) {
        ItemStack phone = ItemStack.EMPTY, dye = ItemStack.EMPTY;
        for (int i = 0; i < in.size(); i++) {
            ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof PhoneItem && phone.isEmpty()) phone = s;
            else if (target(s) != null && dye.isEmpty()) dye = s;
            else return null;
        }
        if (phone.isEmpty() || dye.isEmpty() || phone.getItem() == target(dye)) return null;
        return new ItemStack[] {phone, dye};
    }

    @Override
    public boolean matches(CraftingInput in, Level level) {
        return parts(in) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput in, HolderLookup.Provider registries) {
        ItemStack[] p = parts(in);
        if (p == null) return ItemStack.EMPTY;
        ItemStack out = new ItemStack(target(p[1]));
        out.applyComponents(p[0].getComponentsPatch());
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PHONE_DYE.get();
    }
}

package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import com.retrotech.item.ParcelItem;
import com.retrotech.item.PhoneItem;
import net.minecraft.world.item.Item;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RetroTech.MODID);
    public static final List<DeferredItem<BlockItem>> COMPUTERS = new ArrayList<>();

    public static final DeferredItem<ParcelItem> PARCEL_FOOD = ITEMS.register("parcel_food",
            () -> new ParcelItem(ModBlocks.PARCEL_FOOD.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<ParcelItem> PARCEL_TOOLS = ITEMS.register("parcel_tools",
            () -> new ParcelItem(ModBlocks.PARCEL_TOOLS.get(), new Item.Properties().stacksTo(1)));

    public static final DeferredItem<PhoneItem> PHONE = ITEMS.register("phone", () -> new PhoneItem(new Item.Properties().stacksTo(1)));

    static {
        for (DeferredBlock<ComputerBlock> block : ModBlocks.COMPUTERS) {
            COMPUTERS.add(ITEMS.registerSimpleBlockItem(block.getId().getPath(), block));
        }
    }

    private ModItems() {}
}

package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import com.retrotech.item.CameraItem;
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
    public static final DeferredItem<ParcelItem> PARCEL_GAMES = ITEMS.register("parcel_games",
            () -> new ParcelItem(ModBlocks.PARCEL_GAMES.get(), new Item.Properties().stacksTo(1)));

    /** Телефоны пяти расцветок; «phone» — сакура (так он назывался с самого начала). */
    public static final DeferredItem<PhoneItem> PHONE = phone("phone", "sakura");
    public static final DeferredItem<PhoneItem> PHONE_SKY = phone("phone_sky", "sky");
    public static final DeferredItem<PhoneItem> PHONE_HONEY = phone("phone_honey", "honey");
    public static final DeferredItem<PhoneItem> PHONE_CREAM = phone("phone_cream", "cream");
    public static final DeferredItem<PhoneItem> PHONE_MINT = phone("phone_mint", "mint");
    public static final List<DeferredItem<PhoneItem>> PHONES = List.of(PHONE, PHONE_SKY, PHONE_HONEY, PHONE_CREAM, PHONE_MINT);

    private static DeferredItem<PhoneItem> phone(String id, String color) {
        return ITEMS.register(id, () -> new PhoneItem(color, new Item.Properties().stacksTo(1)));
    }

    /** Фотоаппараты-лисички тех же пяти расцветок. */
    public static final List<DeferredItem<CameraItem>> CAMERAS = List.of(camera("sakura"), camera("sky"), camera("honey"), camera("cream"), camera("mint"));

    private static DeferredItem<CameraItem> camera(String color) {
        return ITEMS.register("camera_" + color, () -> new CameraItem(color, new Item.Properties().stacksTo(1)));
    }

    /** Собранный пазл, который вешают на стену. */
    public static final DeferredItem<com.retrotech.jigsaw.PictureItem> PICTURE = ITEMS.register("picture",
            () -> new com.retrotech.jigsaw.PictureItem(new Item.Properties().stacksTo(16)));

    static {
        for (DeferredBlock<ComputerBlock> block : ModBlocks.COMPUTERS) {
            COMPUTERS.add(ITEMS.registerSimpleBlockItem(block.getId().getPath(), block));
        }
    }

    private ModItems() {}
}

package com.perekus;

import com.perekus.block.CanBlock;
import com.perekus.gen.DrinkList;
import com.perekus.item.DrinkItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Перекус: еда и напитки в уютном пиксельном стиле. Пока — газировка в банках своих марок. */
@Mod(Perekus.MODID)
public class Perekus {
    public static final String MODID = "perekus";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredItem<Item> EMPTY_CAN = ITEMS.registerSimpleItem("empty_can", new Item.Properties().stacksTo(16));
    public static final List<DeferredItem<DrinkItem>> DRINKS = new ArrayList<>();

    static {
        for (DrinkList.Drink d : DrinkList.DRINKS) {
            DeferredBlock<CanBlock> block = BLOCKS.register(d.name(), () -> new CanBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(0.3F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY)));
            DRINKS.add(ITEMS.register(d.name(), () -> new DrinkItem(block.get(), new Item.Properties().stacksTo(16).food(food(d.effect())), d.effect())));
        }
        TABS.register("food", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.perekus.food"))
                .icon(() -> new ItemStack(DRINKS.get(0).get()))
                .displayItems((params, out) -> {
                    DRINKS.forEach(i -> out.accept(i.get()));
                    out.accept(EMPTY_CAN.get());
                })
                .build());
    }

    /** Напиток: немного сытости, всегда можно выпить, остаётся пустая банка, у каждой марки свой бонус. */
    private static FoodProperties food(String effect) {
        Holder<MobEffect> e = switch (effect) {
            case "haste" -> MobEffects.DIG_SPEED;
            case "regeneration" -> MobEffects.REGENERATION;
            case "jump" -> MobEffects.JUMP;
            default -> MobEffects.MOVEMENT_SPEED;
        };
        int ticks = effect.equals("regeneration") ? 100 : 400;
        return new FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).alwaysEdible()
                .usingConvertsTo(EMPTY_CAN.get())
                .effect(new MobEffectInstance(e, ticks, 0), 1.0F).build();
    }

    public Perekus(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}

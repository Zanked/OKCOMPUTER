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
    public static final DeferredItem<Item> EMPTY_BOTTLE = ITEMS.registerSimpleItem("empty_bottle", new Item.Properties().stacksTo(16));
    public static final List<DeferredItem<DrinkItem>> DRINKS = new ArrayList<>();

    static {
        for (DrinkList.Drink d : DrinkList.DRINKS) {
            boolean glass = !d.leaves().equals("can") && !d.leaves().equals("none");
            DeferredBlock<CanBlock> block = BLOCKS.register(d.name(), () -> new CanBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(0.3F).sound(glass ? SoundType.GLASS : d.leaves().equals("none") ? SoundType.WOOL : SoundType.LANTERN)
                    .noOcclusion().pushReaction(PushReaction.DESTROY), d.height()));
            String key = d.effects().isEmpty() ? "water" : d.effects().split("[:,]")[0];
            DRINKS.add(ITEMS.register(d.name(), () -> new DrinkItem(block.get(), new Item.Properties().stacksTo(16).food(food(d)), key, d.effects().equals("cure"))));
        }
        TABS.register("food", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.perekus.food"))
                .icon(() -> new ItemStack(DRINKS.get(0).get()))
                .displayItems((params, out) -> {
                    DRINKS.forEach(i -> out.accept(i.get()));
                    out.accept(EMPTY_CAN.get());
                    out.accept(EMPTY_BOTTLE.get());
                })
                .build());
    }

    /** Напиток: немного сытости, всегда можно выпить, остаётся тара; эффекты из списка «эффект:тики». */
    private static FoodProperties food(DrinkList.Drink d) {
        FoodProperties.Builder b = new FoodProperties.Builder().nutrition(d.effects().isEmpty() ? 1 : 2).saturationModifier(0.3F).alwaysEdible();
        switch (d.leaves()) {
            case "can" -> b.usingConvertsTo(EMPTY_CAN.get());
            case "bottle" -> b.usingConvertsTo(EMPTY_BOTTLE.get());
            case "glass" -> b.usingConvertsTo(net.minecraft.world.item.Items.GLASS_BOTTLE);
            default -> { }
        }
        if (!d.effects().isEmpty() && !d.effects().equals("cure")) {
            for (String part : d.effects().split(",")) {
                String[] kv = part.split(":");
                Holder<MobEffect> e = switch (kv[0]) {
                    case "haste" -> MobEffects.DIG_SPEED;
                    case "regeneration" -> MobEffects.REGENERATION;
                    case "jump" -> MobEffects.JUMP;
                    case "strength" -> MobEffects.DAMAGE_BOOST;
                    case "nausea" -> MobEffects.CONFUSION;
                    case "resistance" -> MobEffects.DAMAGE_RESISTANCE;
                    case "night_vision" -> MobEffects.NIGHT_VISION;
                    default -> MobEffects.MOVEMENT_SPEED;
                };
                b.effect(new MobEffectInstance(e, Integer.parseInt(kv[1]), 0), 1.0F);
            }
        }
        return b.build();
    }

    public Perekus(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}

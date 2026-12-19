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
    public static final List<DeferredItem<? extends Item>> FOODS = new ArrayList<>();

    static {
        for (DrinkList.Drink d : DrinkList.DRINKS) {
            boolean glass = !d.leaves().equals("can") && !d.leaves().equals("none");
            DeferredBlock<CanBlock> block = BLOCKS.register(d.name(), () -> new CanBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(0.3F).sound(glass ? SoundType.GLASS : d.leaves().equals("none") ? SoundType.WOOL : SoundType.LANTERN)
                    .noOcclusion().pushReaction(PushReaction.DESTROY), d.height()));
            String key = d.effects().isEmpty() ? "water" : d.effects().split("[:,]")[0];
            DRINKS.add(ITEMS.register(d.name(), () -> new DrinkItem(block.get(), new Item.Properties().stacksTo(16).food(food(d)), key, d.effects().equals("cure"))));
        }
        for (com.perekus.gen.FoodList.Food f : com.perekus.gen.FoodList.FOODS) {
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.3F)
                    .sound(SoundType.WOOL).noOcclusion().pushReaction(PushReaction.DESTROY);
            FoodProperties.Builder food = new FoodProperties.Builder().nutrition(f.nutrition()).saturationModifier(f.saturation());
            if (f.leaves().equals("bowl")) food.usingConvertsTo(net.minecraft.world.item.Items.BOWL);
            if (f.kind().equals("pizza")) {
                DeferredItem<Item> slice = ITEMS.registerSimpleItem(f.name() + "_slice", new Item.Properties().food(food.fast().build()));
                DeferredBlock<com.perekus.block.PizzaBlock> block = BLOCKS.register(f.name(), () -> new com.perekus.block.PizzaBlock(props, slice));
                FOODS.add(ITEMS.register(f.name(), () -> new net.minecraft.world.item.BlockItem(block.get(), new Item.Properties().stacksTo(16)) {
                    @Override
                    public void appendHoverText(ItemStack stack, TooltipContext ctx, java.util.List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
                        tip.add(Component.translatable("tooltip.perekus.pizza").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                    }
                }));
                FOODS.add(slice);
            } else {
                double[] box = f.box();
                DeferredBlock<com.perekus.block.FoodBlock> block = BLOCKS.register(f.name(), () -> new com.perekus.block.FoodBlock(props, box));
                FOODS.add(ITEMS.register(f.name(), () -> new DrinkItem(block.get(), new Item.Properties().stacksTo(16).food(food.build()), "", false, false)));
            }
        }
        TABS.register("food", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.perekus.food"))
                .icon(() -> new ItemStack(DRINKS.get(0).get()))
                .displayItems((params, out) -> {
                    FOODS.forEach(i -> out.accept(i.get()));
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

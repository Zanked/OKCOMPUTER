package com.zanked.dancearcade;

import com.mojang.serialization.Codec;
import com.zanked.dancearcade.block.AirHockeyBlock;
import com.zanked.dancearcade.block.AirHockeyBlockEntity;
import com.zanked.dancearcade.block.ArcadeMachineBlock;
import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import com.zanked.dancearcade.block.ClawMachineBlock;
import com.zanked.dancearcade.block.BoxingMachineBlock;
import com.zanked.dancearcade.block.BoxingMachineBlockEntity;
import com.zanked.dancearcade.block.ClawMachineBlockEntity;
import com.zanked.dancearcade.block.DuckPartyBlock;
import com.zanked.dancearcade.block.DuckPartyBlockEntity;
import com.zanked.dancearcade.block.KingHammerBlock;
import com.zanked.dancearcade.block.CatSlapBlock;
import com.zanked.dancearcade.block.CatSlapBlockEntity;
import com.zanked.dancearcade.block.FeedCapybaraBlock;
import com.zanked.dancearcade.block.FeedCapybaraBlockEntity;
import com.zanked.dancearcade.block.KingHammerBlockEntity;
import com.zanked.dancearcade.block.CottonCandyMachineBlock;
import com.zanked.dancearcade.block.CottonCandyMachineBlockEntity;
import com.zanked.dancearcade.block.DinoDentistBlock;
import com.zanked.dancearcade.block.DinoDentistBlockEntity;
import com.zanked.dancearcade.block.PrizeShopBlock;
import com.zanked.dancearcade.block.PrizeShopBlockEntity;
import com.zanked.dancearcade.block.WhacAMoleBlock;
import com.zanked.dancearcade.block.WhacAMoleBlockEntity;
import com.zanked.dancearcade.client.AirHockeyRenderer;
import com.zanked.dancearcade.client.ArcadeMachineRenderer;
import com.zanked.dancearcade.client.BoxingMachineRenderer;
import com.zanked.dancearcade.client.ClawMachineRenderer;
import com.zanked.dancearcade.client.DuckPartyRenderer;
import com.zanked.dancearcade.client.CatSlapRenderer;
import com.zanked.dancearcade.client.FeedCapybaraRenderer;
import com.zanked.dancearcade.client.KingHammerRenderer;
import com.zanked.dancearcade.client.CottonCandyRenderer;
import com.zanked.dancearcade.client.DinoDentistRenderer;
import com.zanked.dancearcade.client.SoapBubbleRenderer;
import com.zanked.dancearcade.client.ToyRenderer;
import com.zanked.dancearcade.client.WhacAMoleRenderer;
import com.zanked.dancearcade.client.MiniArcadeCameraController;
import com.zanked.dancearcade.client.PrizeShopRenderer;
import com.zanked.dancearcade.entity.SoapBubbleEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcModel;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import com.zanked.dancearcade.block.ArcColor;
import com.zanked.dancearcade.item.ArcMachineItem;
import com.zanked.dancearcade.item.ArcadeCardItem;
import com.zanked.dancearcade.network.LivePayload;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import com.zanked.dancearcade.item.BubbleWandItem;
import com.zanked.dancearcade.item.CottonCandyItem;
import com.zanked.dancearcade.item.CroissantSquishyItem;
import com.zanked.dancearcade.item.DessertSquishyItem;
import com.zanked.dancearcade.item.FidgetToyItem;
import com.zanked.dancearcade.item.GummyBearItem;
import com.zanked.dancearcade.item.KeycapClickerItem;
import com.zanked.dancearcade.item.KineticSandItem;
import com.zanked.dancearcade.item.PlushieToyItem;
import com.zanked.dancearcade.item.SlimeJarItem;
import com.zanked.dancearcade.item.TamagotchiItem;
import com.zanked.dancearcade.item.TicketItem;
import com.zanked.dancearcade.item.WaterRingGameItem;
import com.zanked.dancearcade.network.AirHockeyActionPayload;
import com.zanked.dancearcade.network.AirHockeyFocusPayload;
import com.zanked.dancearcade.network.ClawActionPayload;
import com.zanked.dancearcade.network.ArcadeMiniActionPayload;
import com.zanked.dancearcade.network.ArcadeMiniFocusPayload;
import com.zanked.dancearcade.network.ClawFocusPayload;
import com.zanked.dancearcade.network.DanceActionPayload;
import com.zanked.dancearcade.network.DanceAudioPayload;
import com.zanked.dancearcade.network.DinoActionPayload;
import com.zanked.dancearcade.network.DinoFocusPayload;
import com.zanked.dancearcade.network.MoleActionPayload;
import com.zanked.dancearcade.network.MoleFocusPayload;
import com.zanked.dancearcade.network.ShopBuyPayload;
import com.zanked.dancearcade.network.TicketPayload;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(DanceArcadeMod.MODID)
public class DanceArcadeMod {
    public static final String MODID = "dancearcade";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> POP_MASK =
            DATA_COMPONENTS.register("pop_mask", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    /** Сколько игр осталось на аркадной карточке. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PLAYS =
            DATA_COMPONENTS.register("plays", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TAMA_DATA =
            DATA_COMPONENTS.register("tama_data", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    // 3D Iridescent Soap Bubble Entity
    public static final DeferredHolder<EntityType<?>, EntityType<SoapBubbleEntity>> SOAP_BUBBLE =
            ENTITIES.register("soap_bubble", () -> EntityType.Builder.<SoapBubbleEntity>of(SoapBubbleEntity::new, MobCategory.MISC)
                    .sized(0.28f, 0.28f)
                    .clientTrackingRange(4)
                    .updateInterval(2)
                    .build("soap_bubble"));

    private static BlockBehaviour.Properties arcadeProps() {
        return BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 14);
    }

    private static BlockBehaviour.Properties toyBlockProps() {
        return BlockBehaviour.Properties.of().strength(1.2F, 3.0F).sound(SoundType.WOOD).noOcclusion();
    }

    // 4 Dance Live Arcade Machines
    public static final DeferredBlock<Block> ARCADE_MACHINE = BLOCKS.register("arcade_machine", () -> new ArcadeMachineBlock(arcadeProps(), 0));
    public static final DeferredBlock<Block> ARCADE_MACHINE_CYAN = BLOCKS.register("arcade_machine_cyan", () -> new ArcadeMachineBlock(arcadeProps(), 1));
    public static final DeferredBlock<Block> ARCADE_MACHINE_PINK = BLOCKS.register("arcade_machine_pink", () -> new ArcadeMachineBlock(arcadeProps(), 2));
    public static final DeferredBlock<Block> ARCADE_MACHINE_CRIMSON = BLOCKS.register("arcade_machine_crimson", () -> new ArcadeMachineBlock(arcadeProps(), 3));

    // 4 Mini Tabletop Low-Poly Dino Dentist Toys
    public static final DeferredBlock<Block> DINO_DENTIST = BLOCKS.register("dino_dentist", () -> new DinoDentistBlock(toyBlockProps(), 0));
    public static final DeferredBlock<Block> DINO_DENTIST_MINT = BLOCKS.register("dino_dentist_mint", () -> new DinoDentistBlock(toyBlockProps(), 1));
    public static final DeferredBlock<Block> DINO_DENTIST_PINK = BLOCKS.register("dino_dentist_pink", () -> new DinoDentistBlock(toyBlockProps(), 2));
    public static final DeferredBlock<Block> DINO_DENTIST_PEACH = BLOCKS.register("dino_dentist_peach", () -> new DinoDentistBlock(toyBlockProps(), 3));

    // Whac-A-Mole + Neon Air Hockey + Cotton Candy Machine + Bear Claw Machine!
    public static final DeferredBlock<Block> WHAC_A_MOLE = BLOCKS.register("whac_a_mole", () -> new WhacAMoleBlock(toyBlockProps()));
    public static final DeferredBlock<Block> AIR_HOCKEY = BLOCKS.register("air_hockey", () -> new AirHockeyBlock(arcadeProps()));
    public static final DeferredBlock<Block> COTTON_CANDY_MACHINE = BLOCKS.register("cotton_candy_machine", () -> new CottonCandyMachineBlock(arcadeProps()));
    public static final DeferredBlock<Block> CLAW_MACHINE = BLOCKS.register("claw_machine", () -> new ClawMachineBlock(arcadeProps()));
    public static final DeferredBlock<Block> DUCK_PARTY = BLOCKS.register("duck_party", () -> new DuckPartyBlock(arcadeProps()));
    public static final DeferredBlock<Block> KING_HAMMER = BLOCKS.register("king_hammer", () -> new KingHammerBlock(arcadeProps()));
    public static final DeferredBlock<Block> BOXING_MACHINE = BLOCKS.register("boxing_machine", () -> new BoxingMachineBlock(arcadeProps()));
    public static final DeferredBlock<Block> CAT_SLAP = BLOCKS.register("cat_slap", () -> new CatSlapBlock(arcadeProps()));
    public static final DeferredBlock<Block> FEED_CAPYBARA = BLOCKS.register("feed_capybara", () -> new FeedCapybaraBlock(arcadeProps()));

    public static final DeferredBlock<Block> PRIZE_SHOP = BLOCKS.register("prize_shop", () -> new PrizeShopBlock(arcadeProps().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    // Block Items
    public static final DeferredItem<BlockItem> ARCADE_MACHINE_ITEM = ITEMS.registerSimpleBlockItem("arcade_machine", ARCADE_MACHINE);
    public static final DeferredItem<BlockItem> ARCADE_MACHINE_CYAN_ITEM = ITEMS.registerSimpleBlockItem("arcade_machine_cyan", ARCADE_MACHINE_CYAN);
    public static final DeferredItem<BlockItem> ARCADE_MACHINE_PINK_ITEM = ITEMS.registerSimpleBlockItem("arcade_machine_pink", ARCADE_MACHINE_PINK);
    public static final DeferredItem<BlockItem> ARCADE_MACHINE_CRIMSON_ITEM = ITEMS.registerSimpleBlockItem("arcade_machine_crimson", ARCADE_MACHINE_CRIMSON);

    public static final DeferredItem<BlockItem> DINO_DENTIST_ITEM = ITEMS.registerSimpleBlockItem("dino_dentist", DINO_DENTIST);
    public static final DeferredItem<BlockItem> DINO_DENTIST_MINT_ITEM = ITEMS.registerSimpleBlockItem("dino_dentist_mint", DINO_DENTIST_MINT);
    public static final DeferredItem<BlockItem> DINO_DENTIST_PINK_ITEM = ITEMS.registerSimpleBlockItem("dino_dentist_pink", DINO_DENTIST_PINK);
    public static final DeferredItem<BlockItem> DINO_DENTIST_PEACH_ITEM = ITEMS.registerSimpleBlockItem("dino_dentist_peach", DINO_DENTIST_PEACH);
    public static final DeferredItem<BlockItem> WHAC_A_MOLE_ITEM = ITEMS.register("whac_a_mole", () -> new ArcMachineItem(WHAC_A_MOLE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> AIR_HOCKEY_ITEM = ITEMS.register("air_hockey", () -> new ArcMachineItem(AIR_HOCKEY.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> COTTON_CANDY_MACHINE_ITEM = ITEMS.register("cotton_candy_machine", () -> new ArcMachineItem(COTTON_CANDY_MACHINE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> CLAW_MACHINE_ITEM = ITEMS.register("claw_machine", () -> new ArcMachineItem(CLAW_MACHINE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> DUCK_PARTY_ITEM = ITEMS.register("duck_party", () -> new ArcMachineItem(DUCK_PARTY.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> KING_HAMMER_ITEM = ITEMS.register("king_hammer", () -> new ArcMachineItem(KING_HAMMER.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> BOXING_MACHINE_ITEM = ITEMS.register("boxing_machine", () -> new ArcMachineItem(BOXING_MACHINE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> CAT_SLAP_ITEM = ITEMS.register("cat_slap", () -> new ArcMachineItem(CAT_SLAP.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> FEED_CAPYBARA_ITEM = ITEMS.register("feed_capybara", () -> new ArcMachineItem(FEED_CAPYBARA.get(), new Item.Properties()));

    public static final DeferredItem<BlockItem> PRIZE_SHOP_ITEM = ITEMS.register("prize_shop", () -> new ArcMachineItem(PRIZE_SHOP.get(), new Item.Properties()));

    // Билеты
    public static final DeferredItem<Item> ARCADE_CARD = ITEMS.register("arcade_card", () -> new ArcadeCardItem(new Item.Properties()));
    public static final DeferredItem<Item> TICKET = ITEMS.register("ticket", () -> new TicketItem(TicketItem.Kind.SINGLE, new Item.Properties()));
    public static final DeferredItem<Item> TICKET_ROLL = ITEMS.register("ticket_roll", () -> new TicketItem(TicketItem.Kind.ROLL, new Item.Properties()));
    public static final DeferredItem<Item> GOLDEN_TICKET = ITEMS.register("golden_ticket", () -> new TicketItem(TicketItem.Kind.GOLD, new Item.Properties()));

    // New v17 Retro & ASMR Toys + Claw Machine Collectible Plushies!
    public static final DeferredItem<Item> WATER_RING_GAME = ITEMS.register("water_ring_game", () -> new WaterRingGameItem(new Item.Properties()));
    public static final DeferredItem<Item> KINETIC_SAND = ITEMS.register("kinetic_sand", () -> new KineticSandItem(new Item.Properties()));
    public static final DeferredItem<Item> CROISSANT_SQUISHY = ITEMS.register("croissant_squishy", () -> new CroissantSquishyItem(new Item.Properties()));
    public static final DeferredItem<Item> MACARON_VANILLA_SQUISHY = ITEMS.register("macaron_vanilla_squishy", () -> new DessertSquishyItem(DessertSquishyItem.DessertType.MACARON_VANILLA, new Item.Properties()));
    public static final DeferredItem<Item> MACARON_MATCHA_SQUISHY = ITEMS.register("macaron_matcha_squishy", () -> new DessertSquishyItem(DessertSquishyItem.DessertType.MACARON_MATCHA, new Item.Properties()));
    public static final DeferredItem<Item> MACARON_STRAWBERRY_SQUISHY = ITEMS.register("macaron_strawberry_squishy", () -> new DessertSquishyItem(DessertSquishyItem.DessertType.MACARON_STRAWBERRY, new Item.Properties()));
    public static final DeferredItem<Item> OREO_SQUISHY = ITEMS.register("oreo_squishy", () -> new DessertSquishyItem(DessertSquishyItem.DessertType.OREO, new Item.Properties()));
    public static final DeferredItem<Item> CHEESE_SQUISHY = ITEMS.register("cheese_squishy", () -> new DessertSquishyItem(DessertSquishyItem.DessertType.CHEESE, new Item.Properties()));
    public static final DeferredItem<Item> KEYCAP_CLICKER_WHITE = ITEMS.register("keycap_clicker_white", () -> new KeycapClickerItem(new Item.Properties(), false));
    public static final DeferredItem<Item> KEYCAP_CLICKER_BLACK = ITEMS.register("keycap_clicker_black", () -> new KeycapClickerItem(new Item.Properties(), true));
    public static final DeferredItem<Item> PLUSH_CAT_BLUE = ITEMS.register("plush_cat_blue", () -> new PlushieToyItem(new Item.Properties(), 0));
    public static final DeferredItem<Item> PLUSH_CAT_WHITE = ITEMS.register("plush_cat_white", () -> new PlushieToyItem(new Item.Properties(), 1));
    public static final DeferredItem<Item> PLUSH_CAT_PURPLE = ITEMS.register("plush_cat_purple", () -> new PlushieToyItem(new Item.Properties(), 2));
    public static final DeferredItem<Item> PLUSH_CHICK = ITEMS.register("plush_chick", () -> new PlushieToyItem(new Item.Properties(), 3));
    public static final DeferredItem<Item> PLUSH_CAPYBARA = ITEMS.register("plush_capybara", () -> new PlushieToyItem(new Item.Properties(), 4));
    public static final DeferredItem<Item> PLUSH_BUNNY = ITEMS.register("plush_bunny", () -> new PlushieToyItem(new Item.Properties(), 5));
    public static final DeferredItem<Item> PLUSH_FROG = ITEMS.register("plush_frog", () -> new PlushieToyItem(new Item.Properties(), 6));
    public static final DeferredItem<Item> PLUSH_PENGUIN = ITEMS.register("plush_penguin", () -> new PlushieToyItem(new Item.Properties(), 7));
    public static final DeferredItem<Item> PLUSH_STAR_CAT = ITEMS.register("plush_star_cat", () -> new PlushieToyItem(new Item.Properties(), 8));

    // Tamagotchis, Slime Jar, Gummy Bears & Cotton Candies
    public static final DeferredItem<Item> TAMAGOTCHI = ITEMS.register("tamagotchi", () -> new TamagotchiItem(new Item.Properties(), 0));
    public static final DeferredItem<Item> TAMAGOTCHI_PINK = ITEMS.register("tamagotchi_pink", () -> new TamagotchiItem(new Item.Properties(), 1));
    public static final DeferredItem<Item> TAMAGOTCHI_LAVENDER = ITEMS.register("tamagotchi_lavender", () -> new TamagotchiItem(new Item.Properties(), 2));
    public static final DeferredItem<Item> TAMAGOTCHI_MINT = ITEMS.register("tamagotchi_mint", () -> new TamagotchiItem(new Item.Properties(), 3));
    public static final DeferredItem<Item> TAMAGOTCHI_YELLOW = ITEMS.register("tamagotchi_yellow", () -> new TamagotchiItem(new Item.Properties(), 4));
    public static final DeferredItem<Item> SLIME_JAR = ITEMS.register("slime_jar", () -> new SlimeJarItem(new Item.Properties()));
    public static final DeferredItem<Item> GUMMY_BEAR_BLUE = ITEMS.register("gummy_bear_blue", () -> new GummyBearItem(new Item.Properties(), 0));
    public static final DeferredItem<Item> GUMMY_BEAR_PINK = ITEMS.register("gummy_bear_pink", () -> new GummyBearItem(new Item.Properties(), 1));
    public static final DeferredItem<Item> GUMMY_BEAR_MINT = ITEMS.register("gummy_bear_mint", () -> new GummyBearItem(new Item.Properties(), 2));
    public static final DeferredItem<Item> GUMMY_BEAR_PEACH = ITEMS.register("gummy_bear_peach", () -> new GummyBearItem(new Item.Properties(), 3));
    public static final DeferredItem<Item> COTTON_CANDY_PINK = ITEMS.register("cotton_candy_pink", () -> new CottonCandyItem(new Item.Properties(), 0));
    public static final DeferredItem<Item> COTTON_CANDY_BLUE = ITEMS.register("cotton_candy_blue", () -> new CottonCandyItem(new Item.Properties(), 1));
    public static final DeferredItem<Item> COTTON_CANDY_MINT = ITEMS.register("cotton_candy_mint", () -> new CottonCandyItem(new Item.Properties(), 2));
    public static final DeferredItem<Item> COTTON_CANDY_RAINBOW = ITEMS.register("cotton_candy_rainbow", () -> new CottonCandyItem(new Item.Properties(), 3));

    // Antistress Fidget Toys
    public static final DeferredItem<Item> MESH_SLIME_BALL = ITEMS.register("mesh_slime_ball",
            () -> new FidgetToyItem(new Item.Properties(), FidgetToyItem.FidgetType.MESH_SLIME));
    public static final DeferredItem<Item> POP_IT = ITEMS.register("pop_it",
            () -> new FidgetToyItem(new Item.Properties(), FidgetToyItem.FidgetType.POP_IT));
    public static final DeferredItem<Item> TABA_PAW = ITEMS.register("taba_paw",
            () -> new FidgetToyItem(new Item.Properties(), FidgetToyItem.FidgetType.TABA_PAW));
    public static final DeferredItem<Item> BUTTER_SQUISHY = ITEMS.register("butter_squishy",
            () -> new FidgetToyItem(new Item.Properties(), FidgetToyItem.FidgetType.BUTTER_SQUISHY));
    public static final DeferredItem<Item> CHOCOLATE_SQUISHY = ITEMS.register("chocolate_squishy",
            () -> new FidgetToyItem(new Item.Properties(), FidgetToyItem.FidgetType.CHOCOLATE_SQUISHY));

    // 4 Sea-Creature Bubble Wands
    public static final DeferredItem<Item> BUBBLE_WAND_PINK = ITEMS.register("bubble_wand_pink", () -> new BubbleWandItem(new Item.Properties(), 0));
    public static final DeferredItem<Item> BUBBLE_WAND_MINT = ITEMS.register("bubble_wand_mint", () -> new BubbleWandItem(new Item.Properties(), 1));
    public static final DeferredItem<Item> BUBBLE_WAND_YELLOW = ITEMS.register("bubble_wand_yellow", () -> new BubbleWandItem(new Item.Properties(), 2));
    public static final DeferredItem<Item> BUBBLE_WAND_BLUE = ITEMS.register("bubble_wand_blue", () -> new BubbleWandItem(new Item.Properties(), 3));

    // Block Entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArcadeMachineBlockEntity>> ARCADE_BE =
            BLOCK_ENTITIES.register("arcade_machine", () ->
                    BlockEntityType.Builder.of(
                            ArcadeMachineBlockEntity::new,
                            ARCADE_MACHINE.get(),
                            ARCADE_MACHINE_CYAN.get(),
                            ARCADE_MACHINE_PINK.get(),
                            ARCADE_MACHINE_CRIMSON.get()
                    ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DinoDentistBlockEntity>> DINO_BE =
            BLOCK_ENTITIES.register("dino_dentist", () ->
                    BlockEntityType.Builder.of(
                            DinoDentistBlockEntity::new,
                            DINO_DENTIST.get(),
                            DINO_DENTIST_MINT.get(),
                            DINO_DENTIST_PINK.get(),
                            DINO_DENTIST_PEACH.get()
                    ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WhacAMoleBlockEntity>> WHAC_BE =
            BLOCK_ENTITIES.register("whac_a_mole", () ->
                    BlockEntityType.Builder.of(WhacAMoleBlockEntity::new, WHAC_A_MOLE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AirHockeyBlockEntity>> AIR_HOCKEY_BE =
            BLOCK_ENTITIES.register("air_hockey", () ->
                    BlockEntityType.Builder.of(AirHockeyBlockEntity::new, AIR_HOCKEY.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CottonCandyMachineBlockEntity>> COTTON_CANDY_BE =
            BLOCK_ENTITIES.register("cotton_candy_machine", () ->
                    BlockEntityType.Builder.of(CottonCandyMachineBlockEntity::new, COTTON_CANDY_MACHINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ClawMachineBlockEntity>> CLAW_BE =
            BLOCK_ENTITIES.register("claw_machine", () ->
                    BlockEntityType.Builder.of(ClawMachineBlockEntity::new, CLAW_MACHINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DuckPartyBlockEntity>> DUCK_PARTY_BE =
            BLOCK_ENTITIES.register("duck_party", () ->
                    BlockEntityType.Builder.of(DuckPartyBlockEntity::new, DUCK_PARTY.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KingHammerBlockEntity>> KING_HAMMER_BE =
            BLOCK_ENTITIES.register("king_hammer", () ->
                    BlockEntityType.Builder.of(KingHammerBlockEntity::new, KING_HAMMER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BoxingMachineBlockEntity>> BOXING_BE =
            BLOCK_ENTITIES.register("boxing_machine", () ->
                    BlockEntityType.Builder.of(BoxingMachineBlockEntity::new, BOXING_MACHINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CatSlapBlockEntity>> CAT_SLAP_BE =
            BLOCK_ENTITIES.register("cat_slap", () ->
                    BlockEntityType.Builder.of(CatSlapBlockEntity::new, CAT_SLAP.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FeedCapybaraBlockEntity>> FEED_CAPYBARA_BE =
            BLOCK_ENTITIES.register("feed_capybara", () ->
                    BlockEntityType.Builder.of(FeedCapybaraBlockEntity::new, FEED_CAPYBARA.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrizeShopBlockEntity>> PRIZE_SHOP_BE =
            BLOCK_ENTITIES.register("prize_shop", () ->
                    BlockEntityType.Builder.of(PrizeShopBlockEntity::new, PRIZE_SHOP.get()).build(null));

    // Sounds
    public static final DeferredHolder<SoundEvent, SoundEvent> SONG_NEON_PULSE = registerSound("song_neon_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> SONG_CYBER_RUSH = registerSound("song_cyber_rush");
    public static final DeferredHolder<SoundEvent, SoundEvent> SONG_HYPER_STEP = registerSound("song_hyper_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_PERFECT = registerSound("hit_perfect");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_MISS = registerSound("hit_miss");
    public static final DeferredHolder<SoundEvent, SoundEvent> DINO_CLICK = registerSound("dino_click");
    public static final DeferredHolder<SoundEvent, SoundEvent> DINO_CHOMP = registerSound("dino_chomp");
    public static final DeferredHolder<SoundEvent, SoundEvent> DINO_TICK = registerSound("dino_tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_POP = registerSound("fidget_pop");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_SLIME = registerSound("fidget_slime");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_SQUISH = registerSound("fidget_squish");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_BUTTER = registerSound("fidget_butter");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_CHOCOLATE = registerSound("fidget_chocolate");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIDGET_CROISSANT = registerSound("fidget_croissant");
    public static final DeferredHolder<SoundEvent, SoundEvent> KINETIC_SAND_CUT = registerSound("kinetic_sand_cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> KEYCAP_THOCK = registerSound("keycap_thock");
    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_GAME_JET = registerSound("water_game_jet");
    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_GAME_SCORE = registerSound("water_game_score");
    public static final DeferredHolder<SoundEvent, SoundEvent> CLAW_MOTOR = registerSound("claw_motor");
    public static final DeferredHolder<SoundEvent, SoundEvent> CLAW_GRAB = registerSound("claw_grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> CLAW_WIN = registerSound("claw_win");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLUSH_SQUEAK = registerSound("plush_squeak");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAMMER_SQUEAK = registerSound("hammer_squeak");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLE_BONK = registerSound("mole_bonk");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLE_POP = registerSound("mole_pop");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOLE_BOMB = registerSound("mole_bomb");
    public static final DeferredHolder<SoundEvent, SoundEvent> BUBBLE_BLOW = registerSound("bubble_blow");
    public static final DeferredHolder<SoundEvent, SoundEvent> BUBBLE_POP = registerSound("bubble_pop");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOCKEY_HIT = registerSound("hockey_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOCKEY_WALL = registerSound("hockey_wall");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOCKEY_GOAL = registerSound("hockey_goal");
    public static final DeferredHolder<SoundEvent, SoundEvent> TAMA_BEEP = registerSound("tama_beep");
    public static final DeferredHolder<SoundEvent, SoundEvent> TAMA_HAPPY = registerSound("tama_happy");
    public static final DeferredHolder<SoundEvent, SoundEvent> COTTON_SPIN = registerSound("cotton_spin");
    public static final DeferredHolder<SoundEvent, SoundEvent> COTTON_READY = registerSound("cotton_ready");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUMMY_WOBBLE = registerSound("gummy_wobble");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLIME_JAR_OPEN = registerSound("slime_jar_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLIME_JAR_STRETCH = registerSound("slime_jar_stretch");
    public static final DeferredHolder<SoundEvent, SoundEvent> TICKET_PRINT = registerSound("ticket_print");
    public static final DeferredHolder<SoundEvent, SoundEvent> TICKET_EAT = registerSound("ticket_eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRIZE_BELL = registerSound("prize_bell");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ARCADE_MACHINES_TAB = CREATIVE_TABS.register("arcade_machines_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.dancearcade.machines"))
                    .icon(() -> CLAW_MACHINE_ITEM.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        // 1. Dance Live (4 colors)
                        output.accept(ARCADE_MACHINE_ITEM.get());
                        output.accept(ARCADE_MACHINE_CYAN_ITEM.get());
                        output.accept(ARCADE_MACHINE_PINK_ITEM.get());
                        output.accept(ARCADE_MACHINE_CRIMSON_ITEM.get());
                        // 2. Prize & Treat Machines
                        colors(output, CLAW_MACHINE.get());
                        colors(output, COTTON_CANDY_MACHINE.get());
                        // 3. Arcade Tables & Reflex Games
                        colors(output, AIR_HOCKEY.get());
                        colors(output, WHAC_A_MOLE.get());
                        colors(output, DUCK_PARTY.get());
                        colors(output, CAT_SLAP.get());
                        colors(output, FEED_CAPYBARA.get());
                        // 4. Strength Testers
                        colors(output, KING_HAMMER.get());
                        colors(output, BOXING_MACHINE.get());
                        // 5. Билеты и лавка призов
                        colors(output, PRIZE_SHOP.get());
                        output.accept(com.zanked.dancearcade.game.Plays.card(com.zanked.dancearcade.game.Plays.FULL));
                        output.accept(TICKET.get());
                        output.accept(TICKET_ROLL.get());
                        output.accept(GOLDEN_TICKET.get());
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> DANCE_TAB = CREATIVE_TABS.register("dance_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.dancearcade.toys"))
                    .icon(() -> MACARON_STRAWBERRY_SQUISHY.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        // 1. Tabletop Toys: Dino Dentist (4 colors)
                        output.accept(DINO_DENTIST_ITEM.get());
                        output.accept(DINO_DENTIST_MINT_ITEM.get());
                        output.accept(DINO_DENTIST_PINK_ITEM.get());
                        output.accept(DINO_DENTIST_PEACH_ITEM.get());
                        // 2. Retro Handhelds & Clickers (5 Tamagotchis + Water Game + 2 Keycaps)
                        output.accept(TAMAGOTCHI.get());
                        output.accept(TAMAGOTCHI_PINK.get());
                        output.accept(TAMAGOTCHI_LAVENDER.get());
                        output.accept(TAMAGOTCHI_MINT.get());
                        output.accept(TAMAGOTCHI_YELLOW.get());
                        output.accept(WATER_RING_GAME.get());
                        output.accept(KEYCAP_CLICKER_WHITE.get());
                        output.accept(KEYCAP_CLICKER_BLACK.get());
                        // 3. Fidgets, Slimes & Kinetic Sand
                        output.accept(POP_IT.get());
                        output.accept(TABA_PAW.get());
                        output.accept(MESH_SLIME_BALL.get());
                        output.accept(SLIME_JAR.get());
                        output.accept(KINETIC_SAND.get());
                        // 4. Food & Dessert Squishies
                        output.accept(BUTTER_SQUISHY.get());
                        output.accept(CHOCOLATE_SQUISHY.get());
                        output.accept(CROISSANT_SQUISHY.get());
                        output.accept(MACARON_VANILLA_SQUISHY.get());
                        output.accept(MACARON_MATCHA_SQUISHY.get());
                        output.accept(MACARON_STRAWBERRY_SQUISHY.get());
                        output.accept(OREO_SQUISHY.get());
                        output.accept(CHEESE_SQUISHY.get());
                        // 5. Gummy Bears (4 flavors)
                        output.accept(GUMMY_BEAR_BLUE.get());
                        output.accept(GUMMY_BEAR_PINK.get());
                        output.accept(GUMMY_BEAR_MINT.get());
                        output.accept(GUMMY_BEAR_PEACH.get());
                        // 6. Cotton Candy (4 flavors)
                        output.accept(COTTON_CANDY_PINK.get());
                        output.accept(COTTON_CANDY_BLUE.get());
                        output.accept(COTTON_CANDY_MINT.get());
                        output.accept(COTTON_CANDY_RAINBOW.get());
                        // 7. Bubble Wands (4 colors)
                        output.accept(BUBBLE_WAND_PINK.get());
                        output.accept(BUBBLE_WAND_MINT.get());
                        output.accept(BUBBLE_WAND_YELLOW.get());
                        output.accept(BUBBLE_WAND_BLUE.get());
                        // 8. Collectible Plushies (9 items = 1 full row)
                        output.accept(PLUSH_CAT_BLUE.get());
                        output.accept(PLUSH_CAT_WHITE.get());
                        output.accept(PLUSH_CAT_PURPLE.get());
                        output.accept(PLUSH_CHICK.get());
                        output.accept(PLUSH_CAPYBARA.get());
                        output.accept(PLUSH_BUNNY.get());
                        output.accept(PLUSH_FROG.get());
                        output.accept(PLUSH_PENGUIN.get());
                        output.accept(PLUSH_STAR_CAT.get());
                    })
                    .build());

    /** Все четыре расцветки автомата. */
    private static void colors(CreativeModeTab.Output output, Block block) {
        for (int c = 0; c < 5; c++) output.accept(ArcColor.stack(block, c));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerSound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    public DanceArcadeMod(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        ENTITIES.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        SOUNDS.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        modEventBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("44");
        registrar.playToServer(DanceActionPayload.TYPE, DanceActionPayload.STREAM_CODEC, DanceActionPayload::handleOnServer);
        registrar.playToClient(DanceAudioPayload.TYPE, DanceAudioPayload.STREAM_CODEC, DanceAudioPayload::handleOnClient);
        registrar.playToServer(DinoActionPayload.TYPE, DinoActionPayload.STREAM_CODEC, DinoActionPayload::handleOnServer);
        registrar.playToClient(DinoFocusPayload.TYPE, DinoFocusPayload.STREAM_CODEC, DinoFocusPayload::handleOnClient);
        registrar.playToServer(MoleActionPayload.TYPE, MoleActionPayload.STREAM_CODEC, MoleActionPayload::handleOnServer);
        registrar.playToClient(MoleFocusPayload.TYPE, MoleFocusPayload.STREAM_CODEC, MoleFocusPayload::handleOnClient);
        registrar.playToServer(AirHockeyActionPayload.TYPE, AirHockeyActionPayload.STREAM_CODEC, AirHockeyActionPayload::handleOnServer);
        registrar.playToClient(AirHockeyFocusPayload.TYPE, AirHockeyFocusPayload.STREAM_CODEC, AirHockeyFocusPayload::handleOnClient);
        registrar.playToServer(ClawActionPayload.TYPE, ClawActionPayload.STREAM_CODEC, ClawActionPayload::handleOnServer);
        registrar.playToClient(ClawFocusPayload.TYPE, ClawFocusPayload.STREAM_CODEC, ClawFocusPayload::handleOnClient);
        registrar.playToClient(LivePayload.TYPE, LivePayload.STREAM_CODEC, LivePayload::handleOnClient);
        registrar.playToServer(ArcadeMiniActionPayload.TYPE, ArcadeMiniActionPayload.STREAM_CODEC, ArcadeMiniActionPayload::handleOnServer);
        registrar.playToClient(ArcadeMiniFocusPayload.TYPE, ArcadeMiniFocusPayload.STREAM_CODEC, ArcadeMiniFocusPayload::handleOnClient);
        registrar.playToClient(TicketPayload.TYPE, TicketPayload.STREAM_CODEC, TicketPayload::handleOnClient);
        registrar.playToServer(ShopBuyPayload.TYPE, ShopBuyPayload.STREAM_CODEC, ShopBuyPayload::handleOnServer);
    }

    @EventBusSubscriber(modid = MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void registerGeometry(ModelEvent.RegisterGeometryLoaders event) {
            event.register(ArcModel.ID, new ArcModel.Loader());
        }

        /** Сколько игр на карточке — цифрой в углу: квадратики в маленькой ячейке не сосчитать. */
        @SubscribeEvent
        public static void registerDecorations(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
            event.register(ARCADE_CARD.get(), (g, font, stack, x, y) -> {
                String n = String.valueOf(com.zanked.dancearcade.game.Plays.of(stack));
                g.pose().pushPose();
                g.pose().translate(0f, 0f, 200f);
                g.drawString(font, n, x + 17 - font.width(n), y + 9, "0".equals(n) ? 0xFF8A96 : 0xFFFFFF, true);
                g.pose().popPose();
                return true;
            });
        }

        @SubscribeEvent
        public static void onAtlas(TextureAtlasStitchedEvent event) {
            ArcMesh.forgetSprite();
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ARCADE_BE.get(), ArcadeMachineRenderer::new);
            event.registerBlockEntityRenderer(DINO_BE.get(), DinoDentistRenderer::new);
            event.registerBlockEntityRenderer(WHAC_BE.get(), WhacAMoleRenderer::new);
            event.registerBlockEntityRenderer(AIR_HOCKEY_BE.get(), AirHockeyRenderer::new);
            event.registerBlockEntityRenderer(COTTON_CANDY_BE.get(), CottonCandyRenderer::new);
            event.registerBlockEntityRenderer(CLAW_BE.get(), ClawMachineRenderer::new);
            event.registerBlockEntityRenderer(DUCK_PARTY_BE.get(), DuckPartyRenderer::new);
            event.registerBlockEntityRenderer(KING_HAMMER_BE.get(), KingHammerRenderer::new);
            event.registerBlockEntityRenderer(BOXING_BE.get(), BoxingMachineRenderer::new);
            event.registerBlockEntityRenderer(CAT_SLAP_BE.get(), CatSlapRenderer::new);
            event.registerBlockEntityRenderer(FEED_CAPYBARA_BE.get(), FeedCapybaraRenderer::new);
            event.registerBlockEntityRenderer(PRIZE_SHOP_BE.get(), PrizeShopRenderer::new);
            PrizeShopBlock.open = p -> MiniArcadeCameraController.startFocus(p, ArcadeMiniFocusPayload.KIND_SHOP);
            event.registerEntityRenderer(SOAP_BUBBLE.get(), SoapBubbleRenderer::new);
        }

        @SubscribeEvent
        public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
            net.minecraft.client.renderer.item.ItemProperties.register(ARCADE_CARD.get(), ResourceLocation.fromNamespaceAndPath(MODID, "plays"),
                    (stack, level, who, seed) -> com.zanked.dancearcade.game.Plays.of(stack) / (float) com.zanked.dancearcade.game.Plays.FULL);
            ToyRenderer.load();     // сетку читаем при запуске, а не в первый раз, когда игрушка попадёт на экран
            IClientItemExtensions toys = new IClientItemExtensions() {
                private ToyRenderer r;
                @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() { return r == null ? (r = new ToyRenderer()) : r; }
            };
            event.registerItem(toys,
                    MACARON_VANILLA_SQUISHY.get(), MACARON_MATCHA_SQUISHY.get(), MACARON_STRAWBERRY_SQUISHY.get(), OREO_SQUISHY.get(), CHEESE_SQUISHY.get(),
                    WATER_RING_GAME.get(), KINETIC_SAND.get(), CROISSANT_SQUISHY.get(), KEYCAP_CLICKER_WHITE.get(), KEYCAP_CLICKER_BLACK.get(),
                    PLUSH_CAT_BLUE.get(), PLUSH_CAT_WHITE.get(), PLUSH_CAT_PURPLE.get(), PLUSH_CHICK.get(),
                    PLUSH_CAPYBARA.get(), PLUSH_BUNNY.get(), PLUSH_FROG.get(), PLUSH_PENGUIN.get(), PLUSH_STAR_CAT.get(),
                    TAMAGOTCHI.get(), TAMAGOTCHI_PINK.get(), TAMAGOTCHI_LAVENDER.get(), TAMAGOTCHI_MINT.get(), TAMAGOTCHI_YELLOW.get(), SLIME_JAR.get(),
                    GUMMY_BEAR_BLUE.get(), GUMMY_BEAR_PINK.get(), GUMMY_BEAR_MINT.get(), GUMMY_BEAR_PEACH.get(),
                    COTTON_CANDY_PINK.get(), COTTON_CANDY_BLUE.get(), COTTON_CANDY_MINT.get(), COTTON_CANDY_RAINBOW.get(),
                    MESH_SLIME_BALL.get(), POP_IT.get(), TABA_PAW.get(), BUTTER_SQUISHY.get(), CHOCOLATE_SQUISHY.get(),
                    BUBBLE_WAND_PINK.get(), BUBBLE_WAND_MINT.get(), BUBBLE_WAND_YELLOW.get(), BUBBLE_WAND_BLUE.get());
        }
    }

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientGameEvents {
        /** Что видит камера в этом кадре: нужно, чтобы не терять верхушки автоматов у края экрана. */
        @SubscribeEvent
        public static void onStage(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                ArcRenderer.frame(event.getFrustum());
                ToyRenderer.world(true);
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) ToyRenderer.world(false);
        }
    }
}

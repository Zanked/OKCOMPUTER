package com.retrotech.horror;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.retrotech.apps.MailStore;
import com.retrotech.registry.ModTabs;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Хоррор-аддон «Не выключай»: диск без подписи с игрой про дом и то, что начинается после неё. Диск лежит в сундуках
 * заброшенных мест, а ещё его однажды присылают письмом. Сама история — только на клиенте и у каждого игрока своя.
 */
@Mod(HorrorMod.MODID)
public class HorrorMod {
    public static final String MODID = "retrotech_horror";
    public static final String GAME = "dont_turn_it_off";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT = DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);

    /** Чьё имя появилось на диске, когда игра пройдена. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> OWNER = COMPONENTS.registerComponentType("owner",
            b -> b.persistent(Codec.string(0, 32)).networkSynchronized(ByteBufCodecs.stringUtf8(32)));
    public static final DeferredItem<DiscItem> DISC = ITEMS.register("disc", () -> new DiscItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    private static final ModConfigSpec.BooleanValue LETTER;
    private static final ModConfigSpec CONFIG;
    static {
        var b = new ModConfigSpec.Builder();
        LETTER = b.comment("Send every player one letter with the unlabelled disc (computer mail, at night, not on the first days)").define("letterWithDisc", true);
        CONFIG = b.build();
    }

    /** Отправитель того самого письма: старшая половина — ноль, значит, тема и текст — ключи перевода. */
    public static final UUID NOBODY = new UUID(0, 13);
    private static final String SENT = "retrotech_horror_letter";

    public HorrorMod(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        LOOT.register("add_disc", () -> AddDisc.CODEC);
        LOOT.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, CONFIG);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> SignDisc.register(e.registrar("1")));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().equals(ModTabs.MAIN.getKey())) e.accept(DISC.get());
        });
        NeoForge.EVENT_BUS.addListener(HorrorMod::tick);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    /** Раз в десять секунд ночью: кому пора прислать диск. Каждому — один раз и не раньше третьего дня. */
    private static void tick(ServerTickEvent.Post e) {
        var server = e.getServer();
        if (server.getTickCount() % 200 != 77 || !LETTER.get()) return;
        long time = server.overworld().getDayTime();
        if (time < 2 * 24000L || Math.floorMod(time, 24000L) < 16000 || Math.floorMod(time, 24000L) > 21000) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            CompoundTag own = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);      // переживает смерть
            if (own.getBoolean(SENT) || p.tickCount < 1200) continue;
            letter(p);
            own.putBoolean(SENT, true);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, own);
        }
    }

    /** Письмо с диском. */
    public static void letter(ServerPlayer p) {
        MailStore.get(p.server).deliver(p, NOBODY, "?", "retrotech_horror.letter.disc.subject", "retrotech_horror.letter.disc.body", List.of(new ItemStack(DISC.get())));
    }
}

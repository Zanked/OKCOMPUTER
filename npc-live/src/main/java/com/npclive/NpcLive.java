package com.npclive;

import com.mojang.logging.LogUtils;
import com.npclive.entity.Resident;
import com.npclive.net.Net;
import com.npclive.talk.Journal;
import com.npclive.talk.Talks;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/** Жители: люди для города, которых одевает, водит и учит говорить сам игрок. */
@Mod(NpcLive.ID)
public final class NpcLive {
    public static final String ID = "npc_live";
    public static final Logger LOG = LogUtils.getLogger();

    /** То, что общий код просит у клиента; на сервере ничего не делает. */
    public interface Side {
        default void gaze(Resident r) {}
        default void talk(Net.Talk v) {}
        default void bubble(Net.Bubble v) {}
        default void tasks(CompoundTag t) {}
        default void marks(List<Integer> ids) {}
        default void town(Net.Town v) {}
        default void edit(int entity, CompoundTag t) {}
    }
    public static Side CLIENT = new Side() {};

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Resident>> RESIDENT = ENTITIES.register("resident", () -> EntityType.Builder.<Resident>of(Resident::new, MobCategory.MISC)
            .sized(0.6F, 1.8F).eyeHeight(1.62F).fireImmune().clientTrackingRange(5).updateInterval(2).setShouldReceiveVelocityUpdates(false).build(ID + ":resident"));
    public static final DeferredItem<AlbumItem> ALBUM = ITEMS.registerItem("album", AlbumItem::new, new Item.Properties().stacksTo(1));

    /** Вещи в руки: по ним сразу видно, кто чем занят. */
    public static final List<String> PROP_NAMES = List.of("broom", "guitar", "cup", "tray", "newspaper", "umbrella", "bouquet", "baguette", "balloon", "suitcase", "wrench", "camera");
    public static final List<DeferredItem<Item>> PROPS = PROP_NAMES.stream().map(n -> ITEMS.registerSimpleItem(n)).toList();

    /** Свои звуки, из которых можно выбирать в альбоме. */
    public static final List<String> SOUND_NAMES = List.of("whistle", "hum", "laugh", "giggle", "sneeze", "cough", "yawn", "snore", "hiccup", "gasp", "sigh", "cheer", "clap", "kiss", "munch", "slurp", "strum", "sweep", "bell", "phone", "typing", "sizzle", "steps", "tada", "sad", "boing", "pop", "meow");
    /** Служебные: бумага, штамп, галочка. */
    private static final List<String> OWN = List.of("page", "pen", "note", "stamp", "tick", "fail", "voice0", "voice1", "voice2", "voice3", "voice4", "voice5", "voice6", "voice7");
    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> ALL_SOUNDS = new LinkedHashMap<>();

    static {
        for (List<String> l : List.of(SOUND_NAMES, OWN)) for (String s : l) ALL_SOUNDS.put(s, SOUNDS.register(s, () -> SoundEvent.createVariableRangeEvent(id(s))));
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.npc_live")).icon(() -> ALBUM.get().getDefaultInstance()).displayItems((params, out) -> {
            out.accept(ALBUM.get());
            for (DeferredItem<Item> i : PROPS) out.accept(i.get());
        }).build());
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }
    public static SoundEvent sound(String s) { return ALL_SOUNDS.get(s).get(); }

    /** Кому можно править жителей: творческий режим, операторы и хозяин своего мира. */
    public static boolean edits(ServerPlayer p) { return p.isCreative() || commands(p); }
    static boolean owner(ServerPlayer p) { return p.server.isSingleplayerOwner(p.getGameProfile()); }
    public static boolean commands(ServerPlayer p) { return p.hasPermissions(2) || owner(p); }

    public NpcLive(IEventBus bus) {
        Legacy.alias(ITEMS, ENTITIES, SOUNDS, TABS);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            java.nio.file.Path d = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get();
            Legacy.move(d.resolve("zhiteli"), d.resolve("npc_live"));
            Legacy.keys("key.zhiteli.", "key.npc_live.");
        }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> Legacy.data(e.getServer(), "zhiteli_journal", "npc_live_journal"));
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(RESIDENT.get(), LivingEntity.createLivingAttributes().build()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            Talks.tick(e.getServer());
            Journal.get(e.getServer()).tick(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Talks.clear());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Journal.get(p.server).login(p); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Talks.end(p, false); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Journal.get(p.server).login(p); });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> { if (e.getSource().getEntity() instanceof ServerPlayer p) Journal.get(p.server).killed(p, e.getEntity()); });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> { if (e.getHand() == InteractionHand.MAIN_HAND && e.getEntity() instanceof ServerPlayer p) Journal.get(p.server).used(p, e.getPos()); });
    }
}

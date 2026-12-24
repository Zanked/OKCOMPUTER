package com.zanked.steklofix.shots;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Повторяет то, на чём падала игра: модель панели берёт кусок списка граней через subList. */
@Mod(value = "steklo_shots", dist = Dist.CLIENT)
public final class StekloShots {
    static final AtomicInteger CUT = new AtomicInteger(), JOINED = new AtomicInteger(), WRONG = new AtomicInteger();
    private int step, wait;

    static final class Cutting extends BakedModelWrapper<BakedModel> {
        Cutting(BakedModel m) { super(m); }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            List<BakedQuad> q = super.getQuads(state, side, rand, data, type);
            if (q.isEmpty()) return q;
            if (q.getClass().getSimpleName().startsWith("Concat")) JOINED.incrementAndGet();
            int half = q.size() / 2;
            List<BakedQuad> out = new ArrayList<>(q.subList(0, half));
            out.addAll(q.subList(half, q.size()));
            CUT.incrementAndGet();
            if (!out.equals(new ArrayList<>(q))) WRONG.incrementAndGet();
            return out;
        }
    }

    public StekloShots(IEventBus bus) {
        bus.addListener(ModelEvent.ModifyBakingResult.class, e -> {
            for (Map.Entry<ModelResourceLocation, BakedModel> m : e.getModels().entrySet()) {
                String id = m.getKey().id().getPath();
                if (!m.getKey().getVariant().equals("inventory") && (id.endsWith("glass_pane") || id.equals("oak_fence") || id.equals("cobblestone_wall"))) m.setValue(new Cutting(m.getValue()));
            }
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (step == 0 && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            step = 1;
            mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(7, false, false), r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        } else if (step == 1 && mc.level != null && mc.player != null && mc.screen == null) {
            if (++wait < 60) return;
            step = 2;
            wait = 0;
            var sv = mc.getSingleplayerServer();
            sv.execute(() -> build(sv.overworld()));
        } else if (step == 2) {
            mc.options.hideGui = true;
            mc.player.getAbilities().flying = true;
            mc.player.moveTo(0.5, -58.6, 0.5, 0, 8);
            mc.player.setDeltaMovement(0, 0, 0);
            if (++wait < 100) return;
            step = 3;
            new File(mc.gameDirectory, "shots").mkdirs();
            try (NativeImage im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                im.writeToFile(new File(mc.gameDirectory, "shots/panes.png"));
            } catch (Exception x) {
                x.printStackTrace();
            }
            System.out.println("SHOTS cut=" + CUT + " joined=" + JOINED + " wrong=" + WRONG);
            System.out.println("SHOTS finished " + (JOINED.get() > 0 && WRONG.get() == 0 ? "OK" : "BAD"));
            mc.stop();
        }
    }

    private static void build(ServerLevel lv) {
        Block[] row = {Blocks.GLASS_PANE, Blocks.PINK_STAINED_GLASS_PANE, Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL};
        for (int k = 0; k < row.length; k++)
            for (int x = 0; x < 3; x++)
                for (int y = 0; y < 3; y++) {
                    BlockPos p = new BlockPos(6 - k * 4 - x, -60 + y, 7);
                    lv.setBlock(p, Block.updateFromNeighbourShapes(row[k].defaultBlockState(), lv, p), 3);
                }
    }
}

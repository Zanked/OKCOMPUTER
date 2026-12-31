package com.zhiteli.shots;

import com.zhiteli.entity.Resident;
import com.zhiteli.talk.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Настоящий сервер и двое игроков: один разговаривает, второй это видит. */
@Mod(value = "zhiteli_shots", dist = Dist.DEDICATED_SERVER)
public class ShotsServer {
    private Resident r;

    public ShotsServer(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var lv = p.serverLevel();
            BlockPos o = new BlockPos(8, lv.getMinBuildHeight() + 4, 8);
            if (r == null) {
                lv.setDayTime(5000);
                ShotsMod.street(lv, o);
                r = ShotsMod.put(p, "lina", o.getX() + 0.5, o.getY(), o.getZ() + 2.5, 0, b -> {
                    b.name = "Лина";
                    b.job = "Цветочница";
                    Quest q = new Quest();
                    q.id = 1;
                    q.title = "Привет соседу";
                    Quest.Step s = new Quest.Step();
                    s.kind = Quest.Step.Kind.TALK;
                    q.steps.add(s);
                    b.quests.add(q);
                    Line l = new Line();
                    l.id = 1;
                    l.text = "Доброе утро, {player}!";
                    Line.Answer a = new Line.Answer("Давай!", Line.END);
                    Act t = new Act(Act.Kind.QUEST);
                    t.n = 1;
                    a.acts.add(t);
                    l.answers.add(a);
                    b.lines.add(l);
                });
            }
            boolean m = p.getGameProfile().getName().equals("Murzik");
            p.teleportTo(lv, o.getX() + (m ? 0.5 : 3.6), o.getY(), o.getZ() + (m ? 5.2 : 5.6), m ? 180 : 130, m ? 4 : 8);
        });
    }
}

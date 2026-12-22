package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;

/** Все состояния карта вблизи: занос, рывок, беды, предметы. usage: race.Poses <куда> [трасса] */
public final class Poses {
    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        int c = a.length > 2 ? java.util.Arrays.asList(Course.IDS).indexOf(a[2]) : 0;
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        while (!v.ready(c)) Thread.sleep(5);
        new File(out).mkdirs();
        String[] what = {"drift1", "drift2", "drift3", "boost1", "boost2", "boost3", "spin", "flip", "squash", "flat", "loops", "bubble", "carton", "vac", "laser", "meow", "bomb", "boom", "trick", "ghost", "done", "behind", "milk", "yarn"};
        for (String w : what) {
            v.reset();
            int[] looks = {Look.of(0, 0, 0, 0, 0), Look.of(1, 6, 1, 0, 1), Look.of(2, 2, 2, 4, 2), Look.of(3, 3, 3, 2, 3), Look.of(4, 4, 4, 0, 4), Look.of(5, 7, 5, 7, 5)};
            Session.Local s = new Session.Local(new Match.Setup(w.startsWith("bo") && w.length() == 4 ? Mode.BOMB : w.equals("ghost") ? Mode.TRIAL : Mode.RACE, c, new byte[] {2, 2, 2, 2, 2, 2}, looks, 1, 3, 9), new int[0], new Race.Events() {});
            Race r = s.match.race;
            while (r.tick < 200) s.advance(1 / 60F);
            Kart k = r.karts[0];
            Course.Way way = r.course.main;
            k.way = 0;
            k.t = 20;
            k.lat = 0;
            k.x = way.px(20, 0);
            k.z = way.pz(20, 0);
            k.y = r.course.ground(0, 20, 0);
            k.h = k.m = way.yaw(20);
            k.air = false;
            k.hurt = k.drift = k.boost = k.safe = 0;
            k.steer = 0;
            k.v = 17;
            int n = 30;
            if (w.startsWith("drift")) {
                k.drift = 1;
                k.steer = 0.8F;
                k.h -= 0.35F;
                k.spark = w.charAt(5) - '0';
            }
            if (w.startsWith("boost")) {
                k.boost = 40;
                v.boost(k, w.charAt(5) - '0');
            }
            if (w.equals("spin")) { k.hurt = Kart.SPIN; k.hurtT = 50; v.hurt(k, 1, false); n = 14; }
            if (w.equals("flip")) { k.hurt = Kart.FLIP; k.hurtT = 60; k.air = true; k.y += 1; v.hurt(k, 2, false); n = 14; }
            if (w.equals("squash")) { k.hurt = Kart.SQUASH; k.hurtT = 40; v.hurt(k, 3, false); n = 16; }
            if (w.equals("flat")) k.flat = 90;
            if (w.equals("loops")) { k.hurt = Kart.SPIN; k.hurtT = 20; v.tangled(k); n = 10; }
            if (w.equals("bubble")) { k.hurt = Kart.FALL; k.hurtT = 40; k.y += 1.4F; }
            if (w.equals("carton")) k.shield = 900;
            if (w.equals("vac")) k.vac = 100;
            if (w.equals("laser")) k.laser = 100;
            if (w.equals("meow")) { v.meow(k); n = 16; }
            if (w.equals("bomb")) { r.holder = 0; r.fuse = 170; }
            if (w.equals("boom")) { v.boom(k); n = 12; }
            if (w.equals("trick")) { k.air = true; k.y += 1.2F; k.tricks = 1; v.trick(k); n = 14; }
            if (w.equals("done")) k.done = true;
            if (w.equals("milk") || w.equals("yarn")) {
                Puddle p = new Puddle();
                p.x = way.px(27, 0.6F); p.z = way.pz(27, 0.6F); p.y = k.y; p.age = 40; p.life = 900; r.puddles.add(p);
                Shot q = new Shot(Item.YARN, 0); q.x = q.x0 = way.px(26, -1); q.z = q.z0 = way.pz(26, -1); q.y = q.y0 = k.y; q.vz = -20; q.age = 9; r.shots.add(q);
                Shot m = new Shot(Item.MOUSE, 0); m.x = way.px(28, -2); m.z = way.pz(28, -2); m.x0 = way.px(27.6F, -2); m.z0 = way.pz(27.6F, -2); m.y = m.y0 = k.y; r.shots.add(m);
            }
            k.remember();
            if (w.equals("ghost")) {
                Ghost g = new Ghost(Look.of(1, 0, 0, 0, 1));
                Kart o = new Kart(0);
                for (int i = 0; i < 400; i += 6) { o.x = way.px(24, 1.2F); o.z = way.pz(24, 1.2F); o.y = k.y; o.h = way.yaw(24); g.add(i, o); }
                v.ghost = g;
            } else v.ghost = null;
            if (!w.equals("behind") && !w.equals("milk") && !w.equals("yarn")) for (int i = 1; i < 6; i++) r.karts[i].here = false;
            for (int i = 0; i < n; i++) v.update(1 / 60F, s);
            Cam cam = new Cam();
            Chase ch = new Chase();
            Session.Pose p = new Session.Pose();
            s.pose(0, p);
            ch.behind = w.equals("behind");
            if (w.equals("done")) ch.circle(cam, p, 1, v.world().far);
            else { ch.follow(cam, p, k, r.course, v.world().far, 1 / 60F, 1); if (!w.equals("behind")) cam.set(cam.x + 0.9F, cam.y - 0.2F, cam.z - 0.6F, cam.yaw + 0.16F, cam.pitch); }
            v.draw(st, cam, s, looks, true);
            st.end();
            st.save(out + "/" + String.format("%02d", java.util.Arrays.asList(what).indexOf(w)) + ".png", 2);
        }
        System.exit(0);
    }
}

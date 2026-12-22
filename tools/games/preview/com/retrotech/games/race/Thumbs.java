package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;

/** Картинки трасс для меню: красивые места с картами. usage: race.Thumbs <куда> (сохраняет art_race_map_N.png 480x320) */
public final class Thumbs {
    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        // место на трассе, отступ, высота, поворот к дороге, наклон, угол обзора
        float[][] at = {{408, 1.5F, 2.6F, 0.10F, -0.16F}, {356, -2.4F, 2.8F, -0.10F, -0.20F}, {200, 2.0F, 2.6F, 0.05F, -0.14F}, {318, 1.6F, 2.6F, 0.04F, -0.12F}, {186, -1.5F, 2.9F, -0.12F, -0.20F}, {286, 1.0F, 2.8F, 0.0F, -0.13F}};
        for (int c = 0; c < 6; c++) {
            while (!v.ready(c)) Thread.sleep(5);
            v.reset();
            int[] looks = {Look.of(0, 0, 0, 0, 0), Look.of(1, 6, 1, 0, 1), Look.of(2, 2, 2, 0, 2), Look.of(3, 3, 3, 0, 3), Look.of(4, 4, 4, 0, 4), Look.of(5, 5, 5, 0, 5)};
            Session.Local s = new Session.Local(new Match.Setup(Mode.RACE, c, new byte[] {2, 2, 2, 2, 2, 2}, looks, 1, 3, 9), new int[0], new Race.Events() {});
            Race r = s.match.race;
            while (r.tick < 30) s.advance(1 / 60F);
            Course.Way w = r.course.main;
            float[] q = at[c];
            for (int i = 0; i < 6; i++) {
                Kart k = r.karts[i];
                float t = w.wrap((q[0] + new float[] {5.5F, 8.2F, 10.5F, 13.5F, 16, 19}[i]) / w.ds);
                k.way = 0;
                k.t = t;
                k.lat = new float[] {-1.1F, 1.2F, -0.4F, 1.3F, -1.4F, 0.2F}[i];
                k.x = w.px(t, k.lat);
                k.z = w.pz(t, k.lat);
                k.y = r.course.ground(0, t, k.lat);
                k.h = k.m = w.yaw(t);
                k.air = false;
                k.hurt = k.safe = 0;
                k.v = 17;
                k.boost = i == 1 ? 30 : 0;
                k.remember();
            }
            for (int i = 0; i < 20; i++) v.update(1 / 60F, s);
            Cam cam = new Cam();
            float t = w.wrap(q[0] / w.ds);
            cam.set(w.px(t, q[1]), w.mix(w.y, t) + q[2], w.pz(t, q[1]), w.yaw(w.wrap(t + 7)) + q[3], q[4]).zoom(54, v.world().far);
            v.draw(st, cam, s, looks, true);
            st.end();
            st.save(out + "/art_race_map_" + c + ".png", 1);
        }
        System.exit(0);
    }
}

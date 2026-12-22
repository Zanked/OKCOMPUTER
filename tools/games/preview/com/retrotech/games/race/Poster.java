package com.retrotech.games.race;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Race.*;
import java.io.File;
import java.io.FileInputStream;

/** Кадры для магазина игр: свора картов летит на камеру. usage: race.Poster <куда> (art_race_hero.png, art_race_cover.png, art_race_thumb.png — 480x320, режет их gen_games_gui.py) */
public final class Poster {
    /** Карт на картинке: сколько метров от камеры вперёд по трассе, отступ, доворот, занос, рывок. */
    private record Car(int look, float ahead, float lat, float turn, int drift, boolean boost, boolean air) {}

    public static void main(String[] a) throws Exception {
        String res = a[0], out = a[1];
        FakeHost h = new FakeHost(new File(res + "/lang"), "bombers", true);
        Model md = Model.read(new FileInputStream(res + "/race/race.bin"));
        SoftStage st = new SoftStage(md, new File(res + "/textures/race/scene.png"), new File(res + "/textures/ui.png"));
        View v = new View(md, h);
        new File(out).mkdirs();
        int ginger = Look.of(0, 0, 0, 1, 0), black = Look.of(1, 1, 1, 0, 1), pink = Look.of(2, 2, 2, 7, 2), grey = Look.of(3, 3, 3, 3, 3), calico = Look.of(4, 7, 4, 5, 5), coal = Look.of(5, 6, 5, 0, 8);
        // камера: отступ, высота, поворот, наклон, угол обзора
        shot(v, st, out + "/art_race_hero.png", 0, 402, new float[] {0.2F, 1.05F, 0.13F, 0, 34},
                new Car(ginger, 7.2F, 0.1F, 0.42F, 1, true, false), new Car(black, 9.9F, 2.1F, 0.1F, 0, false, false), new Car(pink, 9.6F, -1.35F, -0.1F, 0, false, false), new Car(grey, 13.4F, -0.62F, 0, 0, false, false), new Car(calico, 15, 3.1F, 0, 0, true, false), new Car(coal, 14.5F, -2.7F, 0, 0, false, false));
        shot(v, st, out + "/art_race_cover.png", 0, 402, new float[] {0.2F, 1.0F, 0, 0, 56},
                new Car(ginger, 5.7F, 0.1F, 0.42F, 1, true, false), new Car(black, 7.8F, 1.85F, 0.1F, 0, false, false), new Car(pink, 7.6F, -1.4F, -0.1F, 0, false, false), new Car(grey, 11, 0.9F, 0, 0, false, false), new Car(calico, 12, -2.6F, 0, 0, true, false), new Car(coal, 13.5F, 2.4F, 0, 0, false, false));
        shot(v, st, out + "/art_race_thumb.png", 0, 402, new float[] {0.2F, 1.0F, 0, 0, 76},
                new Car(ginger, 5.9F, 0.1F, 0.42F, 1, true, false), new Car(black, 8.0F, 1.95F, 0.1F, 0, false, false), new Car(pink, 7.8F, -1.5F, -0.1F, 0, false, false), new Car(grey, 11, 0.9F, 0, 0, false, false), new Car(calico, 12, -2.6F, 0, 0, true, false), new Car(coal, 13.5F, 2.4F, 0, 0, false, false));
        System.exit(0);
    }

    private static void shot(View v, SoftStage st, String file, int c, float s0, float[] eye, Car... cars) throws Exception {
        while (!v.ready(c)) Thread.sleep(5);
        v.reset();
        int[] looks = new int[6];
        for (int i = 0; i < 6; i++) looks[i] = cars[i].look;
        Session.Local s = new Session.Local(new Match.Setup(Mode.RACE, c, new byte[] {2, 2, 2, 2, 2, 2}, looks, 1, 3, 9), new int[0], new Race.Events() {});
        Race r = s.match.race;
        while (r.tick < 30) s.advance(1 / 60F);
        Course.Way w = r.course.main;
        java.util.Arrays.fill(r.fishWait, 9999);
        java.util.Arrays.fill(r.boxWait, 9999);
        for (int n = 0; n < 24; n++) {
            for (int i = 0; i < 6; i++) {
                Kart k = r.karts[i];
                Car q = cars[i];
                float t = w.wrap((s0 - q.ahead - (24 - n) * 0.05F) / w.ds);
                k.way = 0;
                k.t = t;
                k.lat = q.lat;
                k.x = w.px(t, k.lat);
                k.z = w.pz(t, k.lat);
                k.y = r.course.ground(0, t, k.lat) + (q.air ? 0.8F : 0);
                k.h = w.yaw(t) + q.turn;
                k.m = w.yaw(t);
                k.air = q.air;
                k.hurt = k.safe = 0;
                k.v = 17;
                k.drift = q.drift;
                k.charge = q.drift != 0 ? Race.CHARGE[1] + 2 : 0;
                k.spark = q.drift != 0 ? 2 : 0;
                k.boost = q.boost ? 40 : 0;
                k.remember();
            }
            v.update(1 / 60F, s);
        }
        Cam cam = new Cam();
        float t = w.wrap(s0 / w.ds);
        cam.set(w.px(t, eye[0]), w.mix(w.y, t) + eye[1], w.pz(t, eye[0]), w.yaw(t) + Trig.PI + eye[2], eye[3]).zoom(eye[4], v.world().far);
        v.draw(st, cam, s, looks, true);
        st.end();
        st.save(file, 1);
    }
}

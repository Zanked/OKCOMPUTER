package com.retrotech.client.os.gen;

import com.retrotech.client.os.Sprite;
import net.minecraft.resources.ResourceLocation;

/** Картинки «Котоглиша»: собрано tools/english/art/cat.py, руками не править. */
public final class EnglishArt {
    /** Кадр кота: картинка и её левый верхний угол от точки между задними лапами. */
    public record Fr(Sprite s, int dx, int dy) {}

    private static ResourceLocation t(String n) {
        return com.retrotech.client.os.OsDraw.tex("english_" + n);
    }

    private static final ResourceLocation CAT = t("cat");
    /** Движения: 0 — idle, 1 — blink, 2 — wave, 3 — yay, 4 — sad, 5 — talk, 6 — listen, 7 — think, 8 — sleep. Размеры: 0 — большой, 1 — средний, 2 — для телефона. */
    public static final int IDLE = 0;
    public static final int BLINK = 1;
    public static final int WAVE = 2;
    public static final int YAY = 3;
    public static final int SAD = 4;
    public static final int TALK = 5;
    public static final int LISTEN = 6;
    public static final int THINK = 7;
    public static final int SLEEP = 8;
    public static final Fr[][][] CATS = {
        {
            {new Fr(new Sprite(333, 148, 99, 143, CAT, 1024), -44, -135), new Fr(new Sprite(668, 148, 99, 142, CAT, 1024), -44, -134)},
            {new Fr(new Sprite(433, 148, 99, 143, CAT, 1024), -44, -135)},
            {new Fr(new Sprite(585, 0, 105, 145, CAT, 1024), -44, -137), new Fr(new Sprite(468, 0, 116, 145, CAT, 1024), -44, -137), new Fr(new Sprite(221, 0, 126, 145, CAT, 1024), -44, -137)},
            {new Fr(new Sprite(533, 148, 134, 142, CAT, 1024), -67, -135), new Fr(new Sprite(691, 0, 144, 144, CAT, 1024), -72, -137), new Fr(new Sprite(868, 148, 134, 139, CAT, 1024), -67, -132)},
            {new Fr(new Sprite(836, 0, 100, 144, CAT, 1024), -45, -136), new Fr(new Sprite(768, 148, 99, 142, CAT, 1024), -44, -134)},
            {new Fr(new Sprite(101, 148, 115, 143, CAT, 1024), -60, -135), new Fr(new Sprite(217, 148, 115, 143, CAT, 1024), -60, -135)},
            {new Fr(new Sprite(101, 0, 119, 146, CAT, 1024), -58, -138), new Fr(new Sprite(348, 0, 119, 145, CAT, 1024), -58, -137)},
            {new Fr(new Sprite(0, 0, 100, 147, CAT, 1024), -45, -139)},
            {new Fr(new Sprite(0, 148, 100, 144, CAT, 1024), -45, -136)},
        },
        {
            {new Fr(new Sprite(916, 293, 70, 103, CAT, 1024), -31, -97), new Fr(new Sprite(240, 400, 70, 102, CAT, 1024), -31, -96)},
            {new Fr(new Sprite(0, 400, 70, 103, CAT, 1024), -31, -97)},
            {new Fr(new Sprite(423, 293, 76, 104, CAT, 1024), -32, -98), new Fr(new Sprite(338, 293, 84, 104, CAT, 1024), -32, -98), new Fr(new Sprite(159, 293, 91, 104, CAT, 1024), -32, -98)},
            {new Fr(new Sprite(71, 400, 96, 102, CAT, 1024), -48, -97), new Fr(new Sprite(500, 293, 104, 103, CAT, 1024), -52, -98), new Fr(new Sprite(311, 400, 96, 99, CAT, 1024), -48, -94)},
            {new Fr(new Sprite(844, 293, 71, 103, CAT, 1024), -32, -97), new Fr(new Sprite(168, 400, 71, 102, CAT, 1024), -32, -96)},
            {new Fr(new Sprite(605, 293, 82, 103, CAT, 1024), -43, -97), new Fr(new Sprite(688, 293, 82, 103, CAT, 1024), -43, -97)},
            {new Fr(new Sprite(72, 293, 86, 105, CAT, 1024), -42, -99), new Fr(new Sprite(251, 293, 86, 104, CAT, 1024), -42, -98)},
            {new Fr(new Sprite(0, 293, 71, 106, CAT, 1024), -32, -100)},
            {new Fr(new Sprite(771, 293, 72, 103, CAT, 1024), -33, -97)},
        },
        {
            {new Fr(new Sprite(0, 504, 47, 67, CAT, 1024), -21, -64), new Fr(new Sprite(192, 504, 47, 66, CAT, 1024), -21, -63)},
            {new Fr(new Sprite(48, 504, 47, 67, CAT, 1024), -21, -64)},
            {new Fr(new Sprite(928, 400, 50, 67, CAT, 1024), -21, -64), new Fr(new Sprite(762, 400, 55, 67, CAT, 1024), -21, -64), new Fr(new Sprite(702, 400, 59, 67, CAT, 1024), -21, -64)},
            {new Fr(new Sprite(639, 400, 62, 67, CAT, 1024), -31, -64), new Fr(new Sprite(456, 400, 68, 68, CAT, 1024), -34, -65), new Fr(new Sprite(288, 504, 62, 65, CAT, 1024), -31, -62)},
            {new Fr(new Sprite(96, 504, 47, 67, CAT, 1024), -21, -64), new Fr(new Sprite(240, 504, 47, 66, CAT, 1024), -21, -63)},
            {new Fr(new Sprite(818, 400, 54, 67, CAT, 1024), -28, -64), new Fr(new Sprite(873, 400, 54, 67, CAT, 1024), -28, -64)},
            {new Fr(new Sprite(525, 400, 56, 68, CAT, 1024), -27, -65), new Fr(new Sprite(582, 400, 56, 68, CAT, 1024), -27, -65)},
            {new Fr(new Sprite(408, 400, 47, 69, CAT, 1024), -21, -66)},
            {new Fr(new Sprite(144, 504, 47, 67, CAT, 1024), -21, -64)},
        },
    };
    /** Головы для разговоров: рыжий, серый, кремовый, чёрный; спокоен, говорит, рад, расстроен. */
    public static final Fr[][] HEADS = {
        {new Fr(new Sprite(351, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(384, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(417, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(450, 504, 32, 31, CAT, 1024), -16, -31)},
        {new Fr(new Sprite(483, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(516, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(549, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(582, 504, 32, 31, CAT, 1024), -16, -31)},
        {new Fr(new Sprite(615, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(648, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(681, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(714, 504, 32, 31, CAT, 1024), -16, -31)},
        {new Fr(new Sprite(747, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(780, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(813, 504, 32, 31, CAT, 1024), -16, -31), new Fr(new Sprite(846, 504, 32, 31, CAT, 1024), -16, -31)},
    };
    private static final ResourceLocation HATS = t("hats");
    public static final String[] LOOK_IDS = {"bow", "cup", "paint", "hat", "map", "umbrella", "guitar", "pick", "suitcase", "bag", "chef", "party", "cap", "film", "doctor", "headset", "helmet", "space", "camera", "paper", "tie", "gamepad", "coin", "heart", "lab", "robot", "megaphone", "brain", "book", "crown"};
    /** Наряды: радостный и спокойный кадр для компьютера, кадр для телефона. */
    public static final Fr[][] LOOKS = {
        {new Fr(new Sprite(384, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(475, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(517, 822, 44, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(91, 709, 77, 112, HATS, 1024), -34, -106), new Fr(new Sprite(169, 709, 77, 112, HATS, 1024), -34, -106), new Fr(new Sprite(697, 822, 37, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(0, 596, 95, 112, HATS, 1024), -34, -106), new Fr(new Sprite(96, 596, 95, 112, HATS, 1024), -34, -106), new Fr(new Sprite(938, 709, 46, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(192, 596, 95, 112, HATS, 1024), -39, -106), new Fr(new Sprite(288, 596, 95, 112, HATS, 1024), -39, -106), new Fr(new Sprite(0, 822, 46, 54, HATS, 1024), -19, -51)},
        {new Fr(new Sprite(198, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(295, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(47, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(600, 0, 127, 126, HATS, 1024), -34, -120), new Fr(new Sprite(728, 0, 127, 126, HATS, 1024), -34, -120), new Fr(new Sprite(393, 709, 62, 61, HATS, 1024), -17, -58)},
        {new Fr(new Sprite(0, 0, 97, 137, HATS, 1024), -34, -106), new Fr(new Sprite(98, 0, 97, 137, HATS, 1024), -34, -106), new Fr(new Sprite(247, 709, 47, 65, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(714, 257, 108, 112, HATS, 1024), -34, -106), new Fr(new Sprite(823, 257, 108, 112, HATS, 1024), -34, -106), new Fr(new Sprite(885, 709, 52, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(696, 138, 127, 112, HATS, 1024), -55, -106), new Fr(new Sprite(824, 138, 127, 112, HATS, 1024), -55, -106), new Fr(new Sprite(650, 709, 61, 54, HATS, 1024), -26, -51)},
        {new Fr(new Sprite(248, 257, 121, 112, HATS, 1024), -55, -106), new Fr(new Sprite(370, 257, 121, 112, HATS, 1024), -55, -106), new Fr(new Sprite(772, 709, 58, 54, HATS, 1024), -26, -51)},
        {new Fr(new Sprite(856, 0, 95, 118, HATS, 1024), -34, -112), new Fr(new Sprite(0, 138, 95, 118, HATS, 1024), -34, -112), new Fr(new Sprite(456, 709, 46, 57, HATS, 1024), -17, -54)},
        {new Fr(new Sprite(354, 0, 122, 133, HATS, 1024), -51, -127), new Fr(new Sprite(477, 0, 122, 133, HATS, 1024), -51, -127), new Fr(new Sprite(333, 709, 59, 64, HATS, 1024), -25, -61)},
        {new Fr(new Sprite(566, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(657, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(562, 822, 44, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(392, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(489, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(94, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(748, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(839, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(607, 822, 44, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(310, 138, 101, 113, HATS, 1024), -45, -107), new Fr(new Sprite(412, 138, 101, 113, HATS, 1024), -45, -107), new Fr(new Sprite(555, 709, 49, 55, HATS, 1024), -22, -52)},
        {new Fr(new Sprite(930, 596, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(0, 709, 90, 112, HATS, 1024), -34, -106), new Fr(new Sprite(652, 822, 44, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(0, 370, 98, 112, HATS, 1024), -55, -106), new Fr(new Sprite(99, 370, 98, 112, HATS, 1024), -55, -106), new Fr(new Sprite(141, 822, 46, 54, HATS, 1024), -26, -51)},
        {new Fr(new Sprite(586, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(683, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(188, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(780, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(877, 370, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(235, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(96, 138, 106, 113, HATS, 1024), -35, -107), new Fr(new Sprite(203, 138, 106, 113, HATS, 1024), -35, -107), new Fr(new Sprite(503, 709, 51, 55, HATS, 1024), -17, -52)},
        {new Fr(new Sprite(0, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(97, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(282, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(194, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(291, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(329, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(388, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(485, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(376, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(582, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(679, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(423, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(0, 257, 123, 112, HATS, 1024), -55, -106), new Fr(new Sprite(124, 257, 123, 112, HATS, 1024), -55, -106), new Fr(new Sprite(712, 709, 59, 54, HATS, 1024), -26, -51)},
        {new Fr(new Sprite(492, 257, 110, 112, HATS, 1024), -34, -106), new Fr(new Sprite(603, 257, 110, 112, HATS, 1024), -34, -106), new Fr(new Sprite(831, 709, 53, 54, HATS, 1024), -17, -51)},
        {new Fr(new Sprite(196, 0, 78, 135, HATS, 1024), -35, -129), new Fr(new Sprite(275, 0, 78, 135, HATS, 1024), -35, -129), new Fr(new Sprite(295, 709, 37, 65, HATS, 1024), -17, -62)},
        {new Fr(new Sprite(776, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(873, 483, 96, 112, HATS, 1024), -46, -106), new Fr(new Sprite(470, 822, 46, 54, HATS, 1024), -22, -51)},
        {new Fr(new Sprite(514, 138, 90, 113, HATS, 1024), -34, -107), new Fr(new Sprite(605, 138, 90, 113, HATS, 1024), -34, -107), new Fr(new Sprite(605, 709, 44, 55, HATS, 1024), -17, -52)},
    };
    private static final ResourceLocation THINGS = t("things");
    public static final String[] THING_IDS = {"cup", "ball", "apple", "cheese", "sun", "moon", "star", "flower", "tree", "car", "bus", "train", "plane", "ship", "rocket", "house", "phone", "computer", "key", "chair", "table", "lamp", "door", "window", "bed", "present", "bridge", "tower", "book", "robot", "snow", "umbrella", "guitar", "camera", "suitcase", "heart", "coin", "glass", "shirt", "shoes", "hat"};
    public static final Sprite[] THINGS_40 = {
        new Sprite(463, 41, 40, 29, THINGS, 512),
        new Sprite(0, 0, 40, 40, THINGS, 512),
        new Sprite(197, 0, 34, 40, THINGS, 512),
        new Sprite(286, 81, 40, 23, THINGS, 512),
        new Sprite(93, 41, 40, 38, THINGS, 512),
        new Sprite(439, 0, 40, 39, THINGS, 512),
        new Sprite(259, 41, 40, 35, THINGS, 512),
        new Sprite(322, 0, 26, 40, THINGS, 512),
        new Sprite(232, 0, 32, 40, THINGS, 512),
        new Sprite(163, 81, 40, 25, THINGS, 512),
        new Sprite(300, 41, 40, 34, THINGS, 512),
        new Sprite(81, 81, 40, 27, THINGS, 512),
        new Sprite(450, 81, 40, 19, THINGS, 512),
        new Sprite(41, 81, 39, 28, THINGS, 512),
        new Sprite(349, 0, 24, 40, THINGS, 512),
        new Sprite(423, 41, 39, 32, THINGS, 512),
        new Sprite(72, 41, 20, 39, THINGS, 512),
        new Sprite(0, 41, 40, 39, THINGS, 512),
        new Sprite(327, 81, 40, 23, THINGS, 512),
        new Sprite(265, 0, 28, 40, THINGS, 512),
        new Sprite(204, 81, 40, 25, THINGS, 512),
        new Sprite(41, 41, 30, 39, THINGS, 512),
        new Sprite(294, 0, 27, 40, THINGS, 512),
        new Sprite(41, 0, 39, 40, THINGS, 512),
        new Sprite(245, 81, 40, 25, THINGS, 512),
        new Sprite(217, 41, 41, 35, THINGS, 512),
        new Sprite(368, 81, 40, 20, THINGS, 512),
        new Sprite(397, 0, 20, 40, THINGS, 512),
        new Sprite(409, 81, 40, 20, THINGS, 512),
        new Sprite(418, 0, 20, 40, THINGS, 512),
        new Sprite(374, 0, 22, 40, THINGS, 512),
        new Sprite(134, 41, 40, 37, THINGS, 512),
        new Sprite(381, 41, 41, 32, THINGS, 512),
        new Sprite(341, 41, 39, 33, THINGS, 512),
        new Sprite(81, 0, 39, 40, THINGS, 512),
        new Sprite(175, 41, 41, 36, THINGS, 512),
        new Sprite(121, 0, 38, 40, THINGS, 512),
        new Sprite(160, 0, 36, 40, THINGS, 512),
        new Sprite(0, 81, 40, 28, THINGS, 512),
        new Sprite(122, 81, 40, 27, THINGS, 512),
        new Sprite(0, 110, 40, 18, THINGS, 512),
    };
    public static final Sprite YARN = new Sprite(41, 110, 22, 17, THINGS, 512);
    public static final Sprite FISH = new Sprite(79, 110, 15, 11, THINGS, 512);
    public static final Sprite COIN = new Sprite(64, 110, 14, 14, THINGS, 512);
    public static final Sprite YARN_S = new Sprite(95, 110, 13, 10, THINGS, 512);

    private EnglishArt() {}
}

package com.retrotech.games.engine;

/** Координаты картинок в textures/ui.png. Файл создаёт tools/games/gen_ui.py — руками не править. */
public final class Art {
    public static final int W = 1024, H = 512;
    public static final Spr WHITE = new Spr(495, 499, 4, 4);
    public static final Spr HEART = new Spr(91, 501, 7, 6);
    public static final Spr HEART_OFF = new Spr(107, 501, 7, 6);
    public static final Spr HEART_L = new Spr(99, 501, 7, 6);
    public static final Spr HEART_R = new Spr(115, 501, 7, 6);
    public static final Spr CAKE16 = new Spr(762, 437, 16, 16);
    public static final Spr TICK = new Spr(767, 501, 7, 6);
    public static final Spr CROSS = new Spr(813, 501, 5, 5);
    public static final Spr LOCK = new Spr(312, 499, 9, 9);
    public static final Spr CLOCK = new Spr(842, 499, 7, 7);
    public static final Spr CLOCK_L = new Spr(246, 500, 7, 7);
    public static final Spr NOTE = new Spr(270, 500, 6, 7);
    public static final Spr NOTE_OFF = new Spr(277, 500, 6, 7);
    public static final Spr BELL = new Spr(479, 499, 7, 7);
    public static final Spr BELL_OFF = new Spr(487, 499, 7, 7);
    public static final Spr PAUSE = new Spr(782, 501, 5, 6);
    public static final Spr ARROW = new Spr(17, 472, 12, 11);
    public static final Spr PLAY = new Spr(775, 501, 6, 6);
    public static final Spr ANGER = new Spr(448, 499, 8, 8);
    public static final Spr SWEAT = new Spr(788, 501, 5, 6);
    public static final Spr PAWMARK = new Spr(427, 499, 10, 8);
    public static final Spr CROWN = new Spr(794, 501, 9, 5);
    public static final Spr P_PLUS = new Spr(825, 501, 5, 5);
    public static final Spr P_DOT = new Spr(837, 501, 3, 3);
    public static final Spr P_STAR = new Spr(262, 500, 7, 7);
    public static final Spr P_HEART = new Spr(131, 501, 7, 6);
    public static final Spr P_SPARK = new Spr(322, 499, 9, 9);
    public static final Spr GLOW = new Spr(222, 448, 32, 20);
    public static final Spr STAR_ON = new Spr(831, 384, 34, 31);
    public static final Spr STAR_OFF = new Spr(989, 369, 34, 31);
    public static final Spr PAW_CREAM = new Spr(427, 358, 36, 52);
    public static final Spr PAW_GREY = new Spr(747, 384, 36, 52);
    public static final Spr LOGO_RU = new Spr(596, 111, 295, 109);
    public static final Spr LOGO_EN = new Spr(596, 0, 291, 110);
    public static final Spr LIDS_LOGO_RU = new Spr(586, 221, 287, 99);
    public static final Spr LIDS_LOGO_EN = new Spr(0, 222, 282, 99);
    public static final Spr BADGE = new Spr(438, 499, 9, 8);
    public static final Spr P_Z = new Spr(831, 501, 5, 5);
    public static final Spr P_NOTE = new Spr(819, 501, 5, 5);
    public static final Spr GLOW_R = new Spr(197, 439, 24, 24);
    public static final Spr SPOT = new Spr(892, 0, 96, 96);
    public static final Spr H_LID = new Spr(663, 447, 28, 21);
    public static final Spr H_PAIR = new Spr(966, 432, 22, 23);
    public static final Spr H_COFFEE = new Spr(327, 448, 20, 15);
    public static final Spr H_BELL = new Spr(306, 448, 20, 15);
    public static final Spr H_THIEF = new Spr(141, 385, 28, 30);
    public static final Spr PAW_GINGER = new Spr(710, 384, 36, 52);
    public static final Spr GRANNY_LOGO_RU = new Spr(298, 0, 297, 114);
    public static final Spr GRANNY_LOGO_EN = new Spr(0, 0, 297, 114);
    public static final Spr PAW_S = new Spr(123, 501, 7, 6);
    public static final Spr PAW_B = new Spr(341, 464, 16, 12);
    public static final Spr UNDO = new Spr(457, 499, 8, 8);
    public static final Spr EYE = new Spr(284, 500, 11, 6);
    public static final Spr H_CAKE = new Spr(170, 385, 28, 28);
    public static final Spr H_GOLD = new Spr(634, 447, 28, 21);
    public static final Spr COURIER_LOGO_RU = new Spr(313, 115, 272, 106);
    public static final Spr COURIER_LOGO_EN = new Spr(0, 115, 312, 106);
    public static final Spr FISH = new Spr(466, 499, 12, 7);
    public static final Spr FISH_S = new Spr(804, 501, 8, 5);
    public static final Spr FACE_CAT = new Spr(254, 500, 7, 7);
    public static final Spr H_STEER = new Spr(608, 470, 23, 12);
    public static final Spr H_JUMP = new Spr(744, 469, 26, 12);
    public static final Spr H_DOWN = new Spr(290, 465, 11, 12);
    public static final Spr H_ZONE = new Spr(410, 499, 16, 8);
    public static final Spr[] COIN = {
            new Spr(332, 499, 8, 9), new Spr(341, 499, 8, 9), new Spr(392, 499, 8, 9), new Spr(401, 499, 8, 9),
    };
    public static final Spr[] PUFF = {
            new Spr(692, 447, 16, 16), new Spr(255, 448, 16, 16), new Spr(272, 448, 16, 16), new Spr(289, 448, 16, 16),
    };
    public static final Spr[] STEAM = {
            new Spr(158, 443, 8, 14), new Spr(158, 458, 8, 14),
    };
    public static final Spr[] ORDER = {
            new Spr(501, 222, 60, 62), new Spr(874, 243, 60, 62), new Spr(745, 321, 60, 62), new Spr(305, 358, 60, 62), new Spr(366, 358, 60, 62),
            new Spr(867, 369, 60, 62), new Spr(928, 369, 60, 62), new Spr(527, 384, 60, 62), new Spr(588, 384, 60, 62), new Spr(649, 384, 60, 62),
            new Spr(935, 243, 60, 62), new Spr(501, 285, 60, 62), new Spr(283, 295, 60, 62), new Spr(344, 295, 60, 62), new Spr(405, 295, 60, 62),
            new Spr(874, 306, 60, 62), new Spr(935, 306, 60, 62), new Spr(562, 321, 60, 62), new Spr(623, 321, 60, 62), new Spr(684, 321, 60, 62),
            new Spr(806, 321, 60, 62), new Spr(0, 322, 60, 62), new Spr(61, 322, 60, 62), new Spr(122, 322, 60, 62), new Spr(183, 322, 60, 62),
            new Spr(466, 348, 60, 62), new Spr(244, 358, 60, 62),
    };
    public static final Spr[] TAG = {
            new Spr(199, 385, 26, 26), new Spr(989, 401, 26, 26), new Spr(307, 421, 26, 26), new Spr(54, 432, 26, 26), new Spr(81, 432, 26, 26),
            new Spr(108, 432, 26, 26), new Spr(858, 432, 26, 26), new Spr(885, 432, 26, 26), new Spr(912, 432, 26, 26), new Spr(939, 432, 26, 26),
            new Spr(427, 411, 26, 26), new Spr(454, 411, 26, 26), new Spr(481, 411, 26, 26), new Spr(199, 412, 26, 26), new Spr(170, 414, 26, 26),
            new Spr(141, 416, 26, 26), new Spr(831, 416, 26, 26), new Spr(226, 421, 26, 26), new Spr(253, 421, 26, 26), new Spr(280, 421, 26, 26),
            new Spr(334, 421, 26, 26), new Spr(361, 421, 26, 26), new Spr(388, 421, 26, 26), new Spr(989, 428, 26, 26), new Spr(784, 431, 26, 26),
            new Spr(0, 432, 26, 26), new Spr(27, 432, 26, 26),
    };
    public static final Spr[] KEY = {
            new Spr(168, 441, 22, 22), new Spr(135, 443, 22, 22), new Spr(811, 443, 22, 22), new Spr(834, 443, 22, 22), new Spr(519, 447, 22, 22),
            new Spr(542, 447, 22, 22), new Spr(565, 447, 22, 22), new Spr(588, 447, 22, 22), new Spr(611, 447, 22, 22),
    };
    public static final Spr[] FACE = {
            new Spr(0, 459, 34, 12), new Spr(35, 459, 34, 12), new Spr(468, 464, 34, 12), new Spr(202, 469, 34, 12), new Spr(634, 469, 34, 12),
            new Spr(669, 469, 34, 12), new Spr(503, 470, 34, 12), new Spr(538, 470, 34, 12), new Spr(573, 470, 34, 12), new Spr(981, 470, 34, 12),
            new Spr(70, 459, 34, 12), new Spr(857, 459, 34, 12), new Spr(892, 459, 34, 12), new Spr(927, 459, 34, 12), new Spr(363, 463, 34, 12),
            new Spr(709, 463, 34, 12), new Spr(167, 464, 34, 12), new Spr(306, 464, 34, 12), new Spr(398, 464, 34, 12), new Spr(433, 464, 34, 12),
            new Spr(255, 465, 34, 12), new Spr(105, 466, 34, 12), new Spr(777, 466, 34, 12), new Spr(812, 466, 34, 12),
    };
    public static final Spr[] FLAVOR = {
            new Spr(710, 437, 25, 25), new Spr(736, 437, 25, 25), new Spr(415, 438, 25, 25), new Spr(441, 438, 25, 25), new Spr(467, 438, 25, 25),
            new Spr(493, 438, 25, 25),
    };
    public static final Spr[] MAP = {
            new Spr(892, 97, 108, 72), new Spr(892, 170, 108, 72), new Spr(283, 222, 108, 72), new Spr(392, 222, 108, 72),
    };
    public static final Spr[] FOOD = {
            new Spr(348, 448, 14, 15), new Spr(363, 448, 14, 14), new Spr(378, 448, 14, 14), new Spr(393, 448, 14, 14), new Spr(762, 454, 14, 14),
            new Spr(989, 455, 14, 14), new Spr(1004, 455, 14, 14), new Spr(966, 456, 14, 14),
    };
    public static final Spr[] BONUS = {
            new Spr(72, 472, 12, 10), new Spr(30, 472, 12, 11), new Spr(140, 466, 10, 12), new Spr(300, 499, 11, 9), new Spr(43, 472, 11, 11),
            new Spr(85, 472, 12, 10),
    };
    public static final Spr[] CAT = {
            new Spr(784, 384, 46, 46), new Spr(0, 385, 46, 46), new Spr(47, 385, 46, 46), new Spr(94, 385, 46, 46),
    };
    public static final Spr[] MODE = {
            new Spr(237, 469, 16, 11), new Spr(962, 471, 16, 11), new Spr(0, 472, 16, 11), new Spr(55, 472, 16, 10),
    };
    /** Кончик лапы внутри картинки. */
    public static final int PAW_CREAM_X = 7, PAW_CREAM_Y = 6;
    /** Кончик лапы внутри картинки. */
    public static final int PAW_GREY_X = 7, PAW_GREY_Y = 6;
    /** Кончик лапы внутри картинки. */
    public static final int PAW_GINGER_X = 7, PAW_GINGER_Y = 6;
    public static final String CHARS = "!\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдежзийклмнопрстуфхцчшщъыьэюяЁё«»—…№×";
    /** Крупный шрифт (Press Start 2P): на букву — u, v, ширина картинки, шаг. */
    public static final short[] P8 = {
            847, 466, 8, 8, 856, 472, 8, 8, 865, 472, 8, 8, 874, 472, 8, 8, 883, 472, 8, 8, 892, 472, 8, 8, 901, 472, 8, 8, 910, 472, 8, 8,
            919, 472, 8, 8, 928, 472, 8, 8, 937, 472, 8, 8, 946, 472, 8, 8, 151, 473, 8, 8, 358, 476, 8, 8, 367, 476, 8, 8, 376, 476, 8, 8,
            385, 476, 8, 8, 704, 476, 8, 8, 713, 476, 8, 8, 722, 476, 8, 8, 731, 476, 8, 8, 160, 477, 8, 8, 169, 477, 8, 8, 178, 477, 8, 8,
            187, 477, 8, 8, 302, 477, 8, 8, 311, 477, 8, 8, 320, 477, 8, 8, 329, 477, 8, 8, 338, 477, 8, 8, 347, 477, 8, 8, 394, 477, 8, 8,
            403, 477, 8, 8, 412, 477, 8, 8, 421, 477, 8, 8, 430, 477, 8, 8, 439, 477, 8, 8, 448, 477, 8, 8, 457, 477, 8, 8, 466, 477, 8, 8,
            475, 477, 8, 8, 484, 477, 8, 8, 493, 477, 8, 8, 847, 477, 8, 8, 254, 478, 8, 8, 263, 478, 8, 8, 272, 478, 8, 8, 281, 478, 8, 8,
            290, 478, 8, 8, 98, 479, 8, 8, 107, 479, 8, 8, 116, 479, 8, 8, 125, 479, 8, 8, 134, 479, 8, 8, 771, 479, 8, 8, 780, 479, 8, 8,
            789, 479, 8, 8, 798, 479, 8, 8, 807, 479, 8, 8, 816, 479, 8, 8, 825, 479, 8, 8, 834, 479, 8, 8, 237, 481, 8, 8, 196, 482, 8, 8,
            205, 482, 8, 8, 214, 482, 8, 8, 223, 482, 8, 8, 632, 482, 8, 8, 641, 482, 8, 8, 650, 482, 8, 8, 659, 482, 8, 8, 668, 482, 8, 8,
            677, 482, 8, 8, 686, 482, 8, 8, 695, 482, 8, 8, 740, 482, 8, 8, 749, 482, 8, 8, 758, 482, 8, 8, 55, 483, 8, 8, 64, 483, 8, 8,
            73, 483, 8, 8, 82, 483, 8, 8, 502, 483, 8, 8, 511, 483, 8, 8, 520, 483, 8, 8, 529, 483, 8, 8, 538, 483, 8, 8, 547, 483, 8, 8,
            556, 483, 8, 8, 565, 483, 8, 8, 574, 483, 8, 8, 583, 483, 8, 8, 592, 483, 8, 8, 601, 483, 8, 8, 874, 483, 8, 8, 883, 483, 8, 8,
            892, 483, 8, 8, 901, 483, 8, 8, 910, 483, 8, 8, 919, 483, 8, 8, 928, 483, 8, 8, 937, 483, 8, 8, 946, 483, 8, 8, 955, 483, 8, 8,
            964, 483, 8, 8, 973, 483, 8, 8, 982, 483, 8, 8, 991, 483, 8, 8, 1000, 483, 8, 8, 1009, 483, 8, 8, 0, 484, 8, 8, 9, 484, 8, 8,
            18, 484, 8, 8, 27, 484, 8, 8, 36, 484, 8, 8, 45, 484, 8, 8, 143, 484, 8, 8, 356, 487, 8, 8, 365, 487, 8, 8, 374, 487, 8, 8,
            383, 487, 8, 8, 704, 487, 8, 8, 713, 487, 8, 8, 722, 487, 8, 8, 731, 487, 8, 8, 152, 488, 8, 8, 161, 488, 8, 8, 170, 488, 8, 8,
            179, 488, 8, 8, 299, 488, 8, 8, 308, 488, 8, 8, 317, 488, 8, 8, 326, 488, 8, 8, 335, 488, 8, 8, 344, 488, 8, 8, 392, 488, 8, 8,
            401, 488, 8, 8, 410, 488, 8, 8, 419, 488, 8, 8, 428, 488, 8, 8, 437, 488, 8, 8, 446, 488, 8, 8, 455, 488, 8, 8, 464, 488, 8, 8,
            473, 488, 8, 8, 482, 488, 8, 8, 491, 488, 8, 8, 843, 488, 8, 8, 246, 489, 8, 8, 255, 489, 8, 8, 264, 489, 8, 8, 273, 489, 8, 8,
            282, 489, 8, 8, 91, 490, 8, 8, 100, 490, 8, 8, 109, 490, 8, 8, 118, 490, 8, 8, 127, 490, 8, 8, 865, 483, 8, 8, 767, 490, 8, 8,
            610, 483, 8, 8, 619, 483, 8, 8, 776, 490, 8, 8, 785, 490, 8, 8, 794, 490, 8, 8, 856, 483, 8, 8,
    };
    /** Мелкий шрифт (Tiny5): на букву — u, v, ширина картинки, шаг. */
    public static final short[] T5 = {
            244, 492, 1, 2, 897, 494, 3, 4, 1018, 470, 5, 6, 901, 494, 3, 4, 682, 493, 4, 5, 687, 493, 4, 5, 765, 493, 1, 2, 625, 494, 2, 3,
            389, 498, 2, 3, 905, 494, 3, 4, 909, 494, 3, 4, 89, 494, 1, 2, 913, 494, 3, 4, 52, 495, 1, 2, 158, 499, 2, 3, 917, 494, 3, 4,
            921, 494, 3, 4, 925, 494, 3, 4, 929, 494, 3, 4, 933, 494, 3, 4, 937, 494, 3, 4, 941, 494, 3, 4, 945, 494, 3, 4, 949, 494, 3, 4,
            953, 494, 3, 4, 738, 498, 1, 2, 188, 499, 1, 2, 957, 494, 3, 4, 961, 494, 3, 4, 965, 494, 3, 4, 969, 494, 3, 4, 692, 493, 4, 5,
            697, 493, 4, 5, 740, 493, 4, 5, 745, 493, 4, 5, 750, 493, 4, 5, 755, 493, 4, 5, 760, 493, 4, 5, 54, 494, 4, 5, 59, 494, 4, 5,
            190, 499, 1, 2, 973, 494, 3, 4, 64, 494, 4, 5, 69, 494, 4, 5, 1018, 481, 5, 6, 74, 494, 4, 5, 79, 494, 4, 5, 84, 494, 4, 5,
            500, 494, 4, 5, 505, 494, 4, 5, 510, 494, 4, 5, 977, 494, 3, 4, 515, 494, 4, 5, 136, 490, 5, 6, 812, 490, 5, 6, 818, 490, 5, 6,
            824, 490, 5, 6, 520, 494, 4, 5, 161, 499, 2, 3, 164, 499, 2, 3, 167, 499, 2, 3, 981, 494, 3, 4, 985, 494, 3, 4, 170, 499, 2, 3,
            989, 494, 3, 4, 993, 494, 3, 4, 997, 494, 3, 4, 1001, 494, 3, 4, 1005, 494, 3, 4, 173, 499, 2, 3, 1009, 494, 3, 4, 1013, 494, 3, 4,
            192, 499, 1, 2, 176, 499, 2, 3, 0, 495, 3, 4, 194, 499, 1, 2, 830, 490, 5, 6, 4, 495, 3, 4, 8, 495, 3, 4, 12, 495, 3, 4, 16, 495, 3, 4,
            179, 499, 2, 3, 20, 495, 3, 4, 182, 499, 2, 3, 24, 495, 3, 4, 28, 495, 3, 4, 836, 490, 5, 6, 32, 495, 3, 4, 36, 495, 3, 4, 40, 495, 3, 4,
            44, 495, 3, 4, 298, 499, 1, 2, 48, 495, 3, 4, 525, 494, 4, 5, 535, 494, 4, 5, 540, 494, 4, 5, 545, 494, 4, 5, 550, 494, 4, 5,
            1018, 492, 5, 6, 555, 494, 4, 5, 188, 488, 7, 8, 560, 494, 4, 5, 565, 494, 4, 5, 570, 494, 4, 5, 575, 494, 4, 5, 580, 494, 4, 5,
            196, 493, 5, 6, 585, 494, 4, 5, 590, 494, 4, 5, 595, 494, 4, 5, 600, 494, 4, 5, 605, 494, 4, 5, 146, 495, 3, 4, 610, 494, 4, 5,
            202, 493, 5, 6, 208, 493, 5, 6, 615, 494, 4, 5, 620, 494, 4, 5, 214, 493, 5, 6, 220, 493, 5, 6, 226, 493, 5, 6, 628, 493, 5, 6,
            852, 494, 4, 5, 857, 494, 4, 5, 291, 489, 6, 7, 862, 494, 4, 5, 353, 498, 3, 4, 357, 498, 3, 4, 361, 498, 3, 4, 185, 499, 2, 3,
            867, 494, 4, 5, 365, 498, 3, 4, 634, 493, 5, 6, 369, 498, 3, 4, 872, 494, 4, 5, 877, 494, 4, 5, 373, 498, 3, 4, 882, 494, 4, 5,
            640, 493, 5, 6, 377, 498, 3, 4, 381, 498, 3, 4, 385, 498, 3, 4, 702, 498, 3, 4, 706, 498, 3, 4, 710, 498, 3, 4, 714, 498, 3, 4,
            646, 493, 5, 6, 718, 498, 3, 4, 722, 498, 3, 4, 726, 498, 3, 4, 652, 493, 5, 6, 658, 493, 5, 6, 887, 494, 4, 5, 892, 494, 4, 5,
            730, 498, 3, 4, 734, 498, 3, 4, 664, 493, 5, 6, 150, 499, 3, 4, 530, 494, 4, 5, 154, 499, 3, 4, 232, 492, 5, 6, 238, 492, 5, 6,
            670, 493, 5, 6, 676, 493, 5, 6, 803, 490, 8, 9, 142, 495, 3, 4,
    };

    private Art() {}
}

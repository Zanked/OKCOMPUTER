package com.soundgarden.music;

import java.util.List;

/** Репертуар группы. Все песни сочинены для этого мода. */
public final class Songs {
    public static final List<Song> ALL = List.of(yard(), evening(), home(), funk(), blues(), snow(),
        neighbour(), clay(), seconds(), curfew(), stairs(), circuit(), asphalt(), elevator(), roof(), train(), skate(), basement());

    public static Song get(int i) { return ALL.get(Math.floorMod(i, ALL.size())); }

    /** Дворовый рок: ми минор, тяжёлая гитара. */
    private static Song yard() {
        String riff = "D-xxD-xx x-D-U-xx", bass = "R-R-R-R- R-R-R-5-";
        String[] main = {"k:X-----x- X-x-----", "s:----X--- ----X---", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:----X--- X-XXXXXX", "!h:x-x-x-x- --------"};
        String[] loud = {"k:X-----x- X-x-----", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:----X-X- ----XX--", "!m:-------- X-X-----", "!f:-------- ------XX", "!o:x---x--- --------"};
        String hook = "1':3 7:1 5:4 4:2 5:2 7:4 | 2':3 7:1 5:8 r:4 | 4:3 5:1 7:4 1':4 2':4 | 1':12 r:4";
        String solo = "3':6 1':2 7:4 5:4 | 7:2 1':2 2':4 3':4 2':4 | 1':6 7:2 5:4 4:4 | 5:12 r:4 | 5':4 4':2 3':2 1':4 3':4 | 2':4 3':2 2':2 7:4 5:4 | 1':2 7:2 5:2 4:2 5:4 7:4 | 1':12 r:4";
        // большое соло: крик подтяжкой, слайд, бег по три, тэппинг и рычаг вниз
        String big = "L2 1'':12bv 7':2 5':2l | 6':2 5':2l 3':4v 1'':8sv"
            + "| 4'':1 3'':1l 2'':1l 1'':1l 3'':1 2'':1l 1'':1l 7':1l 2'':1 1'':1l 7':1l 6':1l 1'':1 7':1l 6':1l 5':1l"
            + "| 5':2 3':2l 5':4b 1':6v 1:2q |" + "6'':1t 1'':1t 6':1t ".repeat(8) + "|" + "5'':1t 1'':1t 6':1t ".repeat(4) + "6'':1t 3'':1t 1'':1t ".repeat(4)
            + "|" + "5'':1t 2'':1t #7':1t ".repeat(4) + "5':1 #7':1l 1'':1 2'':1l 3'':1 4'':1l 5'':1 6'':1l | 1''':14bvd r:2";
        return new Song.Builder("yard", new Key(4, true), 138, 0).bass(BassTone.PICK, BassTone.DRIVE).rig(Tone.ALT, Tone.METAL).metal()
            .part(1, "1 2 6 1", 1, 2, riff, "", "", 2, "h:x---x--- x---x---", "k:X------- X-------", "!s:-------- X-X-XXXX")
            .part(1, "1 2 6 1", 2, 2, riff, bass, hook, 2, main)
            .part(2, "1 5 2 6", 2, 2, "x-x-x-x- x-x-x-x-", bass, "", 2, main)
            .part(2, "1 2 6 8", 3, 2, "D---D-U- D-D-D-U-", "R-R-R-R- R-R-8-5-", solo, 2, loud)
            .sec(1, "1 5 6 1 3 5 7 1", 3, "G2 D---x-xx D-xxx-xx", "B R---R-RR R-RRR-RR", big, "k:X---X-dX X-dXX-dX", "s:----X--- ----X---", "r:x---x--- x---x---", "^a:X------- --------", "!c:X------- --------", "!k:X------- --------", "!s:-------- --------", "!r:-------- --------")
            .part(1, "1 5 2 6", 2, 2, "x-x-x-x- x-x-x-x-", bass, "", 2, main)
            .part(2, "1 2 6 1", 3, 2, "D---D-U- D-D-D-U-", "R-R-R-R- R-R-8-5-", hook + "|" + hook, 2, loud)
            .end(1).build();
    }

    /** Тёплый вечер: медленная, чистый звук. */
    private static Song evening() {
        String pick = "1-3-4-3- 5-4-3-4-", bass = "R------- 5---R---";
        String[] soft = {"k:X------- --x-----", "s:----x--- ----x---", "h:x-x-x-x- x-x-x-x-", "!s:----x--- --x-x-xx"};
        String[] wide = {"k:X------x X-------", "s:----X--- ----X---", "r:x-x-x-x- x-x-x-x-", "^c:x------- --------", "!t:-------- x-x-----", "!m:-------- ----x-x-"};
        String verse = "5:6 6:2 5:4 3:4 | 1':8 7:4 6:4 | 6:6 5:2 4:4 6:4 | 5:12 r:4";
        String chorus = "3':6 2':2 1':4 5:4 | 1':6 7:2 6:8 | 6:4 1':4 4':4 3':4 | 2':8 7:4 5:4 | 3':6 2':2 1':4 5:4 | 1':6 7:2 6:8 | 4':4 3':4 2':4 1':4 | 2':12 r:4";
        return new Song.Builder("evening", new Key(0, false), 84, 0).bass(BassTone.FRETLESS, BassTone.FRETLESS)
            .part(1, "1 6 4 5", 0, 0, pick, "", "", 0)
            .part(1, "1 6 4 5", 1, 0, pick, bass, verse, 0, soft)
            .part(2, "1 6 4 5", 2, 0, "D---D-U- -UD-D-U-", "R---R--R 5---R---", chorus, 1, wide)
            .part(1, "4 5 3 6", 1, 0, pick, bass, "", 0, soft)
            .part(2, "1 6 4 5", 2, 0, "D---D-U- -UD-D-U-", "R---R--R 5---R---", chorus, 1, wide)
            .end(1).build();
    }

    /** Пора домой: быстрый панк, ля мажор. */
    private static Song home() {
        String g = "D-D-D-D- D-D-D-D-", b = "R-R-R-R- R-R-R-R-";
        String[] fast = {"k:X---X-X- --X-X---", "s:----X--- ----X---", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:X-X-X-X- XXXXXXXX", "!k:-------- --------", "!h:-------- --------"};
        String[] run = {"k:X-----X- X-----X-", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:----X-X- X-X-XXXX", "!o:x---x--- --------"};
        String sing = "3':4 3':2 2':2 1':4 5:4 | 7:4 7:2 1':2 2':8 | 1':4 1':2 7:2 6:4 1':4 | 4:4 6:4 1':8 | 3':4 3':2 2':2 1':4 5:4 | 7:4 2':4 5':4 2':4 | 3':4 1':4 6:4 1':4 | 1':12 r:4";
        return new Song.Builder("home", new Key(9, false), 172, 0).bass(BassTone.PICK, BassTone.DRIVE).rig(Tone.PUNK, Tone.PUNK).metal()
            .part(1, "1 5 6 4", 2, 2, "D------- --------", "", "", 2, "c:X------- --------", "k:X------- --------", "h:----x--- x---x---", "!s:-------- X-X-XXXX")
            .part(2, "1 5 6 4", 3, 2, g, b, "", 2, fast)
            .part(2, "1 5 6 4", 3, 2, "D---D-D- D---D-D-", b, sing, 2, run)
            .part(1, "4 5 4 5", 1, 2, "x-x-x-x- x-x-x-x-", b, "", 2, "f:x---x--- x---x---", "k:X---X--- X---X---", "!s:X-X-X-X- XXXXXXXX")
            .part(2, "1 5 6 4", 3, 2, g, b, sing, 2, run)
            .end(1).build();
    }

    /** Фанк на районе: ре минор, синкопы и бас впереди. */
    private static Song funk() {
        String g = "..xUx.DU .xxU.xD.", b = "R-mpR-mp m7-p-m5- R-mpR-mR mp-7mp57";
        String[] groove = {"k:X--x--x- --X--x--", "s:----X--g -g--X--g", "h:x-x-x-x- x-x-x-x-", "!s:----X--X --X-XXXX", "!o:-------- ------x-"};
        String[] up = {"k:X--x--x- --X--x--", "s:----X--g -g--X--g", "h:xxxxxxxx xxxxxxxx", "o:------x- --------", "^c:X------- --------", "!s:----X--X X-X-XXXX"};
        String horn = "1':1 r:1 1':1 r:3 7:2 1':2 r:2 3':2 1':2 | r:4 4':2 3':2 1':2 7:2 5:4 | 1':1 r:1 1':1 r:3 7:2 1':2 r:2 4':2 5':2 | 4':2 3':2 1':4 r:8";
        return new Song.Builder("funk", new Key(2, true), 104, 0).bass(BassTone.SLAP, BassTone.SLAP).rig(Tone.BLUES, Tone.ALT)
            .part(1, "1 1", 1, 0, "", b, "", 0, "h:x-x-x-x- x-x-x-x-", "k:X------- --------", "!s:-------- ----XXXX")
            .part(2, "1 1 3 1", 2, 0, g, b, "", 0, groove)
            .part(1, "1 1 3 1", 3, 0, g, b, horn, 1, up)
            .part(2, "5 6 1 1", 2, 0, "D--U--D- --U-D-xx", "R-mR-mp- R-mp-75m", "", 0, groove)
            .part(2, "1 1 3 1", 3, 0, g, b, horn + "|" + horn, 1, up)
            .end(1).build();
    }

    /** Блюз старого двора: двенадцать тактов в ля, качается. */
    private static Song blues() {
        String g = "D---x-U- D---x-U-", b = "R---3--- 5---6--- R---3-5- 6-5-3-2-", form = "1 4 1 1 4 4 1 1 5 4 1 5";
        String[] slow = {"k:X-----x- X-------", "s:----X--- ----X---", "r:x---x-x- x---x-x-", "!s:----X-X- X-X-X-X-"};
        String lick = "r:4 5:2 6:2 1':4 b3':2 3':2 | 1':8 r:8 | r:4 5:2 6:2 1':4 b3':2 3':2 | 5':4 3':2 1':2 6:4 5:4"
            + "| r:4 1':2 b3':2 4':4 b3':2 1':2 | 6:4 1':8 r:4 | r:4 5:2 6:2 1':4 b3':2 3':2 | 1':8 r:8"
            + "| 5':4 5':2 4':2 2':4 7:4 | 4':4 b3':2 1':2 6:4 1':4 | 3':2 1':2 6:2 5:2 1':4 5:4 | 5:4 b6:2 6:2 7:8";
        return new Song.Builder("blues", new Key(9, false), 96, 0.66).bass(BassTone.MOTOWN, BassTone.MOTOWN).rig(Tone.BLUES, Tone.HARD)
            .part(1, form, 1, 1, g, b, "", 1, slow)
            .part(1, form, 2, 1, g, b, lick, 1, slow)
            .part(1, form, 3, 1, "D---D-U- D---D-U-", b, lick, 2, "k:X-----x- X-----x-", "s:----X--- ----X---", "h:x---x-x- x---x-x-", "^c:X------- --------", "!s:X-X-X-X- X-X-X-X-", "!h:-------- --------")
            .end(1).build();
    }

    /** Снег до утра: светлая зимняя песня, соль мажор. */
    private static Song snow() {
        String b = "R---R-R- R---R-5-";
        String[] walk = {"k:X-----X- X-------", "s:----X--- ----X---", "h:x-x-x-x- x-x-x-x-", "^c:x------- --------", "!s:----X--- X-X-XX--", "!f:-------- ------XX"};
        String[] sky = {"k:X-----X- X-X-----", "s:----X--- ----X---", "b:x---x--- x---x---", "^c:X------- --------", "!s:----X-X- X-X-XXXX", "!b:-------- --------"};
        String bells = "5':2 3':2 5':2 3':2 1':4 2':4 | 3':2 1':2 6:4 1':8 | 6:2 1':2 4':4 3':4 1':4 | 2':8 5:8";
        String tune = "1':4 2':2 3':6 5':4 | 3':4 1':4 6:8 | 4':4 3':2 1':6 6:4 | 2':12 r:4 | 1':4 2':2 3':6 5':4 | 6':4 5':4 3':8 | 4':4 3':4 2':4 1':4 | 2':12 r:4";
        return new Song.Builder("snow", new Key(7, false), 122, 0).bass(BassTone.FINGER, BassTone.PICK).rig(Tone.BLUES, Tone.HARD)
            .part(1, "1 6 4 5", 1, 0, "1-3-4-5- 4-3-4-3-", "", bells, 0, "b:x---x--- x---x---", "k:X------- X-------")
            .part(1, "1 6 4 5", 2, 1, "D---D-U- D-U-D-U-", b, "", 1, walk)
            .part(2, "1 6 4 5", 3, 1, "D---D-U- D-U-D-U-", b, tune, 1, sky)
            .part(1, "4 1 2 5", 1, 0, "1-3-4-5- 4-3-4-3-", "R------- R-------", bells, 0, "h:x---x--- x---x---", "k:X------- --x-----", "!s:-------- X-X-XXXX")
            .part(2, "1 6 4 5", 3, 1, "D---D-U- D-U-D-U-", b, tune, 1, sky)
            .end(1).build();
    }

    // ---------------------------------------------------------------- тяжелее и быстрее
    /** Фанк-рок «Сосед сверху»: колючая гитара, бас главный, припев стеной. */
    private static Song neighbour() {
        String[] groove = {"k:X--X--X- -XX-----", "s:----X--g -g--X--g", "h:x-xxx-x- x-xxx-x-", "^c:X------- --------", "!s:----X--X -XX-XXXX"};
        String[] wall = {"k:X-X---X- X-X---X-", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:----X--- X-XXXXXX", "!o:x---x--- --------"};
        String slap = "N 1:2 1:1m 1':1q r:1 7:1 1':2q 1:1m 1:1 b3:2 4:1 b5:1l 5:2 | 1:2 1:1m 1':1q r:1 7:1 1':2q 5:1m 5:1 7:2q 5:1 4:1l b3:2";
        String scratch = "G1 x-xU-xx- xDxU-x-x";
        return new Song.Builder("neighbour", new Key(4, true), 106, 0).bass(BassTone.SLAP, BassTone.DRIVE).rig(Tone.BLUES, Tone.ALT)
            .sec(2, "1 1", 1, slap, "h:x---x--- x---x---", "k:X------- --------", "!s:-------- --X-XXXX")
            .sec(2, "1 1 1 1", 2, scratch, slap, groove[0], groove[1], groove[2], groove[3], groove[4])
            .sec(2, "1 2 3 6", 3, "G2 D-D---D- xxD---U-", "B R-R---R8 --R---5-", "L2 1':3 7:1 5:4 3':4 2':4 | 1':6 r:2 5:4 7:4 | 1':3 7:1 5:4 4':4 3':4 | 2':8 7:8", wall[0], wall[1], wall[2], wall[3], wall[4], wall[5])
            .sec(1, "1 1 1 1", 2, scratch, slap, "L1 r:8 5':1 7':1 5':2 4':2 3':2 | r:16 | r:8 1':1 3':1 4':2 b5':2 4':2 | 3':2 1':6 r:8", groove[0], groove[1], groove[2], groove[3], groove[4])
            .sec(1, "s0 s0 s0 s0", 1, "R2 1:2p r:2 1:1p 1:1p r:2 b3:2p 4:2p r:4 | 1:2p r:2 1:1p 1:1p r:2 b5:2p 4:2p b3:4p", "N 1:2 r:2 1:1 1:1 r:2 b3:2 4:2 r:4 | 1:2 r:2 1:1 1:1 r:2 b5:2 4:2 b3:4", "k:X---XX-- X-X-----", "s:-------- ----X---", "!s:-------- XXXXXXXX")
            .sec(2, "1 2 3 6", 3, "G2 D-D---D- xxD---U-", "B R-R---R8 --R---5-", "L2 1':3 7:1 5:4 3':4 2':4 | 1':6 r:2 5:4 7:4 | 5':3 4':1 3':4 1':4 3':4 | 4':8 5':8", wall[0], wall[1], wall[2], wall[3], wall[4], wall[5])
            .end(1).build();
    }

    /** Альт-рок «Пластилин»: тихий куплет, громкий припев. */
    private static Song clay() {
        String arp = "G0 1--3--4- 5--4--3-", bass = "B R--R--R- R--R--5-";
        String[] calm = {"k:X------x X-------", "s:----x--- ----x---", "h:x-x-x-x- x-x-x-x-", "!s:----x--- --x-XXXX"};
        String[] loud = {"k:X-----X- X-X---X-", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!t:-------- XX------", "!m:-------- --XX----", "!f:-------- ----XXXX", "!s:----X--- --------"};
        String up = "L2 3':4 2':2 1':6 5:4 | 6:4 1':4 3':8 | 4':4 3':4 1':4 6:4 | 5:8 2':8";
        return new Song.Builder("clay", new Key(2, false), 118, 0).bass(BassTone.FINGER, BassTone.PICK).rig(Tone.ALT, Tone.ALT)
            .sec(1, "1 6 4 7", 0, arp)
            .sec(2, "1 6 4 7", 1, arp, bass, "L0 r:16 | r:8 5:2 6:2 1':4 | r:16 | 2':4 1':4 6:8", calm[0], calm[1], calm[2], calm[3])
            .sec(2, "1 5 6 4", 3, "G2 D-D-D-DU D-D-D-DU", "B R-R-R-R- R-R-R-R-", up, loud[0], loud[1], loud[2], loud[3], loud[4], loud[5], loud[6], loud[7])
            .sec(1, "1 6 4 7", 1, arp, bass, "L0 5':6 3':2 1':8 | r:16 | 4':6 3':2 6:8 | r:16", calm[0], calm[1], calm[2], calm[3])
            .sec(3, "1 5 6 4", 3, "G2 D-D-D-DU D-D-D-DU", "B R-R-R-R- R-R-R-R-", up, loud[0], loud[1], loud[2], loud[3], loud[4], loud[5], loud[6], loud[7])
            .sec(1, "4 7", 1, "G2 D------- --------", "B R------- --------", "c:X------- --------", "k:X------- --------")
            .end(1).build();
    }

    /** Хардкор «Сорок секунд»: быстро, коротко, без единой лишней ноты. */
    private static Song seconds() {
        String[] run = {"k:X---X--- X---X---", "s:--X---X- --X---X-", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:--X---X- XXXXXXXX", "!k:X---X--- --------"};
        String gang = "G2 D-D-D-D- D-D-D-D-", b = "B R-R-R-R- R-R-R-R-";
        return new Song.Builder("seconds", new Key(9, false), 196, 0).bass(BassTone.PICK, BassTone.DRIVE).rig(Tone.PUNK, Tone.PUNK)
            .sec(1, "1 1 s3 s5", 2, "G2 D------- --------", "B R------- --------", "c:X------- --------", "k:X------- --------", "!s:-------- XXXXXXXX")
            .sec(2, "1 s3 s5 s10", 3, gang, b, run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(2, "4/5 1 4/5 s3/s10", 3, gang, b, run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(1, "1 1", 3, "G2 D---D--- D-D-D---", "B R---R--- R-R-R---", "k:X---X--- X-X-X---", "s:X---X--- X-X-X---", "c:X------- --------", "a:----X--- X-X-X---")
            .sec(2, "1 s3 s5 s10", 3, gang, b, run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(2, "1 1/s1 1 s3/s1", 3, "G2 D--D--xx D---x-x-", "B R--R--RR R---R-R-", "k:X--X--XX X-------", "s:-------- X-------", "n:X---X--- X---X---", "!s:-------- X-XXXXXX")
            .sec(1, "4/5 1 4/5 1", 3, gang, b, run[0], run[1], run[2], run[3], run[4], run[5])
            .end(1).build();
    }

    /** Хардкор «Комендантский час»: злой, рваный, с кривым соло и вязкой серединой. */
    private static Song curfew() {
        String riff = "R2 1:2p 1:2p b2:2p 1:2p b5:2p 4:2p 1:2p b2:2p | 1:2p 1:2p b2:2p 1:2p 6:2p b5:2p 4:2p b2:2p", bass = "N 1:2 1:2 b2:2 1:2 b5:2 4:2 1:2 b2:2 | 1:2 1:2 b2:2 1:2 6:2 b5:2 4:2 b2:2";
        String[] run = {"k:X--XX--- X--XX---", "s:--X---X- --X---X-", "o:x---x--- x---x---", "^c:X------- --------", "!s:X-X-X-X- XXXXXXXX", "!k:-------- --------"};
        String mad = "L2 1':1 b2':1 1':1 7:1 b5':2 5':2 1':2 b2':2 #7:2 1':2 | 5':1 b5':1 4':1 b5':1 5':4 b2':4 1':4 | 1'&b2':4 1'&b2':4 5':2 b6':2 b5':4 | 4':1 b5':1 4':1 3':1 1':4 #7:8";
        return new Song.Builder("curfew", new Key(11, true), 178, 0).bass(BassTone.DRIVE, BassTone.DRIVE).rig(Tone.PUNK, Tone.PUNK)
            .sec(1, "1 1", 1, bass, "h:x---x--- x---x---", "!s:-------- XXXXXXXX")
            .sec(3, "1 1", 3, riff, bass, run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(2, "s0 s3 s5 s6", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-R-", run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(2, "1 1", 3, riff, bass, mad, run[0], run[1], run[2], run[3], run[4], run[5])
            .sec(2, "s0 s1 s0 s6", 2, "G2 D-----D- ----D---", "B R-----R- ----R-R-", "L2 1'&b2':16 | r:16 | b5':12 4':4 | r:16", "k:X-----X- --------", "s:-------- X-------", "n:X------- X-------", "!s:-------- XXXXXXXX")
            .sec(2, "1 1", 3, riff, bass, mad, run[0], run[1], run[2], run[3], run[4], run[5])
            .end(1).build();
    }

    /** Пост-хардкор «Лестничная клетка»: бас ведёт, гитары спорят, тишина бьёт сильнее шума. */
    private static Song stairs() {
        String dub = "N 1:3 1:1 r:2 5:2 7:2 5:2 r:4 | 1:3 1:1 r:2 4:2 b3:2 1:2 r:4";
        String[] step = {"k:X--X---- --X-----", "s:----x--- ----X---", "h:x-xxx-x- x-xxx-x-", "!s:----x--X --X-X-X-"};
        String[] burst = {"k:X-X---X- X-X---X-", "s:----X--- ----X---", "c:X---X--- --------", "a:-------- X---X---", "!s:----X-X- XXXXXXXX", "!a:-------- --------"};
        String left = "R1 r:4 5':2m 5':2m r:8 | r:4 5'&1'':2 r:2 4'&1'':2 r:6", right = "L1 r:8 1':2o r:2 b3':2o r:2 | r:12 5:2o r:2";
        return new Song.Builder("stairs", new Key(9, true), 112, 0).bass(BassTone.FINGER, BassTone.DRIVE).rig(Tone.POST, Tone.POST)
            .sec(2, "1 1", 0, dub, "h:x---x--- x---x---")
            .sec(2, "1 1", 1, dub, left, step[0], step[1], step[2], step[3])
            .sec(2, "1 1", 2, dub, left, right, step[0], step[1], step[2], step[3])
            .sec(1, "s0 s3 s5 s3", 3, "G2 D-D---D- --D-D---", "B R-R---R- --R-R---", "L2 1':2o 1':2o r:2 b3':4o 4':2o b3':4o | 3':2o 3':2o r:2 5':4o 4':2o 3':4o | 4':2o 4':2o r:2 5':4o 4':2o b3':4o | 5':2o 4':2o 3':4o 1':8o", burst[0], burst[1], burst[2], burst[3], burst[4], burst[5])
            .sec(1, "1", 0, "G2 D------- --------", "B R------- --------", "k:X------- --------", "c:X------- --------")
            .sec(2, "1 1", 1, dub, left, right, step[0], step[1], step[2], step[3])
            .sec(1, "1 1 1 1", 2, "N 1:2 1:2 1:2 1:2 1:2 1:2 1:2 1:2", "G1 x-x-x-x- x-x-x-x-", "L1 1':16o | b3':16o | 4':16o | 5':8o 4':8o", "k:X---X--- X---X---", "f:x-x-x-x- x-x-x-x-", "!s:XXXXXXXX XXXXXXXX")
            .sec(2, "s0 s3 s5 s3", 3, "G2 D-D---D- --D-D---", "B R-R---R- --R-R---", "L2 1':2o 1':2o r:2 b3':4o 4':2o b3':4o | 3':2o 3':2o r:2 5':4o 4':2o 3':4o | 4':2o 4':2o r:2 5':4o 4':2o b3':4o | 5':2o 4':2o 3':4o 1':8o", burst[0], burst[1], burst[2], burst[3], burst[4], burst[5])
            .end(1).build();
    }

    /** Пост-хардкор «Короткое замыкание»: нервные переборы, рывки и припев на срыве. */
    private static Song circuit() {
        String wire = "L1 1':1 5':1 b3':1 5':1 2':1 5':1 b3':1 7':1 1':1 5':1 b3':1 5':1 4':1 5':1 2':1 b3':1";
        String[] nerve = {"k:X--X--X- --X--X--", "s:----X--g -gg-X---", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:X--X--X- XXXXXXXX", "!k:-------- --------"};
        String[] snap = {"k:X-X---X- X-X---X-", "s:----X--- ----X---", "c:X---X--- X---X---", "!t:X-X----- --------", "!m:----X-X- --------", "!f:-------- XXXX----", "!s:-------- ----XXXX", "!c:-------- --------"};
        String cry = "L2 5':6o 4':2o b3':8o | 5':4o 7':4o 5':8o | b6':6o 5':2o 4':8o | b3':4o 4':4o 2':8o";
        return new Song.Builder("circuit", new Key(4, true), 158, 0).bass(BassTone.PICK, BassTone.DRIVE).rig(Tone.POST, Tone.POST)
            .sec(2, "1 1", 1, wire, "h:x---x--- x---x---", "!s:-------- XXXXXXXX")
            .sec(2, "1 1 6 5", 2, wire, "G1 D--D--D- --D--D--", "B R--R--R- --R--R--", nerve[0], nerve[1], nerve[2], nerve[3], nerve[4], nerve[5])
            .sec(2, "1 2 6 3", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-5-", cry, snap[0], snap[1], snap[2], snap[3], snap[4], snap[5], snap[6], snap[7])
            .sec(1, "1 1 s1 s1", 2, "R2 1:1p r:2 1:1p r:2 1:2p r:4 b5:2p 4:2p | 1:1p r:2 1:1p r:2 1:2p r:4 4:2p b3:2p", "N 1:1 r:2 1:1 r:2 1:2 r:4 b5:2 4:2 | 1:1 r:2 1:1 r:2 1:2 r:4 4:2 b3:2", "k:X--X--X- ----X-X-", "s:X--X--X- ----X-X-", "l:X--X--X- --------", "a:-------- ----X-X-")
            .sec(2, "1 1 6 5", 1, "L0 1':4 5':4 b3':4 2':4 | 1':4 5':4 7':8", "B R------- ----5---", "h:x---x--- x---x---", "k:X------- --------", "!s:XXXXXXXX XXXXXXXX")
            .sec(3, "1 2 6 3", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-5-", cry, snap[0], snap[1], snap[2], snap[3], snap[4], snap[5], snap[6], snap[7])
            .end(1).build();
    }

    /** Гранж «Мокрый асфальт»: медленно, тяжело, лениво. */
    private static Song asphalt() {
        String[] slow = {"k:X-----X- --X-----", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:----X--- X-X-XXXX"};
        String mud = "R2 1:4p 1:2pm b3:2p 4:4p b5:2p 4:2p | 1:4p 1:2pm b3:2p b2:4p 1:4p", low = "N 1:4 1:2 b3:2 4:4 b5:2 4:2 | 1:4 1:2 b3:2 b2:4 1:4";
        return new Song.Builder("asphalt", new Key(4, true), 92, 0).bass(BassTone.PICK, BassTone.DRIVE).rig(Tone.ALT, Tone.ALT).metal()
            .sec(1, "1 1", 1, mud, "k:X------- --------", "!s:-------- X-X-XXXX")
            .sec(2, "1 1", 2, mud, low, slow[0], slow[1], slow[2], slow[3], slow[4])
            .sec(1, "1 5 2 6", 1, "G0 1--3-4-- 5--4-3--", "B R-----R- R---5---", "L1 r:8 5:4 7:4 | 1':8 7:4 5:4 | r:8 1':4 2':4 | 3':8 2':8", "k:X-----x- X-------", "s:----x--- ----x---", "h:x---x--- x---x---", "!s:----x--- X-X-XXXX")
            .sec(2, "1 2 3 6", 3, "G2 D-----D- D---D-U-", "B R-----R- R---R-5-", "L2 5':8 3':4 4':4 | 5':12 7':4 | 1'':8 7':4 5':4 | 4':12 3':4", slow[0], slow[1], slow[2], slow[3], slow[4])
            .sec(2, "1 1", 3, mud, low, "L2 r:8 b5':2 4':2 3':4 | 1':16", slow[0], slow[1], slow[2], slow[3], slow[4])
            .end(1).build();
    }

    /** Трэш-метал «Ржавый лифт»: галоп на глухих струнах. */
    private static Song elevator() {
        String gallop = "R2 1:2pm 1:1pm 1:1pm 1:2pm 1:1pm 1:1pm b2:2p 1:1pm 1:1pm b3:2p b2:2p | 1:2pm 1:1pm 1:1pm 1:2pm 1:1pm 1:1pm b5:2p 4:2p b3:2p b2:2p", low = "N 1:2 1:1 1:1 1:2 1:1 1:1 b2:2 1:1 1:1 b3:2 b2:2 | 1:2 1:1 1:1 1:2 1:1 1:1 b5:2 4:2 b3:2 b2:2";
        String[] thrash = {"k:X-XdX-Xd X-XdX-Xd", "s:----X--- ----X---", "h:x---x--- x---x---", "^c:X------- --------", "!s:----X--- XXXXXXXX", "!k:X-XdX-Xd XdXdXdXd"};
        String[] fast = {"k:X---X--- X---X---", "s:--X---X- --X---X-", "f:-------- --------", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:--X---X- XXXXXXXX"};
        String shred = "L2 1':1 2':1 3':1 1':1 2':1 3':1 4':1 2':1 3':1 4':1 5':1 3':1 4':1 5':1 7':1 5':1 | 1'':2 7':1 5':1 b5':1 5':1 4':1 3':1 4':2 3':2 1':4 | 3':1 1':1 5:1 1':1 3':1 5':1 3':1 1':1 4':1 1':1 6:1 1':1 4':1 6':1 4':1 1':1 | 5':4 7':4 1'':8";
        return new Song.Builder("elevator", new Key(4, true), 164, 0).bass(BassTone.DRIVE, BassTone.DRIVE).rig(Tone.METAL, Tone.METAL).metal()
            .sec(1, "s0 s1 s0 s6", 1, "G2 D------- --------", "B R------- --------", "c:X------- --------", "k:X------- --------", "!t:-------- XX------", "!m:-------- --XX----", "!f:-------- ----XXXX")
            .sec(3, "1 1", 3, gallop, low, thrash[0], thrash[1], thrash[2], thrash[3], thrash[4], thrash[5])
            .sec(2, "s0 s3 s1 s5", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-R-", fast[0], fast[1], fast[3], fast[4], fast[5])
            .sec(2, "1 6 7 1", 3, "G2 xxxxxxxx xxxxxxxx", "B R-R-R-R- R-R-R-R-", shred, "k:XdXdXdXd XdXdXdXd", thrash[1], "r:x---x--- x---x---", "^a:X------- --------", thrash[4], thrash[5])
            .sec(2, "1 1", 2, "R2 1:4p 1:2pm 1:2pm b2:4p 1:2pm 1:2pm | 1:4p 1:2pm 1:2pm b5:4p 4:4p", "N 1:4 1:2 1:2 b2:4 1:2 1:2 | 1:4 1:2 1:2 b5:4 4:4", "k:X---X-Xd X---X-Xd", "s:-------- X-------", "n:X---X--- X---X---", "!s:-------- XXXXXXXX")
            .sec(2, "1 1", 3, gallop, low, thrash[0], thrash[1], thrash[2], thrash[3], thrash[4], thrash[5])
            .end(1).build();
    }

    /** Сёрф «Каникулы на крыше»: чистая гитара, быстрые пальцы. */
    private static Song roof() {
        String[] surf = {"k:X-----X- X-------", "s:----X-X- ----X---", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:X-X-X-X- XXXXXXXX", "!k:-------- --------"};
        String wave = "L0 1':2 1':2 2':2 b3':2 5':4 4':2 b3':2 | 4':2 4':2 5':2 4':2 b3':4 2':4 | b3':2 b3':2 4':2 5':2 b6':4 5':2 4':2 | #7:4 2':4 5':8";
        return new Song.Builder("roof", new Key(9, true), 160, 0).bass(BassTone.MOTOWN, BassTone.PICK).rig(Tone.BLUES, Tone.HARD)
            .sec(1, "1 1", 1, "L0 1':1 1':1 1':1 1':1 5:1 5:1 5:1 5:1 3:1 3:1 3:1 3:1 1:1 1:1 1:1 1:1", "s:XXXXXXXX XXXXXXXX", "c:-------- --------")
            .sec(2, "1 3 1 7", 2, "G0 D---x-D- x-D-x---", "B R---R-5- R---8-5-", wave, surf[0], surf[1], surf[2], surf[3], surf[4], surf[5])
            .sec(2, "5 6 1 1", 3, "G1 D-D---D- D-D---D-", "B R-R-5-R- R-R-5-8-", "L1 1'':4 b6':4 5':4 4':4 | 2'':4 7':4 5':4 4':4 | 5':1 5':1 5':1 5':1 b3':1 b3':1 b3':1 b3':1 4':1 4':1 4':1 4':1 2':1 2':1 2':1 2':1 | 1':12 r:4", surf[0], surf[1], surf[2], surf[3], surf[4], surf[5])
            .sec(2, "1 3 1 7", 2, "G0 D---x-D- x-D-x---", "B R---R-5- R---8-5-", wave, surf[0], surf[1], surf[2], surf[3], surf[4], surf[5])
            .end(1).build();
    }

    /** Эмо «Последняя электричка»: звонкие переборы, а потом всё сразу. */
    private static Song train() {
        String tap = "L0 3':1 5':1 1'':1 5':1 3':1 5':1 2'':1 5':1 3':1 5':1 1'':1 7':1 5':2 3':2 | 4':1 6':1 1'':1 6':1 4':1 6':1 3'':1 1'':1 6':1 4':1 6':1 1'':1 5':2 4':2";
        String[] light = {"k:X--x--x- --x-----", "s:----x--g -g--x--g", "r:x-x-x-x- x-x-x-x-", "!s:----x--X --X-XXXX"};
        String[] all = {"k:X-----X- X-X---X-", "s:----X--- ----X---", "w:x---x--- x---x---", "^c:X------- --------", "!s:----X-X- X-XXXXXX"};
        return new Song.Builder("train", new Key(2, false), 138, 0).bass(BassTone.FRETLESS, BassTone.PICK).rig(Tone.POST, Tone.ALT)
            .sec(1, "1 4 1 4", 0, tap)
            .sec(2, "1 4 1 4", 1, tap, "G0 D---U--- --U---U-", "B R-----5- ----R---", light[0], light[1], light[2], light[3])
            .sec(1, "6 4 1 5", 2, "G1 D--D--D- D-D-D---", "B R--R--R- R-R-R---", "L1 1':6 7:2 6:8 | 6:4 1':4 4':8 | 3':6 2':2 1':8 | 2':8 5:8", light[0], light[1], light[2], light[3])
            .sec(2, "4 1 5 6", 3, "G2 D-D-D-DU D-D-D-DU", "B R-R-R-R- R-R-R-R-", "L2 6':6o 5':2o 4':8o | 5':4o 3':4o 1':8o | 2':6o 3':2o 5':8o | 3':4o 2':4o 1':8o", all[0], all[1], all[2], all[3], all[4])
            .sec(1, "1 4 1 4", 0, tap, "B R------- --------", "r:x---x--- x---x---")
            .sec(2, "4 1 5 6", 3, "G2 D-D-D-DU D-D-D-DU", "B R-R-R-R- R-R-R-R-", "L2 6':6o 5':2o 4':8o | 5':4o 3':4o 1':8o | 2':6o 3':2o 5':8o | 3':4o 2':4o 1':8o", all[0], all[1], all[2], all[3], all[4])
            .end(1).build();
    }

    /** Ска-панк «Скейт до ларька»: куплет вприпрыжку, припев бегом. */
    private static Song skate() {
        String[] ska = {"k:X------- X-------", "s:----X--- ----X---", "h:--x---x- --x---x-", "!s:----X--- X-X-XXXX"};
        String[] punk = {"k:X---X-X- --X-X---", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:X-X-X-X- XXXXXXXX", "!k:-------- --------"};
        String walk = "N 1:4 3:4 5:4 6:4 | 5:4 7:4 2':4 7:4 | 6:4 1':4 3':4 1':4 | 4:4 6:4 1':4 6:4";
        String brass = "L1 5':2 r:2 5':2 3':4 5':2 6':4 | 5':2 r:2 2':2 r:10 | 1'':2 r:2 1'':2 6':4 5':2 3':4 | 4':2 r:2 6':2 r:10";
        return new Song.Builder("skate", new Key(0, false), 150, 0).bass(BassTone.MOTOWN, BassTone.PICK).rig(Tone.BLUES, Tone.PUNK)
            .sec(1, "1 5 6 4", 1, "G0 --U---U- --U---U-", walk, ska[0], ska[1], ska[2], ska[3])
            .sec(2, "1 5 6 4", 2, "G0 --U---U- --U---U-", walk, brass, ska[0], ska[1], ska[2], ska[3])
            .sec(2, "4 5 1 6", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-R-", "L2 6':4 5':2 4':6 1':4 | 2':4 5':4 7':8 | 1'':4 7':2 5':6 3':4 | 1':8 3':8", punk[0], punk[1], punk[2], punk[3], punk[4], punk[5])
            .sec(1, "1 5 6 4", 2, "G0 --U---U- --U---U-", walk, brass, ska[0], ska[1], ska[2], ska[3])
            .sec(2, "4 5 1 6", 3, "G2 D-D-D-D- D-D-D-D-", "B R-R-R-R- R-R-R-R-", "L2 6':4 5':2 4':6 1':4 | 2':4 5':4 7':8 | 1'':4 7':2 5':6 3':4 | 1':8 3':8", punk[0], punk[1], punk[2], punk[3], punk[4], punk[5])
            .end(1).build();
    }

    /** Бас-фанк «Подвал»: бас здесь главный — и ритм, и мелодия, и соло. */
    private static Song basement() {
        String sing = "N 1:2 r:2 1':1 3':1l 1':1 7:1 r:1 5:1 7:1 1':1 r:2 7:1m 1':1 | 1:2 r:2 1':1 3':1l 4':1 3':1 r:1 1':1l 7:1 5:1 4:1 b5:1l 5:2 | 4:2 r:2 4':1 #6':1l 4':1 3':1 r:1 1':1 3':1 4':1 r:2 3':1m 4':1 | 4:2 r:1 #6:1l 1':1 2':1 3':1 4':1 #6':2 4':1 3':1 1':1 #6:1l 4:2",
            jump = "N 6:1 6:1m 6:1 r:1 6':1q r:1 3':1 1':1l 6:1 6:1m 3':1 r:1 6':1q 5':1l 3':1 1':1 | 7:1 7:1m 7:1 r:1 7':1q r:1 4':1 2':1l 7:1 7:1m 4':1 r:1 7':1q 6':1l 4':1 2':1 | 1:1 1:1m 1:1 r:1 1':1q r:1 7:1 1':1 3':1q 1':1l 7:1 5:1 r:1 4:1 b5:1l 5:1 | 1:1 1:1m 1:1 r:1 1':1q r:1 7:1 1':1 5':2q 4':1 3':1l 1':2 7:1 1':1",
            high = "N 1:2 r:1 5:1l 1':3 7:1 1':1 3':1l 5':2 3':1 1':1 7:2 | 1:2 r:1 5:1l 7:3 5:1 4:1 5:1l 7:2 1':2 r:2 | 4:2 r:1 1':1l 4':3 3':1 4':1 #6':1l 1'':2 #6':1 4':1 3':2 | 4:2 r:1 1':1l #6':3 5':1 4':1 3':1l 1':2 4:4",
            fly = "N 1'':1 7':1l 5':1 4':1 5':1 4':1l 3':1 1':1 r:1 5':1 7':1 1'':1l 3'':2 1'':2 | 7':1 5':1l 4':1 3':1 4':1 3':1l 1':1 7:1 r:1 5:1 7:1 1':1l 3':2 1':2 | #6':1 1'':1l #6':1 4':1 3':1 4':1l #6':1 1'':1 r:1 #6':1 4':1 3':1l 1':2 3':2 | 4':2 #6':1 4':1l 3':1 1':1 #6:1l 4:1 4:1 4:1m 4:1 r:1 4':2q r:2";
        String[] pocket = {"k:X--X--x- --X--x--", "s:----X--g -g--X--g", "h:x-xxx-xx x-xxx-x-", "!s:----X--X -gXgX-XX", "!o:-------- ------x-"};
        String[] party = {"k:X--X--X- -XX--X--", "s:----X--g -g--X--g", "h:x-x-x-x- x-x-x-x-", "o:--x---x- --x---x-", "^c:X------- --------", "!s:----X--X X-XXXXXX", "!o:-------- --------"};
        String chop = "G1 ..xUx.DU .xxU.xD.";
        return new Song.Builder("basement", new Key(4, true), 102, 0).bass(BassTone.FINGER, BassTone.SLAP).rig(Tone.CLEAN, Tone.BLUES)
            .sec(1, "1 1 8 8", 1, "G0 ----U--- ----U-x-", sing, "h:x---x--- x---x-x-", "k:X------- --------", "!s:-------- --X-XXXX")
            .sec(2, "1 1 8 8", 2, chop, sing, pocket[0], pocket[1], pocket[2], pocket[3], pocket[4])
            .sec(2, "5 6 1 1", 3, "G2 D--U--D- --U-D-xx", jump, "L1 5':2 r:1 5':1 7':2 5':2 3':2 4':2 5':4 | 4':2 r:1 4':1 5':2 4':2 2':2 3':2 4':4 | 1'':3 7':1 5':2 3':2 4':4 3':2 1':2 | 1':10 r:6", party[0], party[1], party[2], party[3], party[4], party[5], party[6])
            .sec(1, "1 1 8 8", 1, high, "k:X-----x- --X-----", "s:----x--g -g--x--g", "r:x-x-x-x- x-x-x-x-")
            .sec(1, "1 1 8 8", 2, chop, fly, pocket[0], pocket[1], pocket[2], pocket[3], pocket[4])
            .sec(1, "1 1 8 8", 2, chop, sing, pocket[0], pocket[1], pocket[2], pocket[3], pocket[4])
            .sec(2, "5 6 1 1", 3, "G2 D--U--D- --U-D-xx", jump, "L1 5':2 r:1 5':1 7':2 5':2 3':2 4':2 5':4 | 4':2 r:1 4':1 5':2 4':2 2':2 3':2 4':4 | 1'':3 7':1 5':2 3':2 4':4 3':2 1':2 | 1':10 r:6", party[0], party[1], party[2], party[3], party[4], party[5], party[6])
            .end(1).build();
    }

    private Songs() {}
}

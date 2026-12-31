package com.gruppa.music;

import java.util.List;

/** Репертуар группы. Все песни сочинены для этого мода. */
public final class Songs {
    public static final List<Song> ALL = List.of(yard(), evening(), home(), funk(), blues(), snow());

    public static Song get(int i) { return ALL.get(Math.floorMod(i, ALL.size())); }

    /** Дворовый рок: ми минор, тяжёлая гитара. */
    private static Song yard() {
        String riff = "D-xxD-xx x-D-U-xx", bass = "R-R-R-R- R-R-R-5-";
        String[] main = {"k:X-----x- X-x-----", "s:----X--- ----X---", "h:x-x-x-x- x-x-x-x-", "^c:X------- --------", "!s:----X--- X-XXXXXX", "!h:x-x-x-x- --------"};
        String[] loud = {"k:X-----x- X-x-----", "s:----X--- ----X---", "o:x---x--- x---x---", "^c:X------- --------", "!s:----X-X- ----XX--", "!m:-------- X-X-----", "!f:-------- ------XX", "!o:x---x--- --------"};
        String hook = "1':3 7:1 5:4 4:2 5:2 7:4 | 2':3 7:1 5:8 r:4 | 4:3 5:1 7:4 1':4 2':4 | 1':12 r:4";
        String solo = "3':6 1':2 7:4 5:4 | 7:2 1':2 2':4 3':4 2':4 | 1':6 7:2 5:4 4:4 | 5:12 r:4 | 5':4 4':2 3':2 1':4 3':4 | 2':4 3':2 2':2 7:4 5:4 | 1':2 7:2 5:2 4:2 5:4 7:4 | 1':12 r:4";
        return new Song.Builder("yard", new Key(4, true), 138, 0)
            .part(1, "1 2 6 1", 1, 2, riff, "", "", 2, "h:x---x--- x---x---", "k:X------- X-------", "!s:-------- X-X-XXXX")
            .part(1, "1 2 6 1", 2, 2, riff, bass, hook, 2, main)
            .part(2, "1 5 2 6", 2, 2, "x-x-x-x- x-x-x-x-", bass, "", 2, main)
            .part(2, "1 2 6 8", 3, 2, "D---D-U- D-D-D-U-", "R-R-R-R- R-R-8-5-", solo, 2, loud)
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
        return new Song.Builder("evening", new Key(0, false), 84, 0)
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
        return new Song.Builder("home", new Key(9, false), 172, 0)
            .part(1, "1 5 6 4", 2, 2, "D------- --------", "", "", 2, "c:X------- --------", "k:X------- --------", "h:----x--- x---x---", "!s:-------- X-X-XXXX")
            .part(2, "1 5 6 4", 3, 2, g, b, "", 2, fast)
            .part(2, "1 5 6 4", 3, 2, "D---D-D- D---D-D-", b, sing, 2, run)
            .part(1, "4 5 4 5", 1, 2, "x-x-x-x- x-x-x-x-", b, "", 2, "f:x---x--- x---x---", "k:X---X--- X---X---", "!s:X-X-X-X- XXXXXXXX")
            .part(2, "1 5 6 4", 3, 2, g, b, sing, 2, run)
            .end(1).build();
    }

    /** Фанк на районе: ре минор, синкопы и бас впереди. */
    private static Song funk() {
        String g = "..xUx.DU .xxU.xD.", b = "R--mR-8- m7-8-m5-";
        String[] groove = {"k:X--x--x- --X--x--", "s:----X--g -g--X--g", "h:x-x-x-x- x-x-x-x-", "!s:----X--X --X-XXXX", "!o:-------- ------x-"};
        String[] up = {"k:X--x--x- --X--x--", "s:----X--g -g--X--g", "h:xxxxxxxx xxxxxxxx", "o:------x- --------", "^c:X------- --------", "!s:----X--X X-X-XXXX"};
        String horn = "1':1 r:1 1':1 r:3 7:2 1':2 r:2 3':2 1':2 | r:4 4':2 3':2 1':2 7:2 5:4 | 1':1 r:1 1':1 r:3 7:2 1':2 r:2 4':2 5':2 | 4':2 3':2 1':4 r:8";
        return new Song.Builder("funk", new Key(2, true), 104, 0)
            .part(1, "1 1", 1, 0, "", b, "", 0, "h:x-x-x-x- x-x-x-x-", "k:X------- --------", "!s:-------- ----XXXX")
            .part(2, "1 1 3 1", 2, 0, g, b, "", 0, groove)
            .part(1, "1 1 3 1", 3, 0, g, b, horn, 1, up)
            .part(2, "5 6 1 1", 2, 0, "D--U--D- --U-D-xx", "R--R--8- R--8-5--", "", 0, groove)
            .part(2, "1 1 3 1", 3, 0, g, b, horn + "|" + horn, 1, up)
            .end(1).build();
    }

    /** Блюз старого двора: двенадцать тактов в ля, качается. */
    private static Song blues() {
        String g = "D---x-U- D---x-U-", b = "R---3--- 5---6---", form = "1 4 1 1 4 4 1 1 5 4 1 5";
        String[] slow = {"k:X-----x- X-------", "s:----X--- ----X---", "r:x---x-x- x---x-x-", "!s:----X-X- X-X-X-X-"};
        String lick = "r:4 5:2 6:2 1':4 b3':2 3':2 | 1':8 r:8 | r:4 5:2 6:2 1':4 b3':2 3':2 | 5':4 3':2 1':2 6:4 5:4"
            + "| r:4 1':2 b3':2 4':4 b3':2 1':2 | 6:4 1':8 r:4 | r:4 5:2 6:2 1':4 b3':2 3':2 | 1':8 r:8"
            + "| 5':4 5':2 4':2 2':4 7:4 | 4':4 b3':2 1':2 6:4 1':4 | 3':2 1':2 6:2 5:2 1':4 5:4 | 5:4 b6:2 6:2 7:8";
        return new Song.Builder("blues", new Key(9, false), 96, 0.66)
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
        return new Song.Builder("snow", new Key(7, false), 122, 0)
            .part(1, "1 6 4 5", 1, 0, "1-3-4-5- 4-3-4-3-", "", bells, 0, "b:x---x--- x---x---", "k:X------- X-------")
            .part(1, "1 6 4 5", 2, 1, "D---D-U- D-U-D-U-", b, "", 1, walk)
            .part(2, "1 6 4 5", 3, 1, "D---D-U- D-U-D-U-", b, tune, 1, sky)
            .part(1, "4 1 2 5", 1, 0, "1-3-4-5- 4-3-4-3-", "R------- R-------", bells, 0, "h:x---x--- x---x---", "k:X------- --x-----", "!s:-------- X-X-XXXX")
            .part(2, "1 6 4 5", 3, 1, "D---D-U- D-U-D-U-", b, tune, 1, sky)
            .end(1).build();
    }

    private Songs() {}
}

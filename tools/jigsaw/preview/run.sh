#!/bin/bash
# «Пазлы» без игры: настоящие классы + заглушки Minecraft. run.sh Shots <куда> [dark] [en] | run.sh Check
export LC_ALL=C.UTF-8; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
R=$(cd "$(dirname "$0")/../../.." && pwd); P=$R/tools/jigsaw/preview; Q=$R/tools/puzzles/preview/stubs; J=$R/src/main/java/com/retrotech/client; D=${TMPDIR:-/tmp}/jigsaw_preview_$1
rm -rf $D; mkdir -p $D
sed 's/public static Path file/public static Path shared(String name) {\n        return dir.resolve(name);\n    }\n\n    public static Path file/' $Q/com/retrotech/client/Profile.java > $D/Profile.java
javac -nowarn -encoding UTF-8 -d $D $D/Profile.java $(find $Q -name "*.java" ! -name Profile.java ! -name PzSound.java) $(find $P/stubs $P/src -name "*.java") $(ls $J/jigsaw/*.java | grep -vE "/(JigArt|JigNet|Snd|WallArt|PictureRenderer|JigClient)\.java") $R/src/main/java/com/retrotech/jigsaw/{JigBoard,JigCut,JigRooms}.java $J/os/gen/{EnglishArt,OsAtlas}.java $J/os/{Anim,Theme,Sprite,OsApp}.java || exit 1
java -Djava.awt.headless=true -Dstdout.encoding=UTF-8 -cp $D com.retrotech.client.jigsaw.$1 "$R" "${@:2}"

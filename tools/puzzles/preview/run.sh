#!/bin/bash
# Просмотр и проверка «Сапёра» и «Судоку» без игры: настоящие классы + заглушки Minecraft.
# run.sh Shots <куда> | run.sh Check
export LC_ALL=C.UTF-8; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
R=$(cd "$(dirname "$0")/../../.." && pwd); P=$R/tools/puzzles/preview; J=$R/src/main/java/com/retrotech/client; D=${TMPDIR:-/tmp}/puzzle_preview
rm -rf $D; mkdir -p $D
javac -nowarn -encoding UTF-8 -d $D $(find $P/stubs $P/src -name "*.java") $(ls $J/puzzle/*.java | grep -v PzSound) $J/os/gen/{PuzzleAtlas,CasualAtlas}.java $J/os/gen/OsAtlas.java $J/os/{Anim,Theme,Sprite,OsApp}.java || exit 1
java -Djava.awt.headless=true -Dstdout.encoding=UTF-8 -cp $D com.retrotech.client.puzzle.$1 "$R" "${@:2}"

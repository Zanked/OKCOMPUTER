#!/bin/bash
# Собрать игры вместе с программным рендером и запустить класс проверки: run.sh cakes.Shots <куда> ru
set -e
cd "$(dirname "$0")/../../.."
O=${TMPDIR:-/tmp}/rt_games; mkdir -p "$O"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=src/games/java/com/retrotech/games; P=tools/games/preview/com/retrotech/games
javac -nowarn -encoding UTF-8 -d "$O" $(ls $S/{engine,net,cakes,lids,granny,courier,bombers,race,tower,pinball}/*.java $P/{engine,cakes,lids,granny,courier,bombers,race,tower,pinball}/*.java 2>/dev/null)
C=$1; shift
exec java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$O:src/games/resources" com.retrotech.games.$C src/games/resources/assets/retrotech_games "$@"

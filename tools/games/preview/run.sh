#!/bin/bash
# Собрать ядро «Фабрики тортов» вместе с программным рендером и запустить класс проверки: run.sh Shots <куда> ru
set -e
cd "$(dirname "$0")/../../.."
O=${TMPDIR:-/tmp}/rt_cakes; mkdir -p "$O"
unset JAVA_TOOL_OPTIONS
javac -nowarn -encoding UTF-8 -d "$O" src/games/java/com/retrotech/games/cakes/*.java tools/games/preview/com/retrotech/games/cakes/*.java
C=$1; shift
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$O" com.retrotech.games.cakes.$C src/games/resources/assets/retrotech_games "$@"

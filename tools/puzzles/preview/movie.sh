#!/bin/bash
# Ролик «Сапёра» и «Судоку»: movie.sh <куда.mp4>
D=$(dirname "$0"); "$D/run.sh" Movie | ffmpeg -v error -y -f rawvideo -pix_fmt rgb24 -s 960x640 -r 30 -i - -vf "scale=1440:960:flags=neighbor" -c:v libx264 -preset slow -crf 20 -pix_fmt yuv420p -movflags +faststart "$1"

#!/bin/sh
# Records the demo runs shown on the game tiles (assets/demo). Run it after changing a game.
# Usage: tools/record_demos.sh [output dir]
set -e
cd "$(dirname "$0")/.."
SRC=app/src/main/java/io/github/daros134/dotarcade
OUT=${1:-app/src/main/assets/demo}
TMP=$(mktemp -d)
javac=${JAVA_HOME:+$JAVA_HOME/bin/}javac java=${JAVA_HOME:+$JAVA_HOME/bin/}java
"$javac" -d "$TMP" $SRC/Toy.java $SRC/Games.java $SRC/MoreGames.java $SRC/MoreToys.java $SRC/PixelText.java tools/DemoRecorder.java
"$java" -cp "$TMP" io.github.daros134.dotarcade.DemoRecorder "$OUT"
rm -rf "$TMP"

#!/usr/bin/env bash
# Le ciel de l'arene, le vrai moteur, sur des images relevees dans le jeu : voir tools/ArenaBench.java
set -e
JH="${JAVA_HOME:-/c/Program Files/Java/jdk-21}"
OUT=build/arena_bench
mkdir -p "$OUT"
CP="$(cygpath -m "$PWD/$OUT")"
for m in lwjgl lwjgl-opengl lwjgl-glfw; do
  for j in $(find "$HOME/.gradle/caches/modules-2/files-2.1/org.lwjgl/$m" -name "$m-*.jar" | grep -vE "sources|x86|arm64|linux|macos"); do CP="$CP;$(cygpath -m "$j")"; done
done
"$JH/bin/javac" -encoding UTF-8 -nowarn -cp "$CP" -d "$OUT" src/main/java/com/emerald/client/arena/*.java src/main/java/com/emerald/client/meteo/*.java src/main/java/com/emerald/game/ArenaPaths.java src/main/java/com/emerald/weather/FissureShape.java tools/ArenaBench.java
"$JH/bin/java" -Xmx6g -cp "$CP" ArenaBench "$@"

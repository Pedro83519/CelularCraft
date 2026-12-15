#!/bin/bash
# Testes com STUBS: compila o codigo real do mod contra substitutos minimos de Minecraft/Fabric (stubs/) e roda test/.
# Nao e o jogo: so prova a logica. Requer JDK 21+ e gson (gson-2.10.jar) - ajuste GSON se necessario.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
GSON="${GSON:-/opt/gradle-8.14.3/lib/gson-2.10.jar}"
OUT="$(mktemp -d)"
Z="$ROOT/src"
SRC=$(find "$HERE/stubs" "$HERE/test" -name '*.java'
  for f in PhoneManager PhoneData PhonePayloads; do echo "$Z/main/java/com/celularcraft/$f.java"; done
  find "$Z/main/java/com/celularcraft/cosmetics" -name '*.java'
  for f in ClientState LocalPhone ServerSupport Theme PhotoStore PhoneGeometry ClientConfig; do echo "$Z/client/java/com/celularcraft/client/$f.java"; done)
javac -nowarn -cp "$GSON" -d "$OUT" $SRC 2>&1 | grep -v "^Note:\|Picked up" || true
java -Drepo="$ROOT" -cp "$OUT:$GSON:$Z/main/resources" com.celularcraft.client.Harness

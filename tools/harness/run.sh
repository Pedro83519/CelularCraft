#!/bin/bash
# Testes com STUBS: compila o codigo real (common/, FabricHost, ServerProtocol, cliente puro) contra substitutos minimos
# de Minecraft/Fabric/Simple Voice Chat (stubs/) e roda test/. NAO e o jogo nem o Paper: so prova a logica.
# Requer JDK 21+ e gson (gson-2.10.jar) - ajuste GSON se necessario.
#
# Codigos de saida: 0 = compilou E todos os testes passaram; != 0 em qualquer outro caso (erro de compilacao, gson ausente,
# teste falho). Nenhum erro de compilacao e ignorado: o codigo de saida real do javac e preservado.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
GSON="${GSON:-/opt/gradle-8.14.3/lib/gson-2.10.jar}"
[ -f "$GSON" ] || { echo "ERRO: gson nao encontrado em $GSON (defina GSON=/caminho/gson.jar)" >&2; exit 2; }
bash "$ROOT/tools/check-separation.sh" "$ROOT" || { echo "Separacao violada: os testes NAO foram executados." >&2; exit 1; }
OUT="$(mktemp -d)"
LOG="$OUT/javac.log"
trap 'rm -rf "$OUT"' EXIT
Z="$ROOT/src"
M="$Z/main/java/com/celularcraft"
{
  find "$HERE/stubs" "$HERE/test" "$ROOT/common/src/main/java" -name '*.java'
  for f in FabricHost CelularPayload CelularCraft; do echo "$M/$f.java"; done
  for f in ClientState LocalPhone ServerSupport ClientNet Theme PhotoStore PhoneGeometry ClientConfig Pix PixFont PixFontData LookArt LookState PhoneSession ScreenFace ScreenAnim PhoneMesh OffHandPose ImageFit CustomImages HandNotice WhisperParser LocalCall CallView OffhandRule FileDialogCmd; do echo "$Z/client/java/com/celularcraft/client/$f.java"; done
} > "$OUT/sources.txt"
mkdir -p "$OUT/classes"
rc=0
javac -nowarn -Xlint:-options -cp "$GSON" -d "$OUT/classes" @"$OUT/sources.txt" > "$LOG" 2>&1 || rc=$?   # codigo REAL do javac
if [ "$rc" -ne 0 ]; then
  sed "/^Picked up/d" "$LOG" >&2
  echo "FALHA DE COMPILACAO (javac saiu com codigo $rc): os testes NAO foram executados." >&2
  exit "$rc"
fi
sed "/^Note:/d;/^Picked up/d" "$LOG"   # so avisos/notas; erros ja teriam abortado acima
java -Drepo="$ROOT" ${CC_DUMPDIR:+-Ddumpdir="$CC_DUMPDIR"} -cp "$OUT/classes:$GSON:$ROOT/common/src/main/resources:$Z/main/resources" com.celularcraft.client.Harness

#!/bin/bash
# Checagem de TIPOS do plugin Paper contra stubs minimos da API Bukkit (paperstubs/). Nao substitui o build real (Gradle + paper-api).
# Codigo de saida: 0 SOMENTE se o javac compilou tudo sem erro; qualquer erro de compilacao devolve o codigo real do javac.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; ROOT="$(cd "$HERE/../.." && pwd)"
GSON="${GSON:-/opt/gradle-8.14.3/lib/gson-2.10.jar}"
[ -f "$GSON" ] || { echo "ERRO: gson nao encontrado em $GSON (defina GSON=/caminho/gson.jar)" >&2; exit 2; }
bash "$ROOT/tools/check-separation.sh" "$ROOT" || { echo "paper-check: separacao violada, nada foi compilado." >&2; exit 1; }
OUT="$(mktemp -d)"; trap 'rm -rf "$OUT"' EXIT
find "$HERE/paperstubs" "$HERE/stubs/de" "$ROOT/common/src/main/java" "$ROOT/paper-plugin/src/main/java" -name '*.java' > "$OUT/sources.txt"
mkdir -p "$OUT/classes"
rc=0
javac -nowarn -Xlint:-options -proc:none -cp "$GSON" -d "$OUT/classes" @"$OUT/sources.txt" > "$OUT/javac.log" 2>&1 || rc=$?   # codigo REAL do javac
if [ "$rc" -ne 0 ]; then
  sed "/^Picked up/d" "$OUT/javac.log" >&2
  echo "paper-check: FALHA DE COMPILACAO (javac saiu com codigo $rc)" >&2
  exit "$rc"
fi
sed "/^Note:/d;/^Picked up/d" "$OUT/javac.log"
echo "paper-check: OK - compilou sem erros contra os STUBS do Bukkit (nao e a API real do Paper)"

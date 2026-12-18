#!/bin/bash
# Erros de FLUXO/LAMBDA nos fontes do mod que o javac acusa SEM precisar das classes do Minecraft:
#   "local variables referenced from a lambda expression must be final or effectively final", variavel nao inicializada,
#   codigo inalcancavel, retorno ausente, variavel ja definida... (os erros de simbolo/pacote do Minecraft sao ignorados aqui:
#   so o build real confirma esses). Limite: lambdas passadas a metodos do Minecraft podem nao ter o corpo analisado sem as classes.
# Saida 0 = nenhum erro desse tipo; 1 = encontrou (lista); 2 = ambiente.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; ROOT="$(cd "$HERE/../.." && pwd)"
GSON="${GSON:-/opt/gradle-8.14.3/lib/gson-2.10.jar}"
[ -f "$GSON" ] || { echo "ERRO: gson nao encontrado em $GSON" >&2; exit 2; }
OUT="$(mktemp -d)"; trap 'rm -rf "$OUT"' EXIT
cd "$ROOT" || exit 2
: > "$OUT/found.txt"
while IFS= read -r f; do
  javac -proc:none -Xmaxerrs 20000 -XDshould-stop.ifError=FLOW -cp "$GSON" \
    -sourcepath "src/client/java:src/main/java:common/src/main/java:tools/harness/stubs/de" -d "$OUT/c" "$f" 2>&1 \
    | grep -A2 -E "error: (local variables referenced from|variable .* (might|is already)|unreachable statement|missing return statement|.*might already have been assigned|cannot assign a value to final|.*might not have been initialized)" >> "$OUT/found.txt"
done < <(find src/client/java src/main/java -name '*.java' | LC_ALL=C sort)
if [ -s "$OUT/found.txt" ]; then
  echo "flow-check: ERROS DE FLUXO/LAMBDA encontrados:" >&2; cat "$OUT/found.txt" >&2; exit 1
fi
echo "flow-check: OK (nenhum erro de lambda/fluxo detectavel sem as classes do Minecraft)"

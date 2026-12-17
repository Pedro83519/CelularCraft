#!/bin/bash
# Testa o guarda de separacao (gradle/source-separation.gradle) com um Gradle REAL contra os arquivos REAIS do projeto.
# Executa SO a tarefa verifySourceSeparation num projeto temporario (plugin 'java', sem Minecraft/Fabric/Paper): NAO e o build do
# mod nem do plugin. Precisa de um Gradle local (GRADLE=/caminho/gradle, /opt/gradle/bin/gradle ou 'gradle' no PATH) e roda offline.
# Saida 0 somente se todos os cenarios se comportarem como esperado.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; ROOT="$(cd "$HERE/../.." && pwd)"
GRADLE="${GRADLE:-}"
[ -n "$GRADLE" ] || for c in /opt/gradle/bin/gradle /opt/gradle-8.14.3/bin/gradle "$(command -v gradle || true)"; do [ -n "$c" ] && [ -x "$c" ] && GRADLE="$c" && break; done
[ -n "$GRADLE" ] || { echo "ERRO: Gradle local nao encontrado (defina GRADLE=...)" >&2; exit 2; }
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
ok=0; bad=0
check() { if [ "$2" = "0" ]; then echo "  PASS $1"; ok=$((ok+1)); else echo "  FAIL $1"; bad=$((bad+1)); fi; }

# Copia "em farol" (diretorios reais, arquivos como links): escrever novos arquivos na copia nao toca no projeto.
mk() {  # mk <dir>
  mkdir -p "$1/gradle"
  cp "$ROOT/gradle/source-separation.gradle" "$ROOT/gradle/obsolete-files.txt" "$1/gradle/"
  cp -as "$ROOT/common" "$1/common"
  mkdir -p "$1/tools"
  cp -as "$ROOT/src" "$1/src"
  mkdir -p "$1/paper-plugin"
  cp -as "$ROOT/paper-plugin/src" "$1/paper-plugin/src"
  echo "rootProject.name = 'sep'" > "$1/settings.gradle"
  { echo "plugins { id 'java' }"; grep -E "^ext\.separation|^apply from" "$ROOT/build.gradle"; } > "$1/build.gradle"
  echo "rootProject.name = 'sepplugin'" > "$1/paper-plugin/settings.gradle"
  { echo "plugins { id 'java' }"; grep -E "^ext\.separation|^apply from" "$ROOT/paper-plugin/build.gradle"; } > "$1/paper-plugin/build.gradle"
}
run_mod()    { (cd "$1" && "$GRADLE" --offline --console=plain -q verifySourceSeparation >"$1/out.txt" 2>&1); }
run_bash()   { (bash "$ROOT/tools/check-separation.sh" "$1" >"$1/bout.txt" 2>&1); }
run_plugin() { (cd "$1/paper-plugin" && "$GRADLE" --offline --console=plain -q verifySourceSeparation >"$1/pout.txt" 2>&1); }

echo "== guarda de separacao (Gradle real, arquivos reais do projeto)"
A="$WORK/a"; mk "$A"
rc=0; run_mod "$A" || rc=$?; check "projeto limpo: guarda do MOD passa" "$rc"
rc=0; run_plugin "$A" || rc=$?; check "projeto limpo: guarda do PLUGIN passa" "$rc"
rc=0; run_bash "$A" || rc=$?; check "projeto limpo: tools/check-separation.sh passa" "$rc"

# 2) reproduz o estado do ZIP extraido sobre o repositorio antigo: copias velhas ao lado de common/
B="$WORK/b"; mk "$B"
while read -r line; do
  p="${line%%#*}"; p="$(echo "$p" | xargs)"; [ -z "$p" ] && continue
  case "$p" in tools/*) continue;; esac
  mkdir -p "$B/$(dirname "$p")"; echo "// resto da versao antiga" > "$B/$p"
done < "$ROOT/gradle/obsolete-files.txt"
rc=0; run_mod "$B" || rc=$?
check "restos da 3.1 em src/main: o guarda FALHA" "$([ "$rc" -ne 0 ] && echo 0 || echo 1)"
n=$(grep -c "OBSOLETO:\|DUPLICADO" "$B/out.txt" || true)
check "... e lista os arquivos a apagar ($n linhas OBSOLETO/DUPLICADO)" "$([ "$n" -ge 11 ] && echo 0 || echo 1)"
for f in PhoneManager.java Catalog.java Voice.java PhoneVoicePlugin.java PhonePayloads.java Fx.java catalog.json; do
  grep -q "$f" "$B/out.txt" || { echo "    (nao citou $f)"; rc=99; }
done
check "... citando classes, o recurso catalog.json e os obsoletos (PhonePayloads, Fx)" "$([ "$rc" -ne 99 ] && echo 0 || echo 1)"
rc=0; run_bash "$B" || rc=$?
check "mesmo estado: tools/check-separation.sh tambem FALHA (sem Gradle)" "$([ "$rc" -eq 1 ] && echo 0 || echo 1)"
nb=$(grep -c "^  - " "$B/bout.txt" || true); ng=$(grep -c "^    - " "$B/out.txt" || true)
check "... e aponta os MESMOS arquivos que o guarda Gradle ($nb x $ng)" "$([ "$nb" -eq "$ng" ] && [ "$nb" -ge 11 ] && echo 0 || echo 1)"

# 3) duplicata nao listada (caminho igual ao de common/): copia de um arquivo real de common/
C="$WORK/c"; mk "$C"
mkdir -p "$C/src/main/java/com/celularcraft"; cp "$ROOT/common/src/main/java/com/celularcraft/Protocol.java" "$C/src/main/java/com/celularcraft/Protocol.java"
rc=0; run_mod "$C" || rc=$?
check "copia de Protocol.java em src/main: FALHA com DUPLICADO" "$([ "$rc" -ne 0 ] && grep -q 'DUPLICADO (java): src/main/java/com/celularcraft/Protocol.java' "$C/out.txt" && echo 0 || echo 1)"
rc=0; run_bash "$C" || rc=$?; check "... e no script bash" "$([ "$rc" -eq 1 ] && grep -q 'DUPLICADO (java): src/main/java/com/celularcraft/Protocol.java' "$C/bout.txt" && echo 0 || echo 1)"

# 4) duplicata em src/client e de recurso em src/main/resources
D="$WORK/d"; mk "$D"
mkdir -p "$D/src/client/java/com/celularcraft" "$D/src/main/resources/data/celularcraft/cosmetics"
cp "$ROOT/common/src/main/java/com/celularcraft/Log.java" "$D/src/client/java/com/celularcraft/Log.java"
cp "$ROOT/common/src/main/resources/data/celularcraft/cosmetics/catalog.json" "$D/src/main/resources/data/celularcraft/cosmetics/catalog.json"
rc=0; run_mod "$D" || rc=$?
check "copia em src/client e recurso duplicado: FALHA" "$([ "$rc" -ne 0 ] && grep -q 'src/client/java/com/celularcraft/Log.java' "$D/out.txt" && grep -q 'DUPLICADO (resources)' "$D/out.txt" && echo 0 || echo 1)"

# 5) plataforma dentro de common/
E="$WORK/e"; mk "$E"
rm "$E/common/src/main/java/com/celularcraft/Log.java"
printf 'package com.celularcraft;\nimport net.minecraft.server.MinecraftServer;\npublic final class Log { }\n' > "$E/common/src/main/java/com/celularcraft/Log.java"
rc=0; run_mod "$E" || rc=$?
check "common/ importando net.minecraft: FALHA" "$([ "$rc" -ne 0 ] && grep -q 'PLATAFORMA EM common/' "$E/out.txt" && echo 0 || echo 1)"
rc=0; run_plugin "$E" || rc=$?
check "... o guarda do PLUGIN tambem falha" "$([ "$rc" -ne 0 ] && grep -q 'PLATAFORMA EM common/' "$E/pout.txt" && echo 0 || echo 1)"
rc=0; run_bash "$E" || rc=$?; check "... e o script bash" "$([ "$rc" -eq 1 ] && grep -q 'PLATAFORMA EM common/' "$E/bout.txt" && echo 0 || echo 1)"

# 6) duplicata dentro do plugin
F="$WORK/f"; mk "$F"
mkdir -p "$F/paper-plugin/src/main/java/com/celularcraft"; cp "$ROOT/common/src/main/java/com/celularcraft/Host.java" "$F/paper-plugin/src/main/java/com/celularcraft/Host.java"
rc=0; run_plugin "$F" || rc=$?
check "copia de Host.java em paper-plugin/src: FALHA" "$([ "$rc" -ne 0 ] && grep -q 'DUPLICADO (java)' "$F/pout.txt" && echo 0 || echo 1)"
rc=0; run_bash "$F" || rc=$?; check "... e no script bash" "$([ "$rc" -eq 1 ] && grep -q 'paper-plugin/src/main/java/com/celularcraft/Host.java' "$F/bout.txt" && echo 0 || echo 1)"

echo "RESULTADO (guarda): $ok ok, $bad falhas"
[ "$bad" -eq 0 ]

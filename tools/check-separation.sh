#!/bin/bash
# Verificacao de separacao common / Fabric / Paper em bash puro (sem Gradle, sem rede). Mesmas regras de gradle/source-separation.gradle:
#   1. nenhum arquivo de src/main, src/client ou paper-plugin/src repete o CAMINHO de um arquivo de common/src/main (classe/recurso duplicado);
#   2. common/ nao importa Minecraft/Mojang/Fabric/Bukkit/Paper/Adventure;
#   3. nenhum arquivo listado em gradle/obsolete-files.txt existe.
# Uso: tools/check-separation.sh [raiz-do-repositorio]      Saida: 0 = ok; 1 = violacao (lista o que apagar); 2 = uso/ambiente.
set -uo pipefail
ROOT="${1:-$(cd "$(dirname "$0")/.." && pwd)}"
cd "$ROOT" || { echo "raiz invalida: $ROOT" >&2; exit 2; }
[ -d common/src/main ] || { echo "ERRO: common/src/main nao encontrado em $ROOT" >&2; exit 2; }
problems=()

# 1) duplicatas por caminho
for entry in java:src/main/java java:src/client/java resources:src/main/resources resources:src/client/resources \
             java:paper-plugin/src/main/java resources:paper-plugin/src/main/resources; do
  kind="${entry%%:*}"; dir="${entry#*:}"
  [ -d "$dir" ] || continue
  while IFS= read -r f; do
    rel="${f#"$dir"/}"
    [ -f "common/src/main/$kind/$rel" ] && problems+=("DUPLICADO ($kind): $f repete common/src/main/$kind/$rel")
  done < <(find "$dir" -type f | LC_ALL=C sort)
done

# 2) plataforma dentro de common/
while IFS= read -r hit; do
  problems+=("PLATAFORMA EM common/: ${hit}")
done < <(grep -rnE '^[[:space:]]*import[[:space:]]+(static[[:space:]]+)?(net\.minecraft|com\.mojang|net\.fabricmc|org\.bukkit|io\.papermc|net\.kyori|com\.destroystokyo|org\.spigotmc|net\.md_5)\.' common/src/main/java 2>/dev/null | LC_ALL=C sort)

# 3) arquivos obsoletos
if [ -f gradle/obsolete-files.txt ]; then
  while IFS= read -r line; do
    t="$(echo "${line%%#*}" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    [ -z "$t" ] && continue
    why="$(echo "$line" | sed -n 's/^[^#]*#//p' | sed 's/^[[:space:]]*//')"
    dup=0; for p in "${problems[@]:-}"; do case "$p" in "DUPLICADO"*" $t repete "*) dup=1;; esac; done
    [ "$dup" -eq 0 ] && [ -e "$t" ] && problems+=("OBSOLETO: $t nao deve existir mais ($why)")
  done < gradle/obsolete-files.txt
fi

if [ "${#problems[@]}" -gt 0 ]; then
  echo "Separacao common/Fabric/Paper VIOLADA (${#problems[@]} problema(s)):" >&2
  for p in "${problems[@]}"; do echo "  - $p" >&2; done
  echo >&2
  echo "Correcao: common/ e a unica fonte das classes e recursos compartilhados. Apague do repositorio os arquivos listados" >&2
  echo "como DUPLICADO ou OBSOLETO (restos de versoes antigas; veja MIGRACAO-3.2.md) e mantenha common/ sem imports de plataforma." >&2
  echo "Atalho para os OBSOLETOS: bash tools/limpar-obsoletos.sh --apply   (apaga so o que esta em gradle/obsolete-files.txt)." >&2
  exit 1
fi
echo "Separacao common/Fabric/Paper: OK (sem duplicatas, sem obsoletos, common/ sem dependencia de plataforma)"

#!/usr/bin/env bash
# Apaga do repositorio os arquivos listados em gradle/obsolete-files.txt (restos de versoes antigas: extrair um ZIP por
# cima de um repositorio NAO apaga nada, e o guarda tools/check-separation.sh falha enquanto eles existirem).
#   bash tools/limpar-obsoletos.sh           # so LISTA o que seria apagado (nada e removido)
#   bash tools/limpar-obsoletos.sh --apply   # apaga de verdade
# Nao toca em nada que nao esteja na lista; nao apaga a lista; recusa caminhos absolutos ou com "..".
set -u
cd "$(dirname "$0")/.." || exit 2
LIST=gradle/obsolete-files.txt
[ -f "$LIST" ] || { echo "ERRO: $LIST nao encontrado (rode na raiz do projeto)" >&2; exit 2; }
apply=0; [ "${1:-}" = "--apply" ] && apply=1
found=0; removed=0
while IFS= read -r line; do
  t="$(echo "${line%%#*}" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
  [ -z "$t" ] && continue
  case "$t" in /*|*..*) echo "ignorado (caminho suspeito): $t" >&2; continue;; esac
  [ -e "$t" ] || continue
  found=$((found + 1))
  if [ "$apply" -eq 1 ]; then
    rm -rf -- "$t" && removed=$((removed + 1)) && echo "apagado: $t"
    d="$(dirname "$t")"
    while [ "$d" != "." ] && [ -d "$d" ] && rmdir "$d" 2>/dev/null; do d="$(dirname "$d")"; done   # remove pastas que ficaram vazias
  else
    echo "seria apagado: $t"
  fi
done < "$LIST"
if [ "$found" -eq 0 ]; then echo "Nada a apagar: nenhum arquivo obsoleto existe."; exit 0; fi
if [ "$apply" -eq 1 ]; then
  echo "$removed item(ns) apagado(s). Agora: git add -A && git commit -m 'Remove arquivos obsoletos' && git push"
else
  echo "$found item(ns) obsoleto(s). Para apagar: bash tools/limpar-obsoletos.sh --apply"
fi

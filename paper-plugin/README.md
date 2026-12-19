# CelularCraft - plugin Paper/Purpur (3.3.0)

Plugin de **servidor** que atende os jogadores com o mod Fabric CelularCraft. Nao exige Fabric no servidor; jogadores sem o mod entram normalmente.
Protocolo: `../PROTOCOLO.md`. Visao geral: `../README.md`.

## Compilar
```
cd paper-plugin
./gradlew build            # Java 21+ (o workflow usa JDK 25); precisa de acesso a repo.papermc.io e maven.maxhenkel.de
```
Resultado: `build/libs/celularcraft-paper-3.3.0.jar`. O projeto compila tambem `../common/src/main/java` (Java puro + Gson, o mesmo codigo do mod).
Dependencias `compileOnly`: `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT` e `de.maxhenkel.voicechat:voicechat-api:2.5.0`.

> **Estado:** este projeto **nao foi compilado com Gradle** (o ambiente de desenvolvimento nao alcanca os repositorios). Foi so verificado contra stubs escritos a mao
> (`../tools/harness/paper-check.sh`). A primeira compilacao real pode revelar diferencas de assinatura da API do Paper; mande o log se falhar.

## Instalar
1. `plugins/celularcraft-paper-3.3.0.jar`, reinicie.
2. (Chamadas) plugin **Simple Voice Chat** para Paper/Bukkit + UDP 24454 aberto. Sem ele o resto funciona. `/celularcraft status` mostra o estado REAL: `ausente`, `com erro (voz desativada)` (registro falhou), `registrado, aguardando o servidor de voz iniciar` ou `integrado (anunciando F_VOICE)`. O recurso de voz so e anunciado aos clientes no ultimo caso.
3. Velocity/BungeeCord: o canal `celularcraft:main` precisa passar pelo proxy (nao testado).

## Arquivos e configuracao (`plugins/CelularCraft/`)
| Arquivo | Uso |
|---|---|
| `data/` | dados multiplayer (mensagens, grupos, perfis, bloqueios, cosmeticos equipados, fotos em `photos/`) - faca backup |
| `cosmetics.json` | `{"stepTicks":4,"maxPointsPerPlayer":32,"maxPointsPerStep":300}`; veja `../docs/PACOTES.md` secao 6 |
| `packs/<nome>/pack.json` | colecoes extras sem recompilar; `docs/PACOTES.md` |
| `trusted-creators.json` | chaves Ed25519 de criadores confiaveis (selo "Oficial") |

## Comandos e permissoes
- `/celularcraft status` e `/celularcraft reload` - permissao `celularcraft.admin` (padrao: op). `reload` relê pacotes, lista de confianca e limites.

## O que o plugin faz / nao faz
- Faz: handshake e validacao do protocolo, limites de tamanho e frequencia, mensagens/contatos/grupos, chamadas (sinalizacao + audio via API do Simple Voice Chat),
  fotos, localizacao (coordenadas do servidor), perfis, privacidade/bloqueios, validacao e emissao de cosmeticos, persistencia.
- Nao faz: nao exige que ninguem tenha o mod; nao envia nada especifico do CelularCraft a quem nao concluiu o handshake; nao autentica jogadores nem altera `online-mode`.
- Limite conhecido: o angulo do corpo para as asas e aproximado pelo da cabeca.

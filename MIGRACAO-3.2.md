# Migracao para a 3.2: apagar os restos da 3.1 (OBRIGATORIO)

## O que aconteceu (Actions, re-run #18)
A 3.2 **moveu** a logica compartilhada de `src/main/java/` para `common/src/main/java/` (e o `catalog.json` para
`common/src/main/resources/`). Um ZIP extraido **por cima** do repositorio **nao apaga** os arquivos antigos: as copias da 3.1
ficaram em `src/main/` ao lado das novas em `common/`, e o Gradle (que compila os dois diretorios como uma so fonte) falhou com:

- **8 classes duplicadas:** `PhoneManager`, `PhoneData`, `Catalog`, `Limits`, `Slot`, `Shapes`, `Voice`, `PhoneVoicePlugin`;
- **1 recurso duplicado:** `data/celularcraft/cosmetics/catalog.json`;
- e, por consequencia, os erros "de integracao": a copia **antiga** de `PhoneManager`/`Voice` (que ainda recebia `MinecraftServer`/`ServerPlayer`)
  era a escolhida, entao `Voice.setLoaded(boolean)`, `onServerStart(Host)`, `onServerStop()` e `FPlayer` (que implementa `Host.Player`)
  "nao existiam"; a `Slot` antiga nao tem `SPECIAL` e a `Catalog.Item` antiga nao tem `shape`/`particle2`/`color2`, e `Fx.java` (substituido por
  `FxEngine`) ainda apontava para elas. **Nao era um erro de logica do `FabricHost` nem do `common/`**: o codigo de `FabricHost`, `CelularCraft` e `common/`
  ja estava coerente (verificado: o `CelularCraft.java` real agora compila e roda contra o `common/` atual no harness; veja `TESTES.md`).
  O plugin Paper compilou porque o seu build nao enxerga `src/main/`.

## O que apagar do repositorio (12 arquivos; na interface web do GitHub: abrir o arquivo > lixeira > Commit)
```
src/main/java/com/celularcraft/PhoneManager.java
src/main/java/com/celularcraft/PhoneData.java
src/main/java/com/celularcraft/PhonePayloads.java
src/main/java/com/celularcraft/cosmetics/Catalog.java
src/main/java/com/celularcraft/cosmetics/Limits.java
src/main/java/com/celularcraft/cosmetics/Slot.java
src/main/java/com/celularcraft/cosmetics/Shapes.java
src/main/java/com/celularcraft/cosmetics/Fx.java
src/main/java/com/celularcraft/voice/Voice.java
src/main/java/com/celularcraft/voice/PhoneVoicePlugin.java
src/main/resources/data/celularcraft/cosmetics/catalog.json
tools/harness/stubs/com/celularcraft/voice/Voice.java
```
Com Git local: `git rm` nos caminhos acima. Opcional: apague tambem o `celularcraft.zip` da raiz (um ZIP dentro do repositorio nao serve para nada; `*.zip` agora esta no `.gitignore`).
Depois disso `src/main/java/com/celularcraft/` deve conter **somente** `CelularCraft.java`, `CelularPayload.java` e `FabricHost.java`.

Alternativa mais segura: em vez de extrair o ZIP por cima, **substitua** o repositorio inteiro pelo conteudo do ZIP (apague tudo, menos `.git`, e copie o ZIP).

## Como evitar para sempre (ja incluido nesta versao)
| Mecanismo | O que faz |
|---|---|
| `gradle/source-separation.gradle` (tarefa `verifySourceSeparation`, aplicada ao mod e ao plugin; roda **antes** de `compileJava`, `compileClientJava`, `processResources` e `processClientResources`) | falha o build, listando o que apagar, se um arquivo de `src/` ou `paper-plugin/src` repetir o caminho de um de `common/`, se existir arquivo de `gradle/obsolete-files.txt`, ou se `common/` importar Minecraft/Mojang/Fabric/Bukkit/Paper |
| `gradle/obsolete-files.txt` | registro de tudo que foi movido/removido (**acrescente aqui toda vez que mover ou apagar um arquivo**) |
| `tools/check-separation.sh` | as mesmas regras em bash puro, **sem Gradle nem rede**; roda como primeiro passo do CI e dentro de `tools/harness/run.sh` e `paper-check.sh` |
| `.github/workflows/build.yml` | alem disso confere que cada JAR traz o nucleo (`PhoneManager`, `catalog.json`), **nao tem entradas duplicadas**, e que o JAR do plugin nao contem classes de Fabric/Minecraft |
| `tools/harness/separation-test.sh` | testa o guarda (Gradle real) e o script bash contra os arquivos reais, incluindo a reproducao do estado "ZIP por cima do repositorio antigo" |

**Nao se usa `duplicatesStrategy`**: uma duplicata e erro, nunca e escondida.

## Onde cada coisa mora (regra)
| Local | Pode conter | Nao pode conter |
|---|---|---|
| `common/src/main/` | **toda** a logica compartilhada (regras do celular, protocolo, catalogo/cosmeticos, voz via fachada) e recursos compartilhados (`catalog.json`); Java puro + Gson (+ API do Simple Voice Chat) | qualquer import de Minecraft/Fabric/Bukkit/Paper |
| `src/main/java/` | **so** a inicializacao Fabric e adaptadores: `CelularCraft` (entrypoint), `FabricHost` (`Host` sobre `MinecraftServer`/`ServerPlayer`), `CelularPayload` | copia de qualquer arquivo de `common/` |
| `src/client/java/` | interface e logica do cliente Fabric | copia de arquivo de `common/` |
| `src/main/resources/` | `fabric.mod.json`, `assets/` (texturas, idiomas, icone) | recursos que ja existam em `common/src/main/resources/` |
| `paper-plugin/src/` | `CelularCraftPlugin`, `PaperHost`, `VoiceHook`, `plugin.yml` | copia de arquivo de `common/` |

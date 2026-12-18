# Relatorio de implementacao - CelularCraft 3.2.0 (rev4)

## Revisao 4 - erro de compilacao em `PhoneScreen.java` (`:compileClientJava`, linhas 440-442)
- **Erro**: `local variables referenced from a lambda expression must be final or effectively final`. A lambda do cartao do jogador na tela inicial usava `gy`, que e alterado logo depois (`gy += 28`).
- **Correcao** (unica mudanca de codigo): `final int playerCardY = gy;` antes da lambda e `gy` -> `playerCardY` nas 3 linhas dela. O valor capturado e o mesmo de antes (o `gy` do momento em que o cartao e desenhado), entao o desenho nao muda; `gy += 28` continua depois, para a grade de aplicativos.
- **Reproduzido aqui antes de corrigir** com `javac -XDshould-stop.ifError=FLOW` (a fase de fluxo, onde esse erro e detectado, roda mesmo sem as classes do Minecraft): acusou exatamente as linhas 440, 441 e 442. Depois da correcao, a mesma checagem varreu TODOS os arquivos de `src/client` e `src/main`: nenhum outro erro de lambda/fluxo. Novo `tools/harness/flow-check.sh` repete isso (falha no `PhoneScreen.java` antigo, passa no corrigido).
- Uma verificacao textual independente (variavel local reatribuida e usada em lambda, por metodo) nao achou mais nada; as 5 suspeitas eram falsos positivos (`bw`/`bh`/`sx` declarados separadamente em cada ramo/laco).
- **Limite**: lambdas passadas a metodos do Minecraft podem nao ter o corpo analisado sem as classes reais; **o build real do mod continua NAO executado aqui** (sem acesso a Gradle/Fabric/Mojang). Outros erros de `compileClientJava` que dependam de assinaturas do Minecraft so aparecem no Actions.

## Revisao 3 (anterior)
## Revisao 3 - falha do Actions #18 (mod Fabric): classes e recursos duplicados
**Resumo**: a falha NAO foi um defeito de logica em `FabricHost`/`CelularCraft`/`common/`: foi **arquitetural/de entrega**. Comparei o seu repositorio (clone) com o meu projeto: sao identicos **exceto** por 12 arquivos da 3.1 que continuaram em `src/main/` e `tools/harness/stubs/`,
porque um ZIP extraido por cima nao apaga o que foi movido para `common/`. Os quatro grupos de erros do log sao consequencia disso:
1. 8 classes duplicadas (`PhoneManager`, `PhoneData`, `Catalog`, `Limits`, `Slot`, `Shapes`, `Voice`, `PhoneVoicePlugin`) = copias antigas em `src/main/java` + as novas em `common/` (compiladas juntas pelo `sourceSets`);
2. `catalog.json` duplicado = copia antiga em `src/main/resources` + a de `common/src/main/resources`;
3. `Voice.setLoaded`, `onServerStart(Host)`, `onServerStop()`, `FPlayer` "incompativeis" = o javac escolheu a `PhoneManager`/`Voice` ANTIGAS (que usam `MinecraftServer`/`ServerPlayer`);
4. `SPECIAL`, `particle2`, `color2`, `shape` ausentes = `Slot`/`Catalog` ANTIGAS (confirmado: nao tem esses campos), e `Fx.java`/`PhonePayloads.java` obsoletos ainda referenciando-as.
O plugin Paper compilou porque o seu build nao enxerga `src/main/`.

**Correcao (arquitetura, sem `duplicatesStrategy`)**:
- `common/` e a unica fonte; `src/main/java` = so `CelularCraft`, `FabricHost`, `CelularPayload`; recursos sem duplicata (tabela em `MIGRACAO-3.2.md`).
- **Guarda de separacao** no build do mod e do plugin (`gradle/source-separation.gradle`, tarefa `verifySourceSeparation`, antes de toda compilacao/processamento de recursos): falha listando o que apagar se houver duplicata por caminho, arquivo de `gradle/obsolete-files.txt` ou plataforma em `common/`; `tools/check-separation.sh` (bash puro) no inicio do CI e dos scripts de teste.
- CI: confere que cada JAR traz o nucleo e **nao tem entradas duplicadas**, e que o JAR do plugin nao traz classes de Fabric/Minecraft.
- `FabricHost` ja implementava o contrato `Host` com `FPlayer implements Host.Player` (sem conversao artificial); o `CelularCraft.java` real agora e compilado e executado no harness contra o `common/` atual (13 verificacoes).
- **Ainda e preciso apagar os 12 arquivos no seu repositorio** (lista em `MIGRACAO-3.2.md`); a partir de agora o proprio build avisa se isso for esquecido.

**O que NAO foi feito**: **nao executei o build real do mod Fabric nem do plugin Paper** (nenhum JAR foi gerado nem verificado): o ambiente de desenvolvimento nao alcanca `services.gradle.org`, `maven.fabricmc.net`, `libraries.minecraft.net`, `repo.papermc.io` nem `maven.maxhenkel.de` (HTTP 403 do proxy) — o Loom nao consegue baixar o Minecraft.
O que o ambiente permitiu: Gradle 8.14.3 local (sem plugins de Minecraft) para testar o guarda, `javac` e o harness. A confirmacao real e o seu Actions. Observacao: como `compileClientJava` depende de `compileJava`, erros no codigo do cliente que estavam mascarados pela falha do #18 ainda podem aparecer no proximo build.
O fato de o plugin Paper ter compilado no #18 (informado por voce) e uma confirmacao REAL de que `common/` + `paper-plugin/` compilam contra Paper API 1.21.11, Gson e a API do Simple Voice Chat 2.5.0; eu nao vi esse log.

## Revisao 2 (anterior)
## Revisao 2 - o que mudou depois da revisao do ZIP
1. **Scripts de teste** (`tools/harness/run.sh`, `paper-check.sh`): removido o `|| true` do `javac`. Agora: `set -euo pipefail`, codigo real do `javac` preservado, aborta em erro de compilacao (nenhum teste roda; nenhum "OK" e impresso) e so reporta sucesso com compilacao + testes passando. Verificado com erro injetado (saida 1), gson ausente (saida 2), mutacao do codigo (testes falham, saida 1) e execucao limpa (saida 0). Tambem removidas 3 verificacoes tautologicas do `Harness`.
2. **Voz no Paper (e no Fabric)**: `PaperHost.voiceInstalled()` retornava a presenca do plugin `voicechat`, mesmo quando `VoiceHook.register()` falhava e `Voice.setLoaded(false)` desligava a integracao. O metodo `Host.voiceInstalled()` foi **removido** das duas plataformas; `ServerProtocol` anuncia `F_VOICE` somente se `Voice.available()` (integracao registrada **e** servidor de voz iniciado; `PhoneVoicePlugin` agora tambem limpa o estado em `VoicechatServerStoppedEvent`). O plugin registra falha/ausencia do servico no log e `/celularcraft status` mostra o estado real. O mesmo vale para o servidor Fabric (que usava `isModLoaded("voicechat")`). Limitacao: o WELCOME e calculado no handshake; um cliente ja conectado so ve a mudanca ao reconectar.
3. **Workflow**: jobs separados `validate-wrappers` (os dois wrappers), `build-mod`, `build-plugin` (independentes; cada um verifica o JAR e faz upload proprio, com `if-no-files-found: error`) e `release` (so tag `v*`, `needs` dos dois builds, confere que os dois JARs existem). Permissao `contents: read` por padrao, `write` so no release. **O workflow nao foi executado** (so validado como YAML); as versoes das acoes (`download-artifact@v8`) foram conferidas na pagina de releases, nao rodadas.
4. Documentacao/testes atualizados (394 verificacoes na rev3). Nenhuma funcionalidade removida.

**Continua valendo:** nenhum Gradle foi executado contra as dependencias reais (Fabric/Loom/Minecraft/Paper/SVC); nao ha JAR; nada aqui e prova de compilacao real.

## Resumo honesto do que foi (e do que nao foi) verificado
| Item | Situacao |
|---|---|
| `./gradlew build` do **mod Fabric** | **NAO executado** (ambiente sem acesso a services.gradle.org, Fabric, Mojang e Maven Central) |
| `./gradlew build` do **plugin Paper** | **NAO executado** (sem acesso a repo.papermc.io e maven.maxhenkel.de) |
| **JAR do mod / JAR do plugin** | **NAO entregues** (so se compilados com sucesso, como voce pediu) |
| Log do GitHub Actions Build #17 | **NAO lido** (a pagina de log ficou inacessivel); a correcao foi feita pelos nomes de classe do seu relato + conferencia no codigo-fonte da Fabric API 1.21.11 |
| Teste real Fabric ↔ Paper, 2 jogadores, jogador sem mod, SVC com audio real, fotos, reconexao | **NAO executados** (nao ha Minecraft, Paper nem Fabric neste ambiente) |
| Logica compartilhada, protocolo, cosmeticos, galeria, geometria | **394 verificacoes com stubs, 0 falhas** (prova a logica, nao a compatibilidade) |
| Plugin Paper | so **checagem de tipos contra stubs do Bukkit escritos a mao**; a API real nao foi usada |
| Sintaxe de todos os fontes (`javac` so parse) | ok |

## Fase 1 - compilacao da 3.1.0
- Causa dos 9 erros em `HeldPhoneRenderer.java`: pacotes errados. Conferido nos fontes da Fabric API 1.21.11:
  `WorldRenderContext` e `WorldRenderEvents` estao em `net.fabricmc.fabric.api.client.rendering.v1.world`; `RenderType` e `RenderTypes` em `net.minecraft.client.renderer.rendertype`.
  Imports corrigidos; **o celular 3D foi preservado**.
- Revisado contra documentacao/fontes (nao compilado): `WorldRenderEvents.AFTER_ENTITIES` (`afterEntities(WorldRenderContext)`), `WorldRenderContext.consumers()`, `matrices()`,
  `gameRenderer()` (herdado de `AbstractWorldRenderContext`), `Camera.position()` e `isDetached()` (nomes Mojang 1.21.11), `RenderTypes.entityCutoutNoCull(Identifier)`.
  A matematica de matrizes/posicao so foi validada no harness de geometria (stubs); **como o celular aparece na mao em 1a/3a pessoa continua sem teste no jogo**.
- Demais classes novas da 3.1 (camera, texturas, galeria): nao foi encontrado erro por leitura, mas **so a compilacao real confirma**.
- `TESTES.md`: a inconsistencia 282 x 192 era uma contagem parcial (192 = servidor + cliente + cosmeticos, sem os blocos da 3.1: 192 + 56 + 34 = 282). Reescrito com a contagem por bloco que o proprio harness imprime.

## Fases 2-5 - arquitetura, protocolo, modos, voz
- `common/` (Java puro) concentra as regras; `FabricHost`/`PaperHost` adaptam para cada plataforma; plugin Paper em `paper-plugin/` (build independente). `ARQUITETURA-3.2.md`.
- Protocolo `celularcraft:main` v1 documentado em `PROTOCOLO.md`: identificacao (HELLO), versao e recursos (WELCOME/INCOMPAT), sincronizacao inicial, fragmentacao,
  validacao, limites de tamanho/frequencia (balde de fichas), desconexao/reconexao. Quem nao concluiu o handshake nao recebe nada do CelularCraft.
- Tres modos: Paper+plugin, servidor Fabric (mesma logica, via `FabricHost`) e servidor sem nada (modo local com mensagens de indisponibilidade).
- Simple Voice Chat: integracao via API 2.5.0 no Fabric (`PhoneVoicePlugin`) e no Paper (`VoiceHook`, `BukkitVoicechatService`); sem SVC tudo o mais funciona; sem voz simulada.
  **Nao testado com o SVC real** (so com um substituto da API).

## Fases 6-7 - cosmeticos de criadores e pacotes
- 3 colecoes **Fan-made / Nao oficial** (Judelow, Wemmbu, Sharpness; 6 itens cada, 18 icones novos), 6 posicoes (nova: Especial), 32 formas de animacao nomeadas (5 a 6 por posicao); custo por posicao fixo, teto de 32 particulas por jogador.
- **Importante:** buscas sobre os tres criadores nao devolveram fatos confiaveis. Por isso os temas (paleta e formas) sao **criacao original do mod, "inspirada em"** cada um, sem afirmar nada sobre o conteudo deles, sem skins/logos/marcas, e rotulados como nao oficiais. Se voce quiser outros temas, e so trocar por um pacote (`docs/PACOTES.md`).
- Pacotes: novos campos `shape`, `particle2`, `color2`, `creator`, `fan`; assinatura Ed25519 e lista de confianca preservadas; colecao sem assinatura que se diga "oficial" e ignorada; id/forma/particula invalidos ignoram so o item; pacote malformado nao afeta o resto.
- Servidor valida o equipado contra o proprio catalogo; resumo `catd` avisa catalogos diferentes.

## Preservado da 3.1.0
Celular 3D, Camera, Galeria, Perfil, Compartilhar, mensagens, contatos, grupos, chamadas, audios, videochamada, temas, cosmeticos antigos (30 itens, ids inalterados). Nenhum recurso removido.

## Riscos conhecidos (confira primeiro no seu Actions)
1. Compilacao real do mod: arquivos do cliente editados nesta versao (`PhoneScreen`, `CelularCraftClient`, `PhotoUpload`, `PhoneVideo`, `ServerSupport`, `ClientNet`) so foram revisados por leitura (o ambiente nao tem as classes do Minecraft).
2. Compilacao real do plugin: assinaturas do Paper usadas: `Registry.PARTICLE_TYPE`, `World.spawnParticle(...)` com `DustOptions`, `Player.sendPluginMessage`, `Messenger`, Adventure `Component.text`; conferidas em javadoc, nao compiladas. Gson vem do `paper-api` (transitivo); se o Gradle reclamar, adicione `compileOnly 'com.google.code.gson:gson'`.
3. Entrega de mensagens no Paper depende de o cliente registrar o canal (`minecraft:register`); o mod Fabric faz isso, mas nao foi visto em um Paper real.
4. `softdepend: [voicechat]`: a documentacao do SVC sugere `depend`; se a ordem de carga causar problema, troque.
5. Asas no Paper usam o angulo da cabeca (limite da API).
6. Proxies Velocity/Bungee: canal nao testado.

## Proximos passos sugeridos
Rodar o Actions (mod + plugin), mandar o log se algo falhar, depois seguir o roteiro manual do `TESTES.md`.

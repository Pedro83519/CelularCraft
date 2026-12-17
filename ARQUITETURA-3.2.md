# Arquitetura 3.2.0

```
CelularCraft/
  common/                    Java puro + Gson, sem Minecraft: PhoneManager (regras), Protocol/ServerProtocol/ClientProtocol,
                             cosmetics/*, voice/*, Host (interface de plataforma), Log
  src/main  (mod Fabric)     CelularCraft (entrypoint), FabricHost (Host -> MinecraftServer), CelularPayload (canal celularcraft:main)
  src/client (mod Fabric)    interface, celular 3D, camera/galeria, ServerSupport (deteccao), ClientNet, LocalPhone (modo local)
  paper-plugin/              build Gradle independente; CelularCraftPlugin, PaperHost (Host -> Bukkit), VoiceHook (Simple Voice Chat)
```

## Regras de separacao (verificadas pelo build)
`common/src/main/` e a **unica** fonte das classes e recursos compartilhados; `src/main/java/` tem so o entrypoint e adaptadores Fabric (`CelularCraft`, `FabricHost`, `CelularPayload`);
`paper-plugin/src/` tem so o plugin e adaptadores Paper; recursos nao se repetem entre `src/main/resources/` e `common/src/main/resources/`. Duplicata, arquivo listado em `gradle/obsolete-files.txt` ou import de plataforma
em `common/` **falham o build** (`gradle/source-separation.gradle`, `tools/check-separation.sh`); `duplicatesStrategy` nao e usado. Detalhes e a tabela completa: `MIGRACAO-3.2.md`.
Adaptador x contrato: `FabricHost implements Host` e `FabricHost.FPlayer implements Host.Player` (record sobre `ServerPlayer`); nenhum tipo do Minecraft atravessa a interface `Host`, e `CelularCraft` so chama o contrato atual
(`Voice.setLoaded`, `PhoneManager.I.onServerStart(Host)`, `onServerStop()`, `onJoin/onLeave(Host.Player)`).

## Decisoes
- **Um nucleo, duas plataformas.** Toda a regra do celular mora em `common/` e conversa com a plataforma pela interface `Host`
  (jogadores, posicao, envio de bytes, particulas, pasta de dados). `FabricHost` e `PaperHost` sao os adaptadores; assim servidor Fabric e Paper se comportam igual e o
  codigo nao e duplicado. `common/` nao importa nada do Minecraft/Bukkit (o harness compila isso de verdade).
- **Protocolo proprio sobre UM canal de plugin** (`celularcraft:main`), bytes crus, independente do networking do Fabric: o Paper
  recebe exatamente os mesmos bytes que um servidor Fabric receberia (`PROTOCOLO.md`). Substitui os varios payloads da 3.1.
- **Handshake antes de tudo.** "Jogador com o mod" = concluiu HELLO/WELCOME; nao mais "registrou o canal". Isso evita enviar dados a clientes que nao entendem e permite negociar versao/recursos.
- **Cliente com estado explicito** (`ServerSupport`): OFFLINE / CONNECTING / SUPPORTED / UNSUPPORTED / INCOMPATIBLE / FAILED. Servidor sem plugin -> `LocalPhone` (modo local).
- **Modulos de build independentes.** O mod (raiz) e o plugin (`paper-plugin/`) tem `build.gradle`, `gradle.properties` e wrapper proprios; ambos adicionam `common/` ao `sourceSets`.
  O plugin nao depende de Fabric/Loom; o mod nao depende do Paper.
- **Simple Voice Chat isolado.** `voice/Voice` e uma fachada; a ligacao com a API 2.5.0 fica em `PhoneVoicePlugin` (carregada so se o SVC existir) e, no Paper, em `VoiceHook`
  (registro via `BukkitVoicechatService`). A unica fonte de verdade sobre voz e `Voice.available()` (ponte criada + `VoicechatServerStartedEvent` recebido; limpo em `VoicechatServerStoppedEvent`); `Host` nao tem mais `voiceInstalled()`. Sem SVC, com registro falho ou com o servidor de voz parado: `F_VOICE` nao e anunciado e as chamadas sao recusadas com mensagem.
- **Cosmeticos:** catalogo (embutido + pacotes) em `common/`; o servidor so aceita ids do PROPRIO catalogo; efeitos = `FxEngine` (formas por posicao em `Shapes`) emitindo particulas pelo `Host`.
  Colecoes de criadores sao dados (JSON), nao codigo: novas colecoes entram por pacote.

## Fluxo de uma sessao
Cliente entra -> HELLO -> servidor negocia -> WELCOME (+recursos) -> estado inicial (fragmentado se grande) -> acoes JSON / fotos em partes / quadros de video ->
saida: servidor esquece o jogador (`onLeave`); reconexao repete o handshake.

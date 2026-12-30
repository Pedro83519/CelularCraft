# Testes - CelularCraft 3.3.0 (rev8)

Tres categorias, que NAO se misturam:

| Categoria | O que e | Situacao nesta versao |
|---|---|---|
| **Build real (Gradle)** | `./gradlew build` do mod e de `paper-plugin/` | **NAO executado** (sem acesso aos repositorios). So o seu GitHub Actions confirma. |
| **Testes com stubs** | `tools/harness/run.sh`: codigo real de `common/`, `FabricHost`, `ServerProtocol` e de parte do cliente contra substitutos minimos; `tools/harness/paper-check.sh` | **529 verificacoes, 0 falhas** (tabela abaixo) + **16 do guarda de separacao** (`separation-test.sh`). Prova a LOGICA, nao o jogo, nem o Fabric/Paper reais. |
| **Testes reais no Minecraft/Paper/SVC** | Cliente + servidor + Simple Voice Chat de verdade | **Nenhum foi executado.** Tudo marcado NAO TESTADO precisa ser conferido por voce. |

**Compilacao:** nem o mod nem o plugin foram compilados aqui; **por isso nao ha .jar**. Alem dos stubs foram feitas: checagem de sintaxe de todos os fontes (`javac` so com parse),
compilacao de `common/` sem Minecraft (so com Gson e a API do Simple Voice Chat em stub), e checagem de tipos do plugin contra `tools/harness/paperstubs/` (Bukkit/Paper escritos a mao).
Nada disso verifica as assinaturas REAIS do Minecraft, Fabric ou Paper: se um stub divergir da classe real, os testes passam e o build falha.

## Contagem exata (saida de `bash tools/harness/run.sh`, "RESUMO POR BLOCO")
| Bloco | Verificacoes |
|---|---|
| Servidor (`PhoneManager` sobre `FabricHost`/`ServerProtocol`: mensagens, grupos, chamadas, audio, video, persistencia, handshake tardio) | 67 |
| Cliente (`ServerSupport`, `LocalPhone`, ajustes por servidor, HELLO/WELCOME/INCOMPAT) | 47 |
| Multiplayer/identidade (`CosHarness`: 2 jogadores + 1 sem mod, reconexao, offline-mode simulado, 20 payloads invalidos, flood, **"particulas removidas"**: sem `cos`/`catd` no estado, nenhuma particula enviada, classes antigas ausentes) | 16 |
| 3.1 fotos/perfil/mao (servidor) | 56 |
| 3.1 cliente (galeria, geometria, perfil local) | 34 |
| 3.2 protocolo (`ProtoHarness`) | 49 |
| 3.2 rev3: entrypoint Fabric (`CelularCraft.java` real sobre stubs do Fabric) | 13 |
| 3.3.0 (`LookHarness`): catalogo de looks (60, 8 modelos, 26 texturas 256x256, rotulos fan-made), protocolo/servidor da capa no HELD, `LookState`, `PhoneSession`, fonte/`Pix`/`ScreenFace`, `ScreenAnim`, `PhoneMesh` (8 modelos: tamanhos, proporcao, vidro dentro do chanfro, antena do RETRO, 3 lentes do PRO), `OffHandPose` (mao nao atravessa o celular, inclusive paralamas) | 92 |
| 3.3.0 rev5 (`ImageHarness`): leitura de PNG/JPG/GIF/BMP, transparencia, limites (16 MB, 8192 px, vazio, truncado, texto .png), `fit`/`cover`/circulo, PNG de ida e volta, gravar/reler/remover `profile.png` e `wallpaper.png`, arquivo salvo corrompido, tela 3D com papel de parede/foto | 45 (inclui o divisor de captura em 13 tamanhos de janela) |
| 3.3.0 rev8 (`HandPhoneHarness`): aviso de mensagem (HandNotice), tela de chamada (botoes, cronometro, textos longos), faixa de mensagem | 16 |
| 3.3.0 rev9 (`Rev9Harness`): `WhisperParser` (formatos e falsos positivos), `LocalCall` (maquina de estados, codigo no fio, 30 s, ocupado), `CallView`, `LocalPhone` (mensagens no celular, chamadas sem plugin, DND, limite de frequencia) + 5 verificacoes novas de `pview`/quadros no servidor | 67 (+5 no bloco do servidor) |
| 3.3.0 rev10 (`Rev10Harness`): regras do celular na off hand (`OffhandRule`), qualidade da foto de perfil/papel de parede (tamanho guardado, escala da tela, reducao com pesos fracionarios), comandos da janela de arquivos do sistema (`FileDialogCmd`, inclusive titulo malicioso) | 22 |
| **Total** | **529 ok, 0 falhas** (72+47+16+56+34+49+13+92+45+16+67+22) |

**rev4:** as colecoes de particulas foram REMOVIDAS (os testes delas - `CreatorHarness`, partes de `CosHarness`/`LookHarness` - sairam junto; por isso o total caiu de 485 para 374). Nao ha mais teste de `openssl`.
Nao existe teste automatico para: Enter no chat, captura de foto, modo avatar da videochamada, a janela de arquivos (`FilePicker`/tinyfd), arrastar e soltar (`onFilesDrop`) e o desenho da foto/papel de parede na GUI (tudo isso depende de classes reais do Minecraft).

**Mudancas da rev3 (falha do Actions #18: classes/recursos duplicados):**
- **Causa**: restos da 3.1 em `src/main/` ao lado do `common/` (ZIP extraido por cima do repositorio antigo). Reproduzido aqui sobre um clone do seu repositorio: javac acusa exatamente as 8 classes duplicadas e o `catalog.json` duplicado. Ver `MIGRACAO-3.2.md`.
- **Guarda de separacao testado com Gradle 8.14.3 real** (`tools/harness/separation-test.sh`, 16 verificacoes, so a tarefa `verifySourceSeparation` num projeto temporario sobre os arquivos REAIS; tambem com cache de configuracao ligado, como o `gradle.properties` do mod): projeto limpo passa (mod, plugin e script bash); restos da 3.1 -> falha listando os arquivos; copia de `Protocol.java` em `src/main`, copia em `src/client`, recurso duplicado, `common/` importando `net.minecraft`/`org.bukkit`, copia de `Host.java` no plugin -> falham; o script `tools/check-separation.sh` (bash puro) concorda com o Gradle.
- `run.sh` e `paper-check.sh` rodam `check-separation.sh` ANTES de compilar (antes o harness compilava uma lista explicita e nao enxergava restos em `src/main/`). Removido o stub antigo `tools/harness/stubs/com/celularcraft/voice/Voice.java` e o stub de `CelularCraft`: agora o `CelularCraft.java` real compila e e executado no harness contra o `common/` atual (13 verificacoes novas, `EntrypointHarness`). Os stubs novos do Fabric (`ModInitializer`, `Event`, `ServerLifecycleEvents`, `ServerTickEvents`, `PayloadTypeRegistry`, `ServerPlayConnectionEvents`, `ServerPlayNetworking.registerGlobalReceiver`) reproduzem as formas da API do Fabric a partir da memoria/documentacao: **nao sao a API real**.

**Mudancas da rev2 (continuam valendo) no proprio conjunto de testes:**
- `run.sh` e `paper-check.sh` nao ignoram mais erros do `javac` (antes havia `|| true`): preservam o codigo de saida real, abortam em erro de compilacao e so imprimem sucesso se compilou e os testes passaram. Provado por injecao de um arquivo com erro de tipo (ambos sairam com codigo 1 e sem linha de "RESULTADO"/"OK") e com o gson ausente (codigo 2). Durante isso foi achado e corrigido um erro na primeira versao do conserto (o codigo de saida era perdido dentro de um `if !`).
- Removidas 3 verificacoes que **sempre passavam** (`... || true` e `check(..., true)`): duas viraram asserções reais (exatamente um grupo visivel para A e B; aviso "Bob nao esta conectado ao Simple Voice Chat" a quem ligou) e uma, redundante, foi removida.
- 7 verificacoes novas de voz: com o SVC presente mas a integracao falha, registrada sem servidor de voz iniciado, servidor de voz parado, ponte indisponivel -> **sem `F_VOICE`**; com servidor de voz iniciado (usando a classe real `PhoneVoicePlugin` e os eventos Started/Stopped simulados) e com ponte disponivel -> `F_VOICE`. Teste de mutacao: voltando o codigo a anunciar `F_VOICE` pela mera presenca do SVC, 5 desses testes falham (378 ok, 5 falhas, saida 1).
- Estes testes usam a API do Simple Voice Chat **em stub**; o comportamento real do SVC 2.5.0 (e quando exatamente dispara `VoicechatServerStartedEvent` em relacao ao `onEnable` do plugin) **nao foi testado**.

Legenda: **STUBS** = verificado nos testes com stubs; **NAO TESTADO** = so o jogo/servidor real prova.

## F - 3.2.0: Fabric + Paper/Purpur, protocolo, criadores
| Item | Estado |
|---|---|
| Voz: `F_VOICE` so quando `Voice.available()` (registro OK + servidor de voz iniciado); presenca do SVC nao basta; cai quando o servidor de voz para | STUBS |
| Protocolo: HELLO obrigatorio antes de qualquer acao; negociacao de versao e recursos; INCOMPAT sem sobreposicao; bits desconhecidos e `F_VOICE` forjado mascarados; HELLO repetido limitado | STUBS |
| Protocolo: JSON malformado/enorme, tipos S2C vindos do cliente e quadros curtos descartados sem excecao; baldes de fichas (rajada 120, 60/s); quadros nunca acima de `MAX_WIRE` | STUBS |
| Fragmentacao/remontagem (fora de ordem, total diferente, excesso) e estado >32 kB chegando inteiro | STUBS |
| Jogador sem o mod: nada entregue nem tentado | STUBS |
| Desconexao e reconexao: novo handshake, historico de volta, quadros de quem saiu ignorados | STUBS |
| Cliente: CONNECTING→SUPPORTED/UNSUPPORTED/INCOMPATIBLE/FAILED, WELCOME tardio, retentativas | STUBS |
| Separacao common/Fabric/Paper (duplicatas, obsoletos, plataforma em `common/`) | Gradle REAL (so a tarefa do guarda) + bash; 16 verificacoes |
| Plugin Paper: tipos coerentes com os stubs do Bukkit (`paper-check.sh`; achou e corrigiu o conflito de nome `Player` x `Host.Player`) | STUBS (NAO e a API real do Paper) |
| **Compilacao real do mod e do plugin** (Fabric API 0.141.7, MC 1.21.11, paper-api 1.21.11) | **NAO TESTADO** |
| **Inicializacao do mod e do plugin** em jogo/servidor reais | **NAO TESTADO** |
| **Comunicacao Fabric ↔ Paper real** (registro do canal `minecraft:register`, entrega das mensagens, tamanho maximo real) | **NAO TESTADO** |
| **Dois jogadores com o mod + um sem o mod** num Paper real | **NAO TESTADO** (a logica: STUBS) |
| **Chamadas com Simple Voice Chat real** (Fabric cliente + Paper + API 2.5.0), audio, `softdepend` | **NAO TESTADO** (so um substituto da API) |
| **Fotos, perfil, privacidade** pela rede real | **NAO TESTADO** (a logica: STUBS) |
| Servidor sem plugin: o cliente cai no modo local sem erro/desconexao | STUBS (a maquina de estados); NAO TESTADO no jogo |
| Velocity/BungeeCord | **NAO TESTADO** |
| Icones novos (18 PNG 16x16) | conferidos visualmente na geracao; NAO vistos no jogo |

### Roteiro manual da 3.2.0
1. Actions: os dois jobs (mod e plugin) verdes; baixe os artifacts `celularcraft-mod-jar` e `celularcraft-plugin-jar`. Se falhar, mande o log.
2. Paper 1.21.11 com o plugin: `/celularcraft status` (sem erros no log). Cliente 1 e 2 com o mod: veem o celular um do outro, trocam mensagens, criam grupo, enviam foto, localizacao e perfil; `/celularcraft status` mostra 2 com o mod.
3. Cliente vanilla no mesmo servidor entra normalmente e nao recebe nada do mod (so avisos na barra).
4. Com Simple Voice Chat nos dois clientes e no servidor: ligar de um para o outro, ouvir o audio, desligar; sem SVC: o celular explica que nao ha chamadas.
5. Capas/modelos: Celular > Cosmeticos: escolha um modelo; o outro cliente (com mod) deve ve-lo na sua mao; reconecte e confira.
6. Servidor Paper SEM o plugin: o cliente com o mod entra, mostra "Sem CelularCraft no servidor: modo local"; Camera/Galeria/Perfil funcionam; recursos de servidor mostram aviso.
7. Reinicie o servidor e reconecte: mensagens e capas persistem.

## E - 3.1.0: celular na mao, Camera, Galeria, Perfil, Compartilhar
Contagem: servidor 3.1 = 56 verificacoes (`PhotoHarness`), cliente 3.1 = 34 (`ClientHarness31`) - ja incluidas no total da tabela acima.

| Item | Estado |
|---|---|
| Servidor: privacidade de fotos (Todos / quem ja falou / Ninguem), so conversa privada, bloqueio (mensagem, foto, ligacao, perfil, local) | STUBS |
| Servidor: envio em partes (ordem, tamanho anunciado, parte avulsa ignorada, expiracao), PNG invalido/grande/dimensoes, cooldown, cotas por jogador e total | STUBS |
| Servidor: download so por participante, 4/s, apagar so o remetente (arquivo some, texto vira "[foto apagada]"), limpeza ao apagar/cortar historico, persistencia | STUBS |
| Servidor: localizacao e cartao de perfil vindos do SERVIDOR (nao ha como forjar coordenadas); frase limpa (sem `§`, controle, >40) | STUBS |
| Servidor: `hold` (sacar/guardar) validado, repassado so a quem tem o mod, enviado a quem entra, desligado quando o jogador sai | STUBS |
| Cliente: galeria em disco (salvar so foto valida, nomes unicos, ordem, favoritos persistentes, apagar, limites de 200 fotos preservando favoritas e a recem-salva, nomes maliciosos/travessia de pasta recusados) | STUBS |
| Cliente: geometria do celular 3D (tamanho, frente voltada para o rosto, tela e costas nao espelhadas, eixos ortogonais em orientacao qualquer, sem NaN olhando para cima, UVs dentro do atlas) | STUBS (a matematica; NAO como aparece no jogo) |
| Cliente: perfil no modo local (frase limpa, banner 0..7) e `client.json` | STUBS |
| **Compilacao** de todo o codigo novo do cliente (PhoneScreen, HeldPhoneRenderer, PhoneCamera, PhotoTextures, Toasts, ...) contra as classes REAIS do Minecraft 1.21.11 | **NAO TESTADO** (so o GitHub Actions) |
| **Celular 3D na mao**: se aparece, onde fica (posicao/rotacao/escala), animacao de sacar/guardar, 1a e 3a pessoa, iluminacao, textura, ordem de desenho, se `WorldRenderEvents.AFTER_ENTITIES` aceita desenhar assim (matrizes relativas a camera, buffer descarregado) | **NAO TESTADO** (a parte de maior risco) |
| **Outros jogadores verem o celular** num servidor real | **NAO TESTADO** (a logica do servidor: STUBS) |
| **Camera**: captura sem interface/celular, 2 quadros de espera, temporizador, reabrir o celular, foto <= 200 KB, `Screenshot.takeScreenshot` fora do HUD | **NAO TESTADO** |
| **Galeria**: miniaturas, visualizador, texturas na GPU (cache LRU), apagar/favoritar na tela | **NAO TESTADO** |
| **Perfil / Contato / Compartilhar** na tela: botoes, campos de texto, rolagem, privacidade, bloqueio | **NAO TESTADO** |
| **Fotos no chat** (miniaturas, "Carregando...", salvar, apagar para todos), localizacao (copiar), cartao de perfil | **NAO TESTADO** |
| **Nova tela inicial** (grade, dock, animacao, transicao deslizante com `enableScissor`, toasts) e legibilidade em varias resolucoes / "Escala da interface" | **NAO TESTADO** |
| Servidor sem o mod: celular 3D so local, Camera/Galeria/Perfil locais, nada de pacotes extras | NAO TESTADO no jogo (a ausencia de envio ao servidor: STUBS) |
| Trafego real de fotos (banda, tempo de envio de 200 KB), varios jogadores | **NAO TESTADO** |

### Roteiro manual da 3.1.0
1. Build verde no GitHub Actions (os imports de `HeldPhoneRenderer` foram corrigidos na 3.2.0). Se falhar, mande o log: as assinaturas da Camera/render sao o ponto mais provavel.
2. Mundo unico: **O** (celular aparece na mao, 1a pessoa), **F5** (3a pessoa: celular na frente do corpo), agachar, **P** (interface abre e o 3D some na 1a pessoa), ESC (volta).
3. Camera: abra o app, enquadre, toque no botao; confira que a foto nao tem celular nem interface; teste temporizador e a tecla **N**. Galeria: abra, favorite, apague (confirme), compartilhe.
4. Servidor com o mod + 2 clientes: um saca o celular, o outro tem que ve-lo; ao guardar/sair some. Enviar foto, localizacao e perfil; testar as tres opcoes de privacidade e bloquear.
5. Cliente SEM o mod num servidor comum: celular 3D so para voce, Camera/Galeria funcionam, Compartilhar mostra o aviso, `/msg` continua.
6. Janela pequena e GUI scale alta/baixa: a tela inicial e as paginas cabem?

## G - rev4: capas/modelos, Enter, foto, videochamada
| Item | Estado |
|---|---|
| Catalogo de looks (60), 8 modelos 3D, tamanhos/proporcoes, `look` validado no servidor e repassado no HELD | STUBS (logica e geometria) |
| Modelos MINI/MAXI/RETRO/PRO e capas: como aparecem no jogo (cores, UV, antena, lentes), na sua mao e na mao de outros | **NAO TESTADO** |
| Enter envia a mensagem na pagina de conversa (`PhoneScreen.keyPressed(KeyEvent)`) | **NAO TESTADO** (so checagem de simbolos) |
| Foto: causa da falha relatada NAO identificada; ha endurecimento (espera por quadros OU 5 ticks) e logs `Foto: ...` no `latest.log` | **NAO TESTADO** |
| Videochamada modo Avatar: quem mostra a camera fica em 1a pessoa; quem ve renderiza o personagem (entidade real ou `RemotePlayer` com skin da tab list) com bracos levantados + celular 2D | **NAO TESTADO** (posicao do celular 2D, skin do `RemotePlayer` e o Mixin do braco na GUI nao calibrados) |
| Videochamada modo Mundo (`FrameGrab`: captura valida para qualquer janela, ate 128 px, retentativas, erro na tela) | divisor/reducao/proporcao: STUBS; captura real e envio: **NAO TESTADO no jogo** (causa do erro original nao confirmada) |

| rev5: janela "Abrir arquivo" do sistema (tinyfd por reflexao) e arrastar-e-soltar de imagem em Perfil/Aparencia | **NAO TESTADO** |
| rev5: foto de perfil redonda e papel de parede desenhados na GUI e na tela 3D | STUBS (a imagem em pixels); NAO TESTADO como aparece no jogo |

| rev8: celular 2D do canto sumiu com o 3D ativo; chamada/mensagem na tela da mao; teclas Y/U; subir sozinho | tela de chamada e faixa: STUBS; o resto **NAO TESTADO no jogo** |

### Roteiro manual da rev4
1. Build verde no Actions (assinaturas novas: `KeyEvent`, `InventoryScreen.renderEntityInInventoryFollowsMouse`, `RemotePlayer`, `Screenshot`). Mande o log se falhar.
2. Celular > Cosmeticos: teste os 8 modelos (use "Liberar todos"); com 2 clientes, o outro deve ver o modelo na sua mao.
3. Conversa: digite e aperte Enter (e KP Enter).
4. Foto: tecla O, depois N; se falhar, envie as linhas `Foto:` do `latest.log`.
5. rev5: Perfil > "Escolher" (ou toque no avatar) e Aparencia > "Minha foto...": escolha uma imagem na janela; se a janela nao abrir (Linux sem zenity/kdialog), arraste a imagem para o jogo com a pagina aberta. Teste PNG, JPG, imagem enorme e um arquivo que nao e imagem.
6. Videochamada entre 2 jogadores (plugin + Simple Voice Chat): quem liga continua em 1a pessoa; o outro ve o avatar segurando o celular. Alternar "Avatar"/"Mundo" no botao.

## A - Singleplayer (servidor integrado, tem o mod)
| Item | Estado |
|---|---|
| Deteccao: vira "Servidor com CelularCraft" | NAO TESTADO (depende do handshake HELLO/WELCOME real) |
| Interface, temas, papeis de parede, configuracoes (por mundo) | NAO TESTADO (a gravacao dos ajustes no servidor: STUBS) |
| Mensagens | sem outros jogadores nao ha com quem conversar; contatos aparecem so ao abrir para LAN |
| Chamadas/audio | exigem Simple Voice Chat ativo no servidor integrado: NAO TESTADO |
| Troca de mundo nao herda dados do anterior | STUBS |

## B - Servidor SEM CelularCraft (modo LOCAL)
| Item | Estado |
|---|---|
| Passa por "Conectando" e so depois vira LOCAL (~3 s) | STUBS |
| Estado local pronto ao entrar (HUD correto sem abrir o celular) | STUBS |
| Contatos = jogadores online | STUBS (lista vem de `getOnlinePlayerNames`; servidores que escondem a tab list mostram menos) |
| Enviar via `/msg`, esconder o eco | STUBS (comando real nao enviado a um servidor) |
| Receber `/msg` padrao, historico, nao lidas, notificacao e som | STUBS |
| Configuracoes e tema por servidor, persistidos; reconexao com outra grafia do IP | STUBS |
| Migracao do arquivo local antigo | STUBS |
| Chamadas/grupos/audio: mensagem clara de que exigem o mod no servidor | STUBS |
| Desenho da interface, botoes, abrir/fechar com P e O | NAO TESTADO |
| Servidores com plugin de `/msg` em formato proprio | NAO SUPORTADO |

## C - Servidor COM CelularCraft (2 jogadores + 1 sem o mod)
| Item | Estado |
|---|---|
| Estado ao entrar, contatos sincronizados, flag "sem CelularCraft" | STUBS |
| Mensagens em tempo real, som, notificacao; DM de terceiros rejeitada | STUBS |
| Jogador sem o mod nao recebe pacotes do mod (so aviso na barra) | STUBS |
| Grupos | STUBS |
| Chamada: iniciar/tocar/atender/mudo/encerrar, historico, ocupado | STUBS (voz roteada por stub do Voice Chat) |
| Recusa se o alvo nao tem o mod ou algum lado nao esta no Simple Voice Chat | STUBS |
| Desconexao no meio da chamada, reconexao sem chamada fantasma | STUBS |
| Audio: gravar 12 frames, enviar, tocar so para participantes | STUBS |
| Videochamada: encaminhar/limitar quadros, descartar invalidos | STUBS |
| Primeira deteccao do mod (canal registrado apos o JOIN): outros jogadores com mod recebem o estado atualizado (compativel, online, chamada, botoes) uma unica vez; syncs seguintes nao reenviam | STUBS |
| Persistencia ao reiniciar o servidor | STUBS |
| Transicoes Conectando/Suportado/Sem resposta/Sem mod, canal tardio | STUBS |
| Audio real ouvido pelos dois jogadores | NAO TESTADO |
| Captura e exibicao do video no jogo | NAO TESTADO |
| Chamada na tela (Chamando/Atender/Recusar aparecem sozinhos) | NAO TESTADO (codigo alterado; so o jogo real prova) |


## 3.3.0 - o que foi executado de fato nesta entrega
- `bash tools/harness/run.sh` -> `RESULTADO: 529 ok, 0 falhas` (stubs; logica pura e geometria; NAO o jogo).
- `bash tools/harness/flow-check.sh` -> OK (erros de lambda/fluxo; nao verifica simbolos do Minecraft).
- `bash tools/check-separation.sh`, `bash tools/harness/separation-test.sh` (16 ok), `bash tools/harness/paper-check.sh` (contra stubs do Bukkit).
- Varredura javac de TODOS os fontes do cliente/mod: so restam "simbolo nao encontrado" de classes do Minecraft/Fabric/SLF4J (esperado sem as dependencias); nenhum simbolo proprio do projeto faltando.
- Renderizacao de teste da tela 3D e dos atlas de capas em PNG, inspecionada visualmente.
- **NAO executado:** `./gradlew build` (mod e plugin), qualquer execucao no Minecraft, Paper real, Simple Voice Chat real. Classes dependentes do Minecraft novas na 3.3.0
  (`HeldPhoneRenderer`, `HumanoidModelMixin`, `ArmPoseHook`, `ScreenTexture`, `PixTextures`, `ScreenSnapshots`, `Looks`, `LiveSession`, alteracoes em `PhoneScreen`) so tem checagem de fluxo.

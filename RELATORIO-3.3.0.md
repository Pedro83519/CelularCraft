# Relatorio 3.3.0 - CelularCraft (Minecraft 1.21.11, Fabric + Paper/Purpur)

Base: `celularcraft-3.2.0-rev4.zip`. Nada do que funcionava foi removido; `common/`, `src/main`, `src/client` e `paper-plugin` continuam separados.

## 0. Estado de verificacao (leia primeiro)
- **Nenhum build real (Gradle) foi executado** - o ambiente nao alcanca Gradle/Fabric/Mojang/PaperMC/Maven. **Nao ha JAR nesta entrega.** Os JARs so existem depois que o seu GitHub Actions terminar com sucesso.
- Executado de verdade: `tools/harness/run.sh` (**480 ok, 0 falhas**, com stubs), `flow-check.sh`, `check-separation.sh`, `separation-test.sh` (16 ok), `paper-check.sh` (contra stubs do Bukkit), varredura javac dos fontes (so faltam simbolos do Minecraft/Fabric/SLF4J, como esperado). Stubs **nao** provam compatibilidade com Minecraft/Fabric/Paper reais.
- Nada foi jogado no Minecraft. **A posicao do celular na mao, a pose do braco, o primeiro plano do braco e os Mixins nao foram vistos em jogo.**
- As APIs do Minecraft 1.21.11 usadas nas classes novas foram conferidas na documentacao de mapeamentos (mappings.dev) quando possivel (`HumanoidModel`, `HumanoidRenderState`, `AvatarRenderState`, `PlayerSkin`, `PlayerModelType`, `NativeImage`, `RenderTypes`), mas nao compiladas. A pagina de `PlayerModel` nao pode ser consultada.

## 1. O que foi REALMENTE implementado (codigo escrito e coberto por teste de logica quando possivel)

### Off hand / modelo 3D
- `OffHandPose` (puro, testado): geometria do ombro/braco/mao a partir do corpo vanilla; em 3a pessoa o celular fica na mao esquerda, com a tela voltada para os olhos; subir/baixar continuo; agachar abaixa. Testado: 5 direcoes, celular a < 12 cm da mao, cos>0.95 da tela para os olhos, lado esquerdo, altura do peito.
- `HeldPhoneRenderer` (reescrito): 1a pessoa com o braco esquerdo do jogador (textura da skin, UV (32,48), `SLIM` considerado) e o celular preso a mao; 3a pessoa na mao quando a pose do braco foi aplicada, senao o celular fica na frente do corpo (comportamento 3.1/3.2). Nunca mexe no item da off hand; **nao ha item registrado**.
- `HumanoidModelMixin` + `ArmPoseHook`: unico Mixin, no fim de `HumanoidModel.setupAnim(HumanoidRenderState)`, levanta o braco esquerdo com transicao suave. `require=0`, `required:false`: se nao aplicar, o renderer cai no fallback. Desativado com item na off hand, usando item, nadando, voando, dormindo, montado.
- `PhoneMesh` (testado): modelo v2 com 4 formatos (padrao, fina, robusta, lamina), corpo com bordas, tela de vidro, modulo de camera com lentes e flash, botoes laterais, alto-falante; menor que o modelo antigo. 16 atlas de textura 256x256 (`tools/gen_assets.py`).
- Opcoes: tamanho 70-130 %, posicao lado/altura, liga/desliga 3D e efeitos.
- Com o plugin, os outros jogadores veem o celular e a capa (HELD + campo `look`); sem plugin, so voce.

### Tela ligada / ultimo aplicativo
- `ScreenFace` (puro, testado): renderiza a tela (96x171) por CPU - paginas Inicio, Lista, Conversa, Camera, Galeria, Perfil, Chamada, Ajustes, Texto - e `ScreenTexture` envia ao `DynamicTexture` so quando muda. Fechar a interface nao volta ao inicio.
- `ScreenAnim` (testado): escurece em repouso (0,55), acende ao usar, animacao de abrir/ligar/desligar, limite de redesenho dos efeitos.
- `PhoneSession`/`LiveSession` (testado): pagina, conversa, contato, aba, rolagem e aba de looks por servidor, `config/celularcraft/session.json`, tolerante a arquivo corrompido, maximo 32 servidores.

### Looks e colecoes (fan-made / nao oficiais)
- 50 looks em 4 colecoes; para cada criador: 2 capas, 1 capa especial (modelo proprio), 2 papeis de parede, icones, moldura, 3 adesivos, tema, efeito animado. Base: 7 capas, icones, molduras, adesivos.
- Arte 100 % original (`LookArt`, `gen_assets.py`); rotulo `Fan-made / Nao oficial` em todas; nenhuma afirmacao sobre os criadores; nenhuma colecao embutida e oficial. Colecoes anteriores (cosmeticos de particulas) e seus slots continuam.
- Desbloqueio gratuito por marcos locais (fotos, mensagens, ligacoes, dias) - **honra do cliente, nao anti-cheat**.
- Equipar/tirar, persistencia (`looks.json` do cliente), pagina "Looks" no celular, adesivos no chat, molduras ao redor do avatar, icones em formas (redondo/circulo/losango/vidro), papel de parede na tela inicial e na tela 3D, tema por look.
- So a capa e sincronizada (servidor valida contra o catalogo).

### Camera, galeria, compartilhamento
- Ja existiam e foram auditados: camera real (`Screenshot`), temporizador, clarao, galeria com miniaturas, favoritos, apagar com confirmacao, mensagem de galeria vazia, compartilhar por mensagem (so conversa privada, validado no servidor, nunca automatico).
- Novo/alterado: fotos em pasta **por jogador** (`photos/<servidor>/<jogador>/`) com migracao automatica e idempotente das fotos antigas (testada); miniaturas com data; foto tirada conta para os marcos e atualiza a tela 3D.

### Qualidade de vida
Botao fechar rapido (x), pagina "Tela 3D" (opcoes), teclas remapeaveis em Controles, adesivos, formas de icone, datas nas miniaturas, sessao restaurada, mensagens de indisponibilidade existentes mantidas. Busca/silenciar/nao lidas/favoritos de mensagens ja existiam e foram mantidos.

## 2. O que NAO foi feito / limites conhecidos
1. Nenhum build real e nenhum teste em jogo (ver secao 0). Podem existir erros de compilacao nas classes que usam o Minecraft; o Actions vai mostrar. Se o Mixin nao compilar, apague `HumanoidModelMixin.java`, `celularcraft.client.mixins.json` e a entrada `"mixins"` de `fabric.mod.json`; o celular volta a ficar na frente do corpo.
2. Posicao/rotacao da mao e do braco em 1a/3a pessoa **nao calibradas no jogo**; agachar e aproximado. Pode haver clipping em armaduras/mangas.
3. `NativeImage.setPixel` foi assumido como ARGB (conferido na doc); se as cores aparecerem trocadas, e este ponto.
4. Escala (zoom) da interface **interativa** do celular nao foi implementada: segue a Escala da GUI do Minecraft. Ha tamanho/posicao do celular 3D.
5. Looks, desbloqueios e adesivos sao locais; so a capa e vista por outros. Adesivos aparecem como `[[st:ID]]` para quem nao tem o mod e no `/msg`.
6. Sem anti-cheat dos desbloqueios; "Liberar todos (teste)" existe de proposito.
7. Dedos/animacao de digitar nao existem; troca de item enquanto o celular esta sacado nao foi testada.
8. Compartilhar foto/mensagens continua exigindo o plugin (ou mod no servidor Fabric); chamadas exigem Simple Voice Chat nos dois lados e no servidor (nao testado de verdade).
9. Fonte pixelada embutida (6x9): descendentes de algumas letras ficam apertados.
10. Mensagens longas/favoritos: sem alteracao alem do que ja existia.

## 3. Arquivos novos / principais alterados
`common/.../looks/PhoneLooks.java`, `common/src/main/resources/data/celularcraft/looks/looks.json`, `Protocol/ClientProtocol/PhoneManager` (campo `look`), cliente: `Pix`, `PixFont`, `PixFontData`, `LookArt`, `LookState`, `Looks`, `PhoneSession`, `LiveSession`, `ScreenFace`, `ScreenAnim`, `ScreenTexture`, `ScreenSnapshots`, `PixTextures`, `PhoneMesh`, `OffHandPose`, `ArmPoseHook`, `mixin/HumanoidModelMixin`, `HeldPhoneRenderer` (reescrito), `PhoneScreen`, `Draw`, `Gallery`, `PhotoStore`, `ClientConfig`, `HeldPhones`, `Theme`, `PhoneCamera`, `CelularCraftClient`; recursos: `celularcraft.client.mixins.json`, `textures/entity/phone/*.png`; ferramentas: `tools/gen_assets.py`, `tools/gen_font.py`; teste: `LookHarness`. Workflow: conferencias extras no JAR (looks.json, texturas, mixins json, classes do cliente).

## 4. Migracao
Extraia por cima de um repositorio 3.2.0-rev4 limpo; nenhum arquivo foi removido. Fotos antigas em `celularcraft/photos/<servidor>/` sao movidas para a subpasta do jogador na primeira entrada.

## 5. Como confirmar
1. Rode o Actions (mod e plugin). Envie o log se algo falhar.
2. No jogo: P, O (celular na mao esquerda), olhe em 3a pessoa (F5); abra Config. > Tela 3D para ajustar tamanho/posicao; tire fotos; abra Looks e use "Liberar todos" para ver as colecoes.

## 6. Revisao rev2 (apos o primeiro teste no jogo)
- **Braco atravessando o celular (1a pessoa):** a ponta do braco ficava dentro do corpo do aparelho. Agora a ponta fica atras do plano de tras do celular (`OffHandPose.first`, `ARM_HALF`). Novo teste com 172.800 amostras (4 modelos, varias poses/direcoes/subida): nenhum ponto do braco dentro do celular; o teste foi confirmado FALHANDO com a geometria antiga. **Continua sem ser visto no jogo.**
- **[SUBSTITUIDO NA rev4 - modo de troca de camera REMOVIDO]** Videochamada "selfie": novo modo (`ClientConfig.selfieCam`, padrao ligado) que usa `Options.setCameraType(CameraType.THIRD_PERSON_FRONT)` (API conferida em mappings.dev 1.21.11) enquanto a camera da chamada esta ligada e restaura a visao anterior ao desligar/encerrar/sair. Botao Selfie/Mundo na chamada. **Nao testado no jogo**; nao e webcam real.
- **[REMOVIDO NA rev4 - particulas nao existem mais]** Cosmeticos (particulas) no modo local: a pagina Cosmeticos agora abre tambem em servidor SEM o CelularCraft; equipar/tirar e a opcao Efeitos ficam salvos em `config/celularcraft-local.json` e o proprio cliente desenha as particulas (`LocalFx`, mesma geometria do servidor via `FxEngine.emitPlayer`). **So voce ve**; para os outros verem e preciso o plugin/mod no servidor. Antes a pagina so mostrava "precisam do CelularCraft no servidor" e as colecoes nunca apareciam.
- **[rev4: as colecoes agora sao capas/modelos 3D]** Colecoes dos criadores: a pagina Cosmeticos ganhou filtro por colecao (Judelow, Wemmbu, Sharpness + as originais). Cada criador tem 6 itens fan-made (Rastro, Aura, Halo, Asas, Orbita, Especial) - todos `Fan-made / Nao oficial`.
- Teste novo: os 48 cosmeticos (18 de criadores) geram exatamente o custo da posicao, perto do jogador, respeitam o teto e recusam id invalido. **O desenho real das particulas (`ClientLevel.addParticle`) nao foi visto no jogo.** Se "Particulas" do Minecraft estiver em "Minimas", os efeitos somem.


## 7. Revisao rev4 (pedido: tirar efeitos, modelos de celular, foto, Enter, FaceTime)
**Removido:** todas as particulas/efeitos de cosmeticos (`cosmetics/` do `common/`, `LocalFx`, catalogo, 48 icones, `docs/PACOTES.md`, `exemplos/pacote-exemplo`, `/celularcraft reload`, opcao `fx`, mensagens `equip/unequip`). O app "Cosmeticos" agora abre direto a pagina de capas/modelos. Arquivos listados em `gradle/obsolete-files.txt`: se extrair por cima de um repositorio antigo, apague-os (o guarda de separacao avisa). Estado salvo antigo com `equipped`/`cos` e simplesmente ignorado.

**Modelos de celular (3D) - cosmeticos de verdade:** 8 modelos (`STANDARD, SLIM, RUGGED, BLADE` + novos `MINI, MAXI, RETRO (grosso, com antena), PRO (3 lentes)`), 60 looks e 26 texturas de capa (4 capas-base novas + 2 capas-modelo por criador Fan-made: Judelow, Wemmbu, Sharpness). Voce e quem tem o mod veem a capa/modelo escolhido na mao do jogador (campo `look` no HELD, validado pelo servidor/plugin). Quem NAO tem o mod nao ve. Verificado so por testes de geometria (tamanho, proporcao, vidro dentro do chanfro, mao nao atravessa o aparelho) - **nao visto no jogo**.

**Enter envia a mensagem** na pagina de conversa (Enter e Enter do teclado numerico). **Nao testado no jogo.**

**Foto:** a causa da falha que voce viu NAO foi identificada (sem log). Endurecido: dispara apos 2 quadros OU 5 ticks, logs `Foto: ...` em cada etapa no `latest.log`, erro mostra a classe da excecao, e apertar N sem o celular na mao agora avisa. **Se ainda falhar, envie as linhas `Foto:` do latest.log.**

**Videochamada (FaceTime):** quem mostra a camera NAO muda de camera: fica em 1a pessoa. Novo modo padrao "Avatar": quem ve renderiza o personagem do outro (entidade real se estiver carregada, senao um `RemotePlayer` com a skin da tab list) de frente, com o braco esquerdo levantado e o celular desenhado em 2D (posicao nao calibrada); a propria miniatura aparece no canto. Modo "Mundo" (botao na chamada) continua enviando a tela do jogo. **NAO foi testado no jogo: nao ha como afirmar que funciona.** Exige o plugin/mod no servidor e Simple Voice Chat para audio; nao e webcam real.

**Executado:** `run.sh` 409 ok/0 falhas (stubs), `flow-check.sh`, `check-separation.sh`, `separation-test.sh`, `paper-check.sh` (resultados finais na resposta). **Nao executado:** build Gradle, qualquer teste em jogo.

## 8. Revisao rev5 (foto de perfil e papel de parede pelo explorador de arquivos)
- **Foto de perfil:** Perfil > "Escolher" (ou tocar no avatar). **Papel de parede:** Aparencia > "Minha foto..." (vira "Trocar foto..." + "Remover"). Abre a janela "Abrir arquivo" do sistema (LWJGL tinyfd, chamado por reflexao para nao quebrar o build se o modulo faltar; roda em outra thread). **Alternativa:** arrastar a imagem para a janela do jogo com a pagina Perfil/Aparencia aberta (`Screen.onFilesDrop`). Em Linux sem zenity/kdialog/yad a janela nao abre: use arrastar-e-soltar.
- Formatos: PNG, JPG, GIF (1o quadro), BMP (via `javax.imageio`; se o Java do launcher nao tiver `java.desktop` a importacao mostra "Nao foi possivel usar esta imagem"). Limites: 16 MB, 8192 px de lado; transparencia vira cinza escuro; mensagens de erro em portugues.
- A foto de perfil e recortada quadrada (centro) em 128x128 e desenhada em circulo onde o SEU avatar aparece (perfil, listas, chamadas); o papel de parede e reduzido (max 360x640) e cortado para a tela ao desenhar, com 12% de escurecimento para o texto branco continuar legivel. Aparece tambem na tela do celular 3D (inicio e perfil). Arquivos em `config/celularcraft/custom/profile.png` e `wallpaper.png`.
- Escolher um papel de parede pronto (ou um look de papel de parede) remove o seu papel de parede personalizado.
- **Limite importante:** a foto e o papel de parede ficam so no seu computador. **Os outros jogadores NAO veem a sua foto de perfil** (ainda veem a skin); compartilhar exigiria enviar a imagem pelo servidor/plugin (nao feito; o protocolo nao mudou).
- Testado: logica de imagem em 35 verificacoes (harness). **NAO testado no jogo:** janela de arquivos, arrastar-e-soltar, desenho da foto/papel de parede, textura do papel de parede com o tamanho real da GUI.

## 9. Falha do Actions #24 (restos obsoletos) - correcao
- **Causa:** o ZIP extraido por cima do repositorio nao apaga nada; os 8 arquivos da implementacao antiga de particulas (`common/.../cosmetics/{Catalog,FxEngine,Limits,Shapes,Slot}.java`, `.../cosmetics/catalog.json`, `LocalFx.java`, `exemplos/pacote-exemplo/pack.json`) continuaram no SEU repositorio e o guarda `check-separation.sh` (corretamente) falhou. Nenhum deles existe neste ZIP e nenhum e referenciado por codigo atual (conferido por busca).
- **Como corrigir no seu repositorio:** apos extrair o ZIP, rode `bash tools/limpar-obsoletos.sh` (so lista) e `bash tools/limpar-obsoletos.sh --apply` (apaga SO o que esta em `gradle/obsolete-files.txt`), depois `git add -A && git commit && git push`. Ou apague os 8 arquivos a mao.
- **Segundo erro, que ia aparecer logo depois (achado agora):** `.github/workflows/build.yml` ainda exigia `data/celularcraft/cosmetics/catalog.json` dentro dos JARs do mod e do plugin; com o arquivo removido o passo "Verify" falharia. Troquei por uma checagem negativa (o JAR NAO pode conter `cosmetics/` nem `LocalFx.class`) e acrescentei a exigencia de `CustomImages.class` no JAR do mod. `looks.json` continua exigido.
- `tools/gen_icons.py` (gerava os icones das particulas, dependia do catalogo removido) foi apagado. `gradle/obsolete-files.txt` MANTEVE todas as entradas e ganhou 3: `tools/gen_icons.py`, `docs/PACOTES.md`, pasta `textures/gui/cosmetic`.
- **Prova (simulacao):** copia do projeto + os 8 arquivos recriados -> `check-separation.sh` sai com codigo 1 listando exatamente os 8; `limpar-obsoletos.sh` (sem `--apply`) nao muda nada; com `--apply` apaga os 8 (e as pastas vazias) e o guarda sai com 0; o resultado e identico ao projeto entregue (PhoneLooks, 60 looks, 26 capas, modelos intactos).

## 10. Falha do Actions #25 (11 obsoletos) - confirmacao com o repositorio real
- Clonei `Pedro83519/CelularCraft` (so leitura) e extrai o ZIP rev5 por cima, como o `unzip` faz: o guarda acusa exatamente **11** itens (os 8 de antes + `tools/gen_icons.py`, `docs/PACOTES.md` e a pasta `textures/gui/cosmetic`). Todos sao restos do sistema antigo de particulas; nenhum existe neste ZIP.
- `bash tools/limpar-obsoletos.sh` (so lista) mostrou os 11; `--apply` apagou os 11 e o guarda passou a sair com 0. `gradle/obsolete-files.txt` ficou byte a byte igual (mesmo SHA-256). O resultado ficou identico ao projeto entregue, exceto pelos 4 itens abaixo.
- **Outros restos no repositorio que NAO estao na lista** (e portanto o guarda nao ve): `celularcraft.zip` na raiz (um ZIP antigo commitado), `gradle/wrapper/.gitkeep`, `tools/harness/test/com/celularcraft/client/CreatorHarness.java` e `tools/harness/stubs/com/celularcraft/CelularCraft.java`. Os dois ultimos fazem `tools/harness/run.sh` NAO compilar no seu repositorio (classe de particulas removida / classe duplicada); nao afetam o Gradle nem o Actions. Apague-os a mao.

## 11. rev7 - modo Mundo da videochamada ("Captura indisponivel")
- **Sintoma (print do jogador):** no modo Mundo a chamada mostrava "Captura indisponivel (veja o log)": a chamada a `Screenshot.takeScreenshot` lancou excecao e o mod desligou o modo ate o fim da chamada. O log nao foi enviado, entao a excecao exata **nao e conhecida**.
- **Causa provavel (nao confirmada):** o mod pedia ao Minecraft uma reducao `round(largura/96)`; o `takeScreenshot` recusa reducoes que nao dividem largura e altura da janela (ex.: 1366x768, 854x480, janelas maximizadas). A foto usava a mesma conta.
- **Correcao:** nova classe `FrameGrab` (usada pela foto e pelo video): pede ao Minecraft so uma reducao que divide exatamente a janela (`ImageFit.captureDivisor`; se ele recusar, tenta sem reducao) e o mod faz o resto da reducao (media de area) fora da thread de renderizacao. Qualidade: o quadro agora tem ate **128 px** de largura (antes 96), caindo para 112/96/80/64 se o PNG passar de 30 000 bytes (limite do protocolo). A foto tenta 400/320/256/192 px.
- **Resiliencia:** a captura nao desliga mais na primeira falha: tenta de novo a cada 2 s, desiste apos 5 falhas seguidas, e a tela da chamada mostra `Captura falhou: <NomeDaExcecao>`; o log registra a pilha (`Captura da camera do jogo falhou`). Se voltar a funcionar, loga `voltou a funcionar`.
- **Mundo limpo:** enquanto voce transmite o Mundo, o braco e o celular em 1a pessoa somem da sua vista, para o outro lado ver o mundo sem o celular na frente.
- **Testado (stubs/logica):** divisor valido em 13 tamanhos de janela, reducao final, proporcao, alfa, limites; `run.sh` 419 ok. **NAO testado no jogo** (captura real, GPU, envio/recepcao dos quadros, velocidade ~4 quadros/s). Se ainda falhar, envie as linhas `Captura da camera do jogo falhou` do `latest.log`.

## 12. rev8 - o celular da mao e o unico celular (chamadas e mensagens na tela dele)
- **Pedido:** tirar o celular 2D grande do canto esquerdo (que aparecia durante chamadas, junto com o da mao) e deixar so o da mao, com mensagens e ligacoes visiveis nele.
- **Feito:** com o "Celular 3D na mao" ligado, o celular 2D do canto da tela **nunca mais e desenhado** (so volta como reserva se o 3D estiver desligado ou der erro de renderizacao).
- **Chamadas na tela da mao:** qualquer chamada (recebida, feita ou em andamento) aparece na tela do celular 3D: nome, estado ("Chamada recebida", "Chamando...", "Em chamada"/"Em videochamada"), cronometro que anda a cada segundo, aviso "Microfone mudo"/"Camera ligada" e os botoes. A tela fica em brilho total durante a chamada. O celular **sobe sozinho** quando uma chamada comeca ou toca (antes ele abria a tela cheia; isso so acontece agora se o 3D estiver desligado).
- **Teclas novas (Controles > CelularCraft, remapeaveis):** **Y atende** e **U recusa/cancela/desliga**, com o celular na mao e sem nenhuma tela aberta. Para mutar, camera, mensagens etc. continue usando P (tela cheia).
- **Mensagens na tela da mao:** mensagem nova mostra uma faixa no topo da tela do celular (remetente + previa) por 5 s, respeitando Notificacoes / Nao perturbar / silenciados (a mesma regra dos avisos). Alem disso a tela da mao continua espelhando o ultimo aplicativo aberto (lista de conversas, conversa, chamadas...).
- **Mundo + celular visivel:** no modo Mundo da videochamada o braco e o celular em 1a pessoa deixam de ser desenhados apenas no quadro que sera capturado (1 quadro a cada ~250 ms), para o outro lado nao ver o seu celular na frente. Efeito colateral possivel: leve piscar do celular na sua vista (nao testado no jogo).
- **Testado (stubs):** 16 verificacoes novas (aviso de mensagem e expiracao, botoes e cronometro da tela de chamada, textos longos/vazios, faixa em varias telas); `run.sh` 529 ok. **NAO testado no jogo:** subida automatica, teclas Y/U, brilho da tela, piscar no modo Mundo, aparencia real da tela 3D.
- **Limite:** o celular da mao continua so mostrando (nao da pra clicar nele); para interagir use P.

## 13. rev9 - mensagens no celular, chamadas sem plugin, vistas 1a/2a/3a

**Mensagens.** No modo sem plugin, mensagens privadas deixam de aparecer no chat e passam a aparecer no celular (banner na tela da mao + aviso no canto): o vanilla
(`commands.message.display.*`) e os formatos de plugins (`[Fulano -> eu] texto`, `X whispers to you:`, `From/To`, `De/Para`) via `WhisperParser`. Para nao engolir chat comum,
formatos de texto so sao consumidos se o remetente for um jogador conhecido; o eco do que voce enviou so some ate 5 s depois do envio. Mensagens de plugin cujo formato nao e reconhecido continuam no chat.

**Chamadas sem plugin.** `LocalCall` (maquina de estados pura) + codigos em `/msg` (ver `PROTOCOLO.md`). Funciona: tocar, atender, recusar, ocupado, 30 s sem resposta, desligar, historico (so em memoria),
camera liga/desliga, videochamada com o personagem (2a/3a pessoa). **NAO funciona sem o servidor: audio privado da chamada** (os canais do Simple Voice Chat so podem ser criados pelo lado do servidor);
use o proximo/grupo do Simple Voice Chat. Quem nao tem o mod ve o codigo no chat (aviso unico ao ligar). Limite: 6 codigos a cada 10 s.

**Vistas.** A vista e escolhida por quem assiste (botao na chamada ou Tela 3D > "Vista na chamada"): 1a = mundo de quem esta sendo mostrado (quadros, so com o plugin; o servidor so retransmite se o destinatario escolheu 1),
2a = personagem de costas (modelo girado 180 graus no `ArmPoseHook`, so enquanto desenhado na tela), 3a = de frente (padrao). A camera de quem esta sendo mostrado nunca e trocada. Sem plugin a 1a pessoa e pulada.
O antigo ajuste `selfieCam` do `client.json` e migrado (avatar -> 3a, mundo -> 1a).

**Testado (stubs):** 72 verificacoes novas (parser, maquina de estados, `LocalPhone`, vistas, `pview`/quadros no servidor); `run.sh` 529 ok. **NAO testado no jogo:** a aparencia do personagem de costas
(depende do `Model.root().yRot` no `HumanoidModelMixin`), `/msg` em servidores reais, formatos de plugins que nao estejam na lista, e qualquer coisa de audio.

## 14. rev10 - celular no lugar da off hand, foto de perfil nitida, janela de arquivos

**Off hand.** O celular agora ocupa SEMPRE o lugar da off hand (braco esquerdo), mesmo com item nela. Enquanto o celular esta a mostra, o item da off hand NAO e desenhado,
mas continua no slot (nada e movido nem consumido); ao guardar o celular o item reaparece. Dois ganchos (mixins, so cliente, tolerantes a falha):
`ItemInHandRendererMixin` (1a pessoa: o `ItemStack` do metodo `renderArmWithItem` vira vazio so na hora de desenhar, escolhido pelo tipo do argumento) e
`LivingEntityMixin` (3a pessoa e janela da videochamada: `getItemHeldByArm(LEFT)` devolve vazio so para desenhar, so em entidades do cliente). Se um gancho nao for
aplicado nesta versao, `OffhandRule` volta ao comportamento anterior para nao sobrepor o celular ao item (1a: celular ao lado, sem braco; 3a: celular flutuando).
Comendo/bloqueando com a off hand o item fica visivel e o celular sai da frente. Jogador canhoto: o celular continua na mao esquerda (esconde o que estiver nela).
**NAO testado no jogo** (mixins nao rodam no harness; nomes conferidos em mappings/yarn: `renderArmWithItem`, `getItemHeldByArm`/`getStackInArm`).

**Foto de perfil.** Guardada ate 512x512 (antes 128), sem ampliar originais menores; reducao com media de area de pesos fracionarios (antes "tudo ou nada" nas bordas);
a textura e gerada na resolucao REAL da tela (tamanho x escala da interface) em vez de uma miniatura ampliada. Mesma ideia no papel de parede (guardado ate 720x1280, textura na resolucao da tela).

**Papel de parede / foto pelo Explorador.** Botao "Do meu computador..." em Aparencia (ancorado dentro da tela) e arrastar e soltar a imagem em Inicio, Aparencia, Tela 3D (papel de parede) ou Perfil (foto).
A janela de arquivos tenta o tinyfd do LWJGL e, se ele nao existir/falhar (ou fechar na hora), o comando do sistema: PowerShell (Windows), osascript (macOS), zenity/kdialog/yad (Linux).

**Testado (stubs):** 22 verificacoes novas; `run.sh` 529 ok. **NAO testado no jogo:** os ganchos da off hand, a nitidez real da foto, a janela de arquivos (qualquer SO).

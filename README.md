# CelularCraft 3.3.0 (Minecraft 1.21.11)

Celular no Minecraft: **celular 3D na mao**, **Camera**, **Galeria**, **Perfil**, **Compartilhar**, mensagens, contatos, grupos, chamadas de voz,
videochamada, temas e cosmeticos (capas/modelos 3D do celular) gratuitos.

**Dois componentes independentes:**

| Componente | Quem instala | Onde | O que faz |
|---|---|---|---|
| **Mod Fabric** (raiz deste projeto) | cada **jogador** | `mods/` do cliente | celular 3D, interface, aplicativos, camera, galeria, perfil, temas e a ponte com o servidor |
| **Plugin Paper/Purpur** (`paper-plugin/`) | o **servidor** | `plugins/` | mensagens, contatos, grupos, chamadas (com Simple Voice Chat), fotos, perfis, localizacao, privacidade/bloqueios, validacao e sincronizacao da capa do celular, persistencia |

Servidor Paper/Purpur **nao precisa de Fabric**. Jogadores **sem** o mod entram normalmente e nao precisam instalar nada.
Os dois lados falam o protocolo `celularcraft:main` ([PROTOCOLO.md](PROTOCOLO.md)) sobre canais de plugin do Minecraft.

> **Atualizando de uma versao anterior? Leia `MIGRACAO-3.2.md` antes de compilar.** Extrair este ZIP por cima do repositorio antigo **nao apaga** os arquivos da 3.1 que
> foram movidos para `common/` e o build falha com "duplicate class". O build agora detecta isso e lista exatamente o que apagar (12 arquivos).
>
> **Estado de verificacao (leia primeiro).** Esta entrega **nao foi compilada com Gradle nem jogada** por quem a escreveu: o ambiente de
> desenvolvimento nao alcanca `services.gradle.org`, os repositorios do Fabric/Mojang/PaperMC nem o Maven Central, entao
> **`./gradlew build` nao foi executado em nenhum dos dois componentes**. Por isso **nao ha `.jar` do mod nem do plugin nesta entrega**: eles so devem existir
> depois que o seu GitHub Actions (`.github/workflows/build.yml`, que agora compila os dois) terminar com sucesso.
> O que foi feito: verificacao de sintaxe de todos os fontes, **529 verificacoes com stubs** (mais 16 do guarda de separacao com Gradle real) (`tools/harness`) da logica compartilhada
> (servidor, protocolo, cosmeticos, galeria, geometria) e uma checagem de tipos do plugin contra substitutos escritos a mao da API do Bukkit.
> **Stubs nao provam compatibilidade com Minecraft, Fabric nem Paper reais.** Nao houve teste Fabric↔Paper real, nem chamada real com
> Simple Voice Chat. Detalhes: `TESTES.md` e `RELATORIO-3.3.0.md`.

## Novidades da 3.3.0 (leia `RELATORIO-3.3.0.md`)
- **Celular na mao ESQUERDA (conceito de off hand)**, sem tocar no item real da off hand: 1a pessoa com o seu braco esquerdo e o celular preso a mao; 3a pessoa com o braco esquerdo
  levantado em pose de uso (Mixin em `HumanoidModel.setupAnim`, com falha silenciosa) e o celular calculado na posicao da mao. Sem o Mixin (ou com item na off hand, nadando, voando, dormindo, montado) o celular volta a ficar na frente do corpo (modo 3.1/3.2).
  **Nao e um item registrado**: funciona sem Fabric no servidor. Com o plugin, os outros veem o celular **e a capa** que voce equipou. **NAO foi testado no jogo** - a posicao exata pode precisar de ajuste (Opcoes do celular > Tela 3D: tamanho e posicao).
- **Modelo 3D v2**: bordas, vidro, modulo de camera com lentes e flash, botoes laterais, alto-falante; 4 formatos (padrao, fina, robusta, lamina) e 16 texturas de capa.
- **Tela 3D viva**: a tela do modelo mostra o ULTIMO aplicativo/pagina (renderizada pelo cliente, nao e uma imagem fixa); com o celular guardado/em repouso a tela fica escurecida e acende ao usar. Fechar a interface **nao reinicia** a tela para o inicio.
- **Sessao persistente**: ultima pagina, conversa, contato, aba, rolagem e aba de looks sao salvos por servidor (`config/celularcraft/session.json`) e restaurados ao reentrar.
- **Looks (aplicativo novo)**: 50 itens em 4 colecoes - Classico, e as **fan-made / nao oficiais** Judelow ("Ceu Estrelado"), Wemmbu ("Brasa Dourada") e Sharpness ("Aco Cristalino"): capas (inclusive 1 modelo 3D especial por criador), papeis de parede, icones, molduras de perfil, adesivos, temas de interface e efeitos animados.
  Tudo e arte original gerada por `tools/gen_assets.py`/`LookArt`; **sem logos, skins, fotos ou material dos criadores e sem vinculo com eles**. Gratuitos; liberam por marcos locais (fotos, mensagens, ligacoes, dias de uso) - honra do cliente, **nao e anti-cheat**; "Liberar todos (teste)" em Tela 3D.
  So a **capa** e sincronizada para outros jogadores (campo `look` no HELD, validado pelo servidor contra o catalogo); o resto e local.
- **Adesivos** no chat (botao de brilho): enviados como texto `[[st:ID]]`; quem nao tem o mod ve o texto cru.
- **Fotos por jogador**: `celularcraft/photos/<servidor>/<jogador>/`; fotos da versao anterior sao movidas sozinhas para a pasta do jogador atual na primeira entrada. Miniaturas com data.
- **Tela 3D / teclas**: Config. > "Tela 3D, teclas e mais": celular 3D, efeitos, botao fechar rapido, tamanho (70-130%), posicao lado/altura, liberar looks (teste). Teclas se mudam em Controles > CelularCraft.
- **Nao implementado**: escala (zoom) da interface interativa do celular (segue a "Escala da GUI" do Minecraft); anti-cheat dos desbloqueios; ver "Limites conhecidos" no relatorio.

> **Atualizando por cima de um repositorio antigo?** Extrair um ZIP nao apaga arquivos removidos e o guarda de separacao falha. Rode `bash tools/limpar-obsoletos.sh --apply` (apaga so o que esta em `gradle/obsolete-files.txt`) e faca commit.

## Requisitos
- **Cliente:** Minecraft Java 1.21.11, Fabric Loader 0.20.1+, Fabric API 0.141.7+1.21.11. Simple Voice Chat (opcional, so para chamadas/audios).
- **Servidor Paper/Purpur:** Paper ou Purpur 1.21.11, Java 21+. Simple Voice Chat (plugin `voicechat`, API 2.5.0) opcional, so para chamadas/audios.
- **Compilar:** JDK 25 (como o workflow) ou JDK 21+ no plugin; o mod roda com Java 21+.

## Instalacao - CLIENTE (jogador)
1. Instale o Fabric Loader e o Fabric API para 1.21.11.
2. Coloque o `.jar` do mod (`build/libs/<nome>-3.3.0.jar`, sem `-sources`) em `mods/`. (Opcional: Simple Voice Chat, mesma pasta.)
3. Entre no servidor. O mod descobre sozinho o que o servidor oferece (veja "Tres modos").

## Instalacao - SERVIDOR Paper/Purpur
1. Coloque `celularcraft-paper-3.3.0.jar` (o plugin) em `plugins/` e reinicie. **Nao instale Fabric/mod no servidor.**
2. (Opcional, para chamadas) instale o plugin **Simple Voice Chat** (versao para Paper/Bukkit, API 2.5.0) e abra a porta UDP dele (padrao 24454). O CelularCraft detecta o plugin `voicechat` e se integra sozinho; sem ele, tudo o mais continua funcionando.
3. Confira com `/celularcraft status` (permissao `celularcraft.admin`, padrao: operadores): mostra versao do protocolo, jogadores com o mod, quadros aceitos/descartados, estado do Simple Voice Chat.
4. Arquivos criados em `plugins/CelularCraft/`: `data/` (mensagens, grupos, perfis, fotos). (Antes da 3.3.0 rev4 havia `cosmetics.json`, `packs/` e `trusted-creators.json` das particulas; foram removidos e podem ser apagados.)
5. **Redes com Velocity/BungeeCord:** o canal `celularcraft:main` precisa chegar ao servidor Paper. Nao foi testado; se o proxy filtrar canais, registre-o nele.
6. `online-mode`: o plugin usa o UUID/nome que o Paper fornece; nao faz login nem contorna autenticacao.

## Instalacao - SERVIDOR Fabric (opcional, como na 3.1)
Coloque o **mesmo** `.jar` do mod em `mods/` do servidor Fabric (com Fabric API). A logica e o mesmo codigo compartilhado (`common/`) do plugin.

## Tres modos (o cliente escolhe sozinho)
1. **Paper/Purpur com o plugin** ou 2. **servidor Fabric com o mod:** todos os recursos multiplayer.
3. **Servidor sem nada do CelularCraft** ("modo LOCAL"): celular 3D (so para voce), interface, Camera, Galeria, perfil local, temas e personalizacao. Os recursos que
   precisam de servidor (grupos, chamadas, fotos para outros, bloqueio, cosmeticos, celular visivel para outros) mostram uma mensagem explicando a indisponibilidade; nada
   desconecta nem gera erro. Mensagens continuam via `/msg`.
- Servidor com **versao incompativel** do protocolo: o cliente cai no modo local e avisa "Servidor incompativel: atualize o mod/plugin".

## Simple Voice Chat
- Chamadas, audios e videochamadas exigem: mod nos dois jogadores, **plugin/mod CelularCraft no servidor** e **Simple Voice Chat nos dois clientes e no servidor**.
  O audio **nao** passa pelo canal do CelularCraft: o plugin registra um `VoicechatPlugin` na API 2.5.0 e roteia o audio entre os dois participantes.
- `F_VOICE` so e anunciado quando a integracao esta **realmente operante** (SVC presente + registro do CelularCraft feito + servidor de voz iniciado), nao apenas quando o plugin/mod do SVC esta instalado. Se o registro falhar, o log avisa e `/celularcraft status` mostra "com erro". Clientes ja conectados nao reavaliam: reconectar apos a voz subir.
- Sem o Simple Voice Chat (ou com a integracao falha): o servidor nao anuncia `F_VOICE`, o celular recusa ligar com uma mensagem clara e todo o resto funciona. **Nenhuma chamada e simulada.**

## Teclas (Opcoes > Controles > CelularCraft)
- **P** abre a interface (cursor livre). ESC volta ao jogo e o celular continua "na mao".
- **O** saca / guarda o celular (com animacao). Sacado, voce anda, corre e olha ao redor normalmente.
- **N** foto rapida (com o celular na mao e sem nenhuma tela aberta).

## Celular na mao (novo na 3.1)
- Modelo 3D proprio (caixa com textura propria: tela com os icones do mod, costas com modulo de camera), desenhado pelo cliente na mao direita:
  **1a pessoa** (canto inferior direito, com leve balanco, a tela voltada para voce) e **3a pessoa** (na frente do corpo, voltado para o rosto; mais baixo ao agachar).
- **Outros jogadores veem** o seu celular quando o servidor tem o CelularCraft: o cliente avisa "sacou/guardou" (`hold`), o servidor valida e repassa so a quem tem o mod; ao sair do jogo, o servidor avisa que foi guardado.
- **Nao e um item registrado** (de proposito: um item novo impediria clientes sem o mod de entrar em servidores com o mod). Por isso o celular nao ocupa slot nem aparece no inventario.
- **Servidor sem o mod**: o celular 3D aparece **so para voce** (e na sua 3a pessoa). Nada e enviado ao servidor e **os outros jogadores nao o veem**.
- Se o desenho 3D falhar por qualquer erro, ele desliga sozinho (registrado no log) e volta o celular do canto da tela. Tambem da para desligar em Config. > "Celular 3D na mao" (`config/celularcraft/client.json`).
- **O celular da mao e o unico celular (rev8):** chamadas (nome, estado, cronometro, mudo) e mensagens novas (faixa com remetente e previa) aparecem na tela dele; o celular 2D do canto so existe como reserva quando o 3D esta desligado. Ele sobe sozinho quando uma chamada toca ou comeca. Teclas (remapeaveis): **Y atende**, **U recusa/desliga**; **P** abre a tela cheia para tudo o mais.

## Aplicativos
Tela inicial nova: grade de aplicativos + **dock** (Mensagens, Chamadas, Camera, Galeria), data/hora, cartao do jogador, selos de nao lidas/perdidas,
animacao de entrada dos icones, transicao deslizante entre telas e **avisos (toasts)** para mensagens novas (respeitam Notificacoes, Nao perturbe e contatos silenciados).
Em telas pequenas o layout compacta (some o cartao do jogador, etc.).

- **Camera**: tira foto do mundo **como voce ve, sem a interface e sem o celular** (a tela fecha, a interface some por 2 quadros, captura, e reabre). Moldura de enquadramento enquanto a Camera esta aberta, **temporizador** (Off/3/5/10 s), som e clarao do obturador. Foto de ~400 px de largura em PNG (<= 200 KB; se passar, reduz mais e tenta de novo, ate 3 vezes).
- **Galeria**: miniaturas em grade, filtro Todas/Favoritas, visualizador com anterior/proximo, **favoritar**, **apagar (com confirmacao)** e compartilhar. Fica em `.minecraft/celularcraft/photos/<servidor>/` (um diretorio por servidor).
  **Limites**: 200 fotos e 150 MB por servidor (as mais antigas **nao favoritas** saem primeiro); so PNG valido de ate 200 KB e 640 px entram, entao toda foto da galeria pode ser compartilhada; no maximo 16 texturas na GPU e 8 fotos recebidas (2 MB) na memoria.
- **Perfil**: seu rosto/skin, nome, frase (ate 40 letras), cor do banner (8), cosmeticos equipados, **privacidade de fotos** (Todos / So quem ja falou comigo [padrao] / Ninguem) e **lista de bloqueados** com Desbloquear. O perfil dos outros jogadores (toque no contato) mostra banner, frase, status e cosmeticos, com Mensagem, Ligar, Silenciar e **Bloquear**.
- **Compartilhar** (servidor com o mod): escolha o contato e envie **uma foto da galeria**, **sua localizacao** (coordenadas lidas **do servidor**, nao do cliente) ou **seu perfil**. No chat as fotos aparecem como miniaturas (toque para abrir, "Salvar na galeria", e o remetente pode "Apagar para todos"); localizacao toca para copiar as coordenadas; o cartao de perfil abre o perfil.
- Mensagens, Chamadas (voz e video), Contatos, Grupos, Aparencia (4 temas, 4 papeis de parede), Cosmeticos e Configuracoes continuam, sem remocoes.

## Privacidade e seguranca (fotos e compartilhamento)
- Foto so vai para **conversa privada**, nunca para grupo, e **o destinatario decide** quem pode lhe enviar (padrao: so quem ja escreveu para ele). Bloqueado nao envia mensagem, foto, localizacao, perfil nem liga.
- O servidor **valida tudo**: assinatura/tamanho/dimensoes/final (IEND) do PNG, tamanho anunciado x recebido, partes em ordem, limites (cooldown de 10 s por envio, 40 fotos por jogador e 2000 no servidor, 4 downloads/s), expiracao de envios incompletos. Quem nao participa da conversa **nao consegue baixar** a foto.
- A localizacao enviada e a posicao do jogador **no servidor**; nao da para enviar coordenadas falsas.
- Nada e enviado sem acao sua; fotos da galeria ficam so no seu computador ate voce envia-las.

## Detalhes dos modos (3.1, ainda validos)
- **Servidor SEM o mod ("LOCAL")**: mensagens por `/msg` (as recebidas sao lidas do chat padrao e guardadas em `config/celularcraft-local.json`), contatos = jogadores online, temas, papeis de parede, notificacoes e sons, **Camera, Galeria e Perfil (frase/cor, so neste computador)** e celular 3D so para voce.
  Sem chamadas, grupos, audios, cosmeticos, compartilhar, fotos para outros jogadores, bloqueio nem celular visivel para os outros (precisam do mod no servidor). Plugins que mudam o formato do `/msg` nao sao reconhecidos.
- **Servidor COM o mod/plugin**: tudo acima, em tempo real; dados salvos no mundo do servidor Fabric (`<mundo>/celularcraft/`) ou em `plugins/CelularCraft/data/` no Paper (fotos recebidas em `photos/`). Chamadas exigem o mod nos dois jogadores e os dois no Simple Voice Chat (porta UDP 24454).
- O cliente decide o modo por um **handshake** (HELLO/WELCOME, `PROTOCOLO.md`) e uma maquina de estados (Conectando / Com CelularCraft / Sem CelularCraft / Incompativel / Sem resposta).

## Identidade e contas
- O mod nao faz login e nao chama servicos da Mojang/Microsoft: identifica o jogador **somente pelo UUID e nome que o servidor fornece**. Funciona igual em servidores de conta oficial e offline-mode.
- Sem bypass de autenticacao e sem falsificar identidade. Em offline-mode o UUID deriva do nome: mudar de nome = identidade nova (regra do servidor).

## Cosmeticos (gratuitos) - capas e MODELOS 3D do celular
**As particulas (rastro, aura, halo, asas, orbita) foram REMOVIDAS na 3.3.0 rev4.** Cosmeticos agora sao **modelos 3D e capas do celular**, no aplicativo **Cosmeticos** (antigo Looks).
- **26 capas** com **8 formatos 3D**: Padrao, Fino, Robusto, Lamina e os novos **Mini** (compacto), **Maxi** (tela grande), **Retro** ("tijolao" grosso com antena) e **Pro** (modulo grande com 3 lentes).
  Colecoes: Classico (original) e as **fan-made / nao oficiais** Judelow, Wemmbu e Sharpness - cada uma com capas, 1 modelo especial e 2 modelos extras, alem de papeis de parede, icones, molduras, adesivos, temas e efeito de tela.
- **Quem ve:** voce ve a capa/modelo no celular da sua mao (1a e 3a pessoa); **outros jogadores que tenham o mod veem a mesma capa/modelo no seu celular** (a capa viaja no pacote `HELD`, validada pelo servidor, so com o plugin/mod no servidor). Jogadores sem o mod nao veem nada (o celular e so do mod).
- Desbloqueio gratuito por uso (fotos, mensagens, ligacoes, dias) - honra do cliente, sem anti-cheat; **Config. > Tela 3D > "Liberar todos os looks (teste)"** libera tudo para experimentar.
- **Todas as colecoes de criadores sao `Fan-made / Nao oficial`**: arte original deste mod, *inspirada em* esses criadores, **sem** skins, logos, marcas ou arte deles e **sem vinculo, aprovacao ou autorizacao** deles. Nenhuma colecao embutida e oficial.

## Foto de perfil e papel de parede personalizados (3.3.0 rev5)
- **Perfil > Escolher** (ou toque no avatar) e **Aparencia > Minha foto...** abrem a janela de arquivos do sistema; escolha PNG, JPG, GIF ou BMP (ate 16 MB). Se a janela nao abrir (Linux sem zenity/kdialog), **arraste a imagem para o jogo** com a pagina Perfil/Aparencia aberta.
- Aparecem na interface e na tela do celular 3D. **Ficam so no seu computador** (`config/celularcraft/custom/`): os outros jogadores nao veem a sua foto de perfil. "Remover" volta ao padrao.
- Nao testado no jogo (so a logica de imagem foi testada com o harness).

## Videochamada (servidores com o mod)
A camera comeca desligada.
- **Modo Avatar (padrao, 3.3.0 rev4):** quem liga a camera **continua em primeira pessoa** (a visao do jogo nao muda) e **nenhuma imagem e enviada**. Quem assiste ve o **personagem do outro de frente, segurando o celular** (desenhado no proprio cliente de quem assiste: o jogador real se ele esta carregado no mundo, ou um boneco com a skin dele), e a sua miniatura no canto. O celular na mao do boneco e uma ilustracao 2D; armadura/itens nao aparecem quando o boneco e criado localmente.
- **Modo Mundo (botao "Avatar/Mundo" na chamada, ou Config. > Tela 3D):** envia ~4 quadros/s da imagem do jogo na sua visao (ate 128 px, PNG, sem HUD; o braco e o celular em 1a pessoa somem da sua vista); se a captura falhar a tela mostra "Captura falhou: <erro>" e tenta de novo a cada 2 s; aparece "AO VIVO: sua tela".
- Nao e webcam real (o Java nao acessa a camera do computador sem bibliotecas nativas). Nada e gravado. **Nao testado no jogo.**

## Limites conhecidos
- A posicao do celular na mao e a pose do braco foram **calculadas, nao ajustadas no jogo** (3.3.0): podem precisar de ajuste (`OffHandPose`, `HeldPhoneRenderer`, opcoes de tamanho/posicao). Sem dedos animados.
- Foto e tirada na resolucao da janela reduzida a ~400 px; nao ha filtros nem zoom. Se a foto falhar, o log traz linhas `Foto: ...` mostrando em que etapa parou.
- Fotos so em conversas privadas (nao em grupos). Fotos recebidas ficam so na memoria ate "Salvar na galeria".
- Mensagens locais so no formato padrao do `/msg`. **Enter envia a mensagem** na conversa (ou o botao de enviar).

- O Paper so entrega mensagens de plugin a quem registrou o canal; o mod Fabric faz isso sozinho. Clientes de outros mods que nao registram `celularcraft:main` nao recebem nada (e sao tratados como "sem o mod").
- A capa/modelo so e vista por outros se o servidor tiver o plugin/mod e o id existir no catalogo (as duas pontas devem ser da mesma versao).

## Compilar e testar
- **Mod Fabric:** na raiz, `./gradlew build` -> `build/libs/*.jar` (use o que nao termina em `-sources`).
- **Plugin Paper/Purpur:** `cd paper-plugin && ./gradlew build` -> `paper-plugin/build/libs/celularcraft-paper-3.3.0.jar`. Ele compila `common/` (Java puro + Gson) junto, sem Minecraft.
- **GitHub Actions** (`.github/workflows/build.yml`) tem jobs separados: `validate-wrappers` (confere os DOIS Gradle Wrappers: raiz e `paper-plugin/`), `build-mod` e `build-plugin` (independentes: se um falhar, o artifact do outro continua disponivel;
  cada um confere que o JAR existe e contem `fabric.mod.json` / `plugin.yml` e a classe principal; artifacts `celularcraft-mod-jar` e `celularcraft-plugin-jar`) e `release` (so em tags `v*` e **somente se os dois builds passaram** e os dois JARs existem).
- Testes com stubs: `bash tools/harness/run.sh`; checagem de tipos do plugin contra stubs do Bukkit: `bash tools/harness/paper-check.sh`. Os dois scripts **param com codigo != 0 em qualquer erro de compilacao** (codigo real do `javac`) e so imprimem sucesso se tudo compilou e os testes passaram (veja `tools/harness/LEIA-ME.txt` e `TESTES.md`).
- Organizacao: `common/` (codigo compartilhado, sem Minecraft), `src/` (mod Fabric), `paper-plugin/` (plugin), `tools/`.
- Documentos: `PROTOCOLO.md`, `ARQUITETURA-3.3.md`, `ARQUITETURA-3.2.md`, `RELATORIO-3.3.0.md`, `RELATORIO-3.2.0.md`, `TESTES.md`, `paper-plugin/README.md`; historico: `RELATORIO-3.1.0.md`, `ARQUITETURA-3.1.md`, `ARQUITETURA-3.0.md`.

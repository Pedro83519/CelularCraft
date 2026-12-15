# CelularCraft 3.1.0 (Fabric, Minecraft 1.21.11)

Celular no Minecraft: **celular 3D na mao**, **Camera**, **Galeria**, **Perfil**, **Compartilhar**, mensagens, contatos, grupos, chamadas de voz,
videochamada, temas e cosmeticos gratuitos.

> **Estado de verificacao (leia primeiro).** Esta versao **nao foi compilada nem jogada** por quem a escreveu: o ambiente de
> desenvolvimento nao alcanca `services.gradle.org` nem os repositorios do Fabric/Mojang e nao tem JDK 25, entao `./gradlew build`
> **nao foi executado**. Por isso **nao ha `.jar` nesta entrega**: ele so deve existir depois que o seu GitHub Actions compilar.
> O que foi feito: verificacao de sintaxe de todos os fontes e **282 verificacoes com stubs** (`tools/harness`) da logica
> (servidor, galeria em disco, geometria do celular, perfil local). Stubs **nao provam** compatibilidade com o Minecraft real.
> O que esta e o que nao esta confirmado: `TESTES.md` e `RELATORIO-3.1.0.md`.

## Requisitos
- Minecraft Java 1.21.11, Fabric Loader 0.20.1+, Fabric API 0.141.7+1.21.11.
- Simple Voice Chat (API 2.5.0) so para chamadas e audios, em servidores que tenham o CelularCraft.
- Compilacao: Java 25 (`./gradlew build`). O mod roda com Java 21 ou superior (`fabric.mod.json`).

## Instalacao
1. Compile (GitHub Actions: cada push gera o artifact `celularcraft-jar`; tags `v*` publicam em Releases) ou rode `./gradlew build` com JDK 25; o jar fica em `build/libs/`.
2. Coloque o `.jar` em `mods/` do cliente (e do servidor, para o modo completo) junto com o Fabric API. Simple Voice Chat e opcional (so chamadas).
3. Servidor **sem** o mod: o cliente com o mod funciona em modo LOCAL (veja abaixo).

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
- Durante uma chamada o celular do canto da tela continua aparecendo (para atender/desligar).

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

## Dois modos
- **Servidor SEM o mod ("LOCAL")**: mensagens por `/msg` (as recebidas sao lidas do chat padrao e guardadas em `config/celularcraft-local.json`), contatos = jogadores online, temas, papeis de parede, notificacoes e sons, **Camera, Galeria e Perfil (frase/cor, so neste computador)** e celular 3D so para voce.
  Sem chamadas, grupos, audios, cosmeticos, compartilhar, fotos para outros jogadores, bloqueio nem celular visivel para os outros (precisam do mod no servidor). Plugins que mudam o formato do `/msg` nao sao reconhecidos.
- **Servidor COM o mod**: tudo acima, em tempo real; dados salvos no mundo (`<mundo>/celularcraft/`, fotos recebidas em `photos/`). Chamadas exigem o mod nos dois jogadores e os dois no Simple Voice Chat (porta UDP 24454).
- O cliente decide o modo por uma maquina de estados no JOIN (Conectando / Com CelularCraft / Sem CelularCraft / Sem resposta), nao por um clique isolado.

## Identidade e contas
- O mod nao faz login e nao chama servicos da Mojang/Microsoft: identifica o jogador **somente pelo UUID e nome que o servidor fornece**. Funciona igual em servidores de conta oficial e offline-mode.
- Sem bypass de autenticacao e sem falsificar identidade. Em offline-mode o UUID deriva do nome: mudar de nome = identidade nova (regra do servidor).

## Cosmeticos (gratuitos)
Sem moeda, compra ou bloqueio. 30 itens em 6 colecoes originais x 5 posicoes (Rastro, Aura, Halo, Asas, Orbita). Sao **efeitos de particula criados pelo servidor** (nao sao modelos 3D). Pacotes de criadores: `docs/PACOTES.md`; o selo **Oficial** so existe com assinatura Ed25519 valida de um criador na SUA lista `trusted-creators.json`.

## Videochamada (servidores com o mod)
A camera comeca desligada. Ao liga-la, o mod envia ~4 quadros/s da imagem do seu mundo (96 px, PNG, sem HUD nem celular); aparece "AO VIVO" enquanto envia. Nada e gravado.

## Limites conhecidos
- O celular 3D e um modelo simples (caixa texturizada), nao tem animacao de braco/dedos; a posicao na mao foi calculada, **nao ajustada no jogo** — pode precisar de ajuste fino (constantes em `HeldPhoneRenderer`).
- Foto e tirada na resolucao da janela reduzida a ~400 px; nao ha filtros, zoom nem selfie.
- Fotos so em conversas privadas (nao em grupos). Fotos recebidas ficam so na memoria ate "Salvar na galeria".
- Mensagens locais so no formato padrao do `/msg`. Nao ha envio com Enter (use o botao).
- Nenhum cosmetico e modelo 3D; o Minecraft pode limitar particulas ("Particulas: Minimas" esconde os efeitos).

## Compilar e testar
- GitHub Actions compila a cada push. Local: JDK 25 e `./gradlew build`.
- Testes com stubs: `tools/harness/run.sh` (veja `tools/harness/LEIA-ME.txt` e `TESTES.md`).
- Documentos: `RELATORIO-3.1.0.md`, `ARQUITETURA-3.1.md`, `ARQUITETURA-3.0.md`, `docs/PACOTES.md`, `TESTES.md`.

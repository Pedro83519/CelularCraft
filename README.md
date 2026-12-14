# CelularCraft 3.0.0 (Fabric, Minecraft 1.21.11)

Celular no Minecraft: mensagens, contatos, grupos, chamadas de voz, temas e cosmeticos gratuitos.

> **Estado de verificacao (leia primeiro).** O codigo desta versao foi conferido por testes com *stubs* (`tools/harness`, veja
> `TESTES.md`). **Ela ainda nao foi compilada nem jogada** pelo autor desta revisao: a compilacao so e confirmada pelo GitHub
> Actions e o comportamento visual/de rede so no jogo real. Onde este README descreve o comportamento, e o que o codigo se
> propoe a fazer; o que esta confirmado e o que nao esta fica em `TESTES.md`.

## Requisitos
- Minecraft Java 1.21.11, Fabric Loader 0.20.1+, Fabric API 0.141.7+1.21.11.
- Simple Voice Chat (API 2.5.0) so para chamadas e audios, em servidores que tenham o CelularCraft.
- Compilacao: Java 25 (`./gradlew build`). O mod roda com Java 21 ou superior (`fabric.mod.json`).

## Teclas (Opcoes > Controles > CelularCraft)
- **P** abre o celular (cursor livre). ESC volta ao jogo e o celular continua "na mao".
- **O** mostra / guarda o celular (canto inferior esquerdo). So voce ve o celular (e desenhado na tela, nao e um modelo 3D).

## Dois modos
- **Servidor SEM o mod ("LOCAL")**: mensagens por `/msg` (as recebidas sao lidas do chat padrao e guardadas em
  `config/celularcraft-local.json`), contatos = jogadores online, temas, papeis de parede, notificacoes e sons, por servidor.
  Sem chamadas, grupos, audios nem cosmeticos (precisam do mod no servidor). Plugins que mudam o formato do `/msg` nao sao reconhecidos.
- **Servidor COM o mod** (Fabric + Fabric API + Simple Voice Chat + este `.jar`): mensagens em tempo real, grupos, chamadas de voz,
  videochamada (imagem do mundo em baixa resolucao, NAO usa webcam), audios, historico, ajustes salvos no mundo (`<mundo>/celularcraft/`) e cosmeticos.
  Chamadas exigem o mod nos dois jogadores e os dois conectados ao Simple Voice Chat (abra a porta UDP 24454).
- O cliente decide o modo por uma maquina de estados no JOIN (Conectando / Com CelularCraft / Sem CelularCraft / Sem resposta), nao por um clique isolado.

## Identidade e contas
- O mod nao faz login e nao chama servicos da Mojang/Microsoft: identifica o jogador **somente pelo UUID e nome que o servidor fornece**.
  Funciona do mesmo jeito em servidores de conta oficial e em servidores **offline-mode** (nenhum recurso depende do tipo de conta).
- Sem bypass de autenticacao e sem falsificar identidade. Em offline-mode o UUID deriva do nome: mudar de nome = identidade nova (regra do servidor), sem cosmeticos/conversas antigos.
- Sem skin disponivel, o avatar vira uma inicial colorida.

## Cosmeticos (gratuitos)
Sem moeda, compra ou bloqueio: tudo liberado. Celular > **Cosmeticos**: `<` `>` troca a posicao, **Usar/Tirar**, **Tirar tudo**, **Efeitos: sim/nao** (liga/desliga os seus efeitos).
- **30 itens em 6 colecoes originais** (Aventura, Redstone, Noite, Gelo, Natureza, Neon) x **5 posicoes**: Rastro, Aura, Halo, Asas, Orbita. Os nomes dizem "Original, inspirada em <tema>"; nada usa nome, logo ou skin de criador real.
- **Sao efeitos de particula criados pelo servidor** (nao sao modelos 3D): capas e roupas NAO existem nesta versao. Como as particulas vem do servidor, qualquer jogador proximo as ve, **inclusive sem o mod** (isso depende do comportamento padrao do Minecraft e ainda nao foi conferido no jogo real).
- **Cores**: itens com a particula `dust` (as 6 Asas e 3 Orbitas) usam a cor e o tamanho do item. As demais particulas tem a cor propria do jogo e nao podem ser tingidas.
- **Sincronizacao**: o cliente envia so o id; o servidor valida contra o catalogo, decide a posicao, ignora campos extras, limita a taxa de trocas, salva por mundo e avisa quem tem o mod (aparece na lista de Contatos). Ids invalidos sao recusados.
- **Desempenho**: tetos por jogador e global por passo, rodizio entre jogadores, passo configuravel (`config/celularcraft/cosmetics.json`, veja `docs/PACOTES.md`). Espectador, invisivel e morto nao emitem.
- **Pacotes de criadores**: `docs/PACOTES.md`. O selo **Oficial** so aparece se o `pack.json` tiver assinatura Ed25519 (`pack.sig`) valida de um criador presente na SUA lista `trusted-creators.json`. Todo o resto aparece como **Personalizado (nao verificado)**.

## Apps atuais
Mensagens, Chamadas, Contatos, Grupos, Aparencia (4 temas, 4 papeis de parede), Cosmeticos, Configuracoes (notificacoes, Nao perturbe, toques).
Previsto para a 3.1 (ainda NAO existe): Camera, Galeria, Perfil, Compartilhar e nova tela inicial.

## Videochamada (servidores com o mod)
A camera comeca desligada. Ao liga-la, o mod envia ~4 quadros/s da imagem do seu mundo (96 px, PNG, sem HUD nem celular);
aparece "AO VIVO" enquanto envia. Nada e gravado. Com F1 a captura pausa. Se a captura falhar, a tela avisa.

## Limites conhecidos
- Mensagens locais so no formato padrao do `/msg`. Nao ha envio com Enter (use o botao).
- Nenhum cosmetico e modelo 3D (nada de capa/roupa); icones de itens de pacote sao quadrados coloridos.
- O Minecraft pode limitar particulas no cliente (opcao "Particulas" nos graficos); com "Minimas" os efeitos podem sumir.

## Compilar e testar
- GitHub Actions compila a cada push (artifact `celularcraft-jar`) e publica em Releases em tags `v*`. Local: JDK 25 e `./gradlew build`.
- Testes com stubs: `tools/harness/run.sh` (veja `tools/harness/LEIA-ME.txt` e `TESTES.md`).
- Documentos: `ARQUITETURA-3.0.md`, `docs/PACOTES.md`, `TESTES.md`.

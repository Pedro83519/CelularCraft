# CelularCraft (Fabric 1.21.11)

Celular no Minecraft para usar em **qualquer servidor**: nao e um item, nao precisa craftar nada. E um mod de cliente.

## Requisitos
- Minecraft 1.21.11, Fabric Loader 0.20.1+, Fabric API.
- Simple Voice Chat so e necessario para chamadas e audios (servidores que tenham o CelularCraft instalado).

## Teclas (Opcoes > Controles > CelularCraft)
- **P**: abre o celular (cursor livre para clicar). ESC volta ao jogo e o celular continua "na mao".
- **O**: mostra / guarda o celular. Sacado, ele aparece no canto inferior esquerdo e voce anda, corre e olha ao redor normalmente.
- So voce ve o celular; os outros jogadores nao veem.

## Em servidores SEM o mod (ex.: servidores publicos, SMPs) - modo "LOCAL"
- Funciona: mensagens privadas (enviadas por `/msg`; as recebidas sao lidas do chat e guardadas em
  `config/celularcraft-local.json`), contatos (jogadores online), temas, papeis de parede, notificacoes e sons.
- Nao funciona: chamadas, videochamadas, audios e grupos. Eles precisam do mod no servidor para rotear voz e guardar dados.
- O servidor precisa permitir `/msg` e usar a mensagem padrao do Minecraft; plugins que mudam esse formato nao sao reconhecidos.

## Em servidores COM o mod (o dono instala o .jar no servidor, alem de Fabric API e Simple Voice Chat)
Tudo funciona: mensagens em tempo real, grupos, chamadas de voz, videochamada (imagem do mundo do jogo em baixa resolucao; NAO usa webcam),
audios, historico de chamadas e ajustes salvos no mundo (`<mundo>/celularcraft/`).

## Novidades (QOL)
- Tema padrao claro no estilo de apps de mensagens: fundo branco, balao azul enviado, cinza recebido, avatar e nome centralizados.
- Silenciar contatos (sino no topo da conversa): sem som nem aviso de mensagem ou toque, mas a mensagem continua chegando.
- Contatos mostram Online / Em chamada / Nao perturbe (servidores com o mod).
- Busca de conversas por nome ou pelo texto das mensagens.
- Celular na mao com animacao de sacar/guardar e leve inclinacao; a tela so e reconstruida quando o estado muda.

## Videochamada com imagem ao vivo (servidores com o mod)
- Nenhum mod extra alem do Simple Voice Chat (audio). Os dois jogadores e o servidor precisam ter o CelularCraft.
- A camera comeca **desligada**. Ao liga-la, o mod envia ~4 quadros por segundo da imagem do seu mundo (sem HUD nem celular),
  pequenos (96 px de largura, PNG). Aparece "AO VIVO: sua tela" enquanto estiver enviando. Nada e gravado nem salvo.
- Para o outro jogador ver voce, fique perto dele ou use a camera de terceira pessoa de frente (F5).
- Com F1 (HUD escondido) a captura pausa. Se a captura nao funcionar na sua versao, a tela avisa "Captura indisponivel".

## Como o mod decide o modo (cliente)
Ao entrar no servidor o cliente passa por estas fases (`ServerSupport`), em vez de decidir a cada clique:
- **Conectando**: acabou de entrar; pede o estado ao servidor. Nada e tratado como "sem mod" nesta fase.
- **Servidor com CelularCraft**: o servidor respondeu. Modo completo.
- **Sem CelularCraft** (modo LOCAL): o servidor nao declarou o canal do mod em ~3 s. So mensagens por `/msg`.
- **Sem resposta**: o canal existe mas o servidor nao respondeu em ~5 s. O cliente avisa e tenta de novo sozinho.
A tela inicial mostra uma linha de status quando nao esta no modo completo.

## Instalacao
**Cliente** (cada jogador): Minecraft 1.21.11 + Fabric Loader 0.20.1+ + Fabric API + este `.jar` em `mods/`.
Para chamadas e audios, instale tambem o **Simple Voice Chat** e conecte-se a voz (o servidor precisa te ver conectado).
**Servidor com CelularCraft** (opcional, libera tudo): Fabric + Fabric API + **Simple Voice Chat** + este `.jar` em `mods/`.
Abra a porta UDP do Simple Voice Chat (padrao 24454). Todos que forem usar chamadas precisam do mod no cliente.
**Servidor sem o mod**: nada a instalar; o celular funciona no modo LOCAL (so `/msg`).

## Limites conhecidos
- Mensagens recebidas no modo LOCAL so sao reconhecidas no formato padrao do `/msg` do Minecraft; plugins que mudam o formato nao funcionam.
- Enviar mensagem com Enter ainda nao existe (use o botao de enviar).
- Chamadas exigem o CelularCraft nos DOIS jogadores, o servidor com o mod e o Simple Voice Chat conectado nos dois.
- O celular e desenhado na tela (HUD), nao e um modelo 3D na mao; so voce o ve.

## Apps
Mensagens, Chamadas, Contatos, Grupos, Aparencia (4 temas, 4 papeis de parede), Configuracoes (notificacoes, Nao perturbe, toques).

## Compilar
O GitHub Actions compila a cada push (artifact `celularcraft-jar`) e publica em Releases ao criar uma tag `v*`.
Local: JDK 21+ e `./gradlew build`.

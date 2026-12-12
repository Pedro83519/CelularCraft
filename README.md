# CelularCraft (Fabric 1.21.11)

Smartphone de verdade no Minecraft: item na mao esquerda, mensagens, grupos, chamadas de voz,
videochamada (camera virtual com a skin), audios, historico de chamadas, temas e papeis de parede.

## Requisitos (todos os jogadores e o servidor)
- Minecraft 1.21.11, Fabric Loader 0.20.1+, Fabric API
- **Simple Voice Chat** (cliente e servidor)
- O mod precisa estar no servidor e em todos os clientes.

## Como usar
- **Item "Celular"**: todo jogador ganha um no primeiro acesso. Receita: ferro (6) + vidro (painel) + redstone, formato
  `IGI / IRI / III`. Tambem esta na aba Ferramentas do criativo.
- **Clique direito** com o celular na mao: ele vai para a **mao esquerda** e abre a interface. **P** tambem abre
  (precisa ter o celular no inventario). Solte o celular com a tecla de trocar de mao (F) ou guarde no inventario;
  contatos, conversas, historico e ajustes ficam salvos no mundo, nao no item.
- Barra inferior da tela = botao Inicio. ESC guarda o celular.
- Apps: Mensagens, Chamadas (historico), Contatos (busca), Grupos, Aparencia (4 temas, 4 papeis de parede), Config.
  (notificacoes, som de chamada, Nao perturbe, toques e sons de mensagem).
- Audio: botao do microfone no chat grava ate 30 s pelo Simple Voice Chat (em push-to-talk, segure a tecla).
- Chamada de voz/video: so quem esta na ligacao ouve; o outro precisa estar online e com um celular no inventario.
- Videochamada mostra a skin dos jogadores e permite ligar/desligar a camera virtual. **Nao e video real.**
- Dados em `<mundo>/celularcraft/`.

## Celular na mao (primeira pessoa)
Com o item na mao, a tela do celular aparece no canto inferior esquerdo e voce continua andando, correndo e olhando ao
redor. **Clique direito** (ou **P**) abre a versao interativa com o cursor; ESC volta a andar. Em terceira pessoa
o modelo 3D aparece na mao esquerda.

## Servidores SEM o mod (modo local)
O mod pode ser instalado so no seu cliente. Nesse modo ("LOCAL" na barra de status, sem precisar do item):
- Funciona: mensagens privadas (enviadas por `/msg` e lidas do chat, guardadas no seu PC em `config/celularcraft-local.json`),
  contatos (jogadores online), temas, papeis de parede, notificacoes e sons.
- Nao funciona: chamadas, videochamadas, audios e grupos (precisam do mod no servidor para rotear voz e guardar dados).
- O servidor precisa permitir `/msg` e usar a mensagem padrao do Minecraft; plugins que mudam esse formato nao sao reconhecidos.
- O Simple Voice Chat e opcional nesse modo; so e necessario para chamadas/audios em servidores com o mod.

## Compilar
O GitHub Actions compila a cada push (artifact `celularcraft-jar`) e publica em Releases ao criar uma tag `v*`.
Local: JDK 21+ e `./gradlew build`.

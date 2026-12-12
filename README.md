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
Tudo funciona: mensagens em tempo real, grupos, chamadas de voz, videochamada (camera virtual com a skin, nao e video real),
audios, historico de chamadas e ajustes salvos no mundo (`<mundo>/celularcraft/`).

## Apps
Mensagens, Chamadas, Contatos, Grupos, Aparencia (4 temas, 4 papeis de parede), Configuracoes (notificacoes, Nao perturbe, toques).

## Compilar
O GitHub Actions compila a cada push (artifact `celularcraft-jar`) e publica em Releases ao criar uma tag `v*`.
Local: JDK 21+ e `./gradlew build`.

# CelularCraft (Fabric 1.21.11)

Celular no Minecraft: tecla **P** abre o celular.
Chamada de voz, videochamada, mensagens, audios e grupos.

## Requisitos (todos os jogadores)
- Minecraft 1.21.11 + Fabric Loader 0.20.1+
- Fabric API
- **Simple Voice Chat** (cliente e servidor)
- Este mod precisa estar no servidor e em todos os clientes.

## Como obter o .jar sem instalar nada (GitHub)
1. Crie um repositorio no github.com e envie todos os arquivos desta pasta.
2. Aba **Actions** -> workflow **build** -> aguarde ficar verde.
3. Em **Artifacts**, baixe `celularcraft-jar` (zip) e pegue `celularcraft-1.0.0.jar`.
   **Link fixo de download:** na aba do repositorio, crie uma tag `v1.0.0`
   (Releases > Draft a new release > Choose a tag > criar `v1.0.0` > Publish).
   O workflow compila e anexa o .jar na pagina de Releases.
4. Coloque o .jar na pasta `mods` junto com Fabric API e Simple Voice Chat.

Alternativa local: JDK 21+ e `./gradlew build` -> `build/libs/celularcraft-1.0.0.jar`.

## Como usar
- **P**: abrir/guardar o celular (muda em Opcoes > Controles).
- Contatos: Msg (conversar), Lig (chamada de voz), Vid (videochamada).
- Mic no chat: grava audio de ate 30 s (fale no Simple Voice Chat; em push-to-talk, segure a tecla). Toque em Parar para enviar.
- Em chamada, ninguem por perto ouve voce; so quem esta na ligacao.
- Videochamada: mostra o rosto (skin) do outro jogador e o seu; a camera pode ser ligada/desligada. Nao e video real da tela.
- Conversas com mensagens novas mostram (n) na lista.
- Dados salvos no mundo: `<mundo>/celularcraft/`.
- Teste com 2 jogadores (servidor ou LAN).

# Protocolo CelularCraft `celularcraft:main` - versao 1

Documenta o protocolo implementado em `common/src/main/java/com/celularcraft/{Protocol,ServerProtocol,ClientProtocol}.java`.
O mesmo codigo e usado pelo mod Fabric (cliente e servidor Fabric) e pelo plugin Paper/Purpur; os bytes do fio sao identicos.

> Estado: implementado e testado **somente com stubs** (`TESTES.md`). Nao foi testado entre um cliente Fabric real e um
> servidor Paper real.

## 1. Transporte
- **Um unico canal de plugin do Minecraft: `celularcraft:main`** (mensagens de plugin = pacote `custom_payload`, nas duas direcoes).
- Fabric (cliente): `CelularPayload` (`CustomPacketPayload`), registrado em `PayloadTypeRegistry.playC2S/playS2C`; o payload e
  "bytes crus": o codec le todos os bytes restantes do pacote. Ao entrar, o Fabric anuncia o canal ao servidor por
  `minecraft:register`.
- Paper/Purpur (servidor): `Messenger.registerIncomingPluginChannel/registerOutgoingPluginChannel` + `Player.sendPluginMessage`.
  **Condicao conhecida do Paper:** ele so entrega a um jogador mensagens de um canal que o CLIENTE registrou via `minecraft:register`;
  caso contrario descarta em silencio. O mod Fabric registra o canal sozinho; por isso o servidor nunca "empurra" nada para quem
  nao fez isso. (Em redes Velocity/BungeeCord, o proxy precisa repassar o canal `celularcraft:main`; nao testado, veja o README.)
- Servidor Fabric (com o mod): o mesmo `CelularPayload` passa por `ServerPlayNetworking`; a logica e a mesma (`ServerProtocol`).

## 2. Quadro
Todo payload e um **quadro**: `u8 tipo` + corpo. Inteiros em **big-endian**; `UTF` = `u16 comprimento` + UTF-8 modificado
(`DataOutputStream.writeUTF`), com teto de comprimento verificado **antes** de alocar.

| Tipo | Valor | Direcao | Corpo |
|---|---|---|---|
| HELLO | 0x01 | C→S | `u16 versaoMax, u16 versaoMin, u32 recursos, UTF versaoDoMod` |
| WELCOME | 0x02 | S→C | `u16 versaoNegociada, u16 versaoMaxServidor, u32 recursos, UTF implementacao, UTF versaoImplementacao` |
| INCOMPAT | 0x03 | S→C | `u16 versaoMaxServidor, u16 versaoMinServidor, UTF motivo` |
| JSON_C2S | 0x10 | C→S | JSON UTF-8 (comando do celular, ate 2000 caracteres) |
| JSON_S2C | 0x11 | S→C | JSON UTF-8 (estado completo ou parcial) |
| SFX | 0x12 | S→C | `u8 tipo, u8 variante` |
| FRAME_C2S | 0x13 | C→S | PNG ate 30000 bytes e 256 px (videochamada) |
| FRAME_S2C | 0x14 | S→C | idem, repassado ao outro participante da chamada |
| PHOTO_CHUNK_C2S | 0x15 | C→S | `u16 indice` + ate 30000 bytes de PNG |
| PHOTO_S2C | 0x16 | S→C | `UTF idFoto` + PNG (ate 200000 bytes, 16..640 px) |
| HELD_S2C | 0x17 | S→C | `UTF uuid` + `u8` (1 = sacou, 0 = guardou o celular) |
| FRAG | 0x1F | S→C | `u16 idMsg, u16 indice, u16 total` + ate 30000 bytes |

Os comandos JSON (`"a"`: `sync`, `set`, `msg`, `grp`, `leave`, `mutec`, `call`, `accept`, `end`, `mute`, `cam`, `pview`, `rec`, `recstop`,
`reccancel`, `play`, `hold`, `profile`, `block`, `pstart`, `pget`, `pdel`, `loc`, `card`) sao validados
campo a campo pelo servidor (`PhoneManager`); o estado enviado ao cliente traz tambem `catd` (resumo do catalogo, 12 hex).

### Vista da videochamada (rev9)
`{"a":"pview","v":1|2|3}`: quem ASSISTE escolhe como quer ver o outro (1 = quadros do mundo dele, 2 = personagem de costas, 3 = de frente; padrao 3;
valores fora da faixa sao limitados). O estado `call` traz `pview` (como eu vejo o outro) e `pv` (como o outro quer me ver). O servidor so retransmite
`FRAME_C2S` -> `FRAME_S2C` quando o destinatario escolheu 1; nas vistas 2 e 3 nenhum quadro e enviado (o destinatario desenha o personagem no proprio
cliente) e a camera de quem esta sendo mostrado nunca e trocada.

### Modo sem plugin (rev9, so no cliente)
Sem o plugin/mod no servidor nao ha canal `celularcraft:main`. As chamadas usam `/msg` com codigos curtos que o cliente de quem recebe esconde do chat:
`CC1:R:0|1` (tocar; 1 = video), `CC1:A` (atender), `CC1:E` (encerrar/recusar/cancelar), `CC1:B` (ocupado), `CC1:C:0|1` (camera). Tocar por mais de 30 s
cancela. Sem o mod, o destinatario ve o codigo no chat. NAO ha audio privado nem quadros do mundo nesse modo.

## 3. Recursos (bits de HELLO / WELCOME)
| Bit | Nome | Significado |
|---|---|---|
| 1 | F_MESSAGES | mensagens, contatos, grupos, chamadas (sinalizacao), perfil, privacidade |
| 2 | F_PHOTOS | fotos, localizacao, cartao de perfil |
| 4 | F_VIDEO | quadros de videochamada |
| 8 | F_COSMETICS | (reservado; mantido por compatibilidade: antes particulas, hoje capas via HELD) |
| 16 | F_HELD | celular na mao visivel para outros jogadores |
| 32 | F_VOICE | **so no WELCOME**: a integracao com o Simple Voice Chat esta **operante agora** (servidor de voz iniciado e CelularCraft registrado); a mera presenca do SVC nao basta. Avaliado a cada handshake; so muda para um cliente quando ele refaz o handshake (reconexao) |

O servidor responde com a **interseccao** do que o cliente pediu e do que ele proprio oferece. Bits desconhecidos sao mascarados;
um cliente nao consegue se atribuir `F_VOICE`.

## 4. Handshake e versoes
1. Ao entrar no mundo, o cliente envia **HELLO** (primeiro tick; repete a cada 20 ticks por ate 100 ticks, depois ate 6 vezes a cada
   200 ticks, porque o registro do canal pode chegar depois do JOIN).
2. O servidor so aceita qualquer outro quadro **depois** de um HELLO valido. Antes disso, tudo e descartado e contado.
3. Versao = `min(versaoMaxCliente, versaoMaxServidor)`; se for menor que `max(minCliente, minServidor)` o servidor responde
   **INCOMPAT** e nao trata o jogador como "com o mod". O cliente entra em modo local e mostra "Servidor incompativel: atualize o mod/plugin".
4. Sucesso: **WELCOME**; o servidor marca o jogador como "com o mod", envia o estado inicial e avisa os outros jogadores com o mod.
5. Sem resposta em ~5 s o cliente assume "servidor sem CelularCraft" (modo local) e continua tentando algumas vezes; se um WELCOME chegar
   depois, o cliente muda para o modo multiplayer sem reconectar.
6. HELLO repetido em menos de 500 ms e ignorado. **Reconexao** = novo JOIN = novo handshake (o servidor esquece o jogador ao sair).

Versao atual: `VERSION = 1`, `MIN_VERSION = 1`. Regra de evolucao: campos novos so no FIM dos corpos (leitores ignoram bytes extras de HELLO/WELCOME), tipos novos
recebem novos valores; mudanca incompativel incrementa `MIN_VERSION`.

## 5. Tamanhos e fragmentacao
- Nenhum quadro no fio passa de `MAX_WIRE = 32000` bytes (limite de mensagem de plugin do Bukkit: 32766; do cliente vanilla C2S: 32767).
- Quadros S→C maiores (estado, foto) sao divididos em **FRAG** de ate 30000 bytes; mensagem remontada ate `MAX_LOGICAL = 600000`.
  O receptor remonta **uma mensagem por vez**; fragmento fora de ordem, com `total` diferente ou excedente descarta a mensagem em andamento.
- C→S nunca e fragmentado: fotos sobem em `PHOTO_CHUNK_C2S` (ate 30000 bytes cada, em ordem), antecedidas do comando JSON `pstart`
  que anuncia numero de partes e tamanho total; o servidor confere tudo.

## 6. Validacao e limites (servidor)
- Quadro vazio, tipo desconhecido, tipo S→C vindo do cliente, quadro acima do limite, UTF acima do teto, PNG invalido
  (assinatura, dimensoes, terminador IEND) ou JSON malformado: **descartado**, sem excecao e sem desconectar o jogador.
- **Frequencia:** balde de fichas por jogador (rajada 120 quadros, reposicao 60/s) mais limites por acao no `PhoneManager`
  (30 acoes/s, 4 downloads de foto/s, 10 s entre fotos, 40 fotos por jogador e 2000 no total, etc.).
- **Identidade:** o servidor usa o UUID/nome que a propria plataforma fornece (`Player.getUniqueId()`); nada no protocolo carrega
  identidade. Coordenadas compartilhadas vem do servidor, nao do cliente. Destinatarios, participantes de conversa, grupos,
  bloqueios e privacidade sao checados no servidor.
  Id desconhecido ou falsificado: recusado.

## 7. Jogadores sem o mod
Nao recebem nenhum quadro, nem tentativa de envio. Recebem apenas o que qualquer jogador vanilla recebe: avisos na barra de acao
(mensagem/chamada para eles) .

## 8. Fora do protocolo (o que **nao** usa este canal)
- Audio das chamadas: Simple Voice Chat (UDP, porta 24454 por padrao). O CelularCraft so faz a sinalizacao e roteia o audio pela API do SVC.
- Nada e enviado a servidores de autenticacao; o mod nao faz login.

## 9. Evolucao 3.3.0: capa no HELD (0x17)
- O corpo do `HELD` (servidor -> cliente) e do comando de hold (cliente -> servidor) ganhou, **no final**, um campo UTF opcional `look` (id da CAPA equipada, ex.: `judelow_case_special`).
  Regra de evolucao do final do corpo: clientes antigos ignoram o excedente; quadros antigos sem o campo sao lidos como capa padrao.
- O servidor valida o id contra o catalogo embutido (`data/celularcraft/looks/looks.json`); id invalido, de outra categoria ou acima do limite e **substituido pela capa padrao**. Nada mais dos looks (papel de parede, icones, adesivos...) trafega no protocolo.
- O servidor reenvia a quem tem o mod quando o jogador saca/guarda **ou troca de capa**; quem entra depois recebe o estado atual dos que estao com o celular na mao.
- Adesivos nao tem quadro proprio: sao mensagens de texto com o token `[[st:ID]]`.

## 10. 3.3.0 rev4: particulas removidas
Os comandos `equip`/`unequip`, os campos `cos`/`catd` do estado e a configuracao `fx` foram **removidos**. Um cliente antigo que ainda envie `equip` e ignorado sem erro (comando desconhecido); um servidor antigo continua compativel com o cliente novo (o campo `cos` ausente e tratado como "nada equipado").

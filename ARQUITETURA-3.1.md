# Arquitetura - o que mudou na 3.1.0

A 3.1.0 e uma evolucao da 3.0.0 (veja `ARQUITETURA-3.0.md`): nada foi removido; o canal JSON unico (`C2S`/`S2C`, chave `a`) e os pacotes extras continuam.

## Protocolo (`PhonePayloads`, `CelularCraft`)
- `PhotoC2S(idx, bytes<=30000)` partes de upload; `PhotoS2C(id, bytes<=200000)` download; `Held(id, on)` celular sacado/guardado.
- Acoes JSON novas (cliente -> servidor): `hold`, `profile`, `block`, `pstart`, `pget`, `pdel`, `loc`, `card`; ajuste `photos`. O estado ganhou `settings.photos/bio/banner/blocked`, contatos `bio/ban/blk`, mensagens `ph` (id da foto) e `k` ("loc"/"prof").
- `validPhoto(bytes)`: assinatura PNG, 40 B..200 KB, 16..640 px, termina em IEND. Usado no servidor (upload e download), na galeria e no cliente (recebimento e textura).

## Servidor (`PhoneManager`, `PhoneData`)
- Foto: `pstart` (privacidade, bloqueio, cooldown 10 s, cotas) -> partes em ordem -> `finishPhoto` (revalida privacidade) -> `<mundo>/celularcraft/photos/<16hex>.png`; mensagem `[Foto]` com `photo`. `pget` so para membros da conversa (4/s). `pdel` so do remetente. Limpeza de arquivos ao cortar o historico.
- `loc`/`card`: texto montado no servidor. `block`: lista por jogador; DM, foto, ligacao e cartoes respeitam o bloqueio.
- `hold`: conjunto de quem esta com o celular; `Held` so para quem tem o mod; reenviado ao entrar; desligado ao sair.

## Cliente (`src/client`)
| Classe | Papel |
|---|---|
| `HeldPhoneRenderer` + `PhoneGeometry` | `WorldRenderEvents.AFTER_ENTITIES`: desenha a caixa texturizada (`textures/entity/phone.png`, atlas 256x256) em coordenadas relativas a camera com `RenderTypes.entityCutoutNoCull`. `PhoneGeometry` (codigo puro, testado) gera as 6 faces. Qualquer excecao liga `failed` e o HUD antigo assume |
| `HeldPhones` | quem esta com o celular (informado pelo servidor) e o progresso da animacao de cada um |
| `PhoneCamera` | maquina de estados: contagem -> esconde GUI (`hideGui`) e fecha a tela -> espera 2 quadros de mundo -> `Screenshot.takeScreenshot` -> PNG em outra thread -> reduz e repete se > 200 KB -> salva -> restaura. Cancela se outra tela abrir/sair do jogo |
| `PhotoStore` / `Gallery` | galeria em disco por servidor (puro, testado): limites, favoritos, nomes validados |
| `PhotoTextures` | cache LRU (16) de `DynamicTexture`; `RemotePhotos` bytes recebidos (8 / 2 MB, so aceita o que foi pedido); `PhotoUpload` envio em partes, uma por tick |
| `Toasts` | avisos no canto da tela (mensagens novas, foto salva) |
| `ClientConfig` | `config/celularcraft/client.json` (`hand3d`, `cameraTimer`) |
| `PhoneScreen` | novas paginas CAMERA, GALLERY, PHOTO, PROFILE, CONTACT, SHARE; tela inicial em grade + dock; transicao deslizante; bolhas de foto/local/perfil no chat |
| `CelularCraftClient` | teclas (P/O/N), receivers `PhotoS2C`/`Held`, sincronizacao de `hold`, tick da camera/upload |

## Decisoes
- **Sem item registrado**: um item novo faria clientes vanilla serem recusados em servidores com o mod (e os cosmeticos por particulas dependem de aceitar vanilla). O celular 3D e um desenho do cliente, sincronizado por `Held`.
- **Falha segura**: erro de render desliga o 3D; erro de captura cancela a foto e restaura a interface.
- **Privacidade por padrao conservadora** (fotos so de quem ja conversou); o servidor, nao o cliente, e a autoridade para localizacao, bloqueio e privacidade.

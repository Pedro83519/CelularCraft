# CelularCraft 3.0.0 - Arquitetura

Base: Minecraft 1.21.11, Fabric, Fabric API 0.141.7+1.21.11, Simple Voice Chat API 2.5.0, Java 25 na compilacao.
Este arquivo descreve **o que a 3.0.0 implementa** (secoes 1-6) e, separado no fim, **o que e apenas plano** para a 3.1/3.2 (secao 7).
Nada da secao 7 existe no codigo.

## 1. Principios (valem no codigo)
1. **Identidade vem do servidor.** A chave de tudo e o UUID que o servidor entrega; o nome vem de `ServerPlayer`. O mod nao autentica, nao le tokens e nao chama servicos da Mojang/Microsoft (conferido por teste de busca no codigo-fonte). Igual em servidor online e offline-mode.
2. **Sem bypass nem falsificacao.** O mod nunca cria UUID/nome. Em offline-mode o UUID e derivado do nome pelo proprio servidor.
3. **Nenhum recurso por tipo de conta, moeda ou bloqueio.** Todos os cosmeticos ficam liberados.
4. **O servidor valida tudo.** O cliente envia so ids; posicao, existencia, taxa e tamanho sao decididos no servidor.
5. **Dados em vez de codigo.** Cosmeticos sao JSON; novos pacotes entram sem recompilar.
6. **Sem botao ficticio.** Cada botao faz uma acao real; o que nao existe nao aparece.

## 2. Mapa do codigo
```
src/main/java/com/celularcraft/                    (servidor + comum)
  CelularCraft.java        entrypoint: registra pacotes/eventos, carrega Limits e Catalog (config/celularcraft/)
  PhoneManager.java        toda a logica do servidor (mensagens, grupos, chamadas, audios, ajustes, cosmeticos equipar/sincronizar)
  PhoneData.java           dados salvos no mundo (inclui `equipped`: uuid -> posicao -> id)
  PhonePayloads.java       pacotes: JSON C2S/S2C, quadros de video, sons
  cosmetics/Slot,Catalog,Shapes,Fx,Limits
  voice/                   integracao com o Simple Voice Chat
src/client/java/com/celularcraft/client/
  CelularCraftClient, ServerSupport (modo), LocalPhone (modo sem mod), PhoneScreen (telas), Draw, ClientState, Theme, PhoneHud, PhoneVideo
src/main/resources/data/celularcraft/cosmetics/catalog.json      catalogo embutido (6 colecoes, 30 itens)
src/main/resources/assets/celularcraft/textures/gui/cosmetic/    30 icones 16x16 (gerados por script, originais)
config/celularcraft/{packs/<p>/pack.json, pack.sig, trusted-creators.json, cosmetics.json}   configuracao do usuario
tools/harness/             testes com stubs (fora do build)
docs/PACOTES.md           formato dos pacotes
```

## 3. Cosmeticos
- **Catalogo** (`Catalog`): embutido + pacotes. Item = `id, name, collection, slot, particle, color, size`. Validacao na carga (ids `a-z0-9_`, posicao/particula/colecao conhecidas, ids unicos, limites de tamanho/itens); pacote malformado e descartado por inteiro.
- **Posicoes** (`Slot`): rastro, aura, halo, asas, orbita. Um item por posicao.
- **Equipar** (`PhoneManager.equip/unequip`): acao `equip {id}` / `unequip {s}`. O servidor busca o item no catalogo, usa a posicao DO CATALOGO (ignora qualquer posicao enviada), aplica intervalo minimo de 4 ticks por jogador, grava em `PhoneData.Data.equipped` e envia o estado a todos os jogadores com o mod. Ids ausentes no catalogo (pacote removido) sao filtrados ao enviar.
- **Estado enviado**: `cos` (meus equipados) e `contacts[].cos` (equipados de quem esta online). Ajuste `fx` por jogador.
- **Efeitos** (`Fx` + `Shapes` + `Limits`): a cada `stepTicks` o servidor gera pontos (geometria pura em `Shapes`) e chama `ServerLevel.sendParticles` por ponto. Particulas comuns e `DustParticleOptions(rgb, tamanho)` para cor propria. Orientacao pela rotacao do CORPO (`yBodyRot`). Limites: teto por jogador, teto global por passo com rodizio, prioridade asas > halo > orbita > aura > rastro; espectador/invisivel/morto/"efeitos: nao" nao emitem.
- **Quem ve**: o servidor envia particulas de nivel como qualquer outra; jogadores proximos as veem mesmo sem o mod (comportamento padrao do jogo; nao verificado no jogo real). Cada particula e um pacote por observador, por isso os limites.
- **Fora da 3.0**: capas, roupas, chapeus/mascaras em modelo 3D e animacoes. Exigem renderizador no cliente; a API de renderizacao do 1.21.11 nao foi validada por compilacao.

## 4. Pacotes e o selo "Oficial"
Ver `docs/PACOTES.md`. Resumo: "Oficial" so quando `pack.sig` (Ed25519 sobre os bytes exatos do `pack.json`) confere com a chave do criador (`signer`) presente na lista LOCAL `trusted-creators.json`. Sem assinatura valida = "Personalizado (nao verificado)". Texto dentro do pacote nunca da o selo. Colecoes embutidas sao "Original, inspirada em <tema>".

## 5. Rede e modo
- Um canal JSON (`a` = acao) C2S/S2C + canais de video e som. S2C so e enviado a quem tem o mod (`hasMod`: canal declarado OU ja enviou pacote nosso).
- `ServerSupport` (cliente): OFFLINE, CONNECTING, SUPPORTED, UNSUPPORTED, FAILED. Sem o mod no servidor, `LocalPhone` cuida de `/msg`; cosmeticos mostram aviso.
- `handle()` ignora pacotes malformados (try/catch), limita 30 acoes/s por jogador e 2000 caracteres por pacote.
- Saida de jogador: durante o aviso aos outros ele ja conta como offline (`leaving`), pois o evento de desconexao pode rodar com ele ainda na lista.

## 6. Interface
`PhoneScreen`: `enum Page` fixo (HOME, MESSAGES, CHAT, CONTACTS, CALLS, GROUP, APPEARANCE, COSMETICS, SETTINGS, CALL). A tela inicial e uma grade 3 colunas x 3 linhas (7 apps; em telas baixas o cartao do jogador some). Pagina Cosmeticos: seletor `<` `>` de posicao, lista rolavel, Usar/Tirar, Tirar tudo, Efeitos sim/nao; rotulo "Oficial:"/"Personalizado:" nas colecoes de pacote.

## 7. PLANO (NAO implementado) - 3.1 e 3.2
Referencia visual: capturas de outro mod, usadas **so como inspiracao de layout** (grade de apps, listas, tela de novo grupo). Nao copiar icones, nomes nem papeis de parede; usar arte e nomes proprios.

| Versao | Conteudo planejado |
|---|---|
| 3.1 | Registro de apps (cada app uma classe), Camera (captura do mundo), Galeria, Perfil/Aparencia, Compartilhar, nova tela inicial com icones proprios, paginas e animacoes |
| 3.2 | Amigos/pedidos/bloqueio, privacidade das fotos, otimizacao, testes finais |
| Depois | Renderizacao 3D de capas/roupas no cliente (precisa validar a API do 1.21.11 compilando) |

Regras que se mantem: nenhum botao fantasma; o servidor valida tudo; fotos exigiriam limites de tamanho e taxa; padrao de privacidade conservador.

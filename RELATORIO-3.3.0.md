# Relatorio 3.3.0 - CelularCraft (Minecraft 1.21.11, Fabric + Paper/Purpur)

Base: `celularcraft-3.2.0-rev4.zip`. Nada do que funcionava foi removido; `common/`, `src/main`, `src/client` e `paper-plugin` continuam separados.

## 0. Estado de verificacao (leia primeiro)
- **Nenhum build real (Gradle) foi executado** - o ambiente nao alcanca Gradle/Fabric/Mojang/PaperMC/Maven. **Nao ha JAR nesta entrega.** Os JARs so existem depois que o seu GitHub Actions terminar com sucesso.
- Executado de verdade: `tools/harness/run.sh` (**480 ok, 0 falhas**, com stubs), `flow-check.sh`, `check-separation.sh`, `separation-test.sh` (16 ok), `paper-check.sh` (contra stubs do Bukkit), varredura javac dos fontes (so faltam simbolos do Minecraft/Fabric/SLF4J, como esperado). Stubs **nao** provam compatibilidade com Minecraft/Fabric/Paper reais.
- Nada foi jogado no Minecraft. **A posicao do celular na mao, a pose do braco, o primeiro plano do braco e os Mixins nao foram vistos em jogo.**
- As APIs do Minecraft 1.21.11 usadas nas classes novas foram conferidas na documentacao de mapeamentos (mappings.dev) quando possivel (`HumanoidModel`, `HumanoidRenderState`, `AvatarRenderState`, `PlayerSkin`, `PlayerModelType`, `NativeImage`, `RenderTypes`), mas nao compiladas. A pagina de `PlayerModel` nao pode ser consultada.

## 1. O que foi REALMENTE implementado (codigo escrito e coberto por teste de logica quando possivel)

### Off hand / modelo 3D
- `OffHandPose` (puro, testado): geometria do ombro/braco/mao a partir do corpo vanilla; em 3a pessoa o celular fica na mao esquerda, com a tela voltada para os olhos; subir/baixar continuo; agachar abaixa. Testado: 5 direcoes, celular a < 12 cm da mao, cos>0.95 da tela para os olhos, lado esquerdo, altura do peito.
- `HeldPhoneRenderer` (reescrito): 1a pessoa com o braco esquerdo do jogador (textura da skin, UV (32,48), `SLIM` considerado) e o celular preso a mao; 3a pessoa na mao quando a pose do braco foi aplicada, senao o celular fica na frente do corpo (comportamento 3.1/3.2). Nunca mexe no item da off hand; **nao ha item registrado**.
- `HumanoidModelMixin` + `ArmPoseHook`: unico Mixin, no fim de `HumanoidModel.setupAnim(HumanoidRenderState)`, levanta o braco esquerdo com transicao suave. `require=0`, `required:false`: se nao aplicar, o renderer cai no fallback. Desativado com item na off hand, usando item, nadando, voando, dormindo, montado.
- `PhoneMesh` (testado): modelo v2 com 4 formatos (padrao, fina, robusta, lamina), corpo com bordas, tela de vidro, modulo de camera com lentes e flash, botoes laterais, alto-falante; menor que o modelo antigo. 16 atlas de textura 256x256 (`tools/gen_assets.py`).
- Opcoes: tamanho 70-130 %, posicao lado/altura, liga/desliga 3D e efeitos.
- Com o plugin, os outros jogadores veem o celular e a capa (HELD + campo `look`); sem plugin, so voce.

### Tela ligada / ultimo aplicativo
- `ScreenFace` (puro, testado): renderiza a tela (96x171) por CPU - paginas Inicio, Lista, Conversa, Camera, Galeria, Perfil, Chamada, Ajustes, Texto - e `ScreenTexture` envia ao `DynamicTexture` so quando muda. Fechar a interface nao volta ao inicio.
- `ScreenAnim` (testado): escurece em repouso (0,55), acende ao usar, animacao de abrir/ligar/desligar, limite de redesenho dos efeitos.
- `PhoneSession`/`LiveSession` (testado): pagina, conversa, contato, aba, rolagem e aba de looks por servidor, `config/celularcraft/session.json`, tolerante a arquivo corrompido, maximo 32 servidores.

### Looks e colecoes (fan-made / nao oficiais)
- 50 looks em 4 colecoes; para cada criador: 2 capas, 1 capa especial (modelo proprio), 2 papeis de parede, icones, moldura, 3 adesivos, tema, efeito animado. Base: 7 capas, icones, molduras, adesivos.
- Arte 100 % original (`LookArt`, `gen_assets.py`); rotulo `Fan-made / Nao oficial` em todas; nenhuma afirmacao sobre os criadores; nenhuma colecao embutida e oficial. Colecoes anteriores (cosmeticos de particulas) e seus slots continuam.
- Desbloqueio gratuito por marcos locais (fotos, mensagens, ligacoes, dias) - **honra do cliente, nao anti-cheat**.
- Equipar/tirar, persistencia (`looks.json` do cliente), pagina "Looks" no celular, adesivos no chat, molduras ao redor do avatar, icones em formas (redondo/circulo/losango/vidro), papel de parede na tela inicial e na tela 3D, tema por look.
- So a capa e sincronizada (servidor valida contra o catalogo).

### Camera, galeria, compartilhamento
- Ja existiam e foram auditados: camera real (`Screenshot`), temporizador, clarao, galeria com miniaturas, favoritos, apagar com confirmacao, mensagem de galeria vazia, compartilhar por mensagem (so conversa privada, validado no servidor, nunca automatico).
- Novo/alterado: fotos em pasta **por jogador** (`photos/<servidor>/<jogador>/`) com migracao automatica e idempotente das fotos antigas (testada); miniaturas com data; foto tirada conta para os marcos e atualiza a tela 3D.

### Qualidade de vida
Botao fechar rapido (x), pagina "Tela 3D" (opcoes), teclas remapeaveis em Controles, adesivos, formas de icone, datas nas miniaturas, sessao restaurada, mensagens de indisponibilidade existentes mantidas. Busca/silenciar/nao lidas/favoritos de mensagens ja existiam e foram mantidos.

## 2. O que NAO foi feito / limites conhecidos
1. Nenhum build real e nenhum teste em jogo (ver secao 0). Podem existir erros de compilacao nas classes que usam o Minecraft; o Actions vai mostrar. Se o Mixin nao compilar, apague `HumanoidModelMixin.java`, `celularcraft.client.mixins.json` e a entrada `"mixins"` de `fabric.mod.json`; o celular volta a ficar na frente do corpo.
2. Posicao/rotacao da mao e do braco em 1a/3a pessoa **nao calibradas no jogo**; agachar e aproximado. Pode haver clipping em armaduras/mangas.
3. `NativeImage.setPixel` foi assumido como ARGB (conferido na doc); se as cores aparecerem trocadas, e este ponto.
4. Escala (zoom) da interface **interativa** do celular nao foi implementada: segue a Escala da GUI do Minecraft. Ha tamanho/posicao do celular 3D.
5. Looks, desbloqueios e adesivos sao locais; so a capa e vista por outros. Adesivos aparecem como `[[st:ID]]` para quem nao tem o mod e no `/msg`.
6. Sem anti-cheat dos desbloqueios; "Liberar todos (teste)" existe de proposito.
7. Dedos/animacao de digitar nao existem; troca de item enquanto o celular esta sacado nao foi testada.
8. Compartilhar foto/mensagens continua exigindo o plugin (ou mod no servidor Fabric); chamadas exigem Simple Voice Chat nos dois lados e no servidor (nao testado de verdade).
9. Fonte pixelada embutida (6x9): descendentes de algumas letras ficam apertados.
10. Mensagens longas/favoritos: sem alteracao alem do que ja existia.

## 3. Arquivos novos / principais alterados
`common/.../looks/PhoneLooks.java`, `common/src/main/resources/data/celularcraft/looks/looks.json`, `Protocol/ClientProtocol/PhoneManager` (campo `look`), cliente: `Pix`, `PixFont`, `PixFontData`, `LookArt`, `LookState`, `Looks`, `PhoneSession`, `LiveSession`, `ScreenFace`, `ScreenAnim`, `ScreenTexture`, `ScreenSnapshots`, `PixTextures`, `PhoneMesh`, `OffHandPose`, `ArmPoseHook`, `mixin/HumanoidModelMixin`, `HeldPhoneRenderer` (reescrito), `PhoneScreen`, `Draw`, `Gallery`, `PhotoStore`, `ClientConfig`, `HeldPhones`, `Theme`, `PhoneCamera`, `CelularCraftClient`; recursos: `celularcraft.client.mixins.json`, `textures/entity/phone/*.png`; ferramentas: `tools/gen_assets.py`, `tools/gen_font.py`; teste: `LookHarness`. Workflow: conferencias extras no JAR (looks.json, texturas, mixins json, classes do cliente).

## 4. Migracao
Extraia por cima de um repositorio 3.2.0-rev4 limpo; nenhum arquivo foi removido. Fotos antigas em `celularcraft/photos/<servidor>/` sao movidas para a subpasta do jogador na primeira entrada.

## 5. Como confirmar
1. Rode o Actions (mod e plugin). Envie o log se algo falhar.
2. No jogo: P, O (celular na mao esquerda), olhe em 3a pessoa (F5); abra Config. > Tela 3D para ajustar tamanho/posicao; tire fotos; abra Looks e use "Liberar todos" para ver as colecoes.

## 6. Revisao rev2 (apos o primeiro teste no jogo)
- **Braco atravessando o celular (1a pessoa):** a ponta do braco ficava dentro do corpo do aparelho. Agora a ponta fica atras do plano de tras do celular (`OffHandPose.first`, `ARM_HALF`). Novo teste com 172.800 amostras (4 modelos, varias poses/direcoes/subida): nenhum ponto do braco dentro do celular; o teste foi confirmado FALHANDO com a geometria antiga. **Continua sem ser visto no jogo.**
- **Videochamada "selfie":** novo modo (`ClientConfig.selfieCam`, padrao ligado) que usa `Options.setCameraType(CameraType.THIRD_PERSON_FRONT)` (API conferida em mappings.dev 1.21.11) enquanto a camera da chamada esta ligada e restaura a visao anterior ao desligar/encerrar/sair. Botao Selfie/Mundo na chamada. **Nao testado no jogo**; nao e webcam real.
- **Cosmeticos (particulas) no modo local:** a pagina Cosmeticos agora abre tambem em servidor SEM o CelularCraft; equipar/tirar e a opcao Efeitos ficam salvos em `config/celularcraft-local.json` e o proprio cliente desenha as particulas (`LocalFx`, mesma geometria do servidor via `FxEngine.emitPlayer`). **So voce ve**; para os outros verem e preciso o plugin/mod no servidor. Antes a pagina so mostrava "precisam do CelularCraft no servidor" e as colecoes nunca apareciam.
- **Colecoes dos criadores:** a pagina Cosmeticos ganhou filtro por colecao (Judelow, Wemmbu, Sharpness + as originais). Cada criador tem 6 itens fan-made (Rastro, Aura, Halo, Asas, Orbita, Especial) - todos `Fan-made / Nao oficial`.
- Teste novo: os 48 cosmeticos (18 de criadores) geram exatamente o custo da posicao, perto do jogador, respeitam o teto e recusam id invalido. **O desenho real das particulas (`ClientLevel.addParticle`) nao foi visto no jogo.** Se "Particulas" do Minecraft estiver em "Minimas", os efeitos somem.

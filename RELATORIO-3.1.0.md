# Relatorio da versao 3.1.0

Evolucao da 3.0.0 (nenhuma funcionalidade removida). Este relatorio separa o que foi **implementado**, o que foi **testado (e como)** e o que **esta pendente**.

## 1. Resultado em uma frase
Todo o codigo pedido foi escrito (celular 3D na mao, Camera, Galeria, Perfil, Compartilhar, nova tela inicial, privacidade/bloqueio, sincronizacao), mas **nada disso foi compilado contra o Minecraft real nem jogado**; por isso **nao ha `.jar`**.

## 2. O que foi implementado
**Celular na mao (prioridade 1)**
- Modelo 3D com textura propria (`textures/entity/phone.png`, gerada para o mod), desenhado em 1a e 3a pessoa, com animacao de sacar/guardar, balanco leve e posicao diferente ao agachar.
- Sacar/guardar com **O**, abrir interface com **P**, foto rapida com **N**. A interface antiga (celular no canto da tela) foi **mantida** como alternativa: usada se o 3D for desligado em Config. ou se falhar, e durante chamadas.
- Outros jogadores veem o celular em servidores com o mod (`hold` -> servidor valida -> `Held` so para quem tem o mod). Servidor sem o mod: so voce ve; nada e enviado.
- Nao e um item registrado, por compatibilidade com clientes sem o mod (justificativa em `ARQUITETURA-3.1.md`).

**Interface**: tela inicial em grade + dock, icones novos (camera, galeria, compartilhar, estrela, lixeira, local, bloquear, cartao), animacao de entrada, transicao deslizante, avisos (toasts), navegacao com "voltar" consciente da origem, layout compacto para telas pequenas.

**Aplicativos**: Camera (temporizador, moldura, som, clarao), Galeria (grade, favoritos, apagar com confirmacao, enviar), Perfil (frase, cor, cosmeticos, privacidade, bloqueados), Perfil de contato (mensagem, ligar, silenciar, bloquear), Compartilhar (foto, localizacao, perfil).

**Armazenamento e limites**: galeria 200 fotos/150 MB por servidor; foto <= 200 KB e 640 px; 16 texturas na GPU; 8 fotos (2 MB) recebidas na memoria; upload em partes de 30000 bytes, uma por tick; servidor: cooldown 10 s, 40 fotos/jogador, 2000 total, 4 downloads/s, expiracao de envios incompletos.

**Multiplayer/privacidade**: servidor valida PNG, tamanhos e ordem das partes; privacidade escolhida pelo destinatario (padrao conservador); bloqueio; so participantes baixam a foto; localizacao e perfil montados no servidor; mensagens/estado compativeis com a 3.0.0; modo sem o mod preservado. Nenhum codigo de autenticacao foi tocado: a identidade e a que o servidor fornece.

## 3. O que foi testado
| Verificacao | Resultado | O que prova |
|---|---|---|
| `./gradlew build` | **NAO EXECUTADO** — o ambiente nao alcanca `services.gradle.org` (HTTP 403) nem os repositorios Fabric/Mojang e nao tem JDK 25 | nada |
| Sintaxe de todos os `.java` (`javac` somente parse) | sem erros | os arquivos sao Java sintaticamente validos |
| Compilacao sem o Minecraft no classpath | so erros de tipos externos ausentes; nenhum metodo/variavel proprio faltando | consistencia interna do mod; **nao** as assinaturas reais |
| `tools/harness/run.sh` (stubs) | **282 ok, 0 falhas** (63 servidor + 41 cliente + 88 cosmeticos + 56 fotos/perfil/mao no servidor + 34 galeria/geometria/perfil local) | logica do servidor, galeria, geometria, perfil local |
| Jogo real (cliente/servidor/Voice Chat) | **nao executado** | nada |

Os testes com stubs **nao** sao prova de compatibilidade com o Minecraft real.

## 4. Pendente / riscos (o que voce precisa verificar)
1. **Compilar** (GitHub Actions). APIs usadas que foram conferidas na documentacao mas nao compiladas: `WorldRenderContext` (`matrices()`, `consumers()`, `gameRenderer()`), `Camera.position()/yRot()/xRot()/isDetached()`, `RenderTypes.entityCutoutNoCull`, `VertexConsumer.addVertex/setUv/setOverlay/setLight/setNormal`, `Screenshot.takeScreenshot`, `GuiGraphics.enableScissor/disableScissor`, `Matrix3x2fStack.scale`, `Minecraft.keyboardHandler.setClipboard`, `DeltaTracker.getGameTimeDeltaPartialTick`, `Entity.isShiftKeyDown/isInvisible`, `LivingEntity.yBodyRot/isDeadOrDying`.
2. **Celular 3D**: posicao, tamanho, rotacao, iluminacao e se as matrizes do evento sao mesmo relativas a camera (suposicao do codigo). Ajuste fino em `HeldPhoneRenderer` (constantes de posicao) se estiver fora do lugar.
3. **Camera**: se a interface realmente some nos 2 quadros esperados e a foto sai sem celular/GUI.
4. Visual de todas as telas novas, em varias resolucoes/escalas de GUI; legibilidade das miniaturas.
5. Servidor real com 2 clientes (celular visto pelo outro, fotos, privacidade, bloqueio) e servidor sem o mod.
6. Desempenho/banda com varios jogadores enviando fotos.

## 5. Limitacoes conhecidas (nao escondidas)
- Celular sem animacao de braco/dedos; fotos so em conversas privadas; sem zoom/filtros/selfie; fotos recebidas ficam so na memoria ate salvar; no modo sem o mod nao ha envio de fotos nem celular visivel para outros.
- Cosmeticos continuam sendo particulas (nao ha capas/roupas).

## 6. Arquivos
Novos no cliente: `HeldPhoneRenderer, PhoneGeometry, HeldPhones, PhoneCamera, PhotoStore, Gallery, PhotoTextures, RemotePhotos, PhotoUpload, Toasts, ClientConfig`; alterados: `PhoneScreen, PhoneHud, CelularCraftClient, LocalPhone, ClientState, Theme, PhoneVideo` (so visibilidade de `encodePng`). Servidor/comum: `PhonePayloads, CelularCraft, PhoneData, PhoneManager`. Recursos: `textures/entity/phone.png`, icones, textos de idioma. Testes: `tools/harness`.

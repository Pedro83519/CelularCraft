# Testes - CelularCraft 3.1.0

Tres categorias, que NAO se misturam:

| Categoria | O que e | Situacao nesta versao |
|---|---|---|
| **Automatizado no build** | Testes JUnit rodados por `./gradlew build` | **Nao existem.** O build so compila. |
| **Testes com stubs** | `tools/harness/run.sh`: codigo real do mod contra substitutos minimos de Minecraft/Fabric, com jogadores simulados | **282 verificacoes, 0 falhas** na ultima execucao (servidor 63 + cliente 41 + cosmeticos/identidade 88 + 3.1 fotos/perfil/mao no servidor 56 + 3.1 galeria/geometria/perfil local no cliente 34; veja abaixo). Prova a LOGICA, nao o jogo. |
| **Testes reais no Minecraft** | Cliente + servidor + Simple Voice Chat de verdade | **Nenhum foi executado.** Tudo marcado NAO TESTADO abaixo precisa ser conferido por voce. |

**Compilacao (3.1.0):** `./gradlew build` NAO foi executado (nem a 3.0.0 nem a 3.1.0 foram compiladas por quem as escreveu); nesta revisao (o ambiente nao alcanca `services.gradle.org`, nem os repositorios do Fabric/Mojang, e nao tem JDK 25). A compilacao da 3.1.0 so e confirmada pelo GitHub Actions. A versao 2.6.x compilou la (confirmado por voce); o codigo novo da 3.0 e da 3.1 ainda nao. **Por isso nao ha .jar nesta entrega.** Alem dos stubs foi feita uma checagem de sintaxe de todos os fontes (`javac` so com parse) e uma compilacao sem o Minecraft no classpath, em que os unicos erros restantes sao tipos do Minecraft/Fabric ausentes (nenhum metodo/variavel PROPRIO do mod faltando) - isso NAO verifica as assinaturas reais do Minecraft.
Risco conhecido dos stubs: se uma classe real do Minecraft tiver assinatura diferente da que foi usada (ex.: `DustParticleOptions(int, float)`, `ServerLevel.sendParticles`, `LivingEntity.yBodyRot`, `isDeadOrDying()`, `ServerPlayer.level()`), os stubs passam e o build falha. Essas assinaturas foram conferidas na documentacao dos mapeamentos 1.21.11, nao compiladas.

Legenda abaixo: **STUBS** = verificado nos testes com stubs; **NAO TESTADO** = so o jogo real prova.

## Contagem exata (ultima execucao de `tools/harness/run.sh`)
- Servidor (`PhoneManager`, mensagens/grupos/chamadas/audio/video/persistencia): 63
- Cliente (`ServerSupport`, `LocalPhone`, ajustes por servidor): 41
- Cosmeticos e identidade: 88, dos quais 3 dependem do `openssl` (sem ele o harness mostra SKIP e o total seria 85)
- Total: 192 ok, 0 falhas. (Explicacao dos numeros antigos: 104 = so servidor 63 + cliente 41, antes dos cosmeticos; 153 = 104 + 49 verificacoes de cosmeticos da primeira entrega da 3.0.0, que o TESTES.md daquela entrega nao atualizou. Agora ha 88 de cosmeticos/identidade.)

## E - 3.1.0: celular na mao, Camera, Galeria, Perfil, Compartilhar
Contagem: servidor 3.1 = 56 verificacoes (`PhotoHarness`), cliente 3.1 = 34 (`ClientHarness31`).

| Item | Estado |
|---|---|
| Servidor: privacidade de fotos (Todos / quem ja falou / Ninguem), so conversa privada, bloqueio (mensagem, foto, ligacao, perfil, local) | STUBS |
| Servidor: envio em partes (ordem, tamanho anunciado, parte avulsa ignorada, expiracao), PNG invalido/grande/dimensoes, cooldown, cotas por jogador e total | STUBS |
| Servidor: download so por participante, 4/s, apagar so o remetente (arquivo some, texto vira "[foto apagada]"), limpeza ao apagar/cortar historico, persistencia | STUBS |
| Servidor: localizacao e cartao de perfil vindos do SERVIDOR (nao ha como forjar coordenadas); frase limpa (sem `§`, controle, >40) | STUBS |
| Servidor: `hold` (sacar/guardar) validado, repassado so a quem tem o mod, enviado a quem entra, desligado quando o jogador sai | STUBS |
| Cliente: galeria em disco (salvar so foto valida, nomes unicos, ordem, favoritos persistentes, apagar, limites de 200 fotos preservando favoritas e a recem-salva, nomes maliciosos/travessia de pasta recusados) | STUBS |
| Cliente: geometria do celular 3D (tamanho, frente voltada para o rosto, tela e costas nao espelhadas, eixos ortogonais em orientacao qualquer, sem NaN olhando para cima, UVs dentro do atlas) | STUBS (a matematica; NAO como aparece no jogo) |
| Cliente: perfil no modo local (frase limpa, banner 0..7) e `client.json` | STUBS |
| **Compilacao** de todo o codigo novo do cliente (PhoneScreen, HeldPhoneRenderer, PhoneCamera, PhotoTextures, Toasts, ...) contra as classes REAIS do Minecraft 1.21.11 | **NAO TESTADO** (so o GitHub Actions) |
| **Celular 3D na mao**: se aparece, onde fica (posicao/rotacao/escala), animacao de sacar/guardar, 1a e 3a pessoa, iluminacao, textura, ordem de desenho, se `WorldRenderEvents.AFTER_ENTITIES` aceita desenhar assim (matrizes relativas a camera, buffer descarregado) | **NAO TESTADO** (a parte de maior risco) |
| **Outros jogadores verem o celular** num servidor real | **NAO TESTADO** (a logica do servidor: STUBS) |
| **Camera**: captura sem interface/celular, 2 quadros de espera, temporizador, reabrir o celular, foto <= 200 KB, `Screenshot.takeScreenshot` fora do HUD | **NAO TESTADO** |
| **Galeria**: miniaturas, visualizador, texturas na GPU (cache LRU), apagar/favoritar na tela | **NAO TESTADO** |
| **Perfil / Contato / Compartilhar** na tela: botoes, campos de texto, rolagem, privacidade, bloqueio | **NAO TESTADO** |
| **Fotos no chat** (miniaturas, "Carregando...", salvar, apagar para todos), localizacao (copiar), cartao de perfil | **NAO TESTADO** |
| **Nova tela inicial** (grade, dock, animacao, transicao deslizante com `enableScissor`, toasts) e legibilidade em varias resolucoes / "Escala da interface" | **NAO TESTADO** |
| Servidor sem o mod: celular 3D so local, Camera/Galeria/Perfil locais, nada de pacotes extras | NAO TESTADO no jogo (a ausencia de envio ao servidor: STUBS) |
| Trafego real de fotos (banda, tempo de envio de 200 KB), varios jogadores | **NAO TESTADO** |

### Roteiro manual da 3.1.0
1. Build verde no GitHub Actions. Se falhar, mande o log: as assinaturas da Camera/render sao o ponto mais provavel.
2. Mundo unico: **O** (celular aparece na mao, 1a pessoa), **F5** (3a pessoa: celular na frente do corpo), agachar, **P** (interface abre e o 3D some na 1a pessoa), ESC (volta).
3. Camera: abra o app, enquadre, toque no botao; confira que a foto nao tem celular nem interface; teste temporizador e a tecla **N**. Galeria: abra, favorite, apague (confirme), compartilhe.
4. Servidor com o mod + 2 clientes: um saca o celular, o outro tem que ve-lo; ao guardar/sair some. Enviar foto, localizacao e perfil; testar as tres opcoes de privacidade e bloquear.
5. Cliente SEM o mod num servidor comum: celular 3D so para voce, Camera/Galeria funcionam, Compartilhar mostra o aviso, `/msg` continua.
6. Janela pequena e GUI scale alta/baixa: a tela inicial e as paginas cabem?

## D - Cosmeticos e identidade (3.0.0)
| Item | Estado |
|---|---|
| Catalogo embutido: 6 colecoes x 5 itens, 30 icones existem, nenhuma colecao embutida "Oficial" | STUBS |
| Os 30 itens: equipar (posicao certa), emitir o numero esperado de particulas perto do jogador, remover | STUBS (um a um) |
| As 5 posicoes juntas = 26 particulas/passo; "Tirar tudo" | STUBS |
| Cores: itens `dust` enviam `DustParticleOptions` com a cor/tamanho do item; outras particulas nao sao tingidas; cor/tamanho de pacote e valores invalidos | STUBS |
| Pacotes: Oficial so com assinatura Ed25519 valida de criador na lista de confianca; texto `authorization/official/signer` sem assinatura = Personalizado; assinatura de outro, adulterada, lixo, lista ausente/ilegivel = Personalizado | STUBS |
| Fluxo de assinatura documentado com `openssl` (gerar chave, assinar, verificar; alterar 1 byte derruba o selo) | STUBS (3 verificacoes, requer openssl) |
| Pacote malformado/enorme/com >200 itens nao quebra o catalogo | STUBS |
| Limites: 30 jogadores x 26 (teto global 300, rodizio justo), teto por jogador, 0 desliga, `stepTicks`, `cosmetics.json` com valores fora da faixa/ilegivel, jogador morto | STUBS |
| Multiplayer simulado (2 jogadores + 1 sem o mod): B ve o que A equipou na hora, sem pacotes para quem nao tem o mod, reconexao e reinicio do servidor mantem cosmeticos, saida marca offline | STUBS |
| Offline-mode simulado (UUID v3 derivado do nome): equipar, mensagens, reconectar com o mesmo nome mantem, nome novo = identidade nova | STUBS |
| Validacao: 20 payloads invalidos (ids nulos/numeros/objetos/gigantes, JSON quebrado, posicao forjada) sem excecao e sem equipar nada; flood limitado a 30/s | STUBS |
| Nenhuma referencia a servicos de autenticacao da Mojang/Microsoft no codigo-fonte | STUBS (busca textual por padroes conhecidos; nao prova ausencia em dependencias) |
| Geometria: pontos finitos e proximos, asas atras e simetricas em 12 rotacoes, halo acima da cabeca, rastro nos pes | STUBS |
| **Jogadores SEM o mod verem as particulas** | **NAO TESTADO** (o servidor as envia como particulas comuns; so um cliente vanilla de verdade confirma) |
| **Aparencia das particulas** (asas parecem asas? halo? cor do `dust`?) e se as particulas respeitam a opcao "Particulas" do cliente | **NAO TESTADO** |
| **Desempenho real** (TPS/banda com varios jogadores) | **NAO TESTADO** (so os tetos foram verificados) |
| **Servidor offline-mode de verdade** (so o comportamento de UUIDs foi simulado) | **NAO TESTADO** |
| App Cosmeticos na tela (botoes, rolagem, selo), grade 3x3 da tela inicial, icones | **NAO TESTADO** |
| Cliente com pacote que o servidor nao tem (e o contrario) | NAO TESTADO (comportamento previsto: servidor recusa id desconhecido) |

## Roteiro de conferencia manual no jogo (para voce executar)
1. Build verde no GitHub Actions; abra o jogo com o `.jar`.
2. Mundo unico: celular > Cosmeticos: equipe os 30 itens um a um, confira o efeito, remova, "Tirar tudo", "Efeitos: nao".
3. Servidor com o mod + 2 clientes: um equipa Asas Neon; o outro precisa ver as particulas e o cosmetico em Contatos. Reconecte e confira.
4. Um cliente vanilla (sem o mod) no mesmo servidor: ele ve as particulas?
5. `online-mode=false` no `server.properties`: repita o passo 3.
6. Pacote: coloque `exemplos/pacote-exemplo` em `config/celularcraft/packs/` (servidor e cliente): deve aparecer "Personalizado". Assine conforme `docs/PACOTES.md` e liste o criador em `trusted-creators.json`: deve aparecer "Oficial".
7. Varios jogadores com tudo equipado: observe TPS e ajuste `cosmetics.json`.

## A - Singleplayer (servidor integrado, tem o mod)
| Item | Estado |
|---|---|
| Deteccao: vira "Servidor com CelularCraft" | NAO TESTADO (depende de canSend/JOIN reais) |
| Interface, temas, papeis de parede, configuracoes (por mundo) | NAO TESTADO (a gravacao dos ajustes no servidor: STUBS) |
| Mensagens | sem outros jogadores nao ha com quem conversar; contatos aparecem so ao abrir para LAN |
| Chamadas/audio | exigem Simple Voice Chat ativo no servidor integrado: NAO TESTADO |
| Troca de mundo nao herda dados do anterior | STUBS |

## B - Servidor SEM CelularCraft (modo LOCAL)
| Item | Estado |
|---|---|
| Passa por "Conectando" e so depois vira LOCAL (~3 s) | STUBS |
| Estado local pronto ao entrar (HUD correto sem abrir o celular) | STUBS |
| Contatos = jogadores online | STUBS (lista vem de `getOnlinePlayerNames`; servidores que escondem a tab list mostram menos) |
| Enviar via `/msg`, esconder o eco | STUBS (comando real nao enviado a um servidor) |
| Receber `/msg` padrao, historico, nao lidas, notificacao e som | STUBS |
| Configuracoes e tema por servidor, persistidos; reconexao com outra grafia do IP | STUBS |
| Migracao do arquivo local antigo | STUBS |
| Chamadas/grupos/audio: mensagem clara de que exigem o mod no servidor | STUBS |
| Desenho da interface, botoes, abrir/fechar com P e O | NAO TESTADO |
| Servidores com plugin de `/msg` em formato proprio | NAO SUPORTADO |

## C - Servidor COM CelularCraft (2 jogadores + 1 sem o mod)
| Item | Estado |
|---|---|
| Estado ao entrar, contatos sincronizados, flag "sem CelularCraft" | STUBS |
| Mensagens em tempo real, som, notificacao; DM de terceiros rejeitada | STUBS |
| Jogador sem o mod nao recebe pacotes do mod (so aviso na barra) | STUBS |
| Grupos | STUBS |
| Chamada: iniciar/tocar/atender/mudo/encerrar, historico, ocupado | STUBS (voz roteada por stub do Voice Chat) |
| Recusa se o alvo nao tem o mod ou algum lado nao esta no Simple Voice Chat | STUBS |
| Desconexao no meio da chamada, reconexao sem chamada fantasma | STUBS |
| Audio: gravar 12 frames, enviar, tocar so para participantes | STUBS |
| Videochamada: encaminhar/limitar quadros, descartar invalidos | STUBS |
| Primeira deteccao do mod (canal registrado apos o JOIN): outros jogadores com mod recebem o estado atualizado (compativel, online, chamada, botoes) uma unica vez; syncs seguintes nao reenviam | STUBS |
| Persistencia ao reiniciar o servidor | STUBS |
| Transicoes Conectando/Suportado/Sem resposta/Sem mod, canal tardio | STUBS |
| Audio real ouvido pelos dois jogadores | NAO TESTADO |
| Captura e exibicao do video no jogo | NAO TESTADO |
| Chamada na tela (Chamando/Atender/Recusar aparecem sozinhos) | NAO TESTADO (codigo alterado; so o jogo real prova) |

# Testes - CelularCraft 3.0.0

Tres categorias, que NAO se misturam:

| Categoria | O que e | Situacao nesta versao |
|---|---|---|
| **Automatizado no build** | Testes JUnit rodados por `./gradlew build` | **Nao existem.** O build so compila. |
| **Testes com stubs** | `tools/harness/run.sh`: codigo real do mod contra substitutos minimos de Minecraft/Fabric, com jogadores simulados | **192 verificacoes, 0 falhas** na ultima execucao (servidor 63 + cliente 41 + cosmeticos/identidade 88; veja abaixo). Prova a LOGICA, nao o jogo. |
| **Testes reais no Minecraft** | Cliente + servidor + Simple Voice Chat de verdade | **Nenhum foi executado.** Tudo marcado NAO TESTADO abaixo precisa ser conferido por voce. |

**Compilacao:** `./gradlew build` NAO foi executado nesta revisao (o ambiente nao alcanca `services.gradle.org`, nem os repositorios do Fabric/Mojang, e nao tem JDK 25). A compilacao da 3.0.0 so e confirmada pelo GitHub Actions. A versao 2.6.x compilou la (confirmado por voce); o codigo novo da 3.0 ainda nao.
Risco conhecido dos stubs: se uma classe real do Minecraft tiver assinatura diferente da que foi usada (ex.: `DustParticleOptions(int, float)`, `ServerLevel.sendParticles`, `LivingEntity.yBodyRot`, `isDeadOrDying()`, `ServerPlayer.level()`), os stubs passam e o build falha. Essas assinaturas foram conferidas na documentacao dos mapeamentos 1.21.11, nao compiladas.

Legenda abaixo: **STUBS** = verificado nos testes com stubs; **NAO TESTADO** = so o jogo real prova.

## Contagem exata (ultima execucao de `tools/harness/run.sh`)
- Servidor (`PhoneManager`, mensagens/grupos/chamadas/audio/video/persistencia): 63
- Cliente (`ServerSupport`, `LocalPhone`, ajustes por servidor): 41
- Cosmeticos e identidade: 88, dos quais 3 dependem do `openssl` (sem ele o harness mostra SKIP e o total seria 85)
- Total: 192 ok, 0 falhas. (Explicacao dos numeros antigos: 104 = so servidor 63 + cliente 41, antes dos cosmeticos; 153 = 104 + 49 verificacoes de cosmeticos da primeira entrega da 3.0.0, que o TESTES.md daquela entrega nao atualizou. Agora ha 88 de cosmeticos/identidade.)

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

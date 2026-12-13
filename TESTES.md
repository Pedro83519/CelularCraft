# Matriz de testes - CelularCraft 2.6.2

Legenda: **LOGICA** = executado com o codigo real contra stubs do Minecraft/Fabric (104 verificacoes, todas passaram).
**NAO TESTADO** = exige o jogo real (cliente + servidor + Simple Voice Chat) e deve ser conferido manualmente.
Nada abaixo foi testado dentro do Minecraft.

## A - Singleplayer (servidor integrado, tem o mod)
| Item | Estado |
|---|---|
| Deteccao: vira "Servidor com CelularCraft" | NAO TESTADO (depende de canSend/JOIN reais) |
| Interface, temas, papeis de parede, configuracoes (por mundo) | NAO TESTADO (a gravacao dos ajustes no servidor: LOGICA) |
| Mensagens | sem outros jogadores nao ha com quem conversar; contatos aparecem so ao abrir para LAN |
| Chamadas/audio | exigem Simple Voice Chat ativo no servidor integrado: NAO TESTADO |
| Troca de mundo nao herda dados do anterior | LOGICA |

## B - Servidor SEM CelularCraft (modo LOCAL)
| Item | Estado |
|---|---|
| Passa por "Conectando" e so depois vira LOCAL (~3 s) | LOGICA |
| Estado local pronto ao entrar (HUD correto sem abrir o celular) | LOGICA |
| Contatos = jogadores online | LOGICA (lista vem de `getOnlinePlayerNames`; servidores que escondem a tab list mostram menos) |
| Enviar via `/msg`, esconder o eco | LOGICA (comando real nao enviado a um servidor) |
| Receber `/msg` padrao, historico, nao lidas, notificacao e som | LOGICA |
| Configuracoes e tema por servidor, persistidos; reconexao com outra grafia do IP | LOGICA |
| Migracao do arquivo local antigo | LOGICA |
| Chamadas/grupos/audio: mensagem clara de que exigem o mod no servidor | LOGICA |
| Desenho da interface, botoes, abrir/fechar com P e O | NAO TESTADO |
| Servidores com plugin de `/msg` em formato proprio | NAO SUPORTADO |

## C - Servidor COM CelularCraft (2 jogadores + 1 sem o mod)
| Item | Estado |
|---|---|
| Estado ao entrar, contatos sincronizados, flag "sem CelularCraft" | LOGICA |
| Mensagens em tempo real, som, notificacao; DM de terceiros rejeitada | LOGICA |
| Jogador sem o mod nao recebe pacotes do mod (so aviso na barra) | LOGICA |
| Grupos | LOGICA |
| Chamada: iniciar/tocar/atender/mudo/encerrar, historico, ocupado | LOGICA (voz roteada por stub do Voice Chat) |
| Recusa se o alvo nao tem o mod ou algum lado nao esta no Simple Voice Chat | LOGICA |
| Desconexao no meio da chamada, reconexao sem chamada fantasma | LOGICA |
| Audio: gravar 12 frames, enviar, tocar so para participantes | LOGICA |
| Videochamada: encaminhar/limitar quadros, descartar invalidos | LOGICA |
| Primeira deteccao do mod (canal registrado apos o JOIN): outros jogadores com mod recebem o estado atualizado (compativel, online, chamada, botoes) uma unica vez; syncs seguintes nao reenviam | LOGICA |
| Persistencia ao reiniciar o servidor | LOGICA |
| Transicoes Conectando/Suportado/Sem resposta/Sem mod, canal tardio | LOGICA |
| Audio real ouvido pelos dois jogadores | NAO TESTADO |
| Captura e exibicao do video no jogo | NAO TESTADO |
| Chamada na tela (Chamando/Atender/Recusar aparecem sozinhos) | NAO TESTADO (codigo alterado; so o jogo real prova) |
